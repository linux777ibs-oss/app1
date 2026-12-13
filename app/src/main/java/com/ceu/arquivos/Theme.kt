package com.ceu.arquivos

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Cores no estilo iOS escuro (as mesmas do HTML original). */
object Col {
    val Bg = Color(0xFF000000)
    val Card = Color(0xFF0F0F11)
    val Inner = Color(0xFF161618)
    val Tile = Color(0xFF1C1C1E)
    val Tile2 = Color(0xFF2C2C2E)
    val Sheet = Color(0xFF121214)
    val Line = Color(0x17FFFFFF)
    val Accent = Color(0xFF0A84FF)
    val AccentDim = Color(0x380A84FF)
    val Folder = Color(0xFF3D8BFF)
    val Muted = Color(0xFF8E8E93)
    val Danger = Color(0xFFFF453A)
    val Green = Color(0xFF30D158)
    val Yellow = Color(0xFFFFD60A)
    val Orange = Color(0xFFFF9F0A)
    val Field = Color(0x3D767680)
    val Text = Color(0xFFFFFFFF)
    val Bar = Color(0xF2121214)
}

private fun circ(cx: Float, cy: Float, r: Float): String =
    "M${cx - r},${cy}a$r,$r 0 1 0 ${2 * r},0a$r,$r 0 1 0 ${-2 * r},0z"

private fun rrect(x: Float, y: Float, w: Float, h: Float, r: Float): String =
    "M${x + r},${y}h${w - 2 * r}a$r,$r 0 0 1 $r,${r}v${h - 2 * r}a$r,$r 0 0 1 ${-r},${r}h${-(w - 2 * r)}a$r,$r 0 0 1 ${-r},${-r}v${-(h - 2 * r)}a$r,$r 0 0 1 $r,${-r}z"

class IconDef(
    val d: String,
    val fill: Boolean = false,
    val stroke: Boolean = true,
    val sw: Float = 1.8f,
    val vw: Float = 24f,
    val vh: Float = 24f
) {
    val path: Path by lazy { PathParser().parsePathString(d).toPath() }
}

private const val FOLDER_TAB =
    "M3 7.5A2.5 2.5 0 0 1 5.5 5H9l2 2.5h7.5A2.5 2.5 0 0 1 21 10v7.5a2.5 2.5 0 0 1-2.5 2.5h-13A2.5 2.5 0 0 1 3 17.5z"

private const val EYE =
    "M2.04 12.32a1 1 0 0 1 0-.64C3.42 7.51 7.36 4.5 12 4.5c4.64 0 8.57 3.01 9.96 7.18.07.21.07.43 0 .64C20.58 16.49 16.64 19.5 12 19.5c-4.64 0-8.57-3.01-9.96-7.18z"

