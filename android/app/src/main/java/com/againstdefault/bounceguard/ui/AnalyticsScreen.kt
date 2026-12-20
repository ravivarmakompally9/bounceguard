package com.againstdefault.bounceguard.ui

import com.againstdefault.bounceguard.R
import com.againstdefault.bounceguard.ui.components.Illustration
import com.againstdefault.bounceguard.ui.i18n.tr

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.againstdefault.bounceguard.engine.Analytics
import com.againstdefault.bounceguard.engine.HealthConfig
import com.againstdefault.bounceguard.engine.MonthFlow
import com.againstdefault.bounceguard.engine.Snapshot
import com.againstdefault.bounceguard.engine.SpendSlice
import com.againstdefault.bounceguard.ui.components.BgCard
import com.againstdefault.bounceguard.ui.components.BgIcon
import com.againstdefault.bounceguard.ui.components.Chip
import com.againstdefault.bounceguard.ui.components.IconSquare
import com.againstdefault.bounceguard.ui.components.Status
import com.againstdefault.bounceguard.ui.components.askAbout
import com.againstdefault.bounceguard.ui.components.pressable
import com.againstdefault.bounceguard.ui.components.rise
import com.againstdefault.bounceguard.ui.theme.Bg
import com.againstdefault.bounceguard.ui.theme.Playfair
import com.againstdefault.bounceguard.ui.theme.Poppins
import java.time.format.TextStyle as JTextStyle

/** The detailed views behind each tile. */
private enum class Detail(val title: String) {
    SPEND("Spending"), WHERE("Where it went"), EMI("EMIs & loans"), FORECAST("Forecast"), FLOW("Money in vs out"), HEALTH("Money health")
}

/**
 * The Insights tab: a saturated header with this month's spending, the Tools list, then a tidy grid of equal tiles.
 * Each tile shows one headline number; tapping it opens that topic's detailed analysis.
 * Every number comes from the engine ([Analytics], [Snapshot]); this screen only lays them out.
 */
@Composable
fun MoneyAnalyticsScreen(
    s: Snapshot, dependants: Int, onDependants: (Int) -> Unit, onMeters: () -> Unit, onPlan: () -> Unit,
    onForecast: () -> Unit, onFix: () -> Unit, onBills: () -> Unit,
) {
    val a = remember(s) { Analytics(s) }
    var open by rememberSaveable { mutableStateOf<Detail?>(null) }
    BackHandler(open != null) { open = null }
    AnimatedContent(open, transitionSpec = {
        ((fadeIn(tween(260)) + scaleIn(tween(300), initialScale = 0.97f)) togetherWith (fadeOut(tween(180)) + scaleOut(tween(220), targetScale = 1.02f)))
            .using(SizeTransform(clip = false))   // the full-bleed header reaches past the page padding
    }, label = "analytics") { d ->
        if (d == null) Overview(s, a, onBills, onForecast) { open = it }
        else DetailPage(d, { open = null }) {
            when (d) {
                Detail.SPEND -> SpendDetail(s, a)
                Detail.WHERE -> WhereDetail(a, onBills)
                Detail.EMI -> EmiDetail(a, onFix, onBills)
                Detail.FORECAST -> ForecastDetail(s, a, onForecast, onFix)
                Detail.FLOW -> FlowDetail(a)
                Detail.HEALTH -> HealthScreen(s, dependants, onDependants, onMeters, onPlan)
            }
        }
    }
}

// ================================================================ shared look

@Composable
private fun T(text: String, size: TextUnit, color: Color = Bg.Ink, weight: FontWeight = FontWeight.Normal, modifier: Modifier = Modifier,
              maxLines: Int = Int.MAX_VALUE, align: TextAlign? = null) =
    Text(text, modifier, fontFamily = Poppins, fontWeight = weight, fontSize = size, color = color, maxLines = maxLines,
        overflow = TextOverflow.Ellipsis, textAlign = align, lineHeight = (size.value * 1.3f).sp)

/** A headline amount on one line: starts at [maxSp] and shrinks until it fits (long amounts in half-width tiles). */
@Composable
private fun FitNumber(text: String, maxSp: Float, color: Color = Bg.Ink, minSp: Float = 18f, modifier: Modifier = Modifier) {
    var size by remember(text, maxSp) { mutableFloatStateOf(maxSp) }
    var ready by remember(text, maxSp) { mutableStateOf(false) }
    Text(text, modifier.drawWithContent { if (ready) drawContent() }, fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = size.sp,
        letterSpacing = (-0.6).sp, color = color, maxLines = 1, softWrap = false, lineHeight = (size * 1.2f).sp,
        onTextLayout = { r -> if (r.didOverflowWidth && size > minSp) size = (size * 0.92f).coerceAtLeast(minSp) else ready = true })
}

/** Breaks out of the page's side padding (and its small top padding): edge to edge, like Home's header. */
private fun Modifier.fullBleed(side: Dp, top: Dp): Modifier = layout { m, c ->
    val sp = side.roundToPx(); val tp = top.roundToPx(); val w = c.maxWidth + 2 * sp
    val p = m.measure(c.copy(minWidth = w, maxWidth = w))
    layout(c.maxWidth, (p.height - tp).coerceAtLeast(0)) { p.place(-sp, -tp) }
}

