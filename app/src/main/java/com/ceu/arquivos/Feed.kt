package com.ceu.arquivos

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.sin

private fun buildItem(n: Node): MediaItem =
    MediaItem.Builder()
        .setMediaId(n.path)
        .setUri(Uri.fromFile(n.file))
        .setMediaMetadata(
            MediaMetadata.Builder().setTitle(n.file.nameWithoutExtension).setArtist("Ceu").build()
        )
        .build()

private fun fmtTime(ms: Long): String {
    val s = (ms / 1000).toInt()
    return String.format(java.util.Locale.US, "%d:%02d", s / 60, s % 60)
}

class PlayerUi {
    var playing by mutableStateOf(false)
    var pos by mutableLongStateOf(0L)
    var dur by mutableLongStateOf(0L)
}

@Composable
private fun rememberPlayerUi(player: Player?, active: Boolean): PlayerUi {
    val ui = remember { PlayerUi() }
    DisposableEffect(player, active) {
        if (player == null || !active) {
            ui.playing = false
            return@DisposableEffect onDispose { }
        }
        ui.playing = player.isPlaying
        val l = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                ui.playing = isPlaying
            }
        }
        player.addListener(l)
        onDispose { player.removeListener(l) }
    }
    LaunchedEffect(player, active) {
        while (player != null && active) {
            ui.pos = player.currentPosition
            val d = player.duration
            ui.dur = if (d == C.TIME_UNSET || d < 0) 0L else d
            delay(250)
        }
    }
    return ui
}

@Composable
private fun Glass(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.size(38.dp).clip(CircleShape).background(Color(0x73000000))
            .border(0.5.dp, Color(0x33FFFFFF), CircleShape).clickable { onClick() },
        contentAlignment = Alignment.Center
    ) { content() }
}

@Composable
private fun Pill(text: String, onClick: (() -> Unit)? = null) {
    Text(
        text, color = Color.White, fontSize = 13.sp, fontFamily = FontFamily.Monospace,
        modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(Color(0x73000000))
            .border(0.5.dp, Color(0x33FFFFFF), RoundedCornerShape(20.dp))
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    )
}

