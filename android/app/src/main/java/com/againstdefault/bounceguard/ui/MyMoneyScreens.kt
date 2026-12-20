package com.againstdefault.bounceguard.ui

import com.againstdefault.bounceguard.ui.i18n.tr

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.againstdefault.bounceguard.data.BillAnswers
import com.againstdefault.bounceguard.engine.AccountRef
import com.againstdefault.bounceguard.engine.Analytics
import com.againstdefault.bounceguard.engine.Bill
import com.againstdefault.bounceguard.engine.BillKind
import com.againstdefault.bounceguard.engine.BillSentence
import com.againstdefault.bounceguard.engine.Cadence
import com.againstdefault.bounceguard.engine.SavingStyle
import com.againstdefault.bounceguard.engine.Snapshot
import com.againstdefault.bounceguard.engine.StatedSalary
import com.againstdefault.bounceguard.engine.UserBill
import com.againstdefault.bounceguard.engine.UserMoney
import com.againstdefault.bounceguard.engine.rupees
import com.againstdefault.bounceguard.ui.components.BgCard
import com.againstdefault.bounceguard.ui.components.BgIcon
import com.againstdefault.bounceguard.ui.components.HeroCard
import com.againstdefault.bounceguard.ui.components.PrimaryButton
import com.againstdefault.bounceguard.ui.components.ScreenHeader
import com.againstdefault.bounceguard.ui.components.pressable
import com.againstdefault.bounceguard.ui.components.rise
import com.againstdefault.bounceguard.ui.theme.Bg
import com.againstdefault.bounceguard.ui.theme.Playfair
import com.againstdefault.bounceguard.ui.theme.Poppins
import com.againstdefault.bounceguard.voice.Listener
import kotlinx.coroutines.launch

// ================================================================ shared bits

@Composable
private fun T(text: String, size: TextUnit, color: Color = Bg.Ink, weight: FontWeight = FontWeight.Normal, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) =
    Text(text, modifier, fontFamily = Poppins, fontWeight = weight, fontSize = size, color = color, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
        lineHeight = (size.value * 1.3f).sp)

@Composable
private fun SectionTitle(text: String, sub: String? = null) {
    Column(Modifier.padding(top = 6.dp)) {
        Text(text, fontFamily = Playfair, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Bg.Ink)
        if (sub != null) T(sub, 16.sp, Bg.Soft)
    }
}

private fun ordinal(n: Int) = if (com.againstdefault.bounceguard.ui.i18n.I18n.lang == "te") "${n}వ" else if (com.againstdefault.bounceguard.ui.i18n.I18n.lang == "hi") "$n" else "$n" + when { n in 11..13 -> "th"; n % 10 == 1 -> "st"; n % 10 == 2 -> "nd"; n % 10 == 3 -> "rd"; else -> "th" }

private fun kindTitle(k: BillKind) = when (k) {
    BillKind.EMI -> tr("EMIs & loans"); BillKind.RENT -> tr("Rent & home"); BillKind.CARD -> tr("Credit cards"); BillKind.SUBSCRIPTION -> tr("Subscriptions")
    BillKind.INSURANCE -> tr("Insurance"); BillKind.SIP -> tr("Investing"); BillKind.CHARGE -> tr("Bank charges"); BillKind.OTHER -> tr("Other bills")
}
private fun kindWord(k: BillKind) = when (k) {
    BillKind.EMI -> "EMI"; BillKind.RENT -> tr("Rent"); BillKind.CARD -> tr("Card"); BillKind.SUBSCRIPTION -> tr("Subscription")
    BillKind.INSURANCE -> tr("Insurance"); BillKind.SIP -> "SIP"; BillKind.CHARGE -> tr("Charge"); BillKind.OTHER -> tr("Other")
}
private fun kindIcon(k: BillKind) = kindLook(k).first
private val KIND_ORDER = listOf(BillKind.EMI, BillKind.RENT, BillKind.CARD, BillKind.SUBSCRIPTION, BillKind.INSURANCE, BillKind.SIP, BillKind.OTHER, BillKind.CHARGE)

