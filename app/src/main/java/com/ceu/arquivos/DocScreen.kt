package com.ceu.arquivos

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

// ───────── PDF ─────────
class PdfDoc(file: File) {
    private val pfd: ParcelFileDescriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer = PdfRenderer(pfd)
    private val lock = Mutex()
    private var closed = false
    val count: Int = renderer.pageCount
    val sizes: List<Pair<Int, Int>>

    init {
        val l = ArrayList<Pair<Int, Int>>()
        for (i in 0 until count) {
            val p = renderer.openPage(i)
            try {
                l.add(Pair(maxOf(1, p.width), maxOf(1, p.height)))
            } finally {
                p.close()
            }
        }
        sizes = l
    }

    suspend fun render(i: Int, widthPx: Int): Bitmap? = lock.withLock {
        if (closed) return@withLock null
        withContext(Dispatchers.IO) {
            val (w, h) = sizes[i]
            val scale = widthPx.toFloat() / w
            val bmp = Bitmap.createBitmap(widthPx, maxOf(1, (h * scale).toInt()), Bitmap.Config.ARGB_8888)
            bmp.eraseColor(android.graphics.Color.WHITE)
            val p = renderer.openPage(i)
            try {
                p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            } finally {
                p.close()
            }
            bmp
        }
    }

    suspend fun closeSafely() {
        lock.withLock {
            if (closed) return
            closed = true
            try {
                renderer.close()
            } catch (e: Exception) {
            }
            try {
                pfd.close()
            } catch (e: Exception) {
            }
        }
    }
}

@Composable
private fun PdfView(node: Node) {
    var doc by remember { mutableStateOf<PdfDoc?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(node.path) {
        try {
            doc = withContext(Dispatchers.IO) { PdfDoc(node.file) }
        } catch (e: Exception) {
            failed = true
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            val d = doc
            if (d != null) CoroutineScope(Dispatchers.IO).launch { d.closeSafely() }
        }
    }
    val d = doc
    Box(Modifier.fillMaxSize().background(Color(0xFF2A2A2D))) {
        if (failed) {
            Text("Não foi possível abrir este PDF", color = Col.Muted, modifier = Modifier.align(Alignment.Center))
        } else if (d == null) {
            CircularProgressIndicator(color = Col.Accent, modifier = Modifier.align(Alignment.Center).size(32.dp))
        } else {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val wPx = minOf(constraints.maxWidth, 1600)
                LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(d.count) { i ->
                        val (pw, ph) = d.sizes[i]
                        val bmp by produceState<Bitmap?>(null, i, wPx) { value = d.render(i, wPx) }
                        Box(Modifier.fillMaxWidth().aspectRatio(pw.toFloat() / ph).background(Color.White)) {
                            val b = bmp
                            if (b != null) {
                                Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillWidth)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ───────── página HTML ─────────
@Composable
private fun WebFileView(node: Node) {
    AndroidView(
        factory = { c ->
            WebView(c).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = true
                settings.mediaPlaybackRequiresUserGesture = false
                webViewClient = WebViewClient()
                loadUrl(Uri.fromFile(node.file).toString())
            }
        },
        onRelease = { it.destroy() },
        modifier = Modifier.fillMaxSize().background(Color.White)
    )
}

// ───────── tela do editor / leitor ─────────
@Composable
fun DocScreen(vm: AppVM, node: Node) {
    val isText = node.kind == Kind.Text
    var editor by remember { mutableStateOf<EditText?>(null) }
    var content by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (isText) {
            content = try {
                withContext(Dispatchers.IO) { Fs.readText(node.file) }
            } catch (e: Exception) {
                vm.toast("Erro ao abrir: " + (e.message ?: ""))
                ""
            }
        }
    }

    DisposableEffect(editor) {
        val e = editor
        val prov: (() -> String)? = if (e != null) {
            { e.text.toString() }
        } else null
        vm.docTextProvider = prov
        onDispose { vm.docTextProvider = null }
    }

    // salva sozinho as notas a cada 10 segundos
    LaunchedEffect(Unit) {
        while (true) {
            delay(10000)
            if (isText && node.local && vm.docDirty) vm.saveDoc(true)
        }
    }

    Column(Modifier.fillMaxSize().background(Col.Bg)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RoundBtn(Ic.down) { vm.closeDoc() }
            Row(
                Modifier.weight(1f).then(if (node.local) Modifier.clickable { vm.renameNote(node) } else Modifier),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    node.name, color = Col.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                )
                if (vm.docDirty) {
                    Box(Modifier.padding(start = 8.dp).size(8.dp).clip(CircleShape).background(Col.Yellow))
                }
            }
            if (isText) {
                RoundBtn(Ic.speaker, if (vm.tts.active) Col.Orange else Col.Accent) {
                    vm.tts.toggle(editor?.text?.toString() ?: "")
                }
                RoundBtn(Ic.wrap, if (!vm.settings.wrap) Col.Orange else Col.Accent) {
                    vm.updateSettings(vm.settings.copy(wrap = !vm.settings.wrap))
                }
                RoundBtn(Ic.check) { vm.saveDoc(false) }
            }
            RoundBtn(Ic.download) {
                vm.requestDownload(node, if (isText) editor?.text?.toString() else null)
            }
        }
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(Col.Line))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (node.kind) {
                Kind.Text -> {
                    val c = content
                    if (c == null) {
                        CircularProgressIndicator(color = Col.Accent, modifier = Modifier.align(Alignment.Center).size(32.dp))
                    } else {
                        AndroidView(
                            factory = { ctx ->
                                EditText(ctx).apply {
                                    background = null
                                    setTextColor(0xF2FFFFFF.toInt())
                                    setHintTextColor(0xFF636366.toInt())
                                    hint = "Escreva algo brilhante…"
                                    textSize = 17f
                                    setLineSpacing(0f, 1.45f)
                                    gravity = Gravity.TOP or Gravity.START
                                    inputType = InputType.TYPE_CLASS_TEXT or
                                        InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                                        InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                                    val d = resources.displayMetrics.density
                                    setPadding((22 * d).toInt(), (20 * d).toInt(), (22 * d).toInt(), (90 * d).toInt())
                                    highlightColor = 0x660A84FF
                                    isVerticalScrollBarEnabled = true
                                    setHorizontallyScrolling(!vm.settings.wrap)
                                    setText(c)
                                    addTextChangedListener(object : TextWatcher {
                                        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                                        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                                        override fun afterTextChanged(s: Editable?) {
                                            if (!vm.docDirty) vm.docDirty = true
                                        }
                                    })
                                    editor = this
                                }
                            },
                            update = { it.setHorizontallyScrolling(!vm.settings.wrap) },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                Kind.Pdf -> PdfView(node)
                Kind.Web -> WebFileView(node)
                else -> {}
            }
        }
    }
}
