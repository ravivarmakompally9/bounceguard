package com.againstdefault.bounceguard.ui

import com.againstdefault.bounceguard.ui.i18n.tr

import android.app.DatePickerDialog
import android.content.Intent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.shape.CircleShape
import com.againstdefault.bounceguard.ui.components.askAbout
import androidx.compose.ui.unit.sp
import com.againstdefault.bounceguard.alerts.BankApps
import com.againstdefault.bounceguard.data.BillAnswers
import com.againstdefault.bounceguard.engine.Alert
import com.againstdefault.bounceguard.engine.Bill
import com.againstdefault.bounceguard.engine.BillKind
import com.againstdefault.bounceguard.engine.Channel
import com.againstdefault.bounceguard.engine.Paise
import com.againstdefault.bounceguard.engine.Snapshot
import com.againstdefault.bounceguard.ui.components.BgCard
import com.againstdefault.bounceguard.ui.components.BgIcon
import com.againstdefault.bounceguard.ui.components.Chip
import com.againstdefault.bounceguard.ui.components.PrimaryButton
import com.againstdefault.bounceguard.ui.components.ScreenHeader
import com.againstdefault.bounceguard.ui.components.SecondaryButton
import com.againstdefault.bounceguard.ui.components.Status
import com.againstdefault.bounceguard.ui.components.pressable
import com.againstdefault.bounceguard.ui.components.rise
import com.againstdefault.bounceguard.ui.theme.Bg
import com.againstdefault.bounceguard.ui.theme.Playfair
import com.againstdefault.bounceguard.ui.theme.Poppins
import java.time.LocalDate

// ---------------------------------------------------------------- shared bill facts

/** One row per bill: this month's payment if it's already paid and not due again this month, else the next due date. */
data class BillLine(val bill: Bill, val date: LocalDate, val paid: Boolean)

fun billLines(s: Snapshot): List<BillLine> = s.bills.map { b ->
    val paidThisMonth = b.lastPaid?.let { it.year == s.today.year && it.month == s.today.month } == true
    if (paidThisMonth && b.nextDue.month != s.today.month) BillLine(b, b.lastPaid!!, true) else BillLine(b, b.nextDue, false)
}.sortedBy { it.date }

/** This month's bills by group, for the donut (paid ones included). */
fun monthGroups(s: Snapshot): List<Triple<String, Paise, Color>> {
    val inMonth = billLines(s).filter { it.date.month == s.today.month && it.date.year == s.today.year }
    fun sum(vararg k: BillKind) = inMonth.filter { it.bill.kind in k }.sumOf { it.bill.amount }
    val rentPaid = inMonth.any { it.bill.kind == BillKind.RENT && it.paid }
    return listOf(
        Triple(tr("Rent {0}{1}", Fmt.rsWhole(sum(BillKind.RENT)), if (rentPaid) tr(" · paid") else ""), sum(BillKind.RENT), Bg.Ink),
        Triple(tr("Card {0}", Fmt.rsWhole(sum(BillKind.CARD))), sum(BillKind.CARD), Bg.AccentDeep),
        Triple(tr("EMIs {0}", Fmt.rsWhole(sum(BillKind.EMI))), sum(BillKind.EMI), Bg.Muted),
        Triple("SIP ${Fmt.rsWhole(sum(BillKind.SIP))}", sum(BillKind.SIP), Bg.Accent),
        Triple(tr("Subscriptions {0}", Fmt.rsWhole(sum(BillKind.SUBSCRIPTION))), sum(BillKind.SUBSCRIPTION), Bg.Accent.copy(alpha = 0.5f)),
        Triple(tr("Insurance and charges {0}", Fmt.rsWhole(sum(BillKind.INSURANCE, BillKind.CHARGE, BillKind.OTHER))), sum(BillKind.INSURANCE, BillKind.CHARGE, BillKind.OTHER), Bg.Line),
    ).filter { it.second > 0 }
}

