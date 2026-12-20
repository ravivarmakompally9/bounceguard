package com.againstdefault.bounceguard.ui

import com.againstdefault.bounceguard.ui.i18n.tr

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.againstdefault.bounceguard.engine.Bill
import com.againstdefault.bounceguard.engine.Channel
import com.againstdefault.bounceguard.engine.FreeToSpend
import com.againstdefault.bounceguard.engine.Insight
import com.againstdefault.bounceguard.engine.Merchants
import com.againstdefault.bounceguard.engine.Snapshot
import com.againstdefault.bounceguard.ui.components.BgCard
import com.againstdefault.bounceguard.ui.components.BgIcon
import com.againstdefault.bounceguard.ui.components.Chip
import com.againstdefault.bounceguard.ui.components.HeroCard
import com.againstdefault.bounceguard.ui.components.IconSquare
import com.againstdefault.bounceguard.ui.components.MaroonGradient
import com.againstdefault.bounceguard.ui.components.Pill
import com.againstdefault.bounceguard.ui.components.PrimaryButton
import com.againstdefault.bounceguard.ui.components.Status
import com.againstdefault.bounceguard.ui.components.pressable
import com.againstdefault.bounceguard.ui.components.askAbout
import com.againstdefault.bounceguard.ui.components.rise
import com.againstdefault.bounceguard.ui.theme.Bg
import com.againstdefault.bounceguard.ui.theme.Playfair
import com.againstdefault.bounceguard.ui.theme.Poppins
import java.time.LocalDate

/** One upcoming bill with its chip (safe / short / price up). */
data class UpNext(val bill: Bill, val due: LocalDate, val status: Status, val chip: String, val sub: String)

fun upNext(s: Snapshot, max: Int = 3): List<UpNext> {
    val shorts = s.forecast.shortfalls.map { it.bill.merchantKey to it.due }.toSet()
    return s.bills.flatMap { b -> b.occurrences(s.today, s.today.plusDays(35)).map { b to it } }
        .sortedBy { it.second }.take(max).map { (b, d) ->
            val acct = b.account?.bank ?: tr("account not known")
            val (st, chip) = when {
                (b.merchantKey to d) in shorts -> Status.SHORT to "short"
                b.priceUp -> Status.WARN to tr("price up")
                else -> Status.SAFE to "safe"
            }
            val sub = when {
                b.priceUp && b.previousAmount != null -> "${channelName(b.channel)} · ${Fmt.rs(b.previousAmount!!)} → ${Fmt.rs(b.amount)}"
                b.kind.name == "EMI" -> "${com.againstdefault.bounceguard.engine.Merchants.displayName(b.merchantKey)} · $acct"
                else -> "${channelName(b.channel)} · $acct"
            }
            UpNext(b, d, st, chip, sub)
        }
}

private fun channelName(c: Channel?) = when (c) {
    Channel.AUTOPAY -> tr("UPI autopay"); Channel.NACH -> "NACH"; Channel.UPI -> "UPI"; else -> tr("Bill")
}