private fun whenLine(b: Bill) = when (b.cadence) {
    Cadence.MONTHLY -> tr("Every month · {0}", ordinal(b.nextDue.dayOfMonth))
    Cadence.YEARLY -> tr("Every year · {0}", Fmt.dm(b.nextDue))
    Cadence.QUARTERLY -> tr("Every 3 months · {0}", Fmt.dm(b.nextDue))
    Cadence.WEEKLY -> tr("Every week · {0}", Fmt.dayShort(b.nextDue))
}

@Composable
private fun ChoiceChip(text: String, on: Boolean, onClick: () -> Unit) {
    Text(text, Modifier.background(if (on) Bg.Accent else Bg.White, RoundedCornerShape(20.dp)).border(1.dp, if (on) Bg.Accent else Bg.Line, RoundedCornerShape(20.dp))
        .pressable(onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = if (on) Color.White else Bg.Ink)
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, placeholder: String, number: Boolean = false, prefix: String? = null, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().height(58.dp).background(Bg.White, RoundedCornerShape(18.dp)).border(1.dp, Bg.Line, RoundedCornerShape(18.dp)).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (prefix != null) T(prefix, 20.sp, Bg.Soft, FontWeight.SemiBold, Modifier.padding(end = 6.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) T(placeholder, 17.sp, Bg.Muted, maxLines = 1)
            BasicTextField(value, onChange, singleLine = true, cursorBrush = SolidColor(Bg.Maroon),
                textStyle = TextStyle(fontFamily = Poppins, fontSize = 18.sp, color = Bg.Ink, fontWeight = FontWeight.Medium),
                keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun DayPicker(day: Int, onDay: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(52.dp).background(Bg.White, RoundedCornerShape(16.dp)).border(1.dp, Bg.Line, RoundedCornerShape(16.dp))
            .pressable({ onDay(if (day <= 1) 31 else day - 1) }), contentAlignment = Alignment.Center) { T("−", 24.sp, Bg.Ink) }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(110.dp)) {
            T(ordinal(day), 26.sp, Bg.Ink, FontWeight.Bold)
            T(tr("of every month"), 14.sp, Bg.Soft)
        }
        Box(Modifier.size(52.dp).background(Bg.ButtonBrush, RoundedCornerShape(16.dp))
            .pressable({ onDay(if (day >= 31) 1 else day + 1) }), contentAlignment = Alignment.Center) { T("+", 24.sp, Color.White) }
    }
}

@Composable
private fun AccountChips(s: Snapshot, chosen: AccountRef?, onChoose: (AccountRef) -> Unit) {
    val accounts = s.ledger.accounts.filter { it !in s.profile.notMineToPlan }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        accounts.forEach { a -> ChoiceChip(a.label, a == chosen) { onChoose(a) } }
    }
}

// ================================================================ Bills tab: "Your money" (top of the tab)

/**
 * The top of the Bills tab: what comes in (salary) and every fixed cost, found in SMS or added by the user,
 * grouped by kind, with one clear "Add a bill" action. Numbers come from the engine.
 */
