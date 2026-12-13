package com.ceu.arquivos

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import java.text.Normalizer
import kotlin.math.abs

private const val BLOG = "https://aplicativoibs.blogspot.com"

private class ApColors(
    val bg: Color, val surface: Color, val ink: Color, val ink2: Color,
    val hair: Color, val accent: Color, val field: Color
)

private fun apColors(dark: Boolean): ApColors =
    if (dark) ApColors(
        Color(0xFF000000), Color(0xFF15171C), Color(0xFFF4F5F8), Color(0xFF9AA1B0),
        Color(0x29BEC6DC), Color(0xFF3D9BFF), Color(0x2E969EB4)
    ) else ApColors(
        Color(0xFFF2F3F7), Color(0xFFFFFFFF), Color(0xFF16181D), Color(0xFF6B7280),
        Color(0x243C4252), Color(0xFF0A7AFF), Color(0x24767E94)
    )

private fun hsl(h: Float, s: Float, l: Float): Color {
    val c = (1f - abs(2f * l - 1f)) * s
    val x = c * (1f - abs((h / 60f) % 2f - 1f))
    val m = l - c / 2f
    val r: Float
    val g: Float
    val b: Float
    when {
        h < 60f -> { r = c; g = x; b = 0f }
        h < 120f -> { r = x; g = c; b = 0f }
        h < 180f -> { r = 0f; g = c; b = x }
        h < 240f -> { r = 0f; g = x; b = c }
        h < 300f -> { r = x; g = 0f; b = c }
        else -> { r = c; g = 0f; b = x }
    }
    return Color(r + m, g + m, b + m)
}

private fun hueOf(s: String): Float {
    var x = 0
    for (ch in s) x = (x * 31 + ch.code) % 360
    return x.toFloat()
}

private val MESES = listOf("jan", "fev", "mar", "abr", "mai", "jun", "jul", "ago", "set", "out", "nov", "dez")
private val MESES_LONGOS = listOf(
    "janeiro", "fevereiro", "março", "abril", "maio", "junho",
    "julho", "agosto", "setembro", "outubro", "novembro", "dezembro"
)

private fun fmtDate(d: String): String {
    if (d.length < 10) return ""
    val y = d.substring(0, 4)
    val m = d.substring(5, 7).toIntOrNull() ?: return ""
    return d.substring(8, 10) + " " + MESES.getOrElse(m - 1) { "" } + " " + y
}

private fun monthLabel(d: String): String {
    if (d.length < 7) return "Sem data"
    val m = d.substring(5, 7).toIntOrNull() ?: return "Sem data"
    return MESES_LONGOS.getOrElse(m - 1) { "" } + " " + d.substring(0, 4)
}

private val marks = Regex("\\p{M}+")
private fun norm(s: String): String =
    Normalizer.normalize(s, Normalizer.Form.NFD).replace(marks, "").lowercase()

private sealed interface BlogItem {
    class Header(val text: String) : BlogItem
    class Entry(val post: Post, val first: Boolean, val last: Boolean) : BlogItem
}