/** A thin divider between rows. */
@Composable
private fun Hairline() = Box(Modifier.fillMaxWidth().height(1.dp).background(Bg.Line))

private fun monthShort(m: java.time.YearMonth) = m.month.getDisplayName(JTextStyle.SHORT, com.againstdefault.bounceguard.ui.i18n.I18n.locale)
private fun ordinalSuffix(n: Int) = if (com.againstdefault.bounceguard.ui.i18n.I18n.lang != "en") "" else when { n in 11..13 -> "th"; n % 10 == 1 -> "st"; n % 10 == 2 -> "nd"; n % 10 == 3 -> "rd"; else -> "th" }

/** Bills & EMIs are the solid accent; everyday spending is a lighter shade of it. */
private val billsC get() = Bg.Accent
private val everydayC get() = Bg.Accent.copy(alpha = 0.38f)

/** Category colours by rank: the biggest in the accent, then amber, green and fading accent shades. Getters, so a style switch re-colours. */
private val rankShades get() = listOf(
    Bg.Accent, Bg.AmberC, Bg.MoneyGreen, Bg.Accent.copy(alpha = 0.55f), Bg.AmberC.copy(alpha = 0.55f),
    Bg.MoneyGreen.copy(alpha = 0.5f), Bg.Accent.copy(alpha = 0.28f), Bg.Muted.copy(alpha = 0.45f),
)
private fun sliceColours(slices: List<SpendSlice>): List<Color> { val sh = rankShades; return slices.indices.map { sh[it % sh.size] } }

private fun scoreColour(score: Int?) = when { score == null -> Bg.Muted; score >= 80 -> Bg.MoneyGreen; score >= 40 -> Bg.AmberC; else -> Bg.Red }
private fun emiColour(share: Int) = when {
    share <= HealthConfig.EMI_GREEN * 100 -> Bg.MoneyGreen; share <= HealthConfig.EMI_RED * 100 -> Bg.AmberC; else -> Bg.Red
}

// ================================================================ overview

@Composable
private fun Overview(s: Snapshot, a: Analytics, onBills: () -> Unit, onForecast: () -> Unit = {}, open: (Detail) -> Unit) {
    val f = s.forecast.freeToSpend
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        InsightsHeader(s, a) { open(Detail.SPEND) }
        Spacer(Modifier.height(2.dp))

        // Tools: the entry points that used to crowd Home, as one quiet list
        val go = com.againstdefault.bounceguard.ui.components.LocalOpen.current
        BgCard(Modifier.rise(60), padding = 0.dp) {
            T(tr("Tools"), 14.sp, Bg.Muted, FontWeight.SemiBold, Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 2.dp))
            val bounced = s.alerts.any { it is com.againstdefault.bounceguard.engine.Alert.Bounced }
            val tools: List<Triple<String, String, () -> Unit>> = listOfNotNull(
                Triple("calendar", tr("Forecast"), onForecast),
                Triple("spark", tr("What if"), { go("what_if:0:0") }),
                Triple("wallet", tr("Salary plan"), { go("plan") }),
                Triple("list", tr("Transactions"), { go("transactions") }),
                Triple("cash", tr("Envelopes"), { go("envelopes") }),
                if (bounced) Triple("alert", tr("A payment bounced"), { go("bounce") }) else null,
            )
            tools.forEachIndexed { i, (icon, label, onClick) ->
                if (i > 0) Box(Modifier.padding(start = 64.dp)) { Hairline() }
                ToolRow(icon, label, onClick)
            }
            Spacer(Modifier.height(4.dp))
        }

        // the grid of tiles: two per row, all the same height
        val slices = a.last30
        val top = slices.firstOrNull()
        val sf = s.forecast.shortfalls.firstOrNull()
        val months = remember(a) { a.months(4) }
        val dues = a.billsBeforeSalary
        TileRow(80, {
            Tile(tr("Where it went"), it, { open(Detail.WHERE) },
                big = top?.label?.let { l -> tr(l) } ?: "—", sub = top?.let { t -> tr("{0}% of {1}", t.percent, Fmt.rsWhole(a.last30Total)) } ?: tr("No spending yet"),
                ask = tr("Where did my money go?")) {
                MiniDonut(slices, sliceColours(slices))
            }
        }, {
            Tile(tr("EMIs"), it, { open(Detail.EMI) },
                big = Fmt.rsWhole(a.emiPerMonth), sub = a.emiShareOfSalary?.let { sh -> tr("a month · {0}% of pay", sh) } ?: tr("a month"),
                badge = if (a.emis.any { e -> e.short }) "short" to Status.SHORT else null) {
                a.emiShareOfSalary?.let { sh -> MiniGauge(sh) }
            }
        })
        TileRow(120, {
            Tile(tr("Forecast"), it, { open(Detail.FORECAST) },
                big = Fmt.rsWhole(f.value.coerceAtLeast(0)), sub = tr("free · {0}/day", Fmt.rsWhole(f.perDay)),
                badge = if (sf != null) "short" to Status.SHORT else null) {
                val acct = sf?.account ?: s.forecast.lines.keys.firstOrNull()
                acct?.let { ac -> MiniLine(s.forecast.lines[ac].orEmpty().map { p -> p.balance }) }
            }
        }, {
            Tile(tr("Bills to pay"), it, onBills,
                big = Fmt.rsWhole(f.billsBeforeSalary), sub = tr("{0} before salary", dues.size)) {
                MiniDues(dues.map { d -> d.first.amount })
            }
        })
        TileRow(160, {
            val last = months.lastOrNull { m -> !m.partial } ?: months.lastOrNull()
            Tile(tr("In vs out"), it, { open(Detail.FLOW) },
                big = last?.let { l -> (if (l.net < 0) "−" else "+") + Fmt.rsWhole(kotlin.math.abs(l.net)) } ?: "—",
                sub = last?.let { l -> tr("left in {0}", monthShort(l.month)) } ?: "",
                bigColor = if ((last?.net ?: 0) < 0) Bg.WarnInk else Bg.Ink) {
                MiniBars(months)
            }
        }, {
            Tile(tr("Money health"), it, { open(Detail.HEALTH) },
                big = s.health.score?.toString() ?: "—", sub = tr(s.health.band)) {
                MiniRing(s.health.score)
            }
        })
        T(tr("Educational, not financial advice"), 12.sp, Bg.Muted, modifier = Modifier.fillMaxWidth().padding(top = 4.dp), align = TextAlign.Center)
    }
}