@Composable
fun HomeScreen(s: Snapshot?, demo: Boolean, onSettings: () -> Unit, onFix: () -> Unit, onForecast: () -> Unit, onTryDemo: () -> Unit, onAllBills: () -> Unit = onForecast, onPlan: () -> Unit = {}, planLocked: Boolean = false,
               onAsk: () -> Unit = {}, onAddBill: () -> Unit = {}, onInsights: () -> Unit = {}, onWhatIf: () -> Unit = {}, onBounce: () -> Unit = {}) {
    // Home (20 Dec first-impression redesign): a full-bleed saturated header with the one number and the bill status,
    // the Money Brain card overlapping its edge, three labelled shortcuts, up next, then the first goal and this week's spending.
    val open = com.againstdefault.bounceguard.ui.components.LocalOpen.current
    val name = s?.profile?.let { p -> when (com.againstdefault.bounceguard.ui.i18n.I18n.lang) { "te" -> p.nameTe; "hi" -> p.nameHi; else -> null }?.ifBlank { null } ?: p.name?.ifBlank { null } }
    val hasData = s != null && !s.isEmpty
    val insight = androidx.compose.runtime.remember(s) { if (s != null && !s.isEmpty) com.againstdefault.bounceguard.engine.Insights.pick(s) else null }
    val bounced = s?.alerts?.any { it is com.againstdefault.bounceguard.engine.Alert.Bounced } == true
    val showBounce = hasData && bounced && insight?.kind != Insight.Kind.SHORTFALL
    val hasBrain = hasData && (showBounce || insight != null)

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        // 1 + 2. the header and the Money Brain card that overlaps its bottom edge (one column, no gap)
        Column(Modifier.fillMaxWidth()) {
            HomeHeader(s, name, hasData, hasBrain, onSettings, onFix, onForecast)
            if (s != null && hasData) {
                if (showBounce) Box(Modifier.pullUp(36.dp).rise(90)) {
                    BrainCard(tr("A payment bounced"), tr("What do I do after a bounce?")) { open("bounce") }
                } else if (insight != null) Box(Modifier.pullUp(36.dp).rise(90)) {
                    BrainCard(insightLine(insight), insightAsk(insight), onClick = when (insight.kind) {
                        Insight.Kind.SHORTFALL -> if (s.forecast.fix != null) onFix else onForecast
                        Insight.Kind.PRICE_UP -> { { open("bills") } }
                        Insight.Kind.CATEGORY_DOWN, Insight.Kind.CATEGORY_UP -> { { open("transactions") } }
                        Insight.Kind.GOAL -> { { open("goals") } }
                    })
                }
            }
        }
        if (s == null || s.isEmpty) { EmptyHome(onTryDemo); return@Column }

        // 3. three labelled shortcuts (recognition over recall)
        Row(Modifier.fillMaxWidth().rise(110), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ActionChip("chart", tr("Forecast"), onForecast)
            ActionChip("sparkle", tr("What if")) { open("what_if:0:0") }
            ActionChip("plus", tr("Add bill"), onAddBill)
        }

        // 4. up next: at most three bills, "See all" on the right
        val next = upNext(s)
        if (next.isNotEmpty()) BgCard(Modifier.rise(130), padding = 18.dp) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Up next"), Modifier.weight(1f), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, color = Bg.Ink)
                Text(tr("See all"), Modifier.clip(RoundedCornerShape(10.dp)).pressable(onAllBills).padding(horizontal = 6.dp, vertical = 4.dp),
                    fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = Bg.Accent)
            }
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { next.forEach { BillRow(it, onClick = if (it.status == Status.SHORT) onFix else onForecast) } }
        }

        // 5. the first goal (picture, ring) and this week's everyday spending
        s.profile.goals.firstOrNull()?.let { g -> Box(Modifier.rise(150)) { GoalCard(g) { open("goals") } } }
        val week = androidx.compose.runtime.remember(s) { com.againstdefault.bounceguard.engine.Analytics(s).daily(7).map { it.first to it.third } }
        Box(Modifier.rise(170)) { WeekCard(week) }
    }
}

/** Places this element [by] higher and takes that much less room, so it overlaps the element above. */
private fun Modifier.pullUp(by: androidx.compose.ui.unit.Dp): Modifier = layout { m, c ->
    val px = by.roundToPx(); val p = m.measure(c)
    layout(p.width, (p.height - px).coerceAtLeast(0)) { p.place(0, -px) }
}

/** Breaks out of the page's side padding (and its small top padding): edge to edge. */
private fun Modifier.fullBleed(side: androidx.compose.ui.unit.Dp, top: androidx.compose.ui.unit.Dp): Modifier = layout { m, c ->
    val sp = side.roundToPx(); val tp = top.roundToPx(); val w = c.maxWidth + 2 * sp
    val p = m.measure(c.copy(minWidth = w, maxWidth = w))
    layout(c.maxWidth, (p.height - tp).coerceAtLeast(0)) { p.place(-sp, -tp) }
}

