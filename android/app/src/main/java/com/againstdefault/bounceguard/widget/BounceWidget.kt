package com.againstdefault.bounceguard.widget

import com.againstdefault.bounceguard.ui.i18n.tr

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.againstdefault.bounceguard.ui.theme.Bg
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.againstdefault.bounceguard.MainActivity
import com.againstdefault.bounceguard.R
import com.againstdefault.bounceguard.engine.FreeToSpend
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The home-screen widget (frame Widget.dc.html, spec 12.2 / 12.5): free to spend till salary, ₹ a day in
 * green / amber / red, the next bill and whether it is short, and the fix. One widget, two layouts:
 * the 4 × 2 card and, when resized small, the 2 × 2 tile.
 */
class BounceWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(SMALL, SMALL_TALL, WIDE, WIDE_TALL))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = WidgetSync.repo(context)
        WidgetSync.applyLanguage(context)
        // a cold process starts with no snapshot yet; wait briefly for the first one
        val first = withTimeoutOrNull(10_000) { repo.snapshot.filterNotNull().first() }
        val initial = WidgetData.from(first)
        provideContent {
            // while the widget session is open, new SMS or cash logs redraw it straight away
            val live = remember { repo.snapshot.filterNotNull().map(WidgetData::from) }
            val data by live.collectAsState(initial)
            Content(data)
        }
    }

    companion object {
        val SMALL = DpSize(110.dp, 110.dp)
        val SMALL_TALL = DpSize(110.dp, 160.dp)
        val WIDE = DpSize(250.dp, 110.dp)
        val WIDE_TALL = DpSize(250.dp, 170.dp)
    }
}

// Colours from ui/theme/Theme.kt (Bg); Glance needs its own ColorProviders.
private object W {
    val Ink = ColorProvider(Bg.Ink)
    val Soft = ColorProvider(Bg.Soft)
    val Muted = ColorProvider(Bg.Muted)
    val Maroon = ColorProvider(Bg.Ink)
    val White = ColorProvider(Bg.White)
    val SafeInk = ColorProvider(Bg.AccentDeep)
    val WarnInk = ColorProvider(Bg.Ink)
    val ShortInk = ColorProvider(Bg.Ink)
    val Green = ColorProvider(Bg.Accent)
    val Amber = ColorProvider(Bg.Muted)
    val Red = ColorProvider(Bg.Ink)
}

private fun style(size: TextUnit, color: ColorProvider, weight: FontWeight = FontWeight.Normal, serif: Boolean = false) =
    TextStyle(color = color, fontSize = size, fontWeight = weight, fontFamily = if (serif) FontFamily.Serif else FontFamily.SansSerif)

@Composable
private fun openApp(screen: String? = null): Action {
    val ctx = LocalContext.current
    val i = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    if (screen != null) i.putExtra("screen", screen)
    return actionStartActivity(i)
}

@Composable
private fun Content(d: WidgetData) {
    val size = LocalSize.current
    when {
        !d.ready -> Empty(size.width < BounceWidget.WIDE.width)
        size.width < BounceWidget.WIDE.width -> Small(d, tall = size.height >= BounceWidget.SMALL_TALL.height)
        else -> Wide(d, tall = size.height >= BounceWidget.WIDE_TALL.height)
    }
}