/** The saturated full-bleed header: date, title, this month's spending and how it compares with usual. White text. */
@Composable
private fun InsightsHeader(s: Snapshot, a: Analytics, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp)
    Box(
        Modifier.fullBleed(16.dp, 8.dp)
            .shadow(16.dp, shape, ambientColor = Bg.Accent.copy(alpha = 0.30f), spotColor = Bg.Accent.copy(alpha = 0.35f))
            .clip(shape).background(Bg.HeaderBrush),
    ) {
        // soft white glows (radial gradients, no blur, so they work on every Android version)
        Canvas(Modifier.matchParentSize()) {
            val c1 = Offset(size.width * 0.95f, size.height * 0.05f); val r1 = size.width * 0.6f
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.20f), Color.Transparent), center = c1, radius = r1), r1, c1)
            val c2 = Offset(0f, size.height); val r2 = size.width * 0.5f
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.10f), Color.Transparent), center = c2, radius = r2), r2, c2)
        }
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 22.dp, bottom = 26.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                T(s.now.format(Fmt.headerDate), 13.sp, Color.White.copy(alpha = 0.78f), modifier = Modifier.rise())
                T(tr("Insights"), 26.sp, Color.White, FontWeight.Bold, Modifier.rise(20), maxLines = 1)
                Spacer(Modifier.height(18.dp))
                Column(Modifier.fillMaxWidth().rise(50).askAbout(tr("Where did my money go?"), onOpen)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        T(tr("Spent this month"), 14.sp, Color.White.copy(alpha = 0.85f), FontWeight.Medium, Modifier.weight(1f), maxLines = 1)
                        BgIcon("chev", Color.White.copy(alpha = 0.85f), 18.dp)
                    }
                    FitNumber(Fmt.rsWhole(a.spentThisMonth), 44f, Color.White, minSp = 28f)
                    a.vsUsualPercent?.let { pct ->
                        Spacer(Modifier.height(8.dp))
                        Row(
                            Modifier.background(Color.White.copy(alpha = 0.18f), RoundedCornerShape(50)).border(1.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(50))
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            BgIcon(if (pct > 100) "trend_up" else "trend_down", Color.White, 15.dp)
                            T(tr("{0}% of usual", pct), 13.sp, Color.White, FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
            }
            Illustration(R.drawable.ill_personal_finance, 124.dp, Modifier.width(120.dp).rise(40))
        }
    }
}

/** Two tiles side by side, same width and height. */
@Composable
private fun TileRow(delay: Int, left: @Composable (Modifier) -> Unit, right: @Composable (Modifier) -> Unit) {
    Row(Modifier.fillMaxWidth().rise(delay), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        left(Modifier.weight(1f)); right(Modifier.weight(1f))
    }
}

/** One tile: small label → a small picture → one big number → one context line. */
@Composable
private fun Tile(title: String, modifier: Modifier, onClick: () -> Unit, big: String, sub: String,
                 badge: Pair<String, Status>? = null, ask: String? = null, bigColor: Color = Bg.Ink, art: @Composable () -> Unit) {
    BgCard(modifier.height(196.dp).then(if (ask != null) Modifier.askAbout(ask, onClick) else Modifier.pressable(onClick)), padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            T(title, 14.sp, Bg.Muted, FontWeight.Medium, Modifier.weight(1f), maxLines = 1)
            if (badge != null) Chip(badge.first, badge.second) else BgIcon("chev", Bg.Muted, 16.dp)
        }
        Box(Modifier.fillMaxWidth().weight(1f).padding(vertical = 8.dp), contentAlignment = Alignment.CenterStart) { art() }
        FitNumber(big, 28f, bigColor)
        T(sub, 13.sp, Bg.Muted, maxLines = 1)
    }
}

