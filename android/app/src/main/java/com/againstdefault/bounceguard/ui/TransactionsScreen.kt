package com.againstdefault.bounceguard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.againstdefault.bounceguard.R
import com.againstdefault.bounceguard.engine.Analytics
import com.againstdefault.bounceguard.engine.BillKind
import com.againstdefault.bounceguard.engine.Channel
import com.againstdefault.bounceguard.engine.Direction
import com.againstdefault.bounceguard.engine.IST
import com.againstdefault.bounceguard.engine.Merchants
import com.againstdefault.bounceguard.engine.Paise
import com.againstdefault.bounceguard.engine.Snapshot
import com.againstdefault.bounceguard.ui.components.BgCard
import com.againstdefault.bounceguard.ui.components.Illustration
import com.againstdefault.bounceguard.ui.components.ScreenHeader
import com.againstdefault.bounceguard.ui.components.askAbout
import com.againstdefault.bounceguard.ui.components.pressable
import com.againstdefault.bounceguard.ui.components.rise
import com.againstdefault.bounceguard.ui.i18n.tr
import com.againstdefault.bounceguard.ui.theme.Bg
import com.againstdefault.bounceguard.ui.theme.Poppins
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

/** One line of the history: read straight from the ledger (bank SMS, UPI app notifications, cash logs, card spends). */
private data class TxRow(
    val at: Instant, val day: LocalDate, val name: String, val sub: String, val icon: String,
    val amount: Paise, val moneyIn: Boolean, val cashOrUpi: Boolean,
)

/** Icons only from the BgIcons set (an unknown name would crash). */
private fun categoryIcon(c: Merchants.Category): String? = when (c) {
    Merchants.Category.FOOD, Merchants.Category.GROCERY -> "receipt"
    Merchants.Category.TRAVEL -> "send"
    Merchants.Category.FUEL -> "bolt"
    Merchants.Category.SHOPPING -> "gift"
    Merchants.Category.VEHICLE -> "settings"
    Merchants.Category.CASH -> "cash"
    Merchants.Category.OTHER -> null
}

/** Last 90 days, newest first, at most 60 rows. Own transfers, bounces and card-side payment copies are left out. */
private fun buildRows(s: Snapshot): List<TxRow> {
    val ledger = s.ledger
    val from = s.today.minusDays(89)
    val billKind: Map<String, BillKind> = s.bills.associate { it.merchantKey to it.kind }
    val salaryKey = s.salary?.payerKey
    fun day(at: Instant) = at.atZone(IST).toLocalDate()
    fun time(at: Instant) = Fmt.hour(LocalDateTime.ofInstant(at, IST))

    val bank = ledger.txns.filter { !ledger.isOwnTransfer(it) }.map { t ->
        val key = Merchants.key(t.counterparty)
        val cat = Merchants.category(key)
        val isCashLog = t.channel == Channel.OTHER && key.startsWith("CASH ") && key.endsWith(" ATM")
        val name = if (isCashLog) {
            val note = key.removePrefix("CASH ").removeSuffix(" ATM").trim().lowercase().replaceFirstChar { it.uppercase() }
            if (note.isEmpty()) tr("Cash") else "${tr("Cash")} · $note"
        } else Merchants.displayName(key)
        val icon = when {
            t.direction == Direction.IN -> "wallet"
            billKind[key] != null -> kindLook(billKind[key]!!).first
            else -> categoryIcon(cat) ?: when (t.channel) {
                Channel.UPI -> "upi"; Channel.ATM -> "cash"; Channel.CARD_PAYMENT -> "card"
                Channel.AUTOPAY, Channel.NACH -> "calendar"; Channel.TRANSFER -> "bank"; Channel.OTHER -> "rupee"
            }
        }
        TxRow(t.at, day(t.at), if (t.direction == Direction.IN && (key == salaryKey || "SALARY" in t.counterparty.uppercase())) tr("Salary") else name,
            "${t.account.label} · ${time(t.at)}", icon, t.amount, t.direction == Direction.IN,
            t.channel == Channel.UPI || t.channel == Channel.ATM || cat == Merchants.Category.CASH)
    }
    val cards = ledger.cardSpends.map { c ->
        val key = Merchants.key(c.merchant)
        TxRow(c.at, day(c.at), Merchants.displayName(key), "${c.bank} ••${c.cardLast4} · ${time(c.at)}",
            categoryIcon(Merchants.category(key)) ?: "card", c.amount, moneyIn = false, cashOrUpi = false)
    }
    return (bank + cards).filter { !it.day.isBefore(from) && !it.day.isAfter(s.today) }.sortedByDescending { it.at }
}

