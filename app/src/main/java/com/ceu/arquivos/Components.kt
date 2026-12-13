package com.ceu.arquivos

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.util.LruCache
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

// ───────── dados de áudio (capa, título, artista) ─────────
object MediaInfo {
    class Meta(val title: String, val artist: String, val cover: ByteArray?)

    private val cache = object : LruCache<String, Meta>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Meta): Int = (value.cover?.size ?: 0) + 64
    }

    fun meta(f: File): Meta {
        val k = f.absolutePath
        val hit = cache.get(k)
        if (hit != null) return hit
        var m = Meta("", "", null)
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(k)
            m = Meta(
                r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE) ?: "",
                r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST) ?: "",
                r.embeddedPicture
            )
        } catch (e: Exception) {
        } finally {
            try {
                r.release()
            } catch (e: Exception) {
            }
        }
        cache.put(k, m)
        return m
    }

    fun decode(bytes: ByteArray, max: Int): Bitmap? {
        return try {
            val o = BitmapFactory.Options()
            o.inJustDecodeBounds = true
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
            var s = 1
            while (o.outWidth / (s * 2) >= max && o.outHeight / (s * 2) >= max) s *= 2
            val o2 = BitmapFactory.Options()
            o2.inSampleSize = s
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o2)
        } catch (e: Exception) {
            null
        }
    }
}

// ───────── miniaturas ─────────
private val ThumbBg = Brush.linearGradient(listOf(Color(0xFF2A2A2E), Color(0xFF1B1B1E)))

@Composable
private fun Placeholder(icon: IconDef) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Ico(icon, Color(0x59FFFFFF), 30.dp)
    }
}

@Composable
fun Thumb(node: Node) {
    val ctx = LocalContext.current
    Box(Modifier.fillMaxSize().background(ThumbBg)) {
        when (node.kind) {
            Kind.Image -> {
                Placeholder(Ic.image)
                AsyncImage(
                    model = ImageRequest.Builder(ctx).data(node.file).size(320).crossfade(true).build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Kind.Video -> {
                Placeholder(Ic.play)
                AsyncImage(
                    model = ImageRequest.Builder(ctx).data(node.file).videoFrameMillis(500).size(320).build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    Modifier.align(Alignment.Center).size(34.dp).clip(CircleShape).background(Color(0x73000000)),
                    contentAlignment = Alignment.Center
                ) { Ico(Ic.play, Color.White, 16.dp) }
            }
            Kind.Audio -> {
                val cover by produceState<Bitmap?>(null, node.path) {
                    value = withContext(Dispatchers.IO) {
                        val b = MediaInfo.meta(node.file).cover
                        if (b != null) MediaInfo.decode(b, 320) else null
                    }
                }
                Placeholder(Ic.note)
                val c = cover
                if (c != null) {
                    Image(c.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
            }
            Kind.Text -> {
                val snippet by produceState<String?>(null, node.path) {
                    value = withContext(Dispatchers.IO) {
                        try {
                            Fs.readSnippet(node.file)
                        } catch (e: Exception) {
                            ""
                        }
                    }
                }
                val t = snippet
                if (t.isNullOrBlank()) {
                    Placeholder(Ic.doc)
                } else {
                    Text(
                        t,
                        modifier = Modifier.fillMaxSize().padding(10.dp),
                        color = Color(0xB3FFFFFF),
                        fontSize = 9.sp,
                        lineHeight = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        overflow = TextOverflow.Clip
                    )
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color(0xFF1B1B1E))
                        )
                    )
                }
            }
            else -> Placeholder(Ic.doc)
        }
    }
}

@Composable
fun SelCircle(selected: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier.size(22.dp).clip(CircleShape)
            .background(if (selected) Col.Accent else Color(0x59000000))
            .border(2.dp, if (selected) Col.Accent else Color(0xBFFFFFFF), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (selected) Ico(Ic.check, Color.White, 13.dp)
    }
}

@Composable
fun Tile(vm: AppVM, node: Node, media: List<Node>, modifier: Modifier = Modifier) {
    val haptic = LocalHapticFeedback.current
    val selected = vm.sel.contains(node.path)
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier
            .clip(shape)
            .background(Col.Tile)
            .border(if (selected) 2.5.dp else 0.5.dp, if (selected) Col.Accent else Col.Line, shape)
            .pointerInput(node) {
                detectTapGestures(
                    onTap = {
                        if (vm.selMode && !node.local) vm.toggleSel(node) else vm.openNode(node, media)
                    },
                    onLongPress = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (node.local) vm.nodeMenu(node)
                        else if (vm.selMode) vm.toggleSel(node)
                        else vm.startSel(node)
                    }
                )
            }
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            Thumb(node)
            if (vm.selMode && !node.local) {
                SelCircle(selected, Modifier.align(Alignment.TopStart).padding(6.dp))
            }
        }
        Column(Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 10.dp)) {
            Text(
                node.name, color = Col.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(kindLabel(node.kind), color = Col.Muted, fontSize = 12.sp, maxLines = 1)
        }
    }
}