// ---------------------------------------------------------------- tile pictures

@Composable
private fun grow(key: Any): Float {
    val g = remember { Animatable(0f) }
    LaunchedEffect(key) { g.snapTo(0f); g.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    return g.value
}

@Composable
private fun MiniDonut(slices: List<SpendSlice>, colours: List<Color>) {
    val p = grow(slices)
    val total = slices.sumOf { it.amount }.coerceAtLeast(1).toFloat()
    val track = Bg.Line
    Canvas(Modifier.size(60.dp)) {
        val w = 8.dp.toPx(); var start = -90f
        val tl = Offset(w / 2, w / 2); val sz = Size(size.width - w, size.height - w)
        drawCircle(track, size.minDimension / 2 - w / 2, style = Stroke(w))
        slices.forEachIndexed { i, sl ->
            val sweep = sl.amount / total * 360f * p
            drawArc(colours[i], start, (sweep - 3f).coerceAtLeast(0.5f), false, tl, sz, style = Stroke(w))
            start += sweep
        }
    }
}

/** EMI share of salary as a thin half-ring: one colour by band (green healthy, amber watch, red risky). */
@Composable
private fun MiniGauge(share: Int, height: Dp = 54.dp) {
    val p = grow(share)
    val top = (HealthConfig.EMI_RED * 100 + 10).toFloat()
    val track = Bg.Line; val c = emiColour(share); val knob = Bg.White
    Canvas(Modifier.fillMaxWidth().height(height)) {
        val w = 8.dp.toPx(); val d = minOf(size.width, size.height * 2) - w
        val tl = Offset((size.width - d) / 2, w / 2); val sz = Size(d, d)
        val sweep = share.coerceIn(0, top.toInt()) / top * 180f * p
        drawArc(track, 180f, 180f, false, tl, sz, style = Stroke(w, cap = StrokeCap.Round))
        drawArc(c, 180f, sweep.coerceAtLeast(0.5f), false, tl, sz, style = Stroke(w, cap = StrokeCap.Round))
        val ang = Math.toRadians(180.0 + sweep)
        val cen = Offset(tl.x + d / 2, tl.y + d / 2)
        val tip = Offset(cen.x + (d / 2) * kotlin.math.cos(ang).toFloat(), cen.y + (d / 2) * kotlin.math.sin(ang).toFloat())
        drawCircle(knob, w * 0.95f, tip); drawCircle(c, w * 0.55f, tip)
    }
}

/** Balance over the coming days: one accent line with a soft fill; the zero line shows only when it dips below. */
@Composable
private fun MiniLine(values: List<Long>) {
    if (values.size < 2) return
    val p = grow(values)
    val accent = Bg.Accent; val line = Bg.Line; val warn = Bg.AmberC; val surface = Bg.White
    Canvas(Modifier.fillMaxWidth().height(56.dp)) {
        val mx = maxOf(values.max(), 0L).toFloat(); val mn = minOf(values.min(), 0L).toFloat(); val span = (mx - mn).coerceAtLeast(1f)
        val pad = 4.dp.toPx(); val h = size.height - 2 * pad
        fun x(i: Int) = i * size.width / (values.size - 1)
        fun y(v: Long) = pad + (mx - v) / span * h
        if (mn < 0) drawLine(line, Offset(0f, y(0)), Offset(size.width, y(0)), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
        val n = ((values.size - 1) * p).toInt().coerceAtLeast(1)
        val path = Path(); val fill = Path()
        for (i in 0..n) {
            if (i == 0) { path.moveTo(x(i), y(values[i])); fill.moveTo(x(i), size.height); fill.lineTo(x(i), y(values[i])) }
            else { path.lineTo(x(i), y(values[i])); fill.lineTo(x(i), y(values[i])) }
        }
        fill.lineTo(x(n), size.height); fill.close()
        drawPath(fill, Brush.verticalGradient(listOf(accent.copy(alpha = 0.18f), Color.Transparent)))
        drawPath(path, accent, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        val low = values.withIndex().minBy { it.value }
        if (low.value < 0 && low.index <= n) { val o = Offset(x(low.index), y(low.value)); drawCircle(surface, 4.5.dp.toPx(), o); drawCircle(warn, 3.dp.toPx(), o) }
    }
}

/** One thin bar per bill due before salary, sized by its amount; the next one in the accent. */
@Composable
private fun MiniDues(amounts: List<Long>) {
    if (amounts.isEmpty()) return
    val p = grow(amounts)
    val shown = amounts.take(8); val max = shown.max().coerceAtLeast(1).toFloat()
    val accent = Bg.Accent; val soft = Bg.Accent.copy(alpha = 0.28f)
    Canvas(Modifier.fillMaxWidth().height(52.dp)) {
        val bw = 8.dp.toPx(); val gap = 6.dp.toPx(); val r = CornerRadius(bw / 2, bw / 2)
        shown.forEachIndexed { i, v ->
            val h = (v / max * size.height).coerceAtLeast(bw) * p
            drawRoundRect(if (i == 0) accent else soft, Offset(i * (bw + gap), size.height - h), Size(bw, h), r)
        }
    }
}

@Composable
private fun MiniBars(months: List<MonthFlow>) {
    val p = grow(months)
    val max = months.maxOfOrNull { maxOf(it.moneyIn, it.moneyOut) }?.coerceAtLeast(1)?.toFloat() ?: return
    val inC = Bg.MoneyGreen; val outC = Bg.Accent
    Canvas(Modifier.fillMaxWidth().height(56.dp)) {
        val slot = size.width / months.size; val bw = 6.dp.toPx(); val r = CornerRadius(bw / 2, bw / 2)
        months.forEachIndexed { i, m ->
            listOf(m.moneyIn to inC, m.moneyOut to outC).forEachIndexed { j, (v, c) ->
                val h = (v / max * size.height).coerceAtLeast(bw) * p
                val x = slot * i + slot / 2 + if (j == 0) -bw - 1.5.dp.toPx() else 1.5.dp.toPx()
                drawRoundRect(c.copy(alpha = if (m.partial) 0.4f else 1f), Offset(x, size.height - h), Size(bw, h), r)
            }
        }
    }
}

@Composable
private fun MiniRing(score: Int?) {
    val p = grow(score ?: 0)
    val track = Bg.Line; val c = scoreColour(score)
    Canvas(Modifier.size(60.dp)) {
        val w = 8.dp.toPx(); val tl = Offset(w / 2, w / 2); val sz = Size(size.width - w, size.height - w)
        drawArc(track, -90f, 360f, false, tl, sz, style = Stroke(w))
        drawArc(c, -90f, (score ?: 0) / 100f * 360f * p, false, tl, sz, style = Stroke(w, cap = StrokeCap.Round))
    }
}

// ================================================================ detail pages

@Composable
private fun DetailPage(d: Detail, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val top = remember { BringIntoViewRequester() }
    LaunchedEffect(d) { top.bringIntoView() }   // open each detail at its top, not where the overview was scrolled to
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth().bringIntoViewRequester(top).padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconSquare("back", tr("Back"), onBack)
            Text(tr(d.title), Modifier.weight(1f), fontFamily = Playfair, fontWeight = FontWeight.Bold, fontSize = 26.sp, color = Bg.Ink,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        content()
    }
}

/** The one card of the Insights pages: solid surface, thin border, soft shadow; an optional title row and action. */
@Composable
private fun Card(title: String? = null, sub: String? = null, action: String? = null, onAction: (() -> Unit)? = null,
                 modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    BgCard(modifier, padding = 18.dp) {
        if (title != null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    T(title, 16.sp, Bg.Ink, FontWeight.SemiBold, maxLines = 1)
                    if (sub != null) T(sub, 13.sp, Bg.Muted, maxLines = 1)
                }
                if (action != null && onAction != null)
                    T(action, 14.sp, Bg.Accent, FontWeight.SemiBold, Modifier.pressable(onAction).padding(start = 8.dp, top = 4.dp, bottom = 4.dp))
            }
            Spacer(Modifier.height(14.dp))
        }
        content()
    }
}

/** A card's headline: small muted label → one big number → one small context line. */
@Composable
private fun Headline(label: String, value: String, context: String? = null, suffix: String? = null) {
    T(label, 14.sp, Bg.Muted, FontWeight.Medium, maxLines = 1)
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FitNumber(value, 34f, modifier = Modifier.weight(1f, fill = false))
        if (suffix != null) T(suffix, 14.sp, Bg.Muted, modifier = Modifier.padding(bottom = 7.dp), maxLines = 1)
    }
    if (context != null) T(context, 13.sp, Bg.Muted)
}