/** Ícones: os mesmos desenhos do HTML, convertidos para desenhar direto na tela. */
object Ic {
    val folder = IconDef(
        "M2 6a4 4 0 0 1 4-4h8.2c1.1 0 2.1.5 2.8 1.3L19 6h15a4 4 0 0 1 4 4v16a4 4 0 0 1-4 4H6a4 4 0 0 1-4-4z",
        fill = true, stroke = false, vw = 40f, vh = 32f
    )
    val folderTab = IconDef(FOLDER_TAB, fill = true, stroke = true)
    val folderBig = IconDef(FOLDER_TAB, fill = false, stroke = true, sw = 1.4f)
    val chev = IconDef("M9 5l7 7-7 7", sw = 2.4f)
    val chevLeft = IconDef("M15 5l-7 7 7 7", sw = 2.4f)
    val down = IconDef("M6 9l6 6 6-6", sw = 2.2f)
    val search = IconDef(circ(11f, 11f, 6.5f) + "M16 16l4.5 4.5", sw = 2f)
    val more = IconDef(circ(5f, 12f, 1.8f) + circ(12f, 12f, 1.8f) + circ(19f, 12f, 1.8f), fill = true, stroke = false)
    val apps = IconDef(
        rrect(4f, 4f, 6.5f, 6.5f, 1.6f) + rrect(13.5f, 4f, 6.5f, 6.5f, 1.6f) +
            rrect(4f, 13.5f, 6.5f, 6.5f, 1.6f) + rrect(13.5f, 13.5f, 6.5f, 6.5f, 1.6f)
    )
    val pad = IconDef(
        "M5 5.5A1.5 1.5 0 0 1 6.5 4h11A1.5 1.5 0 0 1 19 5.5V14l-5 5H6.5A1.5 1.5 0 0 1 5 17.5z" +
            "M14 19v-4a1 1 0 0 1 1-1h4M8.5 9h7M8.5 12.5h4"
    )
    val sliders = IconDef("M4 7h9M19 7h1M4 17h1M11 17h9" + circ(16f, 7f, 2.2f) + circ(8f, 17f, 2.2f))
    val play = IconDef("M8 5v14l11-7z", fill = true, stroke = false)
    val pause = IconDef("M6 5h4v14H6zM14 5h4v14h-4z", fill = true, stroke = false)
    val note = IconDef("M9 18V6l10-2v12" + circ(6f, 18f, 3f) + circ(16f, 16f, 3f))
    val image = IconDef(
        rrect(3.5f, 4.5f, 17f, 15f, 2.5f) + circ(9f, 10f, 1.6f) + "M4 17l5-4.5 3.5 3 3-2.5 5 4"
    )
    val doc = IconDef(
        "M7 3h7l5 5v12a1 1 0 0 1-1 1H7a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1z" +
            "M14 3v5h5M9 13h6M9 16.5h6"
    )
    val download = IconDef("M12 4v11m0 0l-4-4m4 4l4-4M5 20h14")
    val close = IconDef("M6 6l12 12M18 6L6 18", sw = 2.2f)
    val plus = IconDef("M12 5v14M5 12h14", sw = 2f)
    val check = IconDef("M5 12.5l4.5 4.5L19 7.5", sw = 2.4f)
    val eye = IconDef(EYE + circ(12f, 12f, 3f))
    val eyeOff = IconDef(EYE + circ(12f, 12f, 3f) + "M4 4l16 16")
    val speaker = IconDef(
        "M19.1 5.6a9 9 0 0 1 0 12.8M16.5 8.3a5 5 0 0 1 0 7.4" +
            "M12 6.75l-4.5 3.75h-3a.75.75 0 0 0-.75.75v3.5c0 .41.34.75.75.75h3l4.5 3.75z"
    )
    val wrap = IconDef("M3.75 6.75h16.5M3.75 12h16.5m-16.5 5.25H12")
    val arrowDown = IconDef("M12 4.5v15m0 0l6.75-6.75M12 19.5l-6.75-6.75", sw = 2.2f)
    val copy = IconDef(
        rrect(8.5f, 8.5f, 11f, 11f, 2.2f) +
            "M15.5 8.5V6.2A2.2 2.2 0 0 0 13.3 4H6.2A2.2 2.2 0 0 0 4 6.2v7.1a2.2 2.2 0 0 0 2.2 2.2h2.3"
    )
    val cut = IconDef(circ(6f, 6.5f, 2.5f) + circ(6f, 17.5f, 2.5f) + "M8 8l11 9M8 16L19 7")
    val trash = IconDef("M5 7h14M10 7V4.5h4V7M7 7l1 13h8l1-13")
}

@Composable
fun Ico(def: IconDef, tint: Color, size: Dp = 24.dp, modifier: Modifier = Modifier, height: Dp = size) {
    Canvas(modifier.size(size, height)) {
        val s = minOf(this.size.width / def.vw, this.size.height / def.vh)
        scale(s, Offset.Zero) {
            if (def.fill) drawPath(def.path, tint)
            if (def.stroke) {
                drawPath(def.path, tint, style = Stroke(def.sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}
