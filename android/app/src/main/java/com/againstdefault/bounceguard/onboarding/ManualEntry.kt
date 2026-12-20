package com.againstdefault.bounceguard.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.againstdefault.bounceguard.data.MoneyRepository
import com.againstdefault.bounceguard.engine.BillKind
import com.againstdefault.bounceguard.engine.Paise
import com.againstdefault.bounceguard.engine.StatedSalary
import com.againstdefault.bounceguard.engine.UserBill
import com.againstdefault.bounceguard.engine.rupees
import com.againstdefault.bounceguard.ui.components.PrimaryButton
import com.againstdefault.bounceguard.ui.components.SecondaryButton
import com.againstdefault.bounceguard.ui.components.pressable
import com.againstdefault.bounceguard.ui.i18n.tr
import com.againstdefault.bounceguard.ui.theme.Bg
import com.againstdefault.bounceguard.ui.theme.Playfair
import com.againstdefault.bounceguard.ui.theme.Poppins
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Whole rupees from what was typed ("12,000", "12000", "12k"); null if nothing usable. Plain code, no AI. */
internal fun typedRupees(s: String): Long? {
    val t = s.trim().lowercase().replace(",", "").replace("₹", "").replace(" ", "")
    if (t.isEmpty()) return null
    val k = t.endsWith("k")
    val n = t.removeSuffix("k").toDoubleOrNull() ?: return null
    return (if (k) n * 1000 else n).toLong().takeIf { it > 0 }
}

private fun typedDay(s: String): Int? = s.trim().filter { it.isDigit() }.toIntOrNull()?.takeIf { it in 1..31 }

/** An EMI by name ("bike EMI", "home loan"); anything else is a plain monthly bill. */
private fun kindFor(name: String): BillKind {
    val n = name.lowercase()
    return if (listOf("emi", "loan", "ఈఎంఐ", "లోన్", "ईएमआई", "लोन").any { it in n }) BillKind.EMI else BillKind.OTHER
}

private class BillRow { var name by mutableStateOf(""); var amount by mutableStateOf(""); var day by mutableStateOf("") }

/**
 * SMS refused, or the scan found nothing: the user types salary, bank, money in the bank now, rent and up to 3 EMIs or
 * bills. Saved as a manual account (one opening-balance row), a told salary and hand-added bills, so the forecast and
 * health check work the same as with SMS.
 */