private fun channelWord(b: Bill) = when (b.channel) { Channel.AUTOPAY -> tr("UPI autopay"); Channel.NACH -> "NACH"; Channel.UPI -> "UPI"; else -> null }

fun lineView(s: Snapshot, l: BillLine, answers: BillAnswers): UpNext {
    val b = l.bill
    val acct = b.account?.bank
    val sf = s.forecast.shortfalls.firstOrNull { it.bill.merchantKey == b.merchantKey && it.due == l.date }
    val (st, chip) = when {
        l.paid -> Status.INFO to "paid"
        sf != null -> Status.SHORT to tr("short {0}", Fmt.rsWhole(sf.amount))
        b.priceUp -> Status.WARN to "${Fmt.rsWhole(b.previousAmount!!)} → ${Fmt.rsWhole(b.amount)}"
        b.kind == BillKind.SUBSCRIPTION && answers.stillUsingDue(b.merchantKey, s.today) -> Status.WARN to tr("still using?")
        b.kind == BillKind.CARD -> Status.INFO to "due"
        b.kind == BillKind.CHARGE -> Status.INFO to "charge"
        else -> Status.SAFE to "safe"
    }
    val sub = when (b.kind) {
        BillKind.RENT -> listOfNotNull(tr("{0} to landlord", channelWord(b) ?: "UPI"), acct)
        BillKind.EMI -> listOfNotNull(channelWord(b), com.againstdefault.bounceguard.engine.Merchants.displayName(b.merchantKey), acct)
        BillKind.SUBSCRIPTION -> listOfNotNull(channelWord(b), tr("{0} a year", Fmt.rsWhole(perYear(b))))
        BillKind.CARD -> listOfNotNull(tr("Statement"), b.minDue?.let { tr("minimum {0}", Fmt.rsWhole(it)) })
        BillKind.INSURANCE -> listOfNotNull(tr("Yearly premium"), acct)
        BillKind.CHARGE -> listOfNotNull(tr("{0} charge", tr(b.cadence.label).replaceFirstChar { it.uppercase() }), acct)
        else -> listOfNotNull(channelWord(b), acct)
    }.joinToString(" · ")
    return UpNext(b, l.date, st, chip, sub)
}

/** Items for "Needs a look" (the unknown-debit card stays on the main Bills screen). */
sealed interface LookItem {
    data class Zombie(val a: Alert.Zombie) : LookItem
    data class Card(val a: Alert.CardMinimum, val bill: Bill?) : LookItem
    data class Trial(val t: com.againstdefault.bounceguard.engine.Trial) : LookItem
    data class IsBill(val c: com.againstdefault.bounceguard.engine.Candidate) : LookItem
}

fun lookItems(s: Snapshot): List<LookItem> =
    s.alerts.filterIsInstance<Alert.Zombie>().map { LookItem.Zombie(it) } +
        s.alerts.filterIsInstance<Alert.CardMinimum>().map { a -> LookItem.Card(a, s.bills.firstOrNull { it.kind == BillKind.CARD && it.merchantKey.endsWith(a.card) }) } +
        s.alerts.filterIsInstance<Alert.TrialEnding>().map { LookItem.Trial(it.trial) } +
        s.billEngine.candidates.map { LookItem.IsBill(it) }

fun subscriptions(s: Snapshot) = s.bills.filter { it.kind == BillKind.SUBSCRIPTION }

// ---------------------------------------------------------------- shared look (icon tiles, stat tiles, "Why?")

/** A line icon on a soft pastel tile. */
@Composable
internal fun CxTile(icon: String, bg: Color, tint: Color = Bg.Ink, size: Dp = 44.dp) {
    com.againstdefault.bounceguard.ui.components.IconTile(icon, Modifier, tile = bg, ink = tint, size = size)
}