// ───────── cabeçalho de cada tela ─────────
@Composable
fun ScreenHeader(title: String, sub: String?, actions: @Composable () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title, color = Col.Text, fontSize = 34.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f), maxLines = 1
            )
            actions()
        }
        if (sub != null) {
            Text(sub, color = Col.Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun RoundBtn(icon: IconDef, tint: Color = Col.Accent, onClick: () -> Unit) {
    Box(
        Modifier.size(38.dp).clip(CircleShape).clickable { onClick() },
        contentAlignment = Alignment.Center
    ) { Ico(icon, tint, 22.dp) }
}

@Composable
fun SearchField(vm: AppVM) {
    val fr = remember { FocusRequester() }
    LaunchedEffect(vm.searchOpen) {
        if (vm.searchOpen) {
            delay(60)
            try {
                fr.requestFocus()
            } catch (e: Exception) {
            }
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(11.dp)).background(Col.Field).padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Ico(Ic.search, Col.Muted, 17.dp)
            Spacer(Modifier.width(8.dp))
            BasicTextField(
                value = vm.query,
                onValueChange = { vm.onQuery(it) },
                singleLine = true,
                textStyle = TextStyle(color = Col.Text, fontSize = 16.sp),
                cursorBrush = SolidColor(Col.Accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.weight(1f).focusRequester(fr),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (vm.query.isEmpty()) Text("Buscar em todas as pastas", color = Col.Muted, fontSize = 16.sp)
                        inner()
                    }
                }
            )
        }
        Text(
            "Cancelar", color = Col.Accent, fontSize = 16.sp,
            modifier = Modifier.padding(start = 12.dp).clickable { vm.toggleSearch(false) }
        )
    }
}

// ───────── animação de entrada das telas cheias ─────────
class Holder<T> {
    var v: T? = null
}

@Composable
fun <T : Any> SlideOverlay(value: T?, content: @Composable (T) -> Unit) {
    val holder = remember { Holder<T>() }
    if (value != null) holder.v = value
    AnimatedVisibility(
        visible = value != null,
        enter = slideInVertically(tween(340)) { it },
        exit = slideOutVertically(tween(280)) { it }
    ) {
        val v = holder.v
        if (v != null) {
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) { content(v) }
        }
    }
}