@Composable
fun ManualEntryStep(repo: MoneyRepository, today: LocalDate, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var bank by rememberSaveable { mutableStateOf("") }
    var balance by rememberSaveable { mutableStateOf("") }
    var salary by rememberSaveable { mutableStateOf("") }
    var salaryDay by rememberSaveable { mutableStateOf("1") }
    var rent by rememberSaveable { mutableStateOf("") }
    var rentDay by rememberSaveable { mutableStateOf("5") }
    val bills = remember { List(3) { BillRow() } }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun save() {
        if (saving) return
        val bal = typedRupees(balance) ?: if (balance.trim() == "0") 0L else null
        if (bal == null) { error = tr("Please enter the money in your bank now."); return }
        saving = true
        scope.launch {
            val acct = repo.addManualAccount(bank.trim().ifBlank { "My bank" }, rupees(bal))
            typedRupees(salary)?.let { repo.answers.statedSalary = StatedSalary(rupees(it), typedDay(salaryDay) ?: 1, acct) }
            var id = System.currentTimeMillis()
            typedRupees(rent)?.let { r ->
                repo.profileStore.set("rent", rupees(r))
                repo.answers.addUserBill(UserBill(id++, "Rent", BillKind.RENT, rupees(r), typedDay(rentDay) ?: 1, acct, today))
            }
            bills.forEach { b ->
                val amt = typedRupees(b.amount) ?: return@forEach
                val name = b.name.trim().ifBlank { "Bill" }
                repo.answers.addUserBill(UserBill(id++, name, kindFor(name), rupees(amt), typedDay(b.day) ?: 1, acct, today))
            }
            onDone()
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        com.againstdefault.bounceguard.ui.components.Illustration(com.againstdefault.bounceguard.R.drawable.ill_budgeting, 140.dp)
        Text(tr("Add your money by hand"), fontFamily = Playfair, fontWeight = FontWeight.Bold, fontSize = 30.sp, color = Bg.Ink)

        Label(tr("YOUR BANK"), "bank", Bg.Tint)
        Field(bank, { bank = it.take(20) }, tr("Bank name, e.g. SBI"), number = false)
        Field(balance, { balance = it.take(10) }, tr("Money in this bank now (₹)"))

        Label(tr("SALARY"), "rupee", Bg.Tint)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(salary, { salary = it.take(10) }, tr("Monthly salary (₹)"), Modifier.weight(1.6f))
            Field(salaryDay, { salaryDay = it.take(2) }, tr("Day"), Modifier.weight(1f))
        }

        Label(tr("RENT"), "rent", Bg.Tint)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(rent, { rent = it.take(10) }, tr("Rent (₹), if any"), Modifier.weight(1.6f))
            Field(rentDay, { rentDay = it.take(2) }, tr("Day"), Modifier.weight(1f))
        }

        Label(tr("EMIs AND BILLS (UP TO 3)"), "card", Bg.Tint)
        bills.forEachIndexed { i, b ->
            Field(b.name, { b.name = it.take(24) }, if (i == 0) tr("Name, e.g. Bike EMI") else tr("Name"), number = false)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(b.amount, { b.amount = it.take(10) }, tr("Amount (₹)"), Modifier.weight(1.6f))
                Field(b.day, { b.day = it.take(2) }, tr("Day"), Modifier.weight(1f))
            }
            if (i < bills.lastIndex) Spacer(Modifier.height(4.dp))
        }

        error?.let { Text(it, fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Bg.ShortInk) }
        Spacer(Modifier.height(8.dp))
        PrimaryButton(if (saving) tr("Saving…") else tr("Save and continue"), Modifier.fillMaxWidth()) { save() }
        SecondaryButton(tr("Skip, I'll add them later"), Modifier.fillMaxWidth(), onDone)
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun Label(t: String, icon: String, tile: androidx.compose.ui.graphics.Color) =
    Row(Modifier.padding(top = 6.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        androidx.compose.foundation.layout.Box(Modifier.size(32.dp).background(tile, RoundedCornerShape(10.dp)), contentAlignment = androidx.compose.ui.Alignment.Center) {
            com.againstdefault.bounceguard.ui.components.BgIcon(icon, Bg.Ink, 16.dp)
        }
        Text(t, fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 1.2.sp, color = Bg.Muted)
    }

@Composable
internal fun Field(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier.fillMaxWidth(), number: Boolean = true) {
    androidx.compose.foundation.layout.Box(modifier.background(Bg.White, RoundedCornerShape(14.dp)).border(1.dp, Bg.CardBorder, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 14.dp)) {
        if (value.isEmpty()) Text(hint, fontFamily = Poppins, fontSize = 16.sp, color = Bg.Muted)
        BasicTextField(value, onChange, singleLine = true, textStyle = TextStyle(fontFamily = Poppins, fontSize = 18.sp, color = Bg.Ink),
            keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Number else KeyboardType.Text), modifier = Modifier.fillMaxWidth())
    }
}

/** Inline amount fixer on the confirm step: type the right amount, Save; optional Remove for a wrong EMI. */
@Composable
internal fun AmountFix(start: Paise, onSave: (Paise) -> Unit, onRemove: (() -> Unit)?, onCancel: () -> Unit) {
    var v by remember(start) { mutableStateOf((start / 100).toString()) }
    Column(Modifier.fillMaxWidth().background(Bg.Tint, RoundedCornerShape(18.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tr("The right amount (₹)"), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Bg.Ink)
        Field(v, { v = it.take(10) }, tr("Amount (₹)"))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton(tr("Save"), Modifier.weight(1f)) { typedRupees(v)?.let { onSave(rupees(it)) } }
            SecondaryButton(tr("Cancel"), Modifier.weight(1f), onCancel)
        }
        if (onRemove != null) Text(tr("Not my EMI, remove it"), Modifier.padding(vertical = 6.dp).pressable(onRemove),
            fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Bg.ShortInk)
    }
}

/**
 * "How do you earn?" as three chips on the confirm step (kept out of the 6-question chat). Self-employed and gig work
 * plan with the lowest month of the last 3 and aim for a 6-month buffer (engine: BillEngine.planAmount, HealthConfig).
 */
@Composable
internal fun JobChips(repo: MoneyRepository) {
    val v by repo.profileStore.version.collectAsState()
    val job = remember(v) { (repo.profileStore.get("job") as? String)?.replace('-', '_') }
    Label(tr("HOW DO YOU EARN?"), "bars", Bg.Tint)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("salaried" to tr("Salaried"), "self_employed" to tr("Self-employed"), "gig" to tr("Gig work")).forEach { (key, label) ->
            val on = job == key
            Text(label, Modifier.background(if (on) Bg.Ink else Bg.White, RoundedCornerShape(16.dp))
                .border(1.dp, if (on) Bg.Ink else Bg.Line, RoundedCornerShape(16.dp))
                .pressable({ repo.profileStore.set("job", key) }).padding(horizontal = 14.dp, vertical = 10.dp),
                fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = if (on) androidx.compose.ui.graphics.Color.White else Bg.Deep)
        }
    }
}