/** Icon and tile colour for a kind of bill. */
internal fun kindLook(k: BillKind): Pair<String, Color> = when (k) {
    BillKind.EMI -> "rupee" to Bg.Tint
    BillKind.RENT -> "rent" to Bg.Tint
    BillKind.CARD -> "card" to Bg.Tint
    BillKind.SUBSCRIPTION -> "play" to Bg.Tint
    BillKind.INSURANCE -> "shield" to Bg.Tint
    BillKind.SIP -> "chart" to Bg.Tint
    BillKind.CHARGE -> "receipt" to Bg.Tint
    BillKind.OTHER -> "bills" to Bg.Tint
}

/** A small stat tile: icon, a big number, a short label. */
@Composable
internal fun CxStat(icon: String, tile: Color, value: String, label: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    BgCard(modifier.then(if (onClick != null) Modifier.pressable(onClick) else Modifier), padding = 14.dp) {
        CxTile(icon, tile, size = 38.dp)
        Spacer(Modifier.height(10.dp))
        Text(value, fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Bg.Ink, maxLines = 1)
        Text(label, fontFamily = Poppins, fontSize = 16.sp, color = Bg.Muted, maxLines = 1)
    }
}

/** A small "Why?" (or other label) that opens the long text only when asked. */
@Composable
internal fun CxExpand(label: String, content: @Composable () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.pressable({ open = !open }).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            BgIcon("info", Bg.AccentDeep, 16.dp)
            Text(label, fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Bg.AccentDeep)
            BgIcon("down", Bg.AccentDeep, 16.dp, modifier = Modifier.rotate(if (open) 180f else 0f))
        }
        if (open) content()
    }
}

@Composable
internal fun CxNote(text: String, color: Color = Bg.Soft) =
    Text(text, Modifier.fillMaxWidth().background(Bg.Tint, RoundedCornerShape(14.dp)).padding(12.dp), fontFamily = Poppins, fontSize = 16.sp, lineHeight = 23.sp, color = color)

// ---------------------------------------------------------------- Bills (main)

@Composable
fun BillsScreen(s: Snapshot, answers: BillAnswers, onLook: () -> Unit, onUpcoming: () -> Unit, onSubs: () -> Unit,
               top: @Composable () -> Unit = {}, showDonut: Boolean = true) {
    @Suppress("UNUSED_VARIABLE") val v by answers.version.collectAsState()
    val ctx = LocalContext.current
    val groups = monthGroups(s)
    val total = groups.sumOf { it.second }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(tr("Bills"), Modifier.rise(), fontFamily = Playfair, fontWeight = FontWeight.Bold, fontSize = 32.sp, color = Bg.Ink)
        top()
        CheckTheseLink() // "Check these · N SMS", only when N > 0
        Row(Modifier.rise(30), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CxStat("calendar", Bg.Tint, Fmt.rsWhole(total), tr("This month"), Modifier.weight(1f), onUpcoming)
            CxStat("play", Bg.Tint, Fmt.rsWhole(subscriptions(s).sumOf { it.amount }), tr("Subscriptions"), Modifier.weight(1f), onSubs)
        }
        if (showDonut && total > 0) BgCard(Modifier.rise(40)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Donut(groups, total)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    groups.forEach { (label, _, c) ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.size(10.dp).background(c, RoundedCornerShape(3.dp)))
                            Text(label, fontFamily = Poppins, fontSize = 16.sp, color = Bg.Ink)
                        }
                    }
                }
            }
        }
        s.alerts.filterIsInstance<Alert.UnknownDebit>().firstOrNull { !answers.knows(it.raw) }?.let { u ->
            val disowned = answers.disowned(u.raw)
            val bank = s.ledger.cardSpends.firstOrNull { it.cardLast4 == u.card }?.bank
            BgCard(Modifier.rise(80), padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CxTile("alert", Bg.ShortBg, Bg.ShortInk)
                    Column(Modifier.weight(1f)) {
                        Text(tr("Who charged me {0}?", Fmt.rsWhole(u.amount)), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = Bg.Ink)
                        Text("“${u.raw}” · ${u.card?.let { "••$it · " } ?: ""}${Fmt.dm(u.on)}", fontFamily = Poppins, fontSize = 16.sp, color = Bg.Muted, maxLines = 1)
                    }
                }
                Spacer(Modifier.height(12.dp))
                if (!disowned) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton(tr("I know it"), Modifier.weight(1f)) { answers.markKnown(u.raw) }
                    PrimaryButton(tr("I don't"), Modifier.weight(1f)) { answers.markDisowned(u.raw) }
                } else PrimaryButton(tr("Open {0} app to block and report", bank ?: "bank"), Modifier.fillMaxWidth()) { BankApps.open(ctx, bank ?: "ICICI") }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.background(Bg.ShortBg, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BgIcon("clock", Bg.ShortInk, 16.dp)
                    Text(tr("by {0}", Fmt.wdm(u.reportBy)), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Bg.ShortInk)
                }
                Spacer(Modifier.height(6.dp))
                CxExpand(tr("Why?")) { CxNote(tr("Not yours? Report it to your bank by {0} (3 working days).", Fmt.wdm(u.reportBy)), Bg.ShortInk) }
            }
        }
        val look = lookItems(s)
        SectionRow("bell", Bg.Tint, tr("Needs a look"), look.size.toString(), Modifier.rise(120), onLook)
        SectionRow("calendar", Bg.Tint, tr("Upcoming bills"), s.bills.size.toString(), Modifier.rise(150), onUpcoming)
    }
}