@Composable
fun TransactionsScreen(s: Snapshot, onBack: () -> Unit, onAdd: () -> Unit = {}) {
    val all = remember(s) { buildRows(s) }
    val analytics = remember(s) { Analytics(s) }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    val filters = listOf(tr("All"), tr("Money out"), tr("Money in"), tr("Cash/UPI"))
    val rows = all.filter {
        when (filter) { 1 -> !it.moneyIn; 2 -> it.moneyIn; 3 -> it.cashOrUpi; else -> true }
    }.take(60)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader("", tr("Transactions"), onBack) {
            // "+": log a cash spend through Ask (field pre-filled, keyboard up)
            val addLabel = tr("Add a cash spend")
            androidx.compose.foundation.layout.Box(Modifier.size(44.dp).background(Bg.Ink, androidx.compose.foundation.shape.CircleShape)
                .semantics { contentDescription = addLabel }.pressable(onAdd), contentAlignment = Alignment.Center) {
                com.againstdefault.bounceguard.ui.components.BgIcon("plus", androidx.compose.ui.graphics.Color.White, 20.dp, 2f)
            }
        }

        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            filters.forEachIndexed { i, f -> FilterPill(f, i == filter) { filter = i } }
        }

        Row(Modifier.fillMaxWidth().rise(40), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FlowStat(tr("Money in"), Fmt.rsWhole(analytics.moneyInThisMonth), true, Modifier.weight(1f))
            FlowStat(tr("Money out"), Fmt.rsWhole(analytics.spentThisMonth), false, Modifier.weight(1f))
        }

        if (rows.isEmpty()) {
            BgCard(Modifier.rise(80)) {
                Illustration(R.drawable.ill_empty_wallet, 140.dp)
                Spacer(Modifier.height(10.dp))
                Text(tr("No transactions yet"), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, color = Bg.Ink)
            }
        } else {
            rows.groupBy { it.day }.forEach { (d, dayRows) ->
                Text(dayLabel(d, s.today), Modifier.padding(start = 4.dp, top = 6.dp), fontFamily = Poppins, fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp, color = Bg.Muted)
                BgCard(padding = 0.dp) {
                    dayRows.forEachIndexed { i, r ->
                        if (i > 0) androidx.compose.foundation.layout.Box(Modifier.padding(start = 68.dp).fillMaxWidth().height(1.dp).background(Bg.Line))
                        TxLine(r)
                    }
                }
            }
        }
    }
}

private fun dayLabel(d: LocalDate, today: LocalDate) = when (d) {
    today -> tr("Today")
    today.minusDays(1) -> tr("Yesterday")
    else -> Fmt.wdm(d)
}

@Composable
private fun FilterPill(text: String, on: Boolean, onClick: () -> Unit) {
    Text(
        text,
        Modifier.background(if (on) Bg.Accent else Bg.White, RoundedCornerShape(50))
            .border(1.dp, if (on) Bg.Accent else Bg.Line, RoundedCornerShape(50))
            .pressable(onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = if (on) androidx.compose.ui.graphics.Color.White else Bg.Ink, maxLines = 1,
    )
}

@Composable
private fun TxLine(r: TxRow) {
    Row(
        Modifier.fillMaxWidth().askAbout(tr("Explain {0}", r.name)).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CxTile(r.icon, if (r.moneyIn) Bg.SafeBg else Bg.Tint, tint = if (r.moneyIn) Bg.SafeInk else Bg.Accent, size = 40.dp)
        Column(Modifier.weight(1f)) {
            Text(r.name, fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = Bg.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(r.sub, fontFamily = Poppins, fontSize = 12.sp, color = Bg.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text((if (r.moneyIn) "+" else "") + Fmt.rs(r.amount), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 15.sp,
            color = if (r.moneyIn) Bg.SafeInk else Bg.Ink, maxLines = 1)
    }
}

/** This month's money in or out: small label with an arrow, one big number. */
@Composable
private fun FlowStat(label: String, value: String, moneyIn: Boolean, modifier: Modifier) {
    BgCard(modifier, padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), fontFamily = Poppins, fontWeight = FontWeight.Medium, fontSize = 13.sp, color = Bg.Muted, maxLines = 1)
            androidx.compose.foundation.layout.Box(Modifier.size(26.dp).background(if (moneyIn) Bg.SafeBg else Bg.Tint, androidx.compose.foundation.shape.CircleShape),
                contentAlignment = Alignment.Center) {
                com.againstdefault.bounceguard.ui.components.BgIcon(if (moneyIn) "trend_up" else "trend_down", if (moneyIn) Bg.SafeInk else Bg.Accent, 14.dp)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(value, fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 22.sp, letterSpacing = (-0.4).sp, color = if (moneyIn) Bg.SafeInk else Bg.Ink, maxLines = 1,
            overflow = TextOverflow.Ellipsis)
        Text(tr("This month"), fontFamily = Poppins, fontSize = 12.sp, color = Bg.Muted, maxLines = 1)
    }
}