/** A small stat card for a pair in a row. */
@Composable
private fun Stat(label: String, value: String, modifier: Modifier, valueColor: Color = Bg.Ink) {
    BgCard(modifier, padding = 16.dp) {
        T(label, 13.sp, Bg.Muted, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        FitNumber(value, 22f, valueColor, minSp = 15f)
    }
}

@Composable
private fun Legend(dot: Color, label: String, value: String? = null, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(8.dp).background(dot, CircleShape))
        T(label, 13.sp, Bg.Muted, maxLines = 1)
        if (value != null) T(value, 13.sp, Bg.Ink, FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun SplitBar(parts: List<Pair<Long, Color>>, height: Int = 8) {
    val g = grow(parts)
    val total = parts.sumOf { it.first }.coerceAtLeast(1).toFloat()
    val track = Bg.Line
    Canvas(Modifier.fillMaxWidth().height(height.dp)) {
        val gap = 3.dp.toPx(); val r = size.height / 2
        drawRoundRect(track, size = size, cornerRadius = CornerRadius(r, r))
        val shown = parts.filter { it.first > 0 }
        val usable = size.width - gap * (shown.size - 1).coerceAtLeast(0)
        val raw = shown.map { (v, _) -> maxOf(v / total * usable, r) }
        val fit = usable / raw.sum().coerceAtLeast(1f) * g
        var x = 0f
        shown.forEachIndexed { i, (_, c) ->
            val w = raw[i] * fit
            drawRoundRect(c, Offset(x, 0f), Size(w, size.height), CornerRadius(minOf(r, w / 2), minOf(r, w / 2)))
            x += w + gap * g
        }
    }
}

// ---------------------------------------------------------------- spending

@Composable
private fun SpendDetail(s: Snapshot, a: Analytics) {
    val usual = a.usualByNow
    Card {
        Headline(tr("Spent this month"), Fmt.rsWhole(a.spentThisMonth),
            usual?.let { tr("Usually {0} by the {1}{2}", Fmt.rsWhole(it), s.today.dayOfMonth, ordinalSuffix(s.today.dayOfMonth)) +
                (a.vsUsualPercent?.let { p -> tr(" · you're at {0}%", p) } ?: "") })
        Spacer(Modifier.height(16.dp))
        SplitBar(listOf(a.billsThisMonth to billsC, a.everydayThisMonth to everydayC))
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth()) {
            Legend(billsC, tr("Bills & EMIs"), Fmt.rsWhole(a.billsThisMonth), Modifier.weight(1f))
            Legend(everydayC, tr("Everyday"), Fmt.rsWhole(a.everydayThisMonth), Modifier.weight(1f))
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Stat(tr("Money in"), Fmt.rsWhole(a.moneyInThisMonth), Modifier.weight(1f), Bg.SafeInk)
        Stat(tr("Everyday a day"), Fmt.rsWhole(a.everydayPerDay30), Modifier.weight(1f))
    }
    Card(tr("Day by day")) {
        DailyBars(remember(a) { a.daily(30) })
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Legend(billsC, tr("Bills")); Legend(everydayC, tr("Everyday"))
        }
    }
    val places = remember(a) { a.topPlaces(30, 5) }
    if (places.isNotEmpty()) Card(tr("Where you spent most")) {
        places.forEachIndexed { i, (name, amt) ->
            if (i > 0) Hairline()
            Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(28.dp).background(if (i == 0) Bg.AccentSoft else Bg.Tint, CircleShape), contentAlignment = Alignment.Center) {
                    T("${i + 1}", 13.sp, if (i == 0) Bg.Accent else Bg.Muted, FontWeight.Bold)
                }
                T(name, 15.sp, Bg.Ink, FontWeight.Medium, Modifier.weight(1f), maxLines = 1)
                T(Fmt.rsWhole(amt), 15.sp, Bg.Ink, FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

@Composable
private fun DailyBars(days: List<Triple<java.time.LocalDate, Long, Long>>) {
    val p = grow(days)
    val measurer = rememberTextMeasurer()
    val max = days.maxOfOrNull { it.second + it.third }?.coerceAtLeast(1)?.toFloat() ?: return
    val bc = billsC; val ec = everydayC; val grid = Bg.Line; val muted = Bg.Muted
    Canvas(Modifier.fillMaxWidth().height(160.dp)) {
        val labelH = 20.dp.toPx(); val h = size.height - labelH
        for (k in 0..2) { val gy = h * k / 2f; drawLine(grid, Offset(0f, gy), Offset(size.width, gy), 1.dp.toPx(), pathEffect = if (k < 2) PathEffect.dashPathEffect(floatArrayOf(6f, 6f)) else null) }
        val slot = size.width / days.size; val bw = minOf(slot * 0.55f, 6.dp.toPx()); val r = CornerRadius(bw / 2, bw / 2)
        days.forEachIndexed { i, (d, bills, every) ->
            val x = slot * i + (slot - bw) / 2
            val hb = bills / max * h * p; val he = every / max * h * p
            if (he > 0) drawRoundRect(ec, Offset(x, h - he), Size(bw, he), r)
            if (hb > 0) drawRoundRect(bc, Offset(x, h - he - hb), Size(bw, hb), r)
            if (i == 0 || i == days.size / 2 || i == days.size - 1) {
                val t = measurer.measure(Fmt.dm(d), TextStyle(fontFamily = Poppins, fontSize = 11.sp, color = muted))
                drawText(t, topLeft = Offset((slot * i + slot / 2 - t.size.width / 2).coerceIn(0f, size.width - t.size.width), h + 5.dp.toPx()))
            }
        }
    }
}

// ---------------------------------------------------------------- where it went

@Composable
private fun WhereDetail(a: Analytics, onBills: () -> Unit) {
    val slices = a.last30
    if (slices.isEmpty()) { Card { T(tr("No spending in the last 30 days yet."), 15.sp, Bg.Muted) }; return }
    val colours = sliceColours(slices)
    val bills = slices.filter { it.isBill }.sumOf { it.amount }
    Card {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Box(contentAlignment = Alignment.Center) {
                BigDonut(slices, colours)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    T(tr("30 days"), 12.sp, Bg.Muted)
                    FitNumber(Fmt.rsWhole(a.last30Total), 18f, minSp = 12f, modifier = Modifier.width(92.dp))
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Column { T(tr("Bills"), 13.sp, Bg.Muted); T(Fmt.rsWhole(bills), 18.sp, Bg.Ink, FontWeight.Bold, maxLines = 1) }
                Column { T(tr("Everyday"), 13.sp, Bg.Muted); T(Fmt.rsWhole(a.last30Total - bills), 18.sp, Bg.Ink, FontWeight.Bold, maxLines = 1) }
            }
        }
    }
    Card(tr("Every category"), null, tr("Bills ›"), onBills) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            slices.forEachIndexed { i, sl ->
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(8.dp).background(colours[i], CircleShape))
                        T(tr(sl.label), 15.sp, Bg.Ink, FontWeight.Medium, Modifier.weight(1f), maxLines = 1)
                        if (sl.isBill) Chip("bill", Status.BRAND)
                        T(Fmt.rsWhole(sl.amount), 15.sp, Bg.Ink, FontWeight.SemiBold, Modifier.width(88.dp), maxLines = 1, align = TextAlign.End)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f).padding(start = 18.dp)) { Bar(sl.percent / 100f, colours[i]) }
                        T("${sl.percent}%", 12.sp, Bg.Muted, modifier = Modifier.width(40.dp), align = TextAlign.End)
                    }
                }
            }
        }
    }
}