@Composable
private fun SectionRow(icon: String, tile: Color, title: String, value: String, modifier: Modifier, onClick: () -> Unit) {
    Row(modifier.fillMaxWidth().background(Bg.White, RoundedCornerShape(Bg.CardRadius)).border(1.dp, Bg.CardBorder, RoundedCornerShape(Bg.CardRadius))
        .pressable(onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CxTile(icon, tile, size = 40.dp)
        Text(title, Modifier.weight(1f), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Bg.Ink)
        Text(value, fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Bg.Ink)
        BgIcon("chev", Bg.Muted, 18.dp)
    }
}

@Composable
private fun Donut(groups: List<Triple<String, Paise, Color>>, total: Paise) {
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(total) { sweep.snapTo(0f); sweep.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    Box(Modifier.size(120.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(120.dp)) {
            val w = 18.dp.toPx(); val r = Size(size.width - w, size.height - w); val o = Offset(w / 2, w / 2)
            var start = -90f
            groups.forEach { (_, amt, c) ->
                val a = 360f * amt / total.coerceAtLeast(1) * sweep.value
                drawArc(c, start + 1f, (a - 2f).coerceAtLeast(0.5f), false, o, r, style = Stroke(w, cap = StrokeCap.Butt))
                start += a
            }
        }
        Text(Fmt.rsWhole(total), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 19.sp, color = Bg.Ink)
    }
}

// ---------------------------------------------------------------- Needs a look

@Composable
fun NeedsLookScreen(s: Snapshot, answers: BillAnswers, onBack: () -> Unit) {
    @Suppress("UNUSED_VARIABLE") val v by answers.version.collectAsState()
    val ctx = LocalContext.current
    val items = lookItems(s)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader(tr("Bills · {0} more items", items.size), tr("Needs a look"), onBack)
        if (items.isEmpty()) BgCard { Text(tr("Nothing needs a look right now."), fontFamily = Poppins, fontSize = 17.sp, color = Bg.Ink) }
        items.forEachIndexed { i, item ->
            when (item) {
                is LookItem.Zombie -> LookCard("alert", Bg.ShortBg, Bg.ShortInk, tr("Zombie mandate"), Fmt.rsWhole(item.a.amount),
                    "${item.a.lender} · ${Fmt.dm(item.a.on)}", i,
                    why = tr("{0} loan closed on {1}, but {2} was debited on {3}.", item.a.lender, Fmt.dm(item.a.closedOn), Fmt.rsWhole(item.a.amount), Fmt.dm(item.a.on))) {
                    PrimaryButton(tr("Share"), Modifier.fillMaxWidth()) {
                        val text = tr("Dear {0}, my loan was closed on {1}, but {2} was debited from my {3} on {4}. Please cancel the mandate and refund this amount.", item.a.lender, Fmt.dm(item.a.closedOn), Fmt.rsWhole(item.a.amount), item.a.account.label, Fmt.dm(item.a.on))
                        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
                    }
                }
                is LookItem.Card -> {
                    val b = item.bill
                    LookCard("card", Bg.Tint, Bg.Ink, tr("Card ••{0}{1}", item.a.card, b?.let { tr(" · due {0}", Fmt.wdm(it.nextDue)) } ?: ""),
                        "${Fmt.rsWhole(item.a.paid)} / ${Fmt.rsWhole(item.a.of)}", null, i,
                        why = tr(when { item.a.onlyMinimum -> "{0}Last month you paid only the minimum: {1} of {2}."
                            item.a.paid < (item.a.minDue ?: 0L) -> "{0}Last month you paid {1} of {2}: less than the minimum. Late fee and interest apply."
                            else -> "{0}Last month you paid {1} of {2}: more than the minimum, less than the full bill." }, b?.let { tr("Total {0} · minimum {1}. ", Fmt.rsWhole(it.amount), Fmt.rsWhole(it.minDue ?: 0)) } ?: "", Fmt.rsWhole(item.a.paid), Fmt.rsWhole(item.a.of)) +
                            "\n" + tr("Interest of about 3–4% a month runs on the unpaid part.")) {
                        Row(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(Bg.Tint)) {
                            Box(Modifier.fillMaxHeight().weight((item.a.paid.toFloat() / item.a.of).coerceIn(0.02f, 1f)).background(Bg.Muted))
                            Box(Modifier.fillMaxHeight().weight((1f - item.a.paid.toFloat() / item.a.of).coerceAtLeast(0.01f)))
                        }
                    }
                }
                is LookItem.Trial -> {
                    val end = answers.trialEnd(item.t.merchantKey) ?: item.t.turnsPaidOn
                    LookCard("clock", Bg.WarnBg, Bg.WarnInk, tr("Possible free trial"), Fmt.rs(item.t.trialDebit), "${item.t.merchantKey} · ${Fmt.wdm(end)}", i,
                        why = tr("{0} from “{1}” on {2}. Turns paid around {3}", Fmt.rs(item.t.trialDebit), item.t.merchantKey, Fmt.dm(item.t.startedOn), Fmt.wdm(end)) +
                            (item.t.paidAmount?.let { tr(" (up to {0})", Fmt.rsWhole(it)) } ?: "") + tr("? We remind you 2 days before.")) {
                        SecondaryButton(tr("Set the trial end date"), Modifier.fillMaxWidth()) {
                            DatePickerDialog(ctx, { _, y, m, d -> answers.setTrialEnd(item.t.merchantKey, LocalDate.of(y, m + 1, d)) },
                                end.year, end.monthValue - 1, end.dayOfMonth).show()
                        }
                    }
                }
                is LookItem.IsBill -> LookCard("receipt", Bg.Tint, Bg.Ink, tr("Is this a bill?"), Fmt.rsWhole(item.c.amount),
                    "“${item.c.merchantKey}” · ${item.c.dates.joinToString(tr(" and ")) { Fmt.dm(it) }}", i) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PrimaryButton(tr("Yes, {0}", tr(item.c.cadence.label)), Modifier.weight(1f)) { answers.confirm(item.c.merchantKey) }
                        SecondaryButton(tr("No"), Modifier.weight(1f)) { answers.reject(item.c.merchantKey) }
                    }
                }
            }
        }
    }
}