/** The saturated full-bleed header: greeting, the one number, per day, the bill status and the illustration. White text. */
@Composable
private fun HomeHeader(s: Snapshot?, name: String?, hasData: Boolean, overlap: Boolean, onSettings: () -> Unit, onFix: () -> Unit, onForecast: () -> Unit) {
    val shape = RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp)
    val minH = if (hasData) (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.38f).dp else 0.dp
    Box(
        Modifier.fullBleed(16.dp, 8.dp).heightIn(min = minH)
            .shadow(16.dp, shape, ambientColor = Bg.Accent.copy(alpha = 0.30f), spotColor = Bg.Accent.copy(alpha = 0.35f))
            .clip(shape).background(Bg.HeaderBrush)
            .then(if (hasData) Modifier.askAbout(tr("How much can I spend till salary?")) else Modifier),
    ) {
        // soft white glows (radial gradients, no blur modifier, so they work on every Android version)
        Canvas(Modifier.matchParentSize()) {
            val a = Offset(size.width * 0.95f, size.height * 0.05f); val ra = size.width * 0.6f
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.22f), Color.Transparent), center = a, radius = ra), ra, a)
            val b = Offset(size.width * 0.0f, size.height * 1.0f); val rb = size.width * 0.55f
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.12f), Color.Transparent), center = b, radius = rb), rb, b)
        }
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 20.dp, bottom = if (overlap) 60.dp else 26.dp)) {
            // greeting row: avatar initial, greeting + date, settings (glass, so it reads on the gradient in every style)
            Row(Modifier.fillMaxWidth().rise(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(44.dp).background(Color.White.copy(alpha = 0.22f), CircleShape).border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                    contentAlignment = Alignment.Center) {
                    Text((name ?: "B").take(1), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White)
                }
                Column(Modifier.weight(1f)) {
                    Text(if (name != null) tr("Hi {0}", name) else tr("Hello"), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, color = Color.White,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(s?.now?.format(Fmt.headerDate) ?: "", fontFamily = Poppins, fontSize = 13.sp, color = Color.White.copy(alpha = 0.78f))
                }
                val settingsLabel = tr("Settings")
                Box(Modifier.size(44.dp).background(Color.White.copy(alpha = 0.18f), RoundedCornerShape(14.dp)).border(1.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(14.dp))
                    .semantics { contentDescription = settingsLabel }.pressable(onSettings), contentAlignment = Alignment.Center) { BgIcon("settings", Color.White, 20.dp) }
            }
            if (s != null && hasData) {
                val f = s.forecast.freeToSpend
                Spacer(Modifier.height(22.dp))
                Row(Modifier.fillMaxWidth().rise(50), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (s.salary == null) tr("Free to spend this month") else tr("Free to spend till salary"), fontFamily = Poppins, fontWeight = FontWeight.Medium, fontSize = 15.sp, color = Color.White.copy(alpha = 0.85f),
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(2.dp))
                        FitText(Fmt.rsWhole(f.value.coerceAtLeast(0)), 56f)
                        Spacer(Modifier.height(10.dp))
                        Box(Modifier.background(Color.White.copy(alpha = 0.18f), RoundedCornerShape(50)).border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(50))
                            .padding(horizontal = 12.dp, vertical = 6.dp)) {
                            Text(tr("{0}/day · {1} days", Fmt.rsWhole(f.perDay), f.daysToSalary), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Color.White, maxLines = 1)
                        }
                        Spacer(Modifier.height(10.dp))
                        // system status: are all bills covered till salary?
                        val shortCount = s.forecast.shortfalls.map { it.bill.merchantKey }.distinct().size
                        val ok = shortCount == 0
                        Row(Modifier.clip(RoundedCornerShape(50)).background(if (ok) Bg.SafeBg else Bg.WarnBg).pressable(if (!ok && s.forecast.fix != null) onFix else onForecast)
                            .padding(start = 8.dp, end = 12.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(18.dp).background(if (ok) Bg.MoneyGreen else Bg.AmberC, CircleShape), contentAlignment = Alignment.Center) {
                                BgIcon(if (ok) "check" else "alert", Color.White, 12.dp, 2.4f)
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(when (shortCount) { 0 -> tr("All bills covered"); 1 -> tr("1 bill short"); else -> tr("{0} bills short", shortCount) },
                                fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = if (ok) Bg.SafeInk else Bg.WarnInk, maxLines = 1)
                        }
                    }
                    Image(painterResource(com.againstdefault.bounceguard.R.drawable.img_home_hero), null, Modifier.size(130.dp), contentScale = ContentScale.Fit)
                }
            }
        }
    }
}