@Composable
private fun Bar(fraction: Float, colour: Color) {
    val g = grow(fraction)
    val track = Bg.Line
    Canvas(Modifier.fillMaxWidth().height(6.dp)) {
        val r = size.height / 2
        drawRoundRect(track, size = size, cornerRadius = CornerRadius(r, r))
        drawRoundRect(colour, size = Size((size.width * fraction * g).coerceAtLeast(size.height), size.height), cornerRadius = CornerRadius(r, r))
    }
}

@Composable
private fun BigDonut(slices: List<SpendSlice>, colours: List<Color>) {
    val p = grow(slices)
    val total = slices.sumOf { it.amount }.coerceAtLeast(1).toFloat()
    val track = Bg.Line
    Canvas(Modifier.size(140.dp)) {
        val w = 14.dp.toPx(); var start = -90f
        val tl = Offset(w / 2, w / 2); val sz = Size(size.width - w, size.height - w)
        drawCircle(track, size.minDimension / 2 - w / 2, style = Stroke(w))
        slices.forEachIndexed { i, sl ->
            val sweep = sl.amount / total * 360f * p
            drawArc(colours[i], start, (sweep - 2.5f).coerceAtLeast(0.5f), false, tl, sz, style = Stroke(w))
            start += sweep
        }
    }
}