/** One alert: icon, short title, the number, at most one short line, the action; the long text sits behind "Why?". */
@Composable
private fun LookCard(icon: String, tileBg: Color, tint: Color, title: String, number: String, sub: String?, index: Int,
                     why: String? = null, extra: (@Composable () -> Unit)? = null) {
    BgCard(Modifier.rise(40 + index * 50), padding = 14.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CxTile(icon, tileBg, tint)
                Column(Modifier.weight(1f)) {
                    Text(title, fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Bg.Ink, maxLines = 1)
                    if (sub != null) Text(sub, fontFamily = Poppins, fontSize = 16.sp, color = Bg.Muted, maxLines = 1)
                }
                Text(number, fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Bg.Ink)
            }
            extra?.invoke()
            if (why != null) CxExpand(tr("Why?")) { CxNote(why) }
        }
    }
}

// ---------------------------------------------------------------- Upcoming bills

@Composable
fun UpcomingBillsScreen(s: Snapshot, answers: BillAnswers, onBack: () -> Unit, onFix: () -> Unit) {
    @Suppress("UNUSED_VARIABLE") val v by answers.version.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf(tr("All"), tr("EMIs"), tr("Subs"), tr("Cards"))
    val lines = billLines(s).filter { l -> when (tab) { 1 -> l.bill.kind == BillKind.EMI; 2 -> l.bill.kind == BillKind.SUBSCRIPTION; 3 -> l.bill.kind == BillKind.CARD; else -> true } }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ScreenHeader(tr("Bills"), tr("Upcoming bills"), onBack)
        Row(Modifier.fillMaxWidth().background(Bg.Dark, RoundedCornerShape(20.dp)).padding(4.dp)) {
            tabs.forEachIndexed { i, t ->
                val on = i == tab
                Box(Modifier.weight(1f).height(40.dp).background(if (on) Bg.White else Color.Transparent, RoundedCornerShape(16.dp)).pressable({ tab = i }),
                    contentAlignment = Alignment.Center) { Text(t, fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = if (on) Bg.Ink else Bg.White) }
            }
        }
        if (lines.isEmpty()) BgCard { Text(tr("Nothing here."), fontFamily = Poppins, fontSize = 17.sp, color = Bg.Ink) }
        lines.forEachIndexed { i, l ->
            val u = lineView(s, l, answers)
            Box(Modifier.rise(i * 40)) { KindBillRow(u) { if (u.status == Status.SHORT) onFix() } }
        }
    }
}

