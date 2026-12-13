package com.ceu.arquivos

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier

@Composable
fun CeuTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Col.Accent,
            background = Col.Bg,
            surface = Col.Bg,
            onSurface = Col.Text,
            onBackground = Col.Text
        ),
        content = content
    )
}

@Composable
fun Root(vm: AppVM, onGrant: () -> Unit, onImport: () -> Unit, onDownload: (DownloadReq) -> Unit) {
    BackHandler(enabled = vm.canGoBack()) { vm.goBack() }

    LaunchedEffect(vm.download) {
        val d = vm.download
        if (d != null) {
            vm.download = null
            onDownload(d)
        }
    }

    Surface(Modifier.fillMaxSize(), color = Col.Bg, contentColor = Col.Text) {
        Box(Modifier.fillMaxSize().background(Col.Bg)) {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f)) {
                    when (vm.tab) {
                        Tab.Files -> FilesScreen(vm, onGrant)
                        Tab.App -> BlogScreen(vm)
                        Tab.Notes -> NotesScreen(vm, onImport)
                        Tab.Settings -> SettingsScreen(vm, onGrant)
                    }
                }
                if (vm.tab == Tab.Files && vm.selMode) {
                    SelBar(vm)
                } else {
                    if (vm.tab == Tab.Files && vm.root != null && vm.clip.isNotEmpty()) PasteBar(vm)
                    TabBar(vm)
                }
            }

            SlideOverlay(vm.reader) { ReaderScreen(vm, it) }
            SlideOverlay(vm.feed) { FeedScreen(vm, it) }
            SlideOverlay(vm.doc) { DocScreen(vm, it) }
            PickerOverlay(vm)
            SheetOverlay(vm)
            PromptOverlay(vm)
            BusyOverlay(vm)
            ToastOverlay(vm)
        }
    }
}
