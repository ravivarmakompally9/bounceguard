package com.againstdefault.bounceguard.ui

import com.againstdefault.bounceguard.ui.i18n.I18n
import com.againstdefault.bounceguard.ui.i18n.tr

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.againstdefault.bounceguard.engine.HealthEngine
import com.againstdefault.bounceguard.engine.Level
import com.againstdefault.bounceguard.engine.Meter
import com.againstdefault.bounceguard.engine.Snapshot
import com.againstdefault.bounceguard.ui.components.BgCard
import com.againstdefault.bounceguard.ui.components.BgIcon
import com.againstdefault.bounceguard.ui.components.ScreenHeader
import com.againstdefault.bounceguard.ui.components.pressable
import com.againstdefault.bounceguard.ui.components.askAbout
import com.againstdefault.bounceguard.ui.components.rise
import com.againstdefault.bounceguard.ui.theme.Bg
import com.againstdefault.bounceguard.ui.theme.Playfair
import com.againstdefault.bounceguard.ui.theme.Poppins
import java.time.format.TextStyle as JTextStyle
import java.util.Locale

private fun levelColor(l: Level) = when (l) { Level.GREEN -> Bg.MoneyGreen; Level.AMBER -> Bg.AmberC; Level.RED -> Bg.Red; Level.UNKNOWN -> Bg.Line }
private fun bandFor(score: Int?) = when { score == null -> tr("Unknown"); score >= 80 -> tr("Healthy"); score >= 40 -> tr("Coping"); else -> tr("Vulnerable") }
private fun monthName(d: java.time.LocalDate) = d.month.getDisplayName(JTextStyle.FULL, com.againstdefault.bounceguard.ui.i18n.I18n.locale)

/** The user's own monthly trend (spec 10.5), worked out from the SMS months on the phone. */
@Composable
private fun rememberHistory(s: Snapshot) = remember(s) { HealthEngine.history(s.ledger.events, s.profile, s.today) }

// ---------------------------------------------------------------- Money health (main)

