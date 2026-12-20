package com.againstdefault.bounceguard.ui

import com.againstdefault.bounceguard.R
import com.againstdefault.bounceguard.ui.components.Illustration
import androidx.compose.foundation.layout.width
import com.againstdefault.bounceguard.ui.i18n.tr

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.againstdefault.bounceguard.engine.DayPoint
import com.againstdefault.bounceguard.engine.Snapshot
import com.againstdefault.bounceguard.ui.components.BgCard
import androidx.compose.foundation.border
import com.againstdefault.bounceguard.ui.components.Chip
import com.againstdefault.bounceguard.ui.components.Status
import com.againstdefault.bounceguard.ui.components.BgIcon
import com.againstdefault.bounceguard.ui.components.LinkCard
import com.againstdefault.bounceguard.ui.components.ScreenHeader
import com.againstdefault.bounceguard.ui.components.Switch
import com.againstdefault.bounceguard.ui.components.pressable
import com.againstdefault.bounceguard.ui.components.rise
import com.againstdefault.bounceguard.ui.theme.Bg
import com.againstdefault.bounceguard.ui.theme.Poppins

/** EMI Guard: 35-day balance line per account, shortfall markers, Simulate rescue (spec 11.2, 11.3.3). */
@Composable
fun ForecastScreen(s: Snapshot, onBack: () -> Unit, onFix: () -> Unit) {
    val accounts = s.forecast.lines.keys.toList()
    val first = s.forecast.shortfalls.firstOrNull()?.account
    var tab by rememberSaveable { mutableIntStateOf(accounts.indexOf(first).coerceAtLeast(0)) }
    var rescue by rememberSaveable { mutableStateOf(false) }
    val acct = accounts.getOrNull(tab) ?: return
    val fix = s.forecast.fix
    val line = if (rescue && fix != null) s.forecast.rescued(fix)[acct]!! else s.forecast.lines[acct]!!
    val shorts = if (rescue && fix != null) emptyList() else s.forecast.shortfalls.filter { it.account == acct }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader(tr("EMI Guard"), tr("35-day forecast"), onBack) {
            Illustration(R.drawable.ill_projections, 64.dp, Modifier.width(72.dp).rise(20))
        }
        // the chart first
        BgCard(Modifier.rise(40), padding = 18.dp) {
            Text(tr(acct.label), fontFamily = Poppins, fontWeight = FontWeight.Medium, fontSize = 14.sp, color = Bg.Muted, maxLines = 1)
            Spacer(Modifier.height(10.dp))
            ForecastChart(line, shorts.map { it.due }, rescue && fix != null)
            Spacer(Modifier.height(12.dp))
            val legend = s.forecast.shortfalls.filter { it.account == acct }
            if (legend.isEmpty()) LegendRow(Bg.MoneyGreen, tr("No shortfall in the next 35 days"))
            legend.forEachIndexed { i, sf ->
                val covered = rescue && i == 0
                LegendRow(if (covered) Bg.MoneyGreen else Bg.AmberC,
                    "${Fmt.dm(sf.due)} · ${tr(sf.bill.name)}" + if (covered) "" else " · " + if (i == 0) tr("{0} short", Fmt.rs(sf.amount)) else tr("short again"))
            }
        }
        // then one short row per account
        accounts.forEachIndexed { i, a ->
            val b = s.ledger.latestBalance[a]
            val short = s.forecast.shortfalls.firstOrNull { it.account == a }
            val shape = RoundedCornerShape(Bg.CardRadius)
            val isShort = short != null && !(rescue && fix != null)
            Row(Modifier.fillMaxWidth().rise(80 + i * 30)
                .shadow(8.dp, shape, ambientColor = Bg.Ink.copy(alpha = 0.06f), spotColor = Bg.Ink.copy(alpha = 0.06f))
                .background(Bg.White, shape)
                .border(if (i == tab) 2.dp else 1.dp, if (i == tab) Bg.Accent else Bg.CardBorder, shape)
                .pressable({ tab = i }).padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(40.dp).background(if (isShort) Bg.WarnBg else Bg.Tint, RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
                    BgIcon("bank", if (isShort) Bg.WarnInk else Bg.Accent, 20.dp)
                }
                Column(Modifier.weight(1f)) {
                    Text(tr(a.label), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = Bg.Ink, maxLines = 1)
                    b?.let { Text(Fmt.seen(it.seenAt, s.now, IST_ZONE), fontFamily = Poppins, fontSize = 13.sp, color = Bg.Muted, maxLines = 1) }
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(b?.let { Fmt.rs(it.amount) } ?: "—", fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Bg.Ink, maxLines = 1)
                    if (isShort && short != null) Chip(tr("short {0}", Fmt.rsWhole(short.amount)), Status.SHORT) else Chip("safe", Status.SAFE)
                }
            }
        }
        if (fix != null) {
            Row(
                Modifier.fillMaxWidth().rise(160).shadow(12.dp, RoundedCornerShape(Bg.CardRadius), spotColor = Bg.Ink.copy(alpha = 0.2f))
                    .background(Bg.ButtonBrush, RoundedCornerShape(Bg.CardRadius)).padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BgIcon("spark", Color.White, 22.dp)
                Column(Modifier.weight(1f)) {
                    Text(tr("Simulate rescue"), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Color.White)
                    if (rescue) Text("${Fmt.rs(fix.amount)} · ${fix.from.bank} → ${fix.to.bank}", fontFamily = Poppins, fontSize = 13.sp, color = Color.White.copy(alpha = 0.85f))
                }
                Switch(rescue, { rescue = !rescue; tab = accounts.indexOf(fix.to) }, dark = false, onColor = Bg.MoneyGreen)
            }
            LinkCard("spark", tr("See the fix"), "${Fmt.rs(fix.amount)} · ${fix.from.bank} → ${fix.to.bank} · ${Fmt.deadline(fix.deadline)}", onClick = onFix)
        }
    }
}