@Composable
fun FeedScreen(vm: AppVM, feed: FeedState) {
    val list = feed.list
    val controller = PlayerHub.controller
    val scope = rememberCoroutineScope()
    val startPage = feed.start.coerceIn(0, maxOf(0, list.lastIndex))
    val pager = rememberPagerState(initialPage = startPage) { list.size }
    var chromeOff by remember { mutableStateOf(false) }
    var hint by remember { mutableStateOf(list.size > 1) }
    val playable = remember(list) {
        list.withIndex().filter { it.value.kind == Kind.Video || it.value.kind == Kind.Audio }
    }
    val pageToPl = remember(list) {
        val m = HashMap<Int, Int>()
        playable.forEachIndexed { pl, iv -> m[iv.index] = pl }
        m
    }
    val s = vm.settings

    LaunchedEffect(Unit) {
        delay(3300)
        hint = false
    }

    // monta a lista de reprodução (vídeos e músicas) dentro do player
    LaunchedEffect(controller, list) {
        val c = controller ?: return@LaunchedEffect
        if (playable.isEmpty()) return@LaunchedEffect
        val startPl = pageToPl[pager.currentPage]
        c.setMediaItems(playable.map { buildItem(it.value) }, startPl ?: 0, 0L)
        c.repeatMode = if (vm.settings.loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        c.prepare()
        if (startPl != null && vm.settings.autoplay) c.play() else c.pause()
    }

    LaunchedEffect(controller, s.loop) {
        controller?.repeatMode = if (s.loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }

    // ao deslizar para outra página, troca a faixa
    LaunchedEffect(controller, list) {
        snapshotFlow { pager.settledPage }.collect { page ->
            val c = controller ?: return@collect
            val pl = pageToPl[page]
            if (pl == null) {
                c.pause()
            } else if (c.mediaItemCount > pl && c.currentMediaItemIndex != pl) {
                c.seekTo(pl, 0L)
                if (vm.settings.autoplay) c.play() else c.pause()
            }
        }
    }

    // quando a faixa muda sozinha (próxima música), acompanha com a página
    DisposableEffect(controller, list) {
        val c = controller
        if (c == null) return@DisposableEffect onDispose { }
        val l = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                    reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK
                ) {
                    val page = playable.getOrNull(c.currentMediaItemIndex)?.index ?: return
                    if (pager.currentPage != page) scope.launch { pager.animateScrollToPage(page) }
                }
            }
        }
        c.addListener(l)
        onDispose { c.removeListener(l) }
    }

    DisposableEffect(Unit) {
        onDispose {
            val c = PlayerHub.controller
            c?.pause()
            c?.clearMediaItems()
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        VerticalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
            FeedPage(list[page], pager.currentPage == page, controller)
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Glass({ vm.feed = null }) { Ico(Ic.down, Color.White, 18.dp) }
            Spacer(Modifier.width(8.dp))
            if (!chromeOff) Pill((pager.currentPage + 1).toString() + " / " + list.size)
            Spacer(Modifier.weight(1f))
            if (!chromeOff && playable.isNotEmpty()) {
                Pill(if (s.loop) "Repetir" else "Próximo") { vm.updateSettings(s.copy(loop = !s.loop)) }
                Spacer(Modifier.width(8.dp))
            }
            Glass({ chromeOff = !chromeOff }) {
                Ico(if (chromeOff) Ic.eyeOff else Ic.eye, Color.White, 18.dp)
            }
        }

        if (list.size > 1 && !chromeOff) {
            val cur = pager.currentPage
            val from = maxOf(0, cur - 5)
            val to = minOf(list.lastIndex, cur + 5)
            Column(
                Modifier.align(Alignment.CenterEnd).padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                for (i in from..to) {
                    Box(
                        Modifier.width(3.dp).height(if (i == cur) 20.dp else 8.dp).clip(CircleShape)
                            .background(if (i == cur) Color.White else Color(0x66FFFFFF))
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = hint && !chromeOff,
            enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 22.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Ico(Ic.arrowDown, Color(0xB3FFFFFF), 22.dp)
                Text("DESLIZE", color = Color(0xB3FFFFFF), fontSize = 10.sp, letterSpacing = 2.sp)
            }
        }
    }
}

@Composable
private fun FeedPage(node: Node, current: Boolean, player: Player?) {
    val ctx = LocalContext.current
    Box(Modifier.fillMaxSize()) {
        when (node.kind) {
            Kind.Image -> {
                AsyncImage(
                    model = ImageRequest.Builder(ctx).data(node.file).size(200).build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().blur(40.dp).alpha(0.45f)
                )
                AsyncImage(
                    model = ImageRequest.Builder(ctx).data(node.file).crossfade(true).build(),
                    contentDescription = node.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Kind.Video -> {
                if (current && player != null) {
                    AndroidView(
                        factory = { c ->
                            PlayerView(c).apply {
                                useController = true
                                controllerShowTimeoutMs = 2500
                                setShowNextButton(false)
                                setShowPreviousButton(false)
                            }
                        },
                        update = { it.player = player },
                        onRelease = { it.player = null },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    AsyncImage(
                        model = ImageRequest.Builder(ctx).data(node.file).videoFrameMillis(500).build(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        Modifier.align(Alignment.Center).size(64.dp).clip(CircleShape).background(Color(0x73000000)),
                        contentAlignment = Alignment.Center
                    ) { Ico(Ic.play, Color.White, 28.dp) }
                }
            }
            Kind.Audio -> AudioCard(node, current, player)
            else -> {}
        }
    }
}

@Composable
private fun StringAnim(playing: Boolean, modifier: Modifier) {
    var t by remember { mutableFloatStateOf(0f) }
    var amp by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(playing) {
        var last = withFrameNanos { it }
        while (playing || amp > 0f) {
            val now = withFrameNanos { it }
            val dt = (now - last) / 1_000_000_000f
            last = now
            t += dt
            amp = if (playing) minOf(amp + dt * 38f, 22f) else maxOf(amp - dt * 22f, 0f)
        }
    }
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val cy = h / 2f
        val a = amp / 22f * h * 0.3f
        val path = Path()
        val steps = 72
        for (i in 0..steps) {
            val x = i / steps.toFloat()
            val env = sin(PI * x)
            val y = cy + a * env * sin(x * 2.0 * PI * 2.0 + t * 14.0)
            if (i == 0) path.moveTo(0f, y.toFloat()) else path.lineTo(x * w, y.toFloat())
        }
        val brush = Brush.horizontalGradient(listOf(Color(0xFF0A84FF), Color.White, Color(0xFF0A84FF)))
        drawPath(path, brush, alpha = 0.25f, style = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(path, brush, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun AudioCard(node: Node, current: Boolean, player: Player?) {
    val meta by produceState<MediaInfo.Meta?>(null, node.path) {
        value = withContext(Dispatchers.IO) { MediaInfo.meta(node.file) }
    }
    val cover by produceState<Bitmap?>(null, node.path) {
        value = withContext(Dispatchers.IO) {
            val b = MediaInfo.meta(node.file).cover
            if (b != null) MediaInfo.decode(b, 700) else null
        }
    }
    val ui = rememberPlayerUi(player, current)
    var drag by remember { mutableStateOf<Float?>(null) }
    val cv = cover
    val title = meta?.title?.takeIf { it.isNotBlank() } ?: node.file.nameWithoutExtension
    val artist = meta?.artist?.takeIf { it.isNotBlank() } ?: "Ceu"

    Box(Modifier.fillMaxSize().background(Color(0xFF0B0B0D)), contentAlignment = Alignment.Center) {
        if (cv != null) {
            Image(
                cv.asImageBitmap(), null,
                Modifier.fillMaxSize().blur(40.dp).alpha(0.35f), contentScale = ContentScale.Crop
            )
        }
        Column(
            Modifier.fillMaxWidth(0.86f).widthIn(max = 330.dp).clip(RoundedCornerShape(24.dp))
                .background(Color(0xB31C1C1E)).border(0.5.dp, Color(0x1FFFFFFF), RoundedCornerShape(24.dp))
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(Color(0xFF111113)),
                contentAlignment = Alignment.Center
            ) {
                if (cv != null) {
                    Image(cv.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else {
                    StringAnim(ui.playing, Modifier.fillMaxSize().padding(8.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            Text(artist, color = Col.Muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(10.dp))
            val frac = drag ?: (if (ui.dur > 0) (ui.pos.toFloat() / ui.dur.toFloat()).coerceIn(0f, 1f) else 0f)
            Slider(
                value = frac,
                onValueChange = { drag = it },
                onValueChangeFinished = {
                    val d = drag
                    if (d != null && player != null && current && ui.dur > 0) player.seekTo((d * ui.dur).toLong())
                    drag = null
                },
                colors = SliderDefaults.colors(
                    thumbColor = Color.White, activeTrackColor = Col.Accent, inactiveTrackColor = Color(0xFF3A3A3C)
                )
            )
            Row(Modifier.fillMaxWidth()) {
                Text(fmtTime(if (drag != null) (drag!! * ui.dur).toLong() else ui.pos), color = Col.Muted, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                Spacer(Modifier.weight(1f))
                Text(fmtTime(ui.dur), color = Col.Muted, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
            }
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier.size(58.dp).clip(CircleShape).background(Color.White).clickable {
                    val p = player
                    if (p != null && current) {
                        if (p.isPlaying) p.pause() else {
                            if (p.playbackState == Player.STATE_ENDED) p.seekTo(0)
                            p.play()
                        }
                    }
                },
                contentAlignment = Alignment.Center
            ) {
                Ico(if (ui.playing) Ic.pause else Ic.play, Color.Black, 24.dp)
            }
        }
    }
}