/** Opened from Insights, whose page header already says "Money health": score card, the meters, 3 things, dependants. */
@Composable
fun HealthScreen(s: Snapshot, dependants: Int, onDependants: (Int) -> Unit, onMeters: () -> Unit, onPlan: () -> Unit) {
    val h = s.health
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // the score: one clean ring, coloured by band, with the band word under it
        BgCard(Modifier.rise(40).askAbout(tr("How is my money health?")), padding = 18.dp) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ScoreRing(h.score)
                val (ink, bg) = when (h.band) { "Healthy" -> Bg.SafeInk to Bg.SafeBg; "Coping" -> Bg.WarnInk to Bg.WarnBg; else -> Bg.ShortInk to Bg.ShortBg }
                Text(tr(h.band), Modifier.background(bg, RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 4.dp),
                    fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = ink)
            }
        }
        // the meters: one tidy list, a colour dot and the value per row
        BgCard(Modifier.rise(80), padding = 0.dp) {
            Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Your {0} meters", h.meters.size), Modifier.weight(1f), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Bg.Ink)
                Text(tr("Why?"), Modifier.pressable(onMeters).padding(vertical = 4.dp), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Bg.Accent)
            }
            h.meters.forEachIndexed { i, m ->
                if (i > 0) Box(Modifier.padding(start = 40.dp).fillMaxWidth().height(1.dp).background(Bg.Line))
                MeterRow(m, onMeters)
            }
            Spacer(Modifier.height(6.dp))
        }
        // 3 things to do: numbered rows
        BgCard(Modifier.rise(120).pressable(onPlan), padding = 18.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("3 things to do this month"), Modifier.weight(1f), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Bg.Ink)
                BgIcon("chev", Bg.Muted, 18.dp)
            }
            Spacer(Modifier.height(10.dp))
            if (h.actions.isEmpty()) ActionRow(0, tr("Every meter is green. Keep going."))
            h.actions.take(3).forEachIndexed { i, a -> ActionRow(i, tr(a)) }
        }
        // people who depend on you (sets the targets)
        BgCard(Modifier.rise(160), padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(36.dp).background(Bg.Tint, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) { BgIcon("user", Bg.Accent, 18.dp) }
                Text(tr("People who depend on you"), Modifier.weight(1f), fontFamily = Poppins, fontSize = 15.sp, color = Bg.Ink, maxLines = 2)
                Box(Modifier.size(34.dp).background(Bg.Tint, CircleShape)
                    .pressable({ onDependants((dependants - 1).coerceAtLeast(0)) }), contentAlignment = Alignment.Center) { Text("−", fontFamily = Poppins, fontSize = 20.sp, color = Bg.Ink) }
                Text("$dependants", Modifier.width(18.dp), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Bg.Ink,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Box(Modifier.size(34.dp).background(Bg.Accent, CircleShape).pressable({ onDependants((dependants + 1).coerceAtMost(9)) }),
                    contentAlignment = Alignment.Center) { Text("+", fontFamily = Poppins, fontSize = 20.sp, color = Color.White) }
            }
        }
        Text(tr("Educational, not financial advice"), Modifier.fillMaxWidth().padding(top = 4.dp), fontFamily = Poppins, fontSize = 12.sp, color = Bg.Muted,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/** One meter: colour dot, name, its number (or level word), chevron. Tap opens the meters; long-press asks. */
@Composable
private fun MeterRow(m: Meter, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().askAbout(tr("Explain my {0} meter", tr(m.id.title)), onClick).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(10.dp).background(levelColor(m.level), CircleShape))
        Text(tr(m.id.title), Modifier.weight(1f), fontFamily = Poppins, fontWeight = FontWeight.Medium, fontSize = 15.sp, color = Bg.Ink, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        Text(shortValue(m) ?: tr(m.level.name.lowercase().replaceFirstChar { it.uppercase() }), fontFamily = Poppins, fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp, color = Bg.Ink, maxLines = 1)
        BgIcon("chev", Bg.Muted, 14.dp)
    }
}

/** Just the number from a meter's value line (the sentence stays on the detail screen); null when the value has no number. */
private fun shortValue(m: Meter): String? = runCatching {
    val v = m.value
    when (m.id.name) {
        "EMI", "RENT" -> v.substringAfter("= ", "").substringBefore(" ").ifBlank { null }
        "SAVINGS" -> v.substringBefore(" ").takeIf { it.endsWith("%") }
        "BUFFER" -> Regex("""([\d.,]+) months · target (\d+)""").find(v)?.let { "${it.groupValues[1]}/${it.groupValues[2]}" }
        "INVESTING" -> if (v.startsWith("SIP ")) v.removePrefix("SIP ").substringBefore(" ") else null
        else -> null
    }
}.getOrNull()

/** A numbered row: the number in a small accent circle, then the sentence. */
@Composable
private fun ActionRow(i: Int, text: String) {
    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(26.dp).background(Bg.AccentSoft, CircleShape), contentAlignment = Alignment.Center) {
            Text("${i + 1}", fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Bg.Accent)
        }
        Text(text, Modifier.padding(top = 2.dp), fontFamily = Poppins, fontSize = 15.sp, lineHeight = 21.sp, color = Bg.Ink)
    }
}

