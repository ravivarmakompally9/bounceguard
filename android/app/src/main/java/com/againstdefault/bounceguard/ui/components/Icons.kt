package com.againstdefault.bounceguard.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The same line icons as the approved frames (ds.py ICON), 24×24, round caps. */
object BgIcons {
    private fun c(cx: Float, cy: Float, r: Float) = "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0"
    private fun rr(x: Float, y: Float, w: Float, h: Float, r: Float) =
        "M${x + r} ${y}h${w - 2 * r}a$r $r 0 0 1 $r ${r}v${h - 2 * r}a$r $r 0 0 1 ${-r} ${r}h${-(w - 2 * r)}a$r $r 0 0 1 ${-r} ${-r}v${-(h - 2 * r)}a$r $r 0 0 1 $r ${-r}z"

    private val paths = mapOf(
        "home" to listOf("M3 10.5 12 3l9 7.5V20a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z"),
        "bills" to listOf("M5 3v18l2-1.2 2 1.2 2-1.2 2 1.2 2-1.2 2 1.2 2-1.2V3l-2 1.2-2-1.2-2 1.2-2-1.2-2 1.2-2-1.2-2 1.2z", "M9 9h6M9 13h6"),
        "health" to listOf("M22 12h-4l-3 8-6-16-3 8H2"),
        "goals" to listOf(c(12f, 12f, 9f), c(12f, 12f, 5f), c(12f, 12f, 1.5f)),
        "mic" to listOf(rr(9f, 3f, 6f, 11f, 3f), "M5 11a7 7 0 0 0 14 0M12 18v3"),
        "back" to listOf("M15 5l-7 7 7 7"),
        "chev" to listOf("M9 5l7 7-7 7"),
        "down" to listOf("M6 9l6 6 6-6"),
        "settings" to listOf("M4 7h10M18 7h2M4 17h4M12 17h8", c(16f, 7f, 2f), c(10f, 17f, 2f)),
        "spark" to listOf("M12 3l2 5.5L19.5 10 14 12l-2 6-2-6-5.5-2L10 8.5z"),
        "clock" to listOf(c(12f, 12f, 9f), "M12 7v5l3 2"),
        "share" to listOf(c(18f, 5f, 3f), c(6f, 12f, 3f), c(18f, 19f, 3f), "M8.6 13.5l6.8 4M15.4 6.5l-6.8 4"),
        "bank" to listOf("M3 10l9-6 9 6M5 10v9h14v-9M9 19v-5h6v5"),
        "shield" to listOf("M12 3l8 3v6c0 4.5-3.4 8.3-8 9-4.6-.7-8-4.5-8-9V6z", "M9 12l2 2 4-4"),
        "chart" to listOf("M3 3v18h18", "M7 15l4-5 3 3 5-6"),
        "refresh" to listOf("M20 11a8 8 0 0 0-14-5L4 8M4 4v4h4M4 13a8 8 0 0 0 14 5l2-2M20 20v-4h-4"),
        "trash" to listOf("M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13"),
        "lock" to listOf(rr(5f, 11f, 14f, 10f, 2f), "M8 11V8a4 4 0 0 1 8 0v3"),
        "play" to listOf("M8 5v14l11-7z"),
        "bars" to listOf("M4 19V9M10 19V5M16 19v-7M22 19H2"),
        "phone" to listOf("M5 4h4l2 5-2.5 1.5a11 11 0 0 0 5 5L15 13l5 2v4a2 2 0 0 1-2 2A16 16 0 0 1 3 6a2 2 0 0 1 2-2"),
        "help" to listOf(c(12f, 12f, 9f), "M9.5 9.5a2.5 2.5 0 1 1 3.5 2.3c-.6.3-1 .8-1 1.5V14M12 17h.01"),
        "card" to listOf(rr(3f, 6f, 18f, 12f, 2f), "M3 10h18"),
        "bell" to listOf("M12 3a6 6 0 0 0-6 6v4l-2 3h16l-2-3V9a6 6 0 0 0-6-6zM10 20h4"),
        "wallet" to listOf(rr(3f, 6f, 18f, 13f, 3f), "M3 10h18M16 14.5h2"),
        "list" to listOf("M4 6h16M4 12h10M4 18h7"),
        "moon" to listOf("M21 12.8A9 9 0 1 1 11.2 3a7 7 0 0 0 9.8 9.8z"),
        "calendar" to listOf(rr(3f, 5f, 18f, 16f, 3f), "M3 10h18M8 3v4M16 3v4"),
        // 20 Dec redesign: more money icons for the pastel tiles (same 24 grid, round caps)
        "target" to listOf(c(12f, 12f, 9f), c(12f, 12f, 5f), c(12f, 12f, 1.5f)),
        "rent" to listOf(c(8f, 15f, 4f), "M11 12l9-9M17 6l3 3M15 8l2 2"),
        "bolt" to listOf("M13 2 4 14h7l-1 8 9-12h-7z"),
        "cash" to listOf(rr(2f, 6f, 20f, 12f, 2f), c(12f, 12f, 2.5f), "M6 9.5v.01M18 14.5v.01"),
        "rupee" to listOf("M6 4h12M6 9h12M9 4c6 0 6 10 0 10H6l8 7"),
        "info" to listOf(c(12f, 12f, 9f), "M12 11v5M12 8h.01"),
        "sparkle" to listOf("M11 4l1.8 5.2L18 11l-5.2 1.8L11 18l-1.8-5.2L4 11l5.2-1.8z", "M19 3v4M17 5h4"),
        "upi" to listOf("M6 5l5 7-5 7M13 5l5 7-5 7"),
        "receipt" to listOf("M6 3h12v18l-3-2-3 2-3-2-3 2z", "M9 8h6M9 12h6M9 16h3"),
        "send" to listOf("M21 3 10 14", "M21 3l-7 18-4-7-7-4z"),
        "speaker" to listOf("M4 9v6h4l5 4V5L8 9z", "M16 9a4 4 0 0 1 0 6M18.5 6.5a8 8 0 0 1 0 11"),
        "speaker_off" to listOf("M4 9v6h4l5 4V5L8 9z", "M17 9.5l5 5M22 9.5l-5 5"),
        "chip" to listOf(rr(6f, 6f, 12f, 12f, 2f), rr(9.5f, 9.5f, 5f, 5f, 1f), "M9 2.5v3.5M15 2.5v3.5M9 18v3.5M15 18v3.5M2.5 9h3.5M2.5 15h3.5M18 9h3.5M18 15h3.5"),
        "check" to listOf("M5 12.5l4.5 4.5L19 7"),
        "plus" to listOf("M12 5v14M5 12h14"),
        "close" to listOf("M6 6l12 12M18 6 6 18"),
        "alert" to listOf("M12 3 2 20h20z", "M12 10v4M12 17h.01"),
        "user" to listOf(c(12f, 8f, 4f), "M4 21a8 8 0 0 1 16 0"),
        "trend_up" to listOf("M3 17l6-6 4 4 8-8", "M15 7h6v6"),
        "trend_down" to listOf("M3 7l6 6 4-4 8 8", "M15 17h6v-6"),
        "keyboard" to listOf(rr(2f, 6f, 20f, 12f, 2f), "M6 10h.01M10 10h.01M14 10h.01M18 10h.01M7 14h10"),
        "sms" to listOf("M4 5h16v11H9l-5 4z", "M8 9.5h8M8 12.5h5"),
        "stop" to listOf(rr(6f, 6f, 12f, 12f, 2f)),
        "gift" to listOf(rr(3f, 8f, 18f, 4f, 1f), "M5 12v8h14v-8M12 8v12M12 8c-1.5-4-6-4-5-1 .5 1 3 1 5 1zM12 8c1.5-4 6-4 5-1-.5 1-3 1-5 1z"),
    )

    private val cache = HashMap<String, ImageVector>()

    fun get(name: String, strokeWidth: Float = 1.7f): ImageVector = cache.getOrPut("$name@$strokeWidth") {
        val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        paths.getValue(name).forEach { d ->
            b.addPath(
                pathData = PathParser().parsePathString(d).toNodes(),
                fill = if (name == "play" || name == "stop") SolidColor(Color.Black) else null,
                stroke = SolidColor(Color.Black), strokeLineWidth = strokeWidth,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
            )
        }
        b.build()
    }
}

@Composable
fun BgIcon(name: String, tint: Color, size: Dp = 20.dp, strokeWidth: Float = 1.7f, modifier: Modifier = Modifier) {
    Icon(BgIcons.get(name, strokeWidth), contentDescription = null, tint = tint, modifier = modifier.size(size))
}