@Composable
fun YourMoneySection(s: Snapshot, answers: BillAnswers, onAdd: () -> Unit, onProfile: () -> Unit) {
    val a = remember(s) { Analytics(s) }
    val sal = s.salary
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // what comes in
        HeroCard(Modifier.rise(30).pressable(onProfile)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CxTile("wallet", Bg.White, Bg.AccentDeep, 38.dp)
                Spacer(Modifier.width(10.dp))
                T(tr("Money coming in"), 16.sp, Bg.Soft, FontWeight.Medium, Modifier.weight(1f))
                BgIcon("chev", Bg.Muted, 20.dp)
            }
            if (sal != null) {
                T(tr("{0} salary", Fmt.rsWhole(sal.amount)), 30.sp, Bg.Ink, FontWeight.Bold)
                T(tr("{0} of every month · {1} · ", ordinal(sal.usualDay), sal.account.bank).removeSuffix(" · "), 16.sp, Bg.Soft)
            } else {
                T(tr("Salary not found yet"), 24.sp, Bg.Ink, FontWeight.Bold)
                T(tr("Tap to tell us your salary and pay day"), 15.sp, Bg.Maroon, FontWeight.SemiBold)
            }
        }

        // every fixed cost, grouped
        BgCard(Modifier.rise(70), padding = 18.dp) {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text(tr("Fixed costs"), fontFamily = Playfair, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Bg.Ink)
                    T(tr("Monthly ones: {0}", Fmt.rsWhole(a.fixedPerMonth)), 15.sp, Bg.Soft)
                }
                T(tr("{0} bills", s.bills.size), 15.sp, Bg.Maroon, FontWeight.SemiBold)
            }
            Spacer(Modifier.height(10.dp))
            val groups = s.bills.groupBy { it.kind }
            KIND_ORDER.filter { groups.containsKey(it) }.forEach { k ->
                T(kindTitle(k).uppercase(), 13.sp, Bg.Muted, FontWeight.Bold, Modifier.padding(top = 12.dp, bottom = 6.dp))
                groups[k]!!.forEach { b -> FixedRow(b, answers) }
            }
        }

        // one clear action
        Row(
            Modifier.fillMaxWidth().rise(110).height(60.dp).background(Bg.ButtonBrush, RoundedCornerShape(20.dp)).pressable(onAdd),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
        ) {
            BgIcon("plus", Color.White, 20.dp)
            Spacer(Modifier.width(8.dp))
            T(tr("+  Add a bill or EMI").removePrefix("+").trim(), 18.sp, Color.White, FontWeight.SemiBold)
        }
    }
}

@Composable
private fun FixedRow(b: Bill, answers: BillAnswers) {
    val yours = b.merchantKey.startsWith("YOU:")
    val ctx = LocalContext.current
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CxTile(kindIcon(b.kind), kindLook(b.kind).second, size = 42.dp)
        Column(Modifier.weight(1f)) {
            T(tr(b.name), 17.sp, Bg.Ink, FontWeight.SemiBold, maxLines = 1)
            T(whenLine(b) + (b.account?.let { " · ${it.bank}" } ?: "") + if (yours) tr(" · added by you") else "", 14.sp, Bg.Soft, maxLines = 1)
        }
        T(Fmt.rsWhole(b.amount), 17.sp, Bg.Ink, FontWeight.Bold)
        if (yours) Box(Modifier.size(34.dp).background(Bg.Tint, CircleShape).pressable({
            answers.removeUserBill(b.merchantKey.removePrefix("YOU:").toLong())
            Toast.makeText(ctx, tr("Removed {0}", tr(b.name)), Toast.LENGTH_SHORT).show()
        }), contentAlignment = Alignment.Center) { BgIcon("trash", Bg.Soft, 16.dp) }
    }
}

// ================================================================ Add a bill (type or say it)