// ───────── menu (action sheet) ─────────
@Composable
fun SheetOverlay(vm: AppVM) {
    val s = vm.sheet ?: return
    Box(
        Modifier.fillMaxSize().background(Color(0x8C000000))
            .pointerInput(Unit) { detectTapGestures { vm.sheet = null } },
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(8.dp)
                .pointerInput(Unit) { detectTapGestures { } },
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0xF52C2C2E))) {
                if (s.title.isNotEmpty()) {
                    Text(
                        s.title, color = Col.Muted, fontSize = 13.sp, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                    Box(Modifier.fillMaxWidth().height(0.5.dp).background(Col.Line))
                }
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    s.actions.forEachIndexed { i, a ->
                        if (i > 0) Box(Modifier.fillMaxWidth().height(0.5.dp).background(Col.Line))
                        Box(
                            Modifier.fillMaxWidth().clickable {
                                vm.sheet = null
                                a.fn()
                            }.padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(a.label, color = if (a.red) Col.Danger else Col.Accent, fontSize = 18.sp, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF2C2C2E))
                    .clickable { vm.sheet = null }.padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Cancelar", color = Col.Accent, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

// ───────── janela de texto (renomear, nova pasta...) ─────────
@Composable
fun PromptOverlay(vm: AppVM) {
    val p = vm.prompt ?: return
    var tv by remember(p) { mutableStateOf(TextFieldValue(p.value, TextRange(0, p.value.length))) }
    val fr = remember { FocusRequester() }
    LaunchedEffect(p) {
        delay(80)
        try {
            fr.requestFocus()
        } catch (e: Exception) {
        }
    }
    fun ok() {
        val v = tv.text.trim()
        if (v.isEmpty()) return
        vm.prompt = null
        p.onOk(v)
    }
    Box(
        Modifier.fillMaxSize().background(Color(0x99000000))
            .pointerInput(Unit) { detectTapGestures { vm.prompt = null } },
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.widthIn(max = 320.dp).fillMaxWidth().padding(horizontal = 24.dp)
                .clip(RoundedCornerShape(18.dp)).background(Color(0xFF2C2C2E))
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(20.dp)
        ) {
            Text(p.title, color = Col.Text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFF1C1C1E)).padding(horizontal = 12.dp, vertical = 11.dp)) {
                BasicTextField(
                    value = tv,
                    onValueChange = { tv = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Col.Text, fontSize = 16.sp),
                    cursorBrush = SolidColor(Col.Accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { ok() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(fr)
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(Color(0xFF3A3A3C))
                        .clickable { vm.prompt = null }.padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) { Text("Cancelar", color = Col.Text, fontSize = 16.sp) }
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(Col.Accent)
                        .clickable { ok() }.padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) { Text("OK", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

@Composable
fun BusyOverlay(vm: AppVM) {
    val b = vm.busy ?: return
    Box(
        Modifier.fillMaxSize().background(Color(0x99000000)).pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.widthIn(max = 280.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFF2C2C2E)).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CircularProgressIndicator(color = Col.Accent, strokeWidth = 3.dp, modifier = Modifier.size(34.dp))
            if (b.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Text(b, color = Col.Text, fontSize = 14.sp, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun ToastOverlay(vm: AppVM) {
    val id = vm.toastId
    LaunchedEffect(id) {
        delay(2400)
        vm.clearToast(id)
    }
    val holder = remember { Holder<String>() }
    val m = vm.toastMsg
    if (m != null) holder.v = m
    Box(Modifier.fillMaxSize().padding(bottom = 96.dp), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(visible = m != null, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut()) {
            Text(
                holder.v ?: "", color = Col.Text, fontSize = 14.sp, textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 340.dp).clip(RoundedCornerShape(20.dp))
                    .background(Color(0xF22C2C2E)).padding(horizontal = 18.dp, vertical = 11.dp)
            )
        }
    }
}

// ───────── escolher outra pasta ─────────
@Composable
fun PickerOverlay(vm: AppVM) {
    val dir = vm.picker ?: return
    val subs by produceState<List<File>?>(null, dir) {
        value = null
        value = withContext(Dispatchers.IO) {
            (dir.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") }
                ?.sortedBy { Fs.sortKey(it.name) }) ?: emptyList()
        }
    }
    val up = dir.parentFile?.takeIf { it.canRead() }
    Column(Modifier.fillMaxSize().background(Col.Sheet).pointerInput(Unit) { detectTapGestures { } }) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundBtn(Ic.chevLeft) { vm.picker = up }
            Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                Text("Escolher pasta", color = Col.Text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text(dir.absolutePath, color = Col.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            RoundBtn(Ic.close, Col.Muted) { vm.picker = null }
        }
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(Col.Line))
        val list = subs
        Box(Modifier.weight(1f)) {
            if (list == null) {
                CircularProgressIndicator(color = Col.Accent, modifier = Modifier.align(Alignment.Center).size(30.dp))
            } else if (list.isEmpty()) {
                Text("Nenhuma subpasta", color = Col.Muted, fontSize = 15.sp, modifier = Modifier.align(Alignment.Center))
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(list, key = { it.absolutePath }) { f ->
                        Row(
                            Modifier.fillMaxWidth().clickable { vm.picker = f }.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Ico(Ic.folder, Col.Folder, 30.dp, height = 24.dp)
                            Spacer(Modifier.width(14.dp))
                            Text(f.name, color = Col.Text, fontSize = 17.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Ico(Ic.chev, Col.Muted, 18.dp)
                        }
                    }
                }
            }
        }
        Box(
            Modifier.fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(14.dp)).background(Col.Accent)
                .clickable {
                    vm.picker = null
                    vm.openRoot(dir)
                }.padding(vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("Usar esta pasta", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

// ───────── barras de baixo ─────────
@Composable
fun TabBar(vm: AppVM) {
    val tabs = listOf(
        Triple(Tab.Files, Ic.folderTab, "Arquivos"),
        Triple(Tab.App, Ic.apps, "App"),
        Triple(Tab.Notes, Ic.pad, "Notas"),
        Triple(Tab.Settings, Ic.sliders, "Config.")
    )
    Column(Modifier.fillMaxWidth().background(Col.Bar)) {
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(Col.Line))
        Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 6.dp)) {
            for ((t, icon, label) in tabs) {
                val on = vm.tab == t
                Column(
                    Modifier.weight(1f).clickable { vm.setTab(t) }.padding(vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Ico(icon, if (on) Col.Accent else Col.Muted, 26.dp)
                    Text(label, color = if (on) Col.Accent else Col.Muted, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun SelBtn(icon: IconDef, label: String, red: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = if (red) Col.Danger else Col.Accent
    Column(
        modifier.clickable(enabled = enabled) { onClick() }.padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Ico(icon, if (enabled) c else Col.Muted, 24.dp)
        Text(label, color = if (enabled) c else Col.Muted, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun SelBar(vm: AppVM) {
    Column(Modifier.fillMaxWidth().background(Col.Bar)) {
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(Col.Line))
        Text(
            vm.sel.size.toString() + (if (vm.sel.size == 1) " selecionado" else " selecionados"),
            color = Col.Muted, fontSize = 12.sp, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
        )
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            SelBtn(Ic.copy, "Copiar", false, true, Modifier.weight(1f)) { vm.doClip("copy") }
            SelBtn(Ic.cut, "Recortar", false, true, Modifier.weight(1f)) { vm.doClip("cut") }
            SelBtn(Ic.trash, "Excluir", true, true, Modifier.weight(1f)) { vm.askDelete() }
            SelBtn(Ic.more, "Mais", false, true, Modifier.weight(1f)) { vm.selMore() }
        }
    }
}

@Composable
fun PasteBar(vm: AppVM) {
    val target = vm.currentTarget()
    val n = vm.clip.size
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(16.dp)).background(Col.Tile2).padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).clickable { vm.chooseTarget() }) {
            Text(
                (if (vm.clipMode == "cut") "Recortado: " else "Copiado: ") + n + (if (n == 1) " item" else " itens"),
                color = Col.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold
            )
            Text(
                "Colar em: " + (target?.name ?: "") + " · toque para trocar",
                color = Col.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            Modifier.clip(RoundedCornerShape(10.dp)).background(Col.Accent).clickable { vm.doPaste() }
                .padding(horizontal = 16.dp, vertical = 9.dp)
        ) { Text("Colar", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
        Spacer(Modifier.width(2.dp))
        RoundBtn(Ic.close, Col.Muted) { vm.clearClip() }
    }
}
