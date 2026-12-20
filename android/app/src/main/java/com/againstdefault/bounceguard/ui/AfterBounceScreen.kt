package com.againstdefault.bounceguard.ui

import com.againstdefault.bounceguard.R
import com.againstdefault.bounceguard.ui.components.Illustration
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.againstdefault.bounceguard.data.BillAnswers
import com.againstdefault.bounceguard.engine.AfterBounce
import com.againstdefault.bounceguard.engine.Alert
import com.againstdefault.bounceguard.engine.BillKind
import com.againstdefault.bounceguard.engine.BounceReason
import com.againstdefault.bounceguard.engine.Merchants
import com.againstdefault.bounceguard.engine.Snapshot
import com.againstdefault.bounceguard.ui.components.BgCard
import com.againstdefault.bounceguard.ui.components.Chip
import com.againstdefault.bounceguard.ui.components.HeroCard
import com.againstdefault.bounceguard.ui.components.PrimaryButton
import com.againstdefault.bounceguard.ui.components.ScreenHeader
import com.againstdefault.bounceguard.ui.components.SecondaryButton
import com.againstdefault.bounceguard.ui.components.Status
import com.againstdefault.bounceguard.ui.components.rise
import com.againstdefault.bounceguard.ui.i18n.I18n
import com.againstdefault.bounceguard.ui.i18n.tr
import com.againstdefault.bounceguard.ui.theme.Bg
import com.againstdefault.bounceguard.ui.theme.Playfair
import com.againstdefault.bounceguard.ui.theme.Poppins
import java.time.LocalDate

/** After a bounce (spec 5.4): bounce bill, retry watch, credit-report countdown, fee-reversal text; fix the cause (5.5). */
@Composable
fun AfterBounceScreen(s: Snapshot, answers: BillAnswers, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val bounced = s.alerts.filterIsInstance<Alert.Bounced>().lastOrNull()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader(tr("AFTER A BOUNCE"), tr("What to do now"), onBack)
        if (bounced == null) {
            HeroCard(Modifier.rise(40)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        CxTile("shield", Bg.White, Bg.SafeInk, 52.dp)
                        Spacer(Modifier.height(10.dp))
                        Chip("All clear", Status.SAFE)
                        Spacer(Modifier.height(6.dp))
                        Title(tr("No bounce in the last 90 days"))
                    }
                    Illustration(R.drawable.img_bounce, 120.dp, Modifier.width(120.dp))
                }
            }
            ReportCountdown(s.today, null)
            return@Column
        }

        val b = bounced.bounce
        val bill = AfterBounce.billFor(b, s.bills)
        val name = bill?.name?.let { tr(it) } ?: Merchants.displayName(Merchants.key(b.counterparty))
        val (total, estimated) = AfterBounce.totalCost(bounced.bankCharge, bounced.lenderCharge)
        val technical = b.reason == BounceReason.TECHNICAL

        // 1. what it cost
        HeroCard(Modifier.rise(40)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CxTile(bill?.let { kindLook(it.kind).first } ?: "rupee", Bg.White, Bg.ShortInk)
                Column(Modifier.weight(1f)) {
                    Text(name, fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = Bg.Ink, maxLines = 1)
                    Text("${Fmt.rs(b.amount)} · ${b.account.label} · ${Fmt.dm(bounced.on)}", fontFamily = Poppins, fontSize = 16.sp, color = Bg.Soft, maxLines = 1)
                }
                Chip(if (technical) "Technical problem" else "Not enough money", if (technical) Status.WARN else Status.SHORT)
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(Fmt.rs(total), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 44.sp, letterSpacing = (-1).sp, color = Bg.ShortInk)
                    Body(if (estimated) tr("Total cost of this bounce (estimate)") else tr("Total cost of this bounce"))
                }
                Illustration(R.drawable.img_bounce, 88.dp, Modifier.width(88.dp))
            }
            Spacer(Modifier.height(8.dp))
            CostLine(tr("Bank return fee"), bounced.bankCharge)
            CostLine(tr("Lender bounce charge"), bounced.lenderCharge)
        }

        // 2. retry watch
        RetryWatch(s, answers, bounced, bill?.amount ?: b.amount)

        // 3. credit-report countdown
        ReportCountdown(s.today, AfterBounce.retryPaid(b, s.ledger))

        // 4. the bank fee: ask for it back when it was the bank's technical problem
        BgCard(Modifier.rise(160), padding = 14.dp) {
            CardHead("receipt", Bg.Tint, tr("BANK FEE"), bounced.bankCharge?.let { Fmt.rs(it) })
            Spacer(Modifier.height(10.dp))
            if (technical) {
                val text = feeReversalText(s, bounced, name)
                PrimaryButton(tr("Share the text"), Modifier.fillMaxWidth()) { share(ctx, text) }
                Spacer(Modifier.height(6.dp))
                CxExpand(tr("See the text")) {
                    Body(tr("This bounce was the bank's technical problem, not yours. Ask the bank to give back the fee."), Bg.Ink)
                    Quote(text)
                }
            } else {
                CxExpand(tr("Why?")) { Body(tr("The reason was not enough money, so banks usually keep this fee. Paying before the retry stops a second fee.")) }
            }
        }

        // 5. fix the cause
        FixTheCause(s, bill, name, ctx)
    }
}

