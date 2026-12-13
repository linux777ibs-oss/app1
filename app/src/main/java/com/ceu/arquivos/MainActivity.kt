package com.ceu.arquivos

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings as AndroidSettings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    private val vm: AppVM by viewModels()
    private var pendingDownload: DownloadReq? = null

    private val storagePerms = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        vm.refreshAccess()
    }

    private val notifPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private val createDoc = registerForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val req = pendingDownload
        pendingDownload = null
        if (uri != null && req != null) vm.writeDownload(req, uri)
    }

    private val pickText = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) vm.importText(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PlayerHub.connect(this)
        askNotificationsOnce()
        setContent {
            CeuTheme {
                Root(
                    vm = vm,
                    onGrant = { requestAccess() },
                    onImport = { pickText.launch("*/*") },
                    onDownload = { req ->
                        pendingDownload = req
                        createDoc.launch(req.node.name)
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        vm.refreshAccess()
    }

    private fun requestAccess() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                startActivity(
                    Intent(
                        AndroidSettings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            } catch (e: Exception) {
                try {
                    startActivity(Intent(AndroidSettings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                } catch (e2: Exception) {
                    vm.toast("Abra Configurações > Apps > Ceu > Permissões e permita todos os arquivos")
                }
            }
        } else {
            storagePerms.launch(
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                )
            )
        }
    }

    private fun askNotificationsOnce() {
        if (Build.VERSION.SDK_INT < 33) return
        val prefs = getSharedPreferences("ceu_prefs", MODE_PRIVATE)
        if (prefs.getBoolean("asked_notif", false)) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        ) return
        prefs.edit().putBoolean("asked_notif", true).apply()
        notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
