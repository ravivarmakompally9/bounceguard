package com.againstdefault.bounceguard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.againstdefault.bounceguard.ask.Answers
import com.againstdefault.bounceguard.data.MoneyRepository
import com.againstdefault.bounceguard.data.SmsCheckEntity
import com.againstdefault.bounceguard.engine.Direction
import com.againstdefault.bounceguard.engine.IST
import com.againstdefault.bounceguard.engine.Paise
import com.againstdefault.bounceguard.engine.Snapshot
import com.againstdefault.bounceguard.sms.SmsParser
import com.againstdefault.bounceguard.ui.components.BgCard
import com.againstdefault.bounceguard.ui.components.BgIcon
import com.againstdefault.bounceguard.ui.components.LinkCard
import com.againstdefault.bounceguard.ui.components.LocalOpen
import com.againstdefault.bounceguard.ui.components.PrimaryButton
import com.againstdefault.bounceguard.ui.components.ScreenHeader
import com.againstdefault.bounceguard.ui.components.SecondaryButton
import com.againstdefault.bounceguard.ui.components.Segmented
import com.againstdefault.bounceguard.ui.components.rise
import com.againstdefault.bounceguard.ui.i18n.tr
import com.againstdefault.bounceguard.ui.theme.Bg
import com.againstdefault.bounceguard.ui.theme.Poppins
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDateTime

/** Screens reach the one [MoneyRepository] for the "Check these" list through this entry point. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface CheckTheseEntryPoint {
    fun repo(): MoneyRepository
}

@Composable
private fun checkRepo(): MoneyRepository {
    val ctx = LocalContext.current.applicationContext
    return remember { EntryPointAccessors.fromApplication(ctx, CheckTheseEntryPoint::class.java).repo() }
}

@Composable
private fun checkItems(repo: MoneyRepository): State<List<SmsCheckEntity>> = remember { repo.checkThese() }.collectAsState(emptyList())

/** Bills tab: "Check these · N SMS", shown only when something is waiting. */
@Composable
fun CheckTheseLink() {
    val items by checkItems(checkRepo())
    if (items.isEmpty()) return
    val open = LocalOpen.current
    LinkCard("help", tr("Check these · {0} SMS", items.size), tr("Bank SMS we couldn't read")) { open("check_these") }
}

/** "Check these" (spec 2.1): bank SMS neither the rules nor the Money Brain could read; the user confirms or skips each. */
@Composable
fun CheckTheseScreen(@Suppress("UNUSED_PARAMETER") s: Snapshot, onBack: () -> Unit) {
    val repo = checkRepo()
    val items by checkItems(repo)
    val scope = rememberCoroutineScope()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader(tr("{0} SMS", items.size), tr("Check these"), onBack)
        if (items.isEmpty()) BgCard(Modifier.rise(40)) {
            Text(tr("Nothing to check. Every bank SMS was read."), fontFamily = Poppins, fontSize = 17.sp, color = Bg.Ink)
        }
        items.forEachIndexed { i, item ->
            key(item.id) {
                CheckCard(item, i,
                    onPayment = { dir, amt -> scope.launch { repo.confirmCheck(item, dir, amt) } },
                    onNotMoney = { scope.launch { repo.dismissCheck(item, notMoney = true) } },
                    onSkip = { scope.launch { repo.dismissCheck(item, notMoney = false) } })
            }
        }
    }
}

private val CURRENCY = Regex("""(?:Rs\.?|INR|₹)\s?([\d,]+(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE)

/** The amount for "It's a payment ₹X": the Money Brain's (already checked against the SMS), else the first ₹ amount that isn't a balance. */
private fun paymentAmount(item: SmsCheckEntity): Paise? {
    item.brainAmountPaise?.let { return it }
    val written = Answers.amountsIn(item.preview)
    return CURRENCY.findAll(item.preview)
        .filter { m -> "bal" !in item.preview.substring(maxOf(0, m.range.first - 14), m.range.first).lowercase() }
        .map { SmsParser.amount(it.groupValues[1]) }
        .firstOrNull { it > 0 && it in written }
}

@Composable
private fun CheckCard(item: SmsCheckEntity, index: Int, onPayment: (Direction, Paise) -> Unit, onNotMoney: () -> Unit, onSkip: () -> Unit) {
    val amount = remember(item) { paymentAmount(item) }
    val low = item.preview.lowercase()
    val startIn = item.brainType == "credit" || (item.brainType == null && "credit" in low && "debit" !in low)
    var dir by remember(item.id) { mutableIntStateOf(if (startIn) 1 else 0) }
    val at = LocalDateTime.ofInstant(Instant.ofEpochMilli(item.receivedAt), IST)
    BgCard(Modifier.rise(40 + index * 50)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CxTile("sms", Bg.Tint)
                Column(Modifier.weight(1f)) {
                    Text(SmsParser.header(item.sender), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = Bg.Ink)
                    Text("${Fmt.dm(at.toLocalDate())} · ${Fmt.hour(at)}", fontFamily = Poppins, fontSize = 16.sp, color = Bg.Muted)
                }
            }
            Text(item.preview, Modifier.fillMaxWidth().background(Bg.Tint, RoundedCornerShape(12.dp)).padding(12.dp),
                fontFamily = Poppins, fontSize = 16.sp, color = Bg.Ink, lineHeight = 22.sp)
            val guess = listOfNotNull(
                when (item.brainType) { "debit" -> tr("money out"); "credit" -> tr("money in"); else -> null },
                item.brainAmountPaise?.let { Fmt.rs(it) },
                item.brainMerchant,
            )
            if (guess.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BgIcon("sparkle", Bg.AccentDeep, 16.dp)
                Text(guess.joinToString(" · "), fontFamily = Poppins, fontSize = 16.sp, color = Bg.Muted, maxLines = 1)
            }
            if (amount != null) {
                Segmented(listOf(tr("Money out"), tr("Money in")), dir, { dir = it }, Modifier.fillMaxWidth(), fill = true)
                PrimaryButton(tr("It's a payment {0}", Fmt.rs(amount)), Modifier.fillMaxWidth()) {
                    onPayment(if (dir == 1) Direction.IN else Direction.OUT, amount)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton(tr("Not money"), Modifier.weight(1f), onNotMoney)
                SecondaryButton(tr("Skip"), Modifier.weight(1f), onSkip)
            }
        }
    }
}