@Composable
fun AddBillScreen(s: Snapshot, answers: BillAnswers, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var sentence by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(BillKind.EMI) }
    var amount by remember { mutableStateOf("") }
    var day by remember { mutableIntStateOf(s.today.dayOfMonth) }
    var account by remember { mutableStateOf(s.ledger.accounts.firstOrNull { it !in s.profile.notMineToPlan }) }
    var listening by remember { mutableStateOf(false) }
    var heard by remember { mutableStateOf<String?>(null) }

    fun fill(text: String) {
        val d = BillSentence.parse(text)
        d.name?.let { name = it }; d.amount?.let { amount = it.toString() }; d.day?.let { day = it }; kind = d.kind
        heard = text
    }
    fun listen() {
        listening = true
        scope.launch {
            // the listener works out which language was spoken (Telugu, Hindi or English)
            val text = runCatching { Listener.listenAuto(ctx, fallbackLang = com.againstdefault.bounceguard.ui.i18n.I18n.lang) }.getOrNull()?.text
            listening = false
            if (text.isNullOrBlank()) Toast.makeText(ctx, tr("Didn't catch that. You can type it."), Toast.LENGTH_SHORT).show() else { sentence = text; fill(text) }
        }
    }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) listen() else Toast.makeText(ctx, tr("The microphone is needed to hear it. You can still type."), Toast.LENGTH_LONG).show()
    }

    val rupeesTyped = amount.filter { it.isDigit() }.toLongOrNull()
    val match = rupeesTyped?.let { r -> s.bills.firstOrNull { UserMoney.sameBill(rupees(r), day, it.amount, it.nextDue.dayOfMonth) } }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ScreenHeader(tr("Bills"), tr("Add a bill"), onBack)
        com.againstdefault.bounceguard.ui.components.Illustration(com.againstdefault.bounceguard.R.drawable.ill_budgeting, 150.dp, Modifier.fillMaxWidth().rise(10))

        // 1. say or type it
        HeroCard(Modifier.rise(30)) {
            T(tr("Say it or type it"), 17.sp, Bg.Ink, FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(sentence, { sentence = it }, tr("Rent 12k on the 1st"), modifier = Modifier.weight(1f))
                Box(Modifier.size(58.dp).background(if (listening) Bg.Accent else Bg.Ink, CircleShape).pressable({
                    when {
                        listening -> Listener.stop()
                        ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> listen()
                        else -> mic.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }), contentAlignment = Alignment.Center) { BgIcon("mic", Color.White, 26.dp, 1.9f) }
            }
            if (listening) T(tr("Listening… tap the mic to stop"), 15.sp, Bg.Maroon, FontWeight.SemiBold, Modifier.padding(top = 8.dp))
            if (sentence.isNotBlank() && !listening) Text(tr("Fill the form from this ›").trimEnd('›', ' '), Modifier.padding(top = 10.dp).pressable({ fill(sentence) }),
                fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Bg.Maroon)
        }

        // 2. the details (always checked by the user before saving)
        BgCard(Modifier.rise(70), padding = 18.dp) {
            T(tr("What is it?"), 16.sp, Bg.Soft, FontWeight.Medium)
            Spacer(Modifier.height(8.dp))
            Field(name, { name = it }, tr("Laptop EMI"))
            Spacer(Modifier.height(14.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(BillKind.EMI, BillKind.RENT, BillKind.SUBSCRIPTION, BillKind.CARD, BillKind.INSURANCE, BillKind.SIP, BillKind.OTHER).forEach { k ->
                    ChoiceChip(kindWord(k), kind == k) { kind = k }
                }
            }
            Spacer(Modifier.height(18.dp))
            T(tr("How much each month?"), 16.sp, Bg.Soft, FontWeight.Medium)
            Spacer(Modifier.height(8.dp))
            Field(amount, { v -> amount = v.filter { it.isDigit() }.take(8) }, "2500", number = true, prefix = "₹")
            Spacer(Modifier.height(18.dp))
            T(tr("Which day is it paid?"), 16.sp, Bg.Soft, FontWeight.Medium)
            Spacer(Modifier.height(8.dp))
            DayPicker(day) { day = it }
            Spacer(Modifier.height(18.dp))
            T(tr("From which account?"), 16.sp, Bg.Soft, FontWeight.Medium)
            Spacer(Modifier.height(8.dp))
            AccountChips(s, account) { account = it }
        }

        if (match != null) Row(Modifier.fillMaxWidth().background(Bg.WarnBg, RoundedCornerShape(18.dp)).padding(14.dp)) {
            T(tr("This looks like {0} ({1}), already in your bills. It won't be counted twice.", tr(match.name), Fmt.rsWhole(match.amount)), 15.sp, Bg.WarnInk)
        }

        PrimaryButton(if (rupeesTyped == null || name.isBlank()) tr("Add the name and amount") else tr("Add {0} · {1}", name.trim(), Fmt.rsWhole(rupees(rupeesTyped))), Modifier.fillMaxWidth()) {
            if (rupeesTyped == null || rupeesTyped <= 0 || name.isBlank()) {
                Toast.makeText(ctx, tr("Add a name and an amount first."), Toast.LENGTH_SHORT).show(); return@PrimaryButton
            }
            answers.addUserBill(UserBill(System.currentTimeMillis(), name.trim(), kind, rupees(rupeesTyped), day, account, s.today))
            Toast.makeText(ctx, tr("Added {0}. Your forecast now counts it.", name.trim()), Toast.LENGTH_SHORT).show()
            onBack()
        }
    }
}