val IST_ZONE: java.time.ZoneId = com.againstdefault.bounceguard.engine.IST

@Composable
private fun LegendRow(dot: Color, text: String) {
    Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(8.dp).background(dot, CircleShape))
        Text(text, fontFamily = Poppins, fontSize = 14.sp, color = Bg.Ink)
    }
}

/** Balance line (accent; green once rescued) with a soft amber "below ₹0" zone and markers on shortfall days. Draws in with a sweep. */
@Composable
fun ForecastChart(points: List<DayPoint>, markers: List<java.time.LocalDate>, rescued: Boolean) {
    val measurer = rememberTextMeasurer()
    val progress = remember { Animatable(0f) }
    LaunchedEffect(points) { progress.snapTo(0f); progress.animateTo(1f, tween(1100, easing = FastOutSlowInEasing)) }
    if (points.isEmpty()) return
    val lineC = if (rescued) Bg.MoneyGreen else Bg.Accent
    val warn = Bg.AmberC; val warnInk = Bg.WarnInk; val warnBg = Bg.WarnBg; val grid = Bg.Line; val muted = Bg.Muted; val surface = Bg.White
    Canvas(Modifier.fillMaxWidth().height(190.dp)) {
        val left = 0f; val right = size.width; val top = 18.dp.toPx(); val bottom = size.height - 22.dp.toPx()
        val maxV = maxOf(points.maxOf { it.balance }, 0L).toFloat()
        val minV = minOf(points.minOf { it.balance }, 0L).toFloat()
        val span = (maxV - minV).coerceAtLeast(1f) * 1.15f
        fun y(v: Long) = top + (maxV + span * 0.05f - v) / span * (bottom - top)
        fun x(i: Int) = left + i * (right - left) / (points.size - 1)
        val zeroY = y(0)

        // light gridlines
        for (k in 0..2) { val gy = top + (bottom - top) * k / 2f; if (kotlin.math.abs(gy - zeroY) > 6f) drawLine(grid, Offset(left, gy), Offset(right, gy), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))) }
        // below-zero zone: soft amber with fine hatching
        if (minV < 0) {
            drawRect(warn.copy(alpha = 0.08f), Offset(left, zeroY), Size(right - left, bottom - zeroY))
            clipRect(left, zeroY, right, bottom) {
                var hx = left - (bottom - zeroY)
                while (hx < right) { drawLine(warn.copy(alpha = 0.22f), Offset(hx, bottom), Offset(hx + (bottom - zeroY), zeroY), 1.dp.toPx()); hx += 9.dp.toPx() }
            }
            drawText(measurer, tr("Below ₹0: the debit bounces"), Offset(left + 6.dp.toPx(), bottom - 16.dp.toPx()), TextStyle(fontFamily = Poppins, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = warnInk))
        }
        drawLine(grid, Offset(left, zeroY), Offset(right, zeroY), 1.dp.toPx())
        drawText(measurer, "₹0", Offset(right - 18.dp.toPx(), zeroY - 15.dp.toPx()), TextStyle(fontFamily = Poppins, fontSize = 11.sp, color = muted))

        // the line, drawn up to [progress]
        val n = ((points.size - 1) * progress.value).toInt()
        for (i in 0 until n) {
            val a = points[i]; val b = points[i + 1]
            val c = if (a.balance < 0 || b.balance < 0) warn else lineC
            drawLine(c, Offset(x(i), y(a.balance)), Offset(x(i + 1), y(a.balance)), 2.dp.toPx(), cap = StrokeCap.Round)
            drawLine(c, Offset(x(i + 1), y(a.balance)), Offset(x(i + 1), y(b.balance)), 2.dp.toPx(), cap = StrokeCap.Round) // step on the day it happens
        }
        // shortfall markers
        markers.forEach { d ->
            val i = points.indexOfFirst { it.date == d }
            if (i in 0..n) {
                val p = Offset(x(i), y(points[i].balance))
                drawCircle(surface, 6.dp.toPx(), p); drawCircle(warn, 6.dp.toPx(), p, style = Stroke(2.dp.toPx()))
            }
        }
        // lowest point bubble
        val low = points.withIndex().minBy { it.value.balance }
        if (low.value.balance < 0 && low.index <= n) {
            val label = Fmt.rs(low.value.balance)
            val tl = measurer.measure(label, TextStyle(fontFamily = Poppins, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = warnInk))
            val bx = (x(low.index) + 4.dp.toPx()).coerceAtMost(right - tl.size.width - 16.dp.toPx())
            val by = y(low.value.balance) - tl.size.height - 14.dp.toPx()
            drawRoundRect(warnBg, Offset(bx, by), Size(tl.size.width + 16.dp.toPx(), tl.size.height + 6.dp.toPx()), CornerRadius(50f, 50f))
            drawText(tl, topLeft = Offset(bx + 8.dp.toPx(), by + 3.dp.toPx()))
        }
        // x labels: start, middle, end
        listOf(0, points.size / 2, points.size - 1).forEach { i ->
            val t = measurer.measure(Fmt.dm(points[i].date), TextStyle(fontFamily = Poppins, fontSize = 11.sp, color = muted))
            val tx = (x(i) - t.size.width / 2).coerceIn(left, right - t.size.width)
            drawText(t, topLeft = Offset(tx, size.height - t.size.height))
        }
    }
}