/** One labelled shortcut pill: small icon + word. */
@Composable
private fun RowScope.ActionChip(icon: String, label: String, onClick: () -> Unit) {
    Row(
        Modifier.weight(1f).height(48.dp).shadow(6.dp, RoundedCornerShape(50), ambientColor = Bg.Accent.copy(alpha = 0.18f), spotColor = Bg.Accent.copy(alpha = 0.18f))
            .clip(RoundedCornerShape(50)).background(Bg.White).border(1.dp, Bg.Line, RoundedCornerShape(50)).pressable(onClick).padding(start = 6.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(34.dp).background(Bg.AccentSoft, CircleShape), contentAlignment = Alignment.Center) { BgIcon(icon, Bg.Accent, 17.dp, 2f) }
        Text(label, Modifier.weight(1f), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Bg.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The first goal: its picture, name, saved of target and a money-green progress ring. Tap opens Goals. */
@Composable
private fun GoalCard(g: com.againstdefault.bounceguard.engine.Goal, onClick: () -> Unit) {
    val pct = com.againstdefault.bounceguard.engine.GoalMath.percent(g)
    val pic = if (g.name.contains("goa", ignoreCase = true)) com.againstdefault.bounceguard.R.drawable.goal_goa else com.againstdefault.bounceguard.R.drawable.ill_savings
    val shape = RoundedCornerShape(Bg.CardRadius)
    Row(
        Modifier.fillMaxWidth().shadow(10.dp, shape, ambientColor = Bg.AccentDeep.copy(alpha = 0.16f), spotColor = Bg.AccentDeep.copy(alpha = 0.20f))
            .clip(shape).background(Bg.White).border(1.dp, Bg.CardBorder, shape)
            .askAbout(tr("Am I on track for {0}?", tr(g.name)), onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Image(painterResource(pic), null, Modifier.size(92.dp).clip(RoundedCornerShape(18.dp)).background(Bg.SafeBg), contentScale = ContentScale.Crop)
        Column(Modifier.weight(1f)) {
            Text(tr("Goals"), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Bg.SafeInk)
            Text(tr(g.name), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = Bg.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(Fmt.rsWhole(g.saved) + tr(" of {0}", Fmt.rsWhole(g.target)), fontFamily = Poppins, fontSize = 14.sp, color = Bg.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.size(66.dp), contentAlignment = Alignment.Center) {
            val track = Bg.SafeBg; val fill = Bg.MoneyGreen
            Canvas(Modifier.matchParentSize()) {
                val st = 7.dp.toPx()
                val arc = androidx.compose.ui.geometry.Size(size.width - st, size.height - st)
                val tl = Offset(st / 2, st / 2)
                drawArc(track, -90f, 360f, false, tl, arc, style = androidx.compose.ui.graphics.drawscope.Stroke(st))
                drawArc(fill, -90f, 360f * pct / 100f, false, tl, arc, style = androidx.compose.ui.graphics.drawscope.Stroke(st, cap = androidx.compose.ui.graphics.StrokeCap.Round))
            }
            Text("$pct%", fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Bg.Ink)
        }
    }
}

/** This week's everyday spending (engine sums: debits without own transfers and bills), one bar per day, today in the accent. */
@Composable
private fun WeekCard(days: List<Pair<LocalDate, Long>>) {
    val max = days.maxOfOrNull { it.second }?.takeIf { it > 0 } ?: 1L
    BgCard(padding = 18.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("This week"), Modifier.weight(1f), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, color = Bg.Ink)
            Text(Fmt.rsWhole(days.sumOf { it.second }), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Bg.Ink)
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            days.forEachIndexed { i, (d, amt) ->
                val today = i == days.lastIndex
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().height(84.dp), contentAlignment = Alignment.BottomCenter) {
                        Box(Modifier.fillMaxWidth(0.72f).fillMaxHeight((amt.toFloat() / max).coerceIn(0.06f, 1f))
                            .background(if (today) Bg.Accent else Bg.AccentSoft, RoundedCornerShape(8.dp)))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(Fmt.dayShort(d), fontFamily = Poppins, fontWeight = if (today) FontWeight.Bold else FontWeight.Normal, fontSize = 11.sp,
                        color = if (today) Bg.Ink else Bg.Muted, maxLines = 1, overflow = TextOverflow.Clip)
                }
            }
        }
    }
}

/** The big amount on one line: starts at [maxSp] and shrinks until it fits the width (long amounts next to the illustration). */
@Composable
private fun FitText(text: String, maxSp: Float) {
    var size by androidx.compose.runtime.remember(text) { androidx.compose.runtime.mutableFloatStateOf(maxSp) }
    var ready by androidx.compose.runtime.remember(text) { androidx.compose.runtime.mutableStateOf(false) }
    Text(text, Modifier.drawWithContent { if (ready) drawContent() }, fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = size.sp, letterSpacing = (-1.2).sp,
        color = Color.White, maxLines = 1, softWrap = false,
        onTextLayout = { r -> if (r.didOverflowWidth && size > 28f) size *= 0.92f else ready = true })
}

private fun insightAsk(i: Insight): String = when (i.kind) {
    Insight.Kind.SHORTFALL, Insight.Kind.PRICE_UP -> tr("Is my {0} safe?", tr(i.name ?: ""))
    Insight.Kind.GOAL -> tr("Am I on track for {0}?", tr(i.name ?: ""))
    else -> tr("Where did my money go?")
}

/** The words for one engine insight (the numbers all come from [Insight]). */
fun insightLine(i: Insight): String = when (i.kind) {
    Insight.Kind.SHORTFALL -> tr("{0} short for {1} — tap to fix", Fmt.rs(i.amount), tr(i.name ?: ""))
    Insight.Kind.PRICE_UP -> tr("{0} went up {1} — still using it?", tr(i.name ?: ""), Fmt.rsWhole(i.amount))
    Insight.Kind.CATEGORY_DOWN -> tr("You spent {0}% less on {1} this week. Keep it up!", i.percent, categoryWord(i.category))
    Insight.Kind.CATEGORY_UP -> tr("You spent {0}% more on {1} this week", i.percent, categoryWord(i.category))
    Insight.Kind.GOAL -> tr("{0} is {1}% done — {2} this week keeps you on track", tr(i.name ?: ""), i.percent, Fmt.rsWhole(i.amount))
}

private fun categoryWord(c: Merchants.Category?): String {
    val w = when (c) {
        Merchants.Category.FOOD -> tr("Food"); Merchants.Category.GROCERY -> tr("Groceries"); Merchants.Category.TRAVEL -> tr("Travel")
        Merchants.Category.FUEL -> tr("Fuel"); Merchants.Category.SHOPPING -> tr("Shopping"); Merchants.Category.VEHICLE -> tr("Vehicle")
        else -> tr("Other spending")
    }
    return if (com.againstdefault.bounceguard.ui.i18n.I18n.lang == "en") w.lowercase() else w
}

/** "Money Brain" card: the glowing orb, a small label and one coaching line. Tap acts, long-press asks about it. */
@Composable
private fun BrainCard(line: String, ask: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().shadow(16.dp, RoundedCornerShape(Bg.CardRadius), ambientColor = Bg.AccentDeep.copy(alpha = 0.30f), spotColor = Bg.AccentDeep.copy(alpha = 0.40f))
            .background(Bg.White, RoundedCornerShape(Bg.CardRadius)).border(1.dp, Bg.CardBorder, RoundedCornerShape(Bg.CardRadius))
            .askAbout(ask, onClick).padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(38.dp).shadow(12.dp, CircleShape, ambientColor = Bg.Accent.copy(alpha = 0.45f), spotColor = Bg.Accent.copy(alpha = 0.45f))
            .background(com.againstdefault.bounceguard.ui.components.AccentGradient, CircleShape))
        Column(Modifier.weight(1f)) {
            Text(tr("Today's tip"), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Bg.AccentDeep)
            Text(line, fontFamily = Poppins, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 21.sp, color = Bg.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        BgIcon("chev", Bg.Muted, 18.dp)
    }
}

@Composable
fun BillRow(u: UpNext, onClick: () -> Unit, monthOnTile: Boolean = false) {
    val icon = when { u.bill.kind.name == "EMI" -> "rupee"; u.bill.channel == Channel.AUTOPAY || u.bill.channel == Channel.NACH -> "refresh"; else -> "bills" }
    val tile = when (u.status) { Status.SHORT -> Bg.ShortBg; Status.WARN -> Bg.WarnBg; else -> Bg.TileSky }
    val tint = when (u.status) { Status.SHORT -> Bg.ShortInk; Status.WARN -> Bg.WarnInk; else -> Bg.Ink }
    Row(
        Modifier.fillMaxWidth().background(Bg.White, RoundedCornerShape(16.dp)).askAbout(tr("Is my {0} safe?", tr(u.bill.name)), onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(42.dp).background(tile, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) { BgIcon(icon, tint, 20.dp) }
        Column(Modifier.weight(1f)) {
            Text(tr(u.bill.name), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Bg.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val prev = u.bill.previousAmount
            Text(if (u.bill.priceUp && prev != null) "${Fmt.rs(prev)} → ${Fmt.rs(u.bill.amount)}" else Fmt.wdm(u.due), fontFamily = Poppins, fontSize = 14.sp,
                color = if (u.bill.priceUp && prev != null) Bg.WarnInk else Bg.Muted, maxLines = 1)
        }
        Text(Fmt.rs(u.bill.amount), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = if (u.status == Status.SHORT) Bg.ShortInk else Bg.Ink)
        Box(Modifier.size(10.dp).background(u.status.ink, CircleShape))
    }
}

@Composable
private fun EmptyHome(onTryDemo: () -> Unit) {
    BgCard(Modifier.rise(80)) {
        com.againstdefault.bounceguard.ui.components.Illustration(com.againstdefault.bounceguard.R.drawable.ill_empty_wallet, 160.dp)
        Spacer(Modifier.height(10.dp))
        Text(tr("No bank SMS read yet"), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, color = Bg.Ink)
        Spacer(Modifier.height(14.dp))
        PrimaryButton(tr("Try demo mode"), Modifier.fillMaxWidth(), onTryDemo)
    }
}