// ================================================================ Goals tab: money profile

/** The card at the top of the Goals tab. */
@Composable
fun MoneyProfileCard(s: Snapshot, onOpen: () -> Unit) {
    val sal = s.salary
    val style = s.profile.savingStyle
    Column(Modifier.fillMaxWidth().rise(30).background(Bg.HeroBrush, RoundedCornerShape(Bg.HeroRadius)).border(1.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(Bg.HeroRadius))
        .pressable(onOpen).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Your money profile"), Modifier.weight(1f), fontFamily = Playfair, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Bg.Ink)
            BgIcon("chev", Bg.Muted, 20.dp)
        }
        Spacer(Modifier.height(10.dp))
        ProfileLine("wallet", tr("Income"), sal?.let { tr("{0} on the {1}", Fmt.rsWhole(it.amount), ordinal(it.usualDay)) } ?: tr("Not set yet"))
        ProfileLine("spark", tr("How you save"), style?.label?.let { tr(it) } ?: tr("Not set yet"))
        ProfileLine("goals", tr("Goals"), if (s.profile.goals.isEmpty()) tr("None yet") else s.profile.goals.joinToString(", ") { tr(it.name) })
    }
}

@Composable
private fun ProfileLine(icon: String, label: String, value: String) {
    Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(36.dp).background(Bg.White, RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) { BgIcon(icon, Bg.Ink, 18.dp) }
        T(label, 16.sp, Bg.Soft, modifier = Modifier.width(132.dp), maxLines = 1)
        T(value, 16.sp, Bg.Ink, FontWeight.SemiBold, Modifier.weight(1f), maxLines = 1)
    }
}