// ---------------------------------------------------------------- EMIs

@Composable
private fun EmiDetail(a: Analytics, onFix: () -> Unit, onBills: () -> Unit) {
    val emis = a.emis
    Card {
        Headline(tr("All EMIs together"), Fmt.rsWhole(a.emiPerMonth), suffix = tr("a month"))
        a.emiShareOfSalary?.let { share ->
            Spacer(Modifier.height(14.dp))
            MiniGauge(share, 72.dp)
            Spacer(Modifier.height(8.dp))
            T(tr("{0}% of your salary goes to EMIs. Under {1}% is healthy; over {2}% is risky.", share, (HealthConfig.EMI_GREEN * 100).toInt(), (HealthConfig.EMI_RED * 100).toInt()),
                13.sp, Bg.Muted, align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
    }
    if (emis.isNotEmpty()) Card(tr("Each EMI"), null, tr("All ›"), onBills) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            emis.forEach { e ->
                Row(
                    Modifier.fillMaxWidth().background(if (e.short) Bg.WarnBg else Bg.Tint, RoundedCornerShape(16.dp))
                        .pressable(if (e.short) onFix else onBills).padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        T(tr(e.bill.name), 15.sp, Bg.Ink, FontWeight.SemiBold, maxLines = 1)
                        T("${Fmt.wdm(e.due)} · ${e.bill.account?.bank ?: "account not known"}", 13.sp, Bg.Muted, maxLines = 1)
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        T(Fmt.rsWhole(e.bill.amount), 15.sp, Bg.Ink, FontWeight.Bold, maxLines = 1)
                        Chip(if (e.short) tr("short · fix it") else "safe", if (e.short) Status.SHORT else Status.SAFE)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- forecast

@Composable
private fun ForecastDetail(s: Snapshot, a: Analytics, onForecast: () -> Unit, onFix: () -> Unit) {
    val f = s.forecast.freeToSpend
    val sf = s.forecast.shortfalls.firstOrNull()
    val dues = a.billsBeforeSalary
    Card {
        Headline(tr("Free to spend till salary"), Fmt.rsWhole(f.value.coerceAtLeast(0)),
            tr("{0} a day · ", Fmt.rsWhole(f.perDay)) + (f.nextSalary?.let { tr("salary {0}, {1} days", Fmt.wdm(it), f.daysToSalary) } ?: tr("next 30 days")))
    }
    val acct = sf?.account ?: s.forecast.lines.keys.firstOrNull()
    if (acct != null) Card(tr("{0} balance", acct.bank), null, tr("Full ›"), onForecast) {
        ForecastChart(s.forecast.lines[acct].orEmpty(), s.forecast.shortfalls.filter { it.account == acct }.map { it.due }, false)
        if (sf != null) {
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth().background(Bg.WarnBg, RoundedCornerShape(16.dp)).pressable(onFix).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BgIcon("alert", Bg.WarnInk, 20.dp)
                Column(Modifier.weight(1f)) {
                    T(tr("{0} {1} · {2} short", tr(sf.bill.name), Fmt.dayShort(sf.due), Fmt.rs(sf.amount)), 15.sp, Bg.WarnInk, FontWeight.SemiBold)
                    s.forecast.fix?.let { T(tr("Move {0} {1} → {2} by {3}", Fmt.rs(it.amount), it.from.bank, it.to.bank, Fmt.deadline(it.deadline)), 13.sp, Bg.Muted) }
                }
                BgIcon("chev", Bg.WarnInk, 18.dp)
            }
        }
    }
    if (dues.isNotEmpty()) Card(tr("Bills before salary"), tr("{0} bills · {1}", dues.size, Fmt.rsWhole(f.billsBeforeSalary))) {
        dues.forEachIndexed { i, (b, d) ->
            if (i > 0) Hairline()
            Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                T(Fmt.wdm(d), 13.sp, Bg.Muted, modifier = Modifier.width(96.dp), maxLines = 1)
                T(tr(b.name), 15.sp, Bg.Ink, modifier = Modifier.weight(1f), maxLines = 1)
                T(Fmt.rsWhole(b.amount), 15.sp, Bg.Ink, FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

// ---------------------------------------------------------------- money in vs out

@Composable
private fun FlowDetail(a: Analytics) {
    val months = remember(a) { a.months(4) }
    Card(tr("Last 4 months")) {
        MonthBars(months)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) { Legend(Bg.MoneyGreen, tr("In")); Legend(Bg.Accent, tr("Out")) }
    }
    Card(tr("Month by month")) {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
            T(tr("Month"), 12.sp, Bg.Muted, modifier = Modifier.weight(1f)); T(tr("In"), 12.sp, Bg.Muted, modifier = Modifier.width(80.dp), align = TextAlign.End)
            T(tr("Out"), 12.sp, Bg.Muted, modifier = Modifier.width(80.dp), align = TextAlign.End); T(tr("Left"), 12.sp, Bg.Muted, modifier = Modifier.width(80.dp), align = TextAlign.End)
        }
        months.forEach { m ->
            Hairline()
            Row(Modifier.fillMaxWidth().padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                T(monthShort(m.month), 15.sp, Bg.Ink, FontWeight.SemiBold, Modifier.weight(1f))
                T(Fmt.rsWhole(m.moneyIn), 14.sp, Bg.SafeInk, modifier = Modifier.width(80.dp), align = TextAlign.End, maxLines = 1)
                T(Fmt.rsWhole(m.moneyOut), 14.sp, Bg.Ink, modifier = Modifier.width(80.dp), align = TextAlign.End, maxLines = 1)
                T((if (m.net < 0) "−" else "+") + Fmt.rsWhole(kotlin.math.abs(m.net)), 14.sp, if (m.net < 0) Bg.WarnInk else Bg.SafeInk, FontWeight.SemiBold,
                    Modifier.width(80.dp), align = TextAlign.End, maxLines = 1)
            }
        }
    }
}

@Composable
private fun MonthBars(months: List<MonthFlow>) {
    val measurer = rememberTextMeasurer()
    val p = grow(months)
    val max = months.maxOfOrNull { maxOf(it.moneyIn, it.moneyOut) }?.coerceAtLeast(1)?.toFloat() ?: return
    val inC = Bg.MoneyGreen; val outC = Bg.Accent; val grid = Bg.Line; val muted = Bg.Muted
    Canvas(Modifier.fillMaxWidth().height(190.dp)) {
        val labelH = 24.dp.toPx(); val chartH = size.height - labelH
        for (k in 0..3) { val gy = chartH * k / 3f; drawLine(grid, Offset(0f, gy), Offset(size.width, gy), 1.dp.toPx(), pathEffect = if (k < 3) PathEffect.dashPathEffect(floatArrayOf(6f, 6f)) else null) }
        val slot = size.width / months.size; val barW = minOf(14.dp.toPx(), slot / 4f); val r = CornerRadius(barW / 2, barW / 2)
        months.forEachIndexed { i, m ->
            val cx = slot * i + slot / 2
            listOf(m.moneyIn to inC, m.moneyOut to outC).forEachIndexed { j, (v, c) ->
                val h = ((v / max) * (chartH - 8.dp.toPx())).coerceAtLeast(barW) * p
                drawRoundRect(c.copy(alpha = if (m.partial) 0.4f else 1f), Offset(cx + (if (j == 0) -barW - 2.dp.toPx() else 2.dp.toPx()), chartH - h), Size(barW, h), r)
            }
            val t = measurer.measure(monthShort(m.month), TextStyle(fontFamily = Poppins, fontWeight = FontWeight.Medium, fontSize = 12.sp, color = muted))
            drawText(t, topLeft = Offset(cx - t.size.width / 2, chartH + 6.dp.toPx()))
        }
    }
}

/** One row in the Tools list: small icon, label, chevron. */
@Composable
private fun ToolRow(icon: String, label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().pressable(onClick).padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(34.dp).background(Bg.Tint, RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) { BgIcon(icon, Bg.Accent, 18.dp) }
        T(label, 15.sp, Bg.Ink, FontWeight.Medium, Modifier.weight(1f), maxLines = 1)
        BgIcon("chev", Bg.Muted, 16.dp)
    }
}