/** 4 × 2: the hero card from the frame, with the fix as the second line of the bill row. */
@Composable
private fun Wide(d: WidgetData, tall: Boolean) {
    val (dot, label, ink) = when (d.colour) {
        FreeToSpend.Colour.GREEN -> Triple(W.Green, tr("Green"), W.SafeInk)
        FreeToSpend.Colour.AMBER -> Triple(W.Amber, tr("Amber"), W.WarnInk)
        FreeToSpend.Colour.RED -> Triple(W.Red, tr("Red"), W.ShortInk)
    }
    Column(
        GlanceModifier.fillMaxSize().appWidgetBackground().background(ImageProvider(R.drawable.widget_hero_bg))
            .clickable(openApp("health")).padding(horizontal = 16.dp, vertical = if (tall) 16.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(d.title, GlanceModifier.defaultWeight(), style = style(if (tall) 14.sp else 13.sp, W.Soft, FontWeight.Medium), maxLines = 1)
            Image(ImageProvider(R.drawable.widget_dot), contentDescription = null, GlanceModifier.size(8.dp), colorFilter = ColorFilter.tint(dot))
            Spacer(GlanceModifier.width(6.dp))
            Text(label, style = style(if (tall) 13.sp else 12.sp, ink, FontWeight.Medium), maxLines = 1)
        }
        Spacer(GlanceModifier.height(if (tall) 8.dp else 4.dp))
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Text(d.amount, style = style(if (tall) 38.sp else 32.sp, W.Ink, FontWeight.Bold), maxLines = 1)
            Spacer(GlanceModifier.width(8.dp))
            Text(d.perDay, GlanceModifier.defaultWeight().padding(bottom = 5.dp), style = style(15.sp, W.Soft), maxLines = 1)
            // spent this month (the dashboard's first number), right-aligned
            Column(horizontalAlignment = Alignment.End) {
                Text(tr("Spent this month"), style = style(12.sp, W.Muted), maxLines = 1)
                Text(d.spent, style = style(if (tall) 18.sp else 16.sp, W.Maroon, FontWeight.Bold), maxLines = 1)
            }
        }
        if (tall) {
            Spacer(GlanceModifier.height(10.dp))
            Row(GlanceModifier.fillMaxWidth()) {
                // Glance allows at most 10 children in a Row: one box per segment, the gap is padding inside it
                for (i in 0 until WidgetData.SEGMENTS) {
                    Box(GlanceModifier.defaultWeight().height(8.dp).padding(start = if (i > 0) 3.dp else 0.dp)) {
                        Box(GlanceModifier.fillMaxSize()
                            .background(ImageProvider(if (i < d.runwayOn) R.drawable.widget_seg_on else R.drawable.widget_seg_off))) {}
                    }
                }
            }
        }
        if (d.billLine != null) {
            Spacer(GlanceModifier.height(if (tall) 10.dp else 8.dp))
            Row(
                GlanceModifier.fillMaxWidth().background(ImageProvider(R.drawable.widget_row_bg))
                    .clickable(openApp(if (d.billShort) "fix" else null)).padding(start = 12.dp, top = 7.dp, bottom = 7.dp, end = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(GlanceModifier.defaultWeight()) {
                    Text(d.billLine, style = style(if (tall) 14.sp else 13.sp, if (d.billShort) W.ShortInk else W.Ink, FontWeight.Medium), maxLines = 1)
                    d.fixLine?.let { Text(it, style = style(if (tall) 13.sp else 12.sp, if (d.billShort) W.Soft else W.SafeInk), maxLines = 1) }
                }
                Spacer(GlanceModifier.width(8.dp))
                // the frame's mic button: opens the Ask screen
                Box(GlanceModifier.size(34.dp).background(ImageProvider(R.drawable.widget_mic_bg)).clickable(openApp("ask")),
                    contentAlignment = Alignment.Center) {
                    Image(ImageProvider(R.drawable.ic_widget_mic), contentDescription = tr("Ask BounceGuard"), GlanceModifier.size(16.dp))
                }
            }
        }
    }
}

/** 2 × 2: the small white tile from the frame. */
@Composable
private fun Small(d: WidgetData, tall: Boolean) {
    Column(
        GlanceModifier.fillMaxSize().appWidgetBackground().background(ImageProvider(R.drawable.widget_small_bg))
            .clickable(openApp(if (d.billShort) "fix" else "health")).padding(14.dp),
    ) {
        Text(d.smallTitle, style = style(13.sp, W.Muted, FontWeight.Medium), maxLines = 1)
        Spacer(GlanceModifier.defaultWeight())
        Text(d.amount, style = style(28.sp, W.Maroon, FontWeight.Bold), maxLines = 1)
        Text(d.smallSub, style = style(12.sp, W.Soft), maxLines = 1)
        // only when the tile is tall enough: the short-bill chip below must never be pushed out
        if (tall) Text(tr("Spent {0} this month", d.spent), style = style(12.sp, W.Ink, FontWeight.Medium), maxLines = 1)
        Spacer(GlanceModifier.defaultWeight())
        Text(
            d.chip,
            GlanceModifier.background(ImageProvider(if (d.billShort) R.drawable.widget_chip_short else R.drawable.widget_chip_safe))
                .padding(horizontal = 9.dp, vertical = 3.dp),
            style = style(12.sp, if (d.billShort) W.ShortInk else W.SafeInk, FontWeight.Bold), maxLines = 1,
        )
    }
}

/** Before onboarding or with no money data yet. */
@Composable
private fun Empty(small: Boolean) {
    Column(
        GlanceModifier.fillMaxSize().appWidgetBackground()
            .background(ImageProvider(if (small) R.drawable.widget_small_bg else R.drawable.widget_hero_bg))
            .clickable(openApp()).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(tr("BounceGuard"), style = style(18.sp, W.Ink, FontWeight.Bold, serif = true), maxLines = 1)
        Spacer(GlanceModifier.height(4.dp))
        Text(tr("Open the app to see your money here"), style = style(12.sp, W.Soft), maxLines = 2)
    }
}