/** Icon tile + small label + (optional) number on the right. */
@Composable
private fun CardHead(icon: String, tile: Color, label: String, value: String? = null, trailing: (@Composable () -> Unit)? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CxTile(icon, tile, size = 40.dp)
        Label(label, Modifier.weight(1f))
        value?.let { Text(it, fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Bg.Ink) }
        trailing?.invoke()
    }
}

@Composable
private fun RetryWatch(s: Snapshot, answers: BillAnswers, bounced: Alert.Bounced, amount: Long) {
    val b = bounced.bounce
    // stored in the Bills answers file (bg_bills), so "delete all" clears it too
    val ctx = LocalContext.current
    val store = remember { ctx.getSharedPreferences("bg_bills", Context.MODE_PRIVATE) }
    val key = "retry:${b.smsId}"
    var retry by remember { mutableStateOf(store.getLong(key, -1L).takeIf { it >= 0 }?.let(LocalDate::ofEpochDay) ?: AfterBounce.defaultRetry(bounced.on)) }
    fun setRetry(d: LocalDate) { retry = d; store.edit().putLong(key, d.toEpochDay()).apply() }
    val paidOn = AfterBounce.retryPaid(b, s.ledger)
    val balance = s.ledger.latestBalance[b.account]?.amount
    val need = AfterBounce.neededForRetry(amount, balance)
    val days = AfterBounce.daysUntil(s.today, retry)
    BgCard(Modifier.rise(100), padding = 14.dp) {
        CardHead("refresh", Bg.Tint, tr("RETRY WATCH")) {
            when {
                paidOn != null -> Chip("Paid", Status.SAFE)
                days < 0 -> Chip("Date passed", Status.WARN)
                else -> Chip(tr("{0} days left", days), if (need > 0) Status.SHORT else Status.SAFE)
            }
        }
        Spacer(Modifier.height(12.dp))
        if (paidOn != null) {
            Body(tr("The lender tried again on {0} and it went through.", Fmt.wdm(paidOn)), Bg.SafeInk, bold = true)
            Spacer(Modifier.height(8.dp))
        }
        if (paidOn == null) {
            Body(tr("Likely within 10 days · your guess: {0}", Fmt.wdm(retry)))
            Spacer(Modifier.height(8.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton("−", Modifier.width(56.dp)) { setRetry(retry.minusDays(1)) }
            Text(Fmt.wdm(retry), Modifier.weight(1f), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Bg.Ink,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            SecondaryButton("+", Modifier.width(56.dp)) { setRetry(retry.plusDays(1)) }
        }
        if (paidOn == null) {
            Spacer(Modifier.height(10.dp))
            if (need > 0) {
                Body(tr("Keep {0} in {1} by then.", Fmt.rs(amount), b.account.label), Bg.Ink, bold = true)
                Body(tr("It has {0} now, so add {1}.", Fmt.rs(balance ?: 0), Fmt.rs(need)), Bg.ShortInk, bold = true)
            }
            else Body(tr("{0} already has {1}, enough for the {2} retry.", b.account.label, Fmt.rs(balance ?: 0), Fmt.rs(amount)), Bg.SafeInk, bold = true)
        }
    }
}

@Composable
private fun ReportCountdown(today: LocalDate, paidOn: LocalDate?) {
    val report = AfterBounce.nextReportDate(today)
    val days = AfterBounce.daysUntil(today, report)
    BgCard(Modifier.rise(130), padding = 14.dp) {
        Label(tr("CREDIT REPORT"))
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            CxTile("calendar", if (paidOn != null) Bg.Tint else Bg.Tint, size = 56.dp)
            Column(Modifier.weight(1f)) {
                Text(tr("{0} days left", days), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 30.sp, color = Bg.Ink)
                Text(Fmt.wdm(report), fontFamily = Poppins, fontSize = 16.sp, color = Bg.Muted)
            }
        }
        if (paidOn != null) { Spacer(Modifier.height(8.dp)); Body(tr("Already paid on {0}, so it should not show as unpaid.", Fmt.wdm(paidOn)), Bg.SafeInk, bold = true) }
        Spacer(Modifier.height(6.dp))
        CxExpand(tr("Why?")) {
            Body(tr("Lenders send unpaid EMIs to the credit bureaus on the 9th, 16th, 23rd and the last day of the month. Next: {0}.", Fmt.wdm(report)), Bg.Ink)
        }
    }
}

@Composable
private fun FixTheCause(s: Snapshot, bill: com.againstdefault.bounceguard.engine.Bill?, name: String, ctx: Context) {
    val drift = s.alerts.filterIsInstance<Alert.Drift>().let { d -> d.firstOrNull { it.bill.merchantKey == bill?.merchantKey } ?: d.firstOrNull() }
    val salary = s.salary
    val timing = AfterBounce.timingMismatch(salary, bill)
    BgCard(Modifier.rise(190), padding = 14.dp) {
        CardHead("bolt", Bg.Tint, tr("FIX THE CAUSE"))
        Spacer(Modifier.height(10.dp))
        if (drift == null && !timing) {
            Body(tr("Your salary and EMI dates look fine. This bounce looks like a one-off."))
            return@BgCard
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (drift != null) Chip("Account drift", Status.WARN)
            if (timing && salary != null && bill != null) Chip("Timing mismatch", Status.WARN)
        }
        val emi = bill?.takeIf { it.kind == BillKind.EMI } ?: drift?.bill
        if (emi != null) {
            val letter = lenderLetter(s, emi, timing, drift)
            Spacer(Modifier.height(12.dp))
            PrimaryButton(tr("Share the letter"), Modifier.fillMaxWidth()) { share(ctx, letter) }
            Spacer(Modifier.height(6.dp))
            CxExpand(tr("A ready letter to the lender:").trimEnd(':', '：')) { Quote(letter) }
        }
        Spacer(Modifier.height(4.dp))
        CxExpand(tr("Why?")) {
            if (drift != null) Body(tr("Your salary now comes to {0}, but {1} still debits {2}.", drift.salaryAccount.label, tr(drift.bill.name), drift.bill.account?.label ?: "?"), Bg.Ink)
            if (timing && salary != null && bill != null)
                Body(tr("Your salary usually comes on day {0}, but this EMI is due on day {1}. The EMI is taken before the money arrives.", salary.usualDay, bill.nextDue.dayOfMonth), Bg.Ink)
        }
    }
}

private fun feeReversalText(s: Snapshot, a: Alert.Bounced, billName: String): String {
    val b = a.bounce
    val fee = a.bankCharge?.let { Fmt.rs(it) }
    val name = s.profile.name.takeIf { it.isNotBlank() }
    return when (I18n.lang) {
        "te" -> "${b.account.bank} టీమ్ గారికి,\n\n" +
            "నా ఖాతా ${b.account.label} నుండి $billName కోసం ${Fmt.rs(b.amount)} ఆటో-డెబిట్ ${Fmt.dm(a.on)} న రిటర్న్ అయింది. " +
            "ఇది డబ్బు లేక కాదు, టెక్నికల్ సమస్య వల్ల జరిగింది. నా ఖాతా నుండి తీసుకున్న రిటర్న్ ఛార్జీ${fee?.let { " $it" } ?: ""}ని దయచేసి తిరిగి ఇవ్వండి.\n\n" +
            "ధన్యవాదాలు,\n${name ?: "ఖాతాదారు"}"
        "hi" -> "प्रिय ${b.account.bank} टीम,\n\n" +
            "मेरे खाते ${b.account.label} से $billName के लिए ${Fmt.rs(b.amount)} का ऑटो-डेबिट ${Fmt.dm(a.on)} को रिटर्न हो गया। " +
            "यह पैसे की कमी से नहीं, तकनीकी समस्या से हुआ। कृपया मेरे खाते से काटा गया रिटर्न चार्ज${fee?.let { " $it" } ?: ""} वापस करें।\n\n" +
            "धन्यवाद,\n${name ?: "खाताधारक"}"
        else -> "Dear ${b.account.bank} team,\n\n" +
            "The ${Fmt.rs(b.amount)} auto-debit for $billName from my account ${b.account.label} was returned on ${Fmt.dm(a.on)} " +
            "because of a technical problem, not for lack of funds. Please reverse the return charge ${fee?.let { "of $it " } ?: ""}debited from my account.\n\n" +
            "Thank you,\n${name ?: "Account holder"}"
    }
}

private fun lenderLetter(s: Snapshot, emi: com.againstdefault.bounceguard.engine.Bill, timing: Boolean, drift: Alert.Drift?): String {
    val lender = Merchants.displayName(emi.merchantKey)
    val sal = s.salary
    val newDay = sal?.let { AfterBounce.suggestedEmiDay(it) }
    val who = s.profile.name.ifBlank { "________" }
    val acc = emi.account?.label ?: "________"
    val emiDay = emi.nextDue.dayOfMonth
    return when (I18n.lang) {
        "te" -> buildString {
            append("$lender గారికి,\n\nవిషయం: నా EMI తేదీ మార్పు కోసం విన్నపం\n\n")
            append("లోన్: ${tr(emi.name)}, EMI ${Fmt.rs(emi.amount)}, ఖాతా $acc.\nలోన్ నంబర్: ________\n\n")
            if (timing && sal != null && newDay != null) append("నా జీతం ప్రతి నెల ${sal.usualDay}వ తేదీన వస్తుంది, ఇది EMI తేదీ (${emiDay}వ తేదీ) తర్వాత. EMI ఎప్పుడూ సమయానికి కట్టేలా, దయచేసి నా EMI తేదీని ప్రతి నెల ${newDay}వ తేదీకి మార్చండి.\n\n")
            if (drift != null) append("నా జీతం ఇప్పుడు ${drift.salaryAccount.label} ఖాతాలో వస్తుంది. దయచేసి EMI ను ఈ ఖాతా నుండి తీసుకునేలా మార్చండి, దానికి కావలసిన మాండేట్ ఫారం పంపండి.\n\n")
            append("ధన్యవాదాలు,\n$who")
        }
        "hi" -> buildString {
            append("सेवा में, $lender\n\nविषय: मेरी EMI की तारीख बदलने का अनुरोध\n\n")
            append("लोन: ${tr(emi.name)}, EMI ${Fmt.rs(emi.amount)}, खाता $acc.\nलोन नंबर: ________\n\n")
            if (timing && sal != null && newDay != null) append("मेरी सैलरी हर महीने की ${sal.usualDay} तारीख को आती है, जो EMI की तारीख (${emiDay} तारीख) के बाद है। कृपया मेरी EMI की तारीख हर महीने की $newDay तारीख कर दें, ताकि EMI हमेशा समय पर कटे।\n\n")
            if (drift != null) append("मेरी सैलरी अब ${drift.salaryAccount.label} खाते में आती है। कृपया EMI इसी खाते से काटें और इसके लिए मैंडेट फ़ॉर्म भेजें।\n\n")
            append("धन्यवाद,\n$who")
        }
        else -> buildString {
            append("To $lender,\n\nSubject: Request to change my EMI date\n\n")
            append("Loan: ${emi.name}, EMI ${Fmt.rs(emi.amount)}, paid from $acc.\nLoan number: ________\n\n")
            if (timing && sal != null && newDay != null) append("My salary comes on day ${sal.usualDay} of each month, after the EMI date (day $emiDay). Please move my EMI date to day $newDay of each month, so the EMI is always paid on time.\n\n")
            if (drift != null) append("My salary now comes to ${drift.salaryAccount.label}. Please take the EMI from this account and send me the mandate form for it.\n\n")
            append("Thank you,\n$who")
        }
    }
}

/** Android share sheet with plain text. The user picks the app and presses send; we never send anything. */
private fun share(ctx: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    ctx.startActivity(Intent.createChooser(send, tr("Share")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Composable
private fun CostLine(label: String, seen: Long?) {
    Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontFamily = Poppins, fontSize = 16.sp, color = Bg.Soft)
        Text(if (seen != null) Fmt.rs(seen) else tr("about {0} (estimate)", Fmt.rs(AfterBounce.ESTIMATED_CHARGE)),
            fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = if (seen != null) Bg.Ink else Bg.Muted)
    }
}

@Composable
private fun Title(text: String) =
    Text(text, fontFamily = Playfair, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 32.sp, color = Bg.Ink)

@Composable
private fun Label(text: String, modifier: Modifier = Modifier) =
    Text(if (text == text.uppercase()) text.lowercase().replaceFirstChar { it.uppercase() } else text, modifier, fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Bg.Ink)

@Composable
private fun Body(text: String, color: Color = Bg.Soft, bold: Boolean = false) =
    Text(text, fontFamily = Poppins, fontSize = 16.sp, lineHeight = 24.sp, color = color, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal)

@Composable
private fun Quote(text: String) =
    Text(text, Modifier.fillMaxWidth().background(Bg.Tint, RoundedCornerShape(14.dp)).padding(12.dp), fontFamily = Poppins, fontSize = 16.sp, lineHeight = 24.sp, color = Bg.Ink)