/** The score as one ring on a thin track, in the band's colour, with the number in the middle. */
@Composable
private fun ScoreRing(score: Int?) {
    val grow = remember { Animatable(0f) }
    LaunchedEffect(score) { grow.snapTo(0f); grow.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    val track = Bg.Line
    val c = when { score == null -> Bg.Muted; score >= 80 -> Bg.MoneyGreen; score >= 40 -> Bg.AmberC; else -> Bg.Red }
    Box(Modifier.size(148.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(148.dp)) {
            val w = 12.dp.toPx(); val o = Offset(w / 2, w / 2); val sz = Size(size.width - w, size.height - w)
            drawArc(track, -90f, 360f, false, o, sz, style = Stroke(w))
            drawArc(c, -90f, (score ?: 0) / 100f * 360f * grow.value, false, o, sz, style = Stroke(w, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(score?.toString() ?: "–", fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 38.sp, color = Bg.Ink, lineHeight = 42.sp)
            Text("/100", fontFamily = Poppins, fontSize = 13.sp, color = Bg.Muted)
        }
    }
}

// ---------------------------------------------------------------- Your 7 meters

@Composable
fun MetersScreen(s: Snapshot, onBack: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader(tr("Money health"), tr("Your {0} meters", s.health.meters.size), onBack)
        s.health.meters.forEachIndexed { i, m -> MeterCard(m, i) }
        Text(tr("Educational, not financial advice"), Modifier.fillMaxWidth().padding(top = 4.dp), fontFamily = Poppins, fontSize = 12.sp, color = Bg.Muted,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
private fun MeterCard(m: Meter, index: Int) {
    var why by remember { mutableStateOf(false) }
    BgCard(Modifier.rise(30 + index * 40).askAbout(tr("Explain my {0} meter", tr(m.id.title))), padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(10.dp).background(levelColor(m.level), CircleShape))
            Text(tr(m.id.title), Modifier.weight(1f), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Bg.Ink, maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            val (ink, bg) = when (m.level) { Level.GREEN -> Bg.SafeInk to Bg.SafeBg; Level.AMBER -> Bg.WarnInk to Bg.WarnBg; Level.RED -> Bg.ShortInk to Bg.ShortBg; else -> Bg.InfoInk to Bg.InfoBg }
            Text(tr(m.level.name.lowercase().replaceFirstChar { it.uppercase() }), Modifier.background(bg, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 2.dp),
                fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = ink)
        }
        shortValue(m)?.let {
            Spacer(Modifier.height(6.dp))
            Text(it, fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = Bg.Ink, maxLines = 1, lineHeight = 32.sp)
        }
        Spacer(Modifier.height(10.dp))
        // zone bar with knob
        val knob = remember { Animatable(0f) }
        LaunchedEffect(m.position) { knob.animateTo(m.position.coerceIn(0.02f, 0.98f), tween(700, easing = FastOutSlowInEasing)) }
        BoxWithConstraints(Modifier.fillMaxWidth().height(16.dp), contentAlignment = Alignment.CenterStart) {
            Row(Modifier.fillMaxWidth().height(6.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                m.zones.forEach { (f, l) -> Box(Modifier.weight(f).height(6.dp).background(levelColor(l).copy(alpha = 0.45f), RoundedCornerShape(3.dp))) }
            }
            Box(Modifier.offset(x = maxWidth * knob.value - 8.dp).size(16.dp).background(Bg.White, CircleShape).border(3.dp, levelColor(m.level), CircleShape))
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tr(m.value), Modifier.weight(1f), fontFamily = Poppins, fontSize = 14.sp, lineHeight = 20.sp, color = Bg.Muted)
            Text(tr("Why?"), Modifier.pressable({ why = !why }).padding(vertical = 2.dp), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Bg.Accent)
        }
        AnimatedVisibility(why, enter = expandVertically() + fadeIn()) {
            Text(tr(m.why), Modifier.padding(top = 10.dp).fillMaxWidth().background(Bg.Tint, RoundedCornerShape(14.dp)).padding(12.dp),
                fontFamily = Poppins, fontSize = 14.sp, lineHeight = 21.sp, color = Bg.Ink)
        }
    }
}

// ---------------------------------------------------------------- This month (3 things + progress)

@Composable
fun HealthPlanScreen(s: Snapshot, onBack: () -> Unit) {
    val hist = rememberHistory(s)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader(tr("Money health"), tr("This month"), onBack)
        BgCard(Modifier.rise(40), padding = 18.dp) {
            Text(tr("{0} things to do this month", s.health.actions.size), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Bg.Ink)
            Spacer(Modifier.height(10.dp))
            if (s.health.actions.isEmpty()) ActionRow(0, tr("Every meter is green. Keep going."))
            s.health.actions.forEachIndexed { i, a -> ActionRow(i, tr(a)) }
        }
        BgCard(Modifier.rise(100), padding = 18.dp) {
            Text(tr("Your progress"), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Bg.Ink)
            Spacer(Modifier.height(12.dp))
            ProgressChart(hist.filter { it.second != null }.map { it.first to it.second!! })
        }
        Text(tr("Educational, not financial advice"), Modifier.fillMaxWidth().padding(top = 4.dp), fontFamily = Poppins, fontSize = 12.sp, color = Bg.Muted,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
private fun ProgressChart(points: List<Pair<java.time.LocalDate, Int>>) {
    val m = rememberTextMeasurer()
    val draw = remember { Animatable(0f) }
    LaunchedEffect(points) { draw.snapTo(0f); draw.animateTo(1f, tween(1000, easing = FastOutSlowInEasing)) }
    if (points.size < 2) { Text(tr("Your trend appears after your first full month."), fontFamily = Poppins, fontSize = 14.sp, color = Bg.Muted); return }
    val accent = Bg.Accent; val grid = Bg.Line; val muted = Bg.Muted; val surface = Bg.White
    Canvas(Modifier.fillMaxWidth().height(150.dp)) {
        val top = 30.dp.toPx(); val bottom = size.height - 22.dp.toPx(); val left = 16.dp.toPx(); val right = size.width - 16.dp.toPx()
        fun x(i: Int) = left + i * (right - left) / (points.size - 1)
        fun y(v: Int) = bottom - (v / 100f) * (bottom - top)
        // Coping line at 40
        drawLine(grid, Offset(0f, y(40)), Offset(size.width, y(40)), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
        drawText(m, tr("40 · Coping"), Offset(0f, y(40) - 16.dp.toPx()), TextStyle(fontFamily = Poppins, fontSize = 11.sp, color = muted))
        val line = Path(); val fill = Path()
        points.forEachIndexed { i, (_, v) -> if (i == 0) { line.moveTo(x(i), y(v)); fill.moveTo(x(i), bottom); fill.lineTo(x(i), y(v)) } else { line.lineTo(x(i), y(v)); fill.lineTo(x(i), y(v)) } }
        fill.lineTo(x(points.lastIndex), bottom); fill.close()
        drawPath(fill, Brush.verticalGradient(listOf(accent.copy(alpha = 0.16f * draw.value), Color.Transparent), top, bottom))
        drawPath(line, accent.copy(alpha = draw.value), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        points.forEachIndexed { i, (d, v) ->
            val p = Offset(x(i), y(v))
            if (i == points.lastIndex) {
                drawCircle(surface, 6.dp.toPx(), p); drawCircle(accent, 4.dp.toPx(), p)
                val t = m.measure("$v", TextStyle(fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.White))
                drawRoundRect(accent, Offset(p.x - t.size.width / 2 - 8.dp.toPx(), p.y - t.size.height - 14.dp.toPx()),
                    Size(t.size.width + 16.dp.toPx(), t.size.height + 6.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(50f, 50f))
                drawText(t, topLeft = Offset(p.x - t.size.width / 2, p.y - t.size.height - 11.dp.toPx()))
            } else { drawCircle(surface, 4.5.dp.toPx(), p); drawCircle(accent, 4.5.dp.toPx(), p, style = Stroke(2.dp.toPx())) }
            val lt = m.measure(d.month.getDisplayName(JTextStyle.SHORT, com.againstdefault.bounceguard.ui.i18n.I18n.locale), TextStyle(fontFamily = Poppins, fontSize = 11.sp, color = muted))
            drawText(lt, topLeft = Offset(p.x - lt.size.width / 2, size.height - lt.size.height))
        }
    }
}