/** Bill row: icon tile by kind · name and date · amount and status chip. Long-press asks about it. */
@Composable
internal fun KindBillRow(u: UpNext, onClick: () -> Unit) {
    val (icon, tile) = kindLook(u.bill.kind)
    Row(
        Modifier.fillMaxWidth().background(Bg.White, RoundedCornerShape(18.dp)).border(1.dp, Bg.CardBorder, RoundedCornerShape(18.dp))
            .askAbout(tr("Is my {0} safe?", tr(u.bill.name)), onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CxTile(icon, tile, size = 42.dp)
        Column(Modifier.weight(1f)) {
            Text(tr(u.bill.name), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Bg.Ink, maxLines = 1)
            Text(Fmt.wdm(u.due), fontFamily = Poppins, fontSize = 16.sp, color = Bg.Muted, maxLines = 1)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(Fmt.rsWhole(u.bill.amount), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Bg.Ink)
            Chip(u.chip, u.status)
        }
    }
}

// ---------------------------------------------------------------- Subscriptions

@Composable
fun SubscriptionsScreen(s: Snapshot, answers: BillAnswers, onBack: () -> Unit) {
    @Suppress("UNUSED_VARIABLE") val v by answers.version.collectAsState()
    val subs = subscriptions(s)
    val monthly = subs.sumOf { it.amount }
    val ask = subs.firstOrNull { !it.priceUp && answers.stillUsingDue(it.merchantKey, s.today) }
    var showCancel by remember(ask?.merchantKey) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader(tr("Bills"), tr("Subscriptions"), onBack)
        Row(Modifier.rise(30), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CxStat("calendar", Bg.Tint, Fmt.rsWhole(monthly), tr(" a month").trim(), Modifier.weight(1f))
            CxStat("rupee", Bg.Tint, Fmt.rsWhole(subs.sumOf { perYear(it) }), tr("{0} a year", "").trim(), Modifier.weight(1f))
        }
        subs.forEachIndexed { i, b ->
            BgCard(Modifier.rise(60 + i * 30), padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CxTile("play", if (i % 2 == 0) Bg.Tint else Bg.Tint, size = 42.dp)
                    Column(Modifier.weight(1f)) {
                        Text(tr(b.name), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Bg.Ink, maxLines = 1)
                        Text(Fmt.dm(b.nextDue), fontFamily = Poppins, fontSize = 16.sp, color = Bg.Muted)
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(Fmt.rsWhole(b.amount), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Bg.Ink)
                        when {
                            b.priceUp -> Chip("${Fmt.rsWhole(b.previousAmount!!)} → ${Fmt.rsWhole(b.amount)}", Status.WARN)
                            answers.stillUsingDue(b.merchantKey, s.today) -> Chip(tr("Still using?"), Status.WARN)
                        }
                    }
                }
                if (b.priceUp) {
                    val up = b.amount - b.previousAmount!!
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth().background(Bg.WarnBg, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BgIcon("trend_up", Bg.WarnInk, 18.dp)
                        Text(tr("{0} a year", "+" + Fmt.rsWhole(up * 12)), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Bg.WarnInk)
                    }
                }
            }
        }
        ask?.let { b ->
            BgCard(Modifier.rise(100), padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CxTile("help", Bg.Tint)
                    Text(tr("Still using {0}?", tr(b.name)), Modifier.weight(1f), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = Bg.Ink)
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton(tr("Yes"), Modifier.weight(1f)) { answers.answeredStillUsing(b.merchantKey, s.today) }
                    PrimaryButton(tr("No, how to cancel?"), Modifier.weight(1.4f)) { showCancel = true }
                }
                if (showCancel) {
                    Spacer(Modifier.height(12.dp))
                    val steps = when (b.channel) {
                        Channel.AUTOPAY, Channel.UPI -> listOf(tr("Open the UPI app you set it up in."), tr("Go to Autopay (or Mandates)."), tr("Pick {0}, tap Cancel, enter your UPI PIN.", tr(b.name)))
                        Channel.NACH -> listOf(tr("Call your bank or the company that set up the NACH."), tr("Ask them to cancel the mandate for {0}.", tr(b.name)), tr("Keep the reference number they give you."))
                        else -> listOf(tr("Open {0}'s app or website.", tr(b.name)), tr("Go to your account or subscription page."), tr("Cancel the plan."))
                    }
                    Column(Modifier.fillMaxWidth().background(Bg.Tint, RoundedCornerShape(14.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        steps.forEachIndexed { i, t -> StepLine(i + 1, t) }
                    }
                    Spacer(Modifier.height(10.dp))
                    SecondaryButton(tr("Done, I cancelled it"), Modifier.fillMaxWidth()) { answers.answeredStillUsing(b.merchantKey, s.today) }
                }
            }
        }
    }
}

/** A numbered step: a small round number and one short line. */
@Composable
internal fun StepLine(n: Int, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(26.dp).background(Bg.Ink, CircleShape), contentAlignment = Alignment.Center) {
            Text("$n", fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = androidx.compose.ui.graphics.Color.White)
        }
        Text(text, Modifier.weight(1f), fontFamily = Poppins, fontSize = 16.sp, lineHeight = 22.sp, color = Bg.Ink)
    }
}

/** Yearly cost from the detected cycle (spec 5.1): weekly ×52, monthly ×12, quarterly ×4, yearly ×1. */
private fun perYear(b: Bill): Long = b.amount * when (b.cadence) {
    com.againstdefault.bounceguard.engine.Cadence.WEEKLY -> 52
    com.againstdefault.bounceguard.engine.Cadence.MONTHLY -> 12
    com.againstdefault.bounceguard.engine.Cadence.QUARTERLY -> 4
    com.againstdefault.bounceguard.engine.Cadence.YEARLY -> 1
}