@Composable
fun BlogScreen(vm: AppVM) {
    val c = apColors(isSystemInDarkTheme())
    val q = norm(vm.blogQuery.trim())
    val filtered = if (q.isEmpty()) vm.posts
    else vm.posts.filter { norm(it.title).contains(q) || norm(it.desc).contains(q) }

    val items = ArrayList<BlogItem>()
    var currentMonth = ""
    var group = ArrayList<Post>()
    fun flush() {
        group.forEachIndexed { i, p -> items.add(BlogItem.Entry(p, i == 0, i == group.lastIndex)) }
        group = ArrayList()
    }
    for (p in filtered) {
        val ml = monthLabel(p.date)
        if (ml != currentMonth) {
            flush()
            currentMonth = ml
            items.add(BlogItem.Header(ml))
        }
        group.add(p)
    }
    flush()

    LazyColumn(Modifier.fillMaxSize().background(c.bg), contentPadding = PaddingValues(bottom = 28.dp)) {
        item(key = "hdr") {
            Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(c.accent))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        (if (vm.posts.isEmpty()) "ARTIGOS" else vm.posts.size.toString() + " PUBLICAÇÕES"),
                        color = c.ink2, fontSize = 11.sp, fontFamily = FontFamily.Monospace, letterSpacing = 1.5.sp
                    )
                }
                Text(
                    "Artigos", color = c.ink, fontSize = 40.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Text(
                    "aplicativoibs.blogspot.com", color = c.ink2, fontSize = 13.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        item(key = "search") {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).height(40.dp)
                    .clip(RoundedCornerShape(12.dp)).background(c.field).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Ico(Ic.search, c.ink2, 17.dp)
                Spacer(Modifier.width(8.dp))
                BasicTextField(
                    value = vm.blogQuery,
                    onValueChange = { vm.blogQuery = it },
                    singleLine = true,
                    textStyle = TextStyle(color = c.ink, fontSize = 16.sp),
                    cursorBrush = SolidColor(c.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (vm.blogQuery.isEmpty()) Text("Buscar artigos", color = c.ink2, fontSize = 16.sp)
                            inner()
                        }
                    }
                )
            }
        }
        if (vm.posts.isEmpty()) {
            item(key = "state") {
                Column(
                    Modifier.fillMaxWidth().padding(40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (vm.blogState == "error") {
                        Text("Não foi possível carregar os artigos.", color = c.ink2, fontSize = 15.sp, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(14.dp))
                        Box(
                            Modifier.clip(RoundedCornerShape(12.dp)).background(c.accent).clickable { vm.fetchPosts() }
                                .padding(horizontal = 22.dp, vertical = 11.dp)
                        ) { Text("Tentar de novo", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
                    } else {
                        Text("Carregando artigos…", color = c.ink2, fontSize = 15.sp)
                    }
                }
            }
        } else if (items.isEmpty()) {
            item(key = "none") {
                Text(
                    "Nenhum artigo encontrado", color = c.ink2, fontSize = 15.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(40.dp)
                )
            }
        } else {
            itemsIndexed(items, key = { i, it -> if (it is BlogItem.Entry) "p" + it.post.link + i else "h$i" }) { _, it ->
                when (it) {
                    is BlogItem.Header -> Text(
                        it.text.uppercase(), color = c.ink2, fontSize = 11.sp, fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.4.sp, modifier = Modifier.padding(start = 28.dp, top = 18.dp, bottom = 6.dp)
                    )
                    is BlogItem.Entry -> PostRow(vm, c, it)
                }
            }
        }
    }
}

@Composable
private fun PostRow(vm: AppVM, c: ApColors, e: BlogItem.Entry) {
    val r = 18.dp
    val shape = RoundedCornerShape(
        topStart = if (e.first) r else 0.dp, topEnd = if (e.first) r else 0.dp,
        bottomStart = if (e.last) r else 0.dp, bottomEnd = if (e.last) r else 0.dp
    )
    val h = hueOf(e.post.title)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(shape).background(c.surface)) {
        Row(
            Modifier.fillMaxWidth().clickable { vm.reader = e.post }.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(11.dp))
                    .background(Brush.linearGradient(listOf(hsl(h, 0.78f, 0.55f), hsl((h + 40f) % 360f, 0.78f, 0.42f)))),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    e.post.title.trim().take(1).uppercase(), color = Color.White,
                    fontSize = 20.sp, fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    e.post.title, color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                if (e.post.desc.isNotEmpty()) {
                    Text(
                        e.post.desc, color = c.ink2, fontSize = 14.sp, lineHeight = 19.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                }
                Text(fmtDate(e.post.date), color = c.ink2, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
            Spacer(Modifier.width(8.dp))
            Ico(Ic.chev, c.ink2, 16.dp)
        }
        if (!e.last) Box(Modifier.fillMaxWidth().padding(start = 72.dp).height(0.5.dp).background(c.hair))
    }
}

// ───────── leitor em tela cheia (abre o artigo) ─────────
@Composable
fun ReaderScreen(vm: AppVM, post: Post) {
    var pending by remember { mutableStateOf<PermissionRequest?>(null) }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val r = pending
        pending = null
        if (r != null) {
            if (granted) r.grant(arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE)) else r.deny()
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    setBackgroundColor(android.graphics.Color.WHITE)
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            if (!request.isForMainFrame) return false
                            val u = request.url.toString()
                            val clean = u.substringBefore('#')
                            if (clean == BLOG || clean == "$BLOG/") return false
                            if (u.startsWith("http") || u.startsWith("mailto:") || u.startsWith("tel:")) {
                                try {
                                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)))
                                } catch (e: Exception) {
                                    vm.toast("Não foi possível abrir o link")
                                }
                                return true
                            }
                            return false
                        }
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onPermissionRequest(request: PermissionRequest) {
                            val wantsMic = request.resources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)
                            if (!wantsMic) {
                                request.deny()
                                return
                            }
                            val ok = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) ==
                                PackageManager.PERMISSION_GRANTED
                            if (ok) {
                                request.grant(arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE))
                            } else {
                                pending = request
                                micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    }
                    loadDataWithBaseURL("$BLOG/", post.html, "text/html", "UTF-8", null)
                }
            },
            onRelease = { it.destroy() },
            modifier = Modifier.fillMaxSize()
        )
        // deslizar da borda esquerda para a direita fecha o artigo
        Box(
            Modifier.align(Alignment.CenterStart).fillMaxHeight().width(18.dp)
                .pointerInput(Unit) {
                    var dx = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { dx = 0f },
                        onDragEnd = { },
                        onDragCancel = { },
                        onHorizontalDrag = { _, d ->
                            dx += d
                            if (dx > 70.dp.toPx()) {
                                dx = -1_000_000f
                                vm.reader = null
                            }
                        }
                    )
                }
        )
    }
}