/** Income and pay day, and how the user likes to save. */
@Composable
fun MoneyProfileScreen(s: Snapshot, answers: BillAnswers, onBack: () -> Unit, onGoals: () -> Unit, onPlan: () -> Unit) {
    val ctx = LocalContext.current
    val sal = s.salary
    val fromSms = sal != null && !sal.stated
    var amount by remember { mutableStateOf(answers.statedSalary?.amount?.div(100)?.toString() ?: "") }
    var day by remember { mutableIntStateOf(answers.statedSalary?.day ?: 1) }
    var account by remember { mutableStateOf(answers.statedSalary?.account ?: s.ledger.accounts.firstOrNull()) }
    val style = s.profile.savingStyle
    val goal = s.profile.goals.firstOrNull()

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ScreenHeader(tr("Goals"), tr("Your money profile"), onBack)
        com.againstdefault.bounceguard.ui.components.Illustration(com.againstdefault.bounceguard.R.drawable.ill_savings, 170.dp, Modifier.fillMaxWidth().rise(10))

        SectionTitle(tr("Income and pay day"))
        if (fromSms) {
            HeroCard(Modifier.rise(30)) {
                T(tr("{0} salary", Fmt.rsWhole(sal!!.amount)), 30.sp, Bg.Ink, FontWeight.Bold)
                T(tr("{0} of every month into {1}", ordinal(sal.usualDay), sal.account.label), 16.sp, Bg.Soft)
            }
        } else {
            BgCard(Modifier.rise(30), padding = 18.dp) {
                T(tr("Monthly salary"), 16.sp, Bg.Soft, FontWeight.Medium)
                Spacer(Modifier.height(8.dp))
                Field(amount, { v -> amount = v.filter { it.isDigit() }.take(8) }, "42000", number = true, prefix = "₹")
                Spacer(Modifier.height(16.dp))
                T(tr("Pay day"), 16.sp, Bg.Soft, FontWeight.Medium)
                Spacer(Modifier.height(8.dp))
                DayPicker(day) { day = it }
                Spacer(Modifier.height(16.dp))
                T(tr("Comes into"), 16.sp, Bg.Soft, FontWeight.Medium)
                Spacer(Modifier.height(8.dp))
                AccountChips(s, account) { account = it }
                Spacer(Modifier.height(16.dp))
                PrimaryButton(tr("Save my income"), Modifier.fillMaxWidth()) {
                    val r = amount.toLongOrNull()
                    if (r == null || r <= 0) { Toast.makeText(ctx, tr("Add your monthly salary first."), Toast.LENGTH_SHORT).show(); return@PrimaryButton }
                    answers.statedSalary = StatedSalary(rupees(r), day, account)
                    Toast.makeText(ctx, tr("Saved. Your forecast now expects it on the {0}.", ordinal(day)), Toast.LENGTH_SHORT).show()
                }
            }
        }

        SectionTitle(tr("How you like to save"))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SavingStyle.entries.forEachIndexed { i, st ->
                val on = st == style
                Row(
                    Modifier.fillMaxWidth().rise(60 + i * 30).background(if (on) Bg.AccentSoft else Bg.White, RoundedCornerShape(20.dp))
                        .border(if (on) 2.dp else 1.dp, if (on) Bg.Accent else Bg.Line, RoundedCornerShape(20.dp)).pressable({ answers.savingStyle = st }).padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(Modifier.size(24.dp).border(2.dp, if (on) Bg.AccentDeep else Bg.Line, CircleShape), contentAlignment = Alignment.Center) {
                        if (on) Box(Modifier.size(12.dp).background(Bg.AccentDeep, CircleShape))
                    }
                    Column(Modifier.weight(1f)) {
                        T(tr(st.label), 17.sp, Bg.Ink, FontWeight.SemiBold)
                    }
                }
            }
        }
        if (style != null && goal != null) Row(Modifier.fillMaxWidth().background(Bg.SafeBg, RoundedCornerShape(18.dp)).padding(16.dp)) {
            T(when (style) {
                SavingStyle.SALARY_DAY -> tr("On salary day, put {0} aside for {1} before anything else. The salary plan helps you do it.", Fmt.rsWhole(goal.monthly), tr(goal.name))
                SavingStyle.SIP -> tr("An automatic {0} a month keeps {1} on track without thinking about it.", Fmt.rsWhole(goal.monthly), tr(goal.name))
                SavingStyle.WEEKLY -> tr("About {0} every Sunday keeps {1} on track. The Sunday check-in reminds you.", Fmt.rsWhole(UserMoney.weekly(goal.monthly)), tr(goal.name))
                SavingStyle.LEFTOVER -> tr("Saving what's left is the hardest way. {0} needs {1} a month: try putting it aside on salary day.", tr(goal.name), Fmt.rsWhole(goal.monthly))
            }, 16.sp, Bg.SafeInk)
        }

        SectionTitle(tr("Your goals and plan"))
        BgCard(Modifier.pressable(onGoals), padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CxTile("target", Bg.Tint)
                Column(Modifier.weight(1f)) {
                    T(tr("Your goals"), 17.sp, Bg.Ink, FontWeight.SemiBold)
                    if (s.profile.goals.isNotEmpty()) T(s.profile.goals.joinToString(" · ") { tr("{0} {1}/month", tr(it.name), Fmt.rsWhole(it.monthly)) }, 16.sp, Bg.Soft, maxLines = 1)
                }
                BgIcon("chev", Bg.Muted, 20.dp)
            }
        }
        BgCard(Modifier.pressable(onPlan), padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CxTile("wallet", Bg.Tint)
                Column(Modifier.weight(1f)) {
                    T(tr("Salary-day plan"), 17.sp, Bg.Ink, FontWeight.SemiBold)
                }
                BgIcon("chev", Bg.Muted, 20.dp)
            }
        }
    }
}
