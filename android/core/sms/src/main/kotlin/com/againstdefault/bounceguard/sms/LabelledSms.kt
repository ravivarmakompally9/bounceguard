package com.againstdefault.bounceguard.sms

import com.againstdefault.bounceguard.engine.Direction
import com.againstdefault.bounceguard.engine.MoneyEvent
import com.againstdefault.bounceguard.engine.RawSms
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Instant

/**
 * The accuracy check (spec 9): 50 labelled bank SMS (English + Hindi, 5 promos) run through the real parser.
 * Used by the unit test and the on-phone Accuracy screen, so both show the same number.
 * Right = expected kind, and the amount to the exact paise (debit/credit also need the right direction;
 * a statement's amount is the total due). A promo is right only if it is dropped (Ignored).
 */
object LabelledSms {
    @Serializable
    data class Item(val id: Long, val sender: String, val body: String, val type: String, val amount: String? = null, val topic: String = "", val lang: String = "en")

    @Serializable
    private data class File(val note: String = "", val messages: List<Item>)

    data class Miss(val item: Item, val got: String)
    data class Score(val right: Int, val total: Int, val misses: List<Miss>) {
        val percent: Int get() = if (total == 0) 0 else right * 100 / total
    }

    private val json = Json { ignoreUnknownKeys = true }

    fun load(): List<Item> {
        val text = LabelledSms::class.java.getResourceAsStream("/accuracy/labelled_sms.json")!!.bufferedReader(Charsets.UTF_8).use { it.readText() }
        return json.decodeFromString(File.serializer(), text).messages
    }

    private val AT: Instant = Instant.parse("2026-12-20T04:00:00Z")

    /** What the parser made of one SMS, as (type, amount in paise). */
    fun read(item: Item): Pair<String, Long?> {
        val r = SmsParser.parse(RawSms(10_000 + item.id, item.sender, AT, item.body))
        return when (r) {
            SmsParser.Result.Ignored -> "promo" to null
            is SmsParser.Result.NotUnderstood -> "not_understood" to null
            is SmsParser.Result.Parsed -> when (val e = r.event) {
                is MoneyEvent.AccountTxn -> (if (e.direction == Direction.OUT) "debit" else "credit") to e.amount
                is MoneyEvent.Bounce -> "bounce" to e.amount
                is MoneyEvent.CardSpend -> "card_spend" to e.amount
                is MoneyEvent.CardStatement -> "card_statement" to e.totalDue
                is MoneyEvent.CardPayment -> "card_payment" to e.amount
                is MoneyEvent.LenderNotice -> "lender_notice" to e.emi
                is MoneyEvent.MandateCreated -> "mandate" to e.maxAmount
                is MoneyEvent.LoanClosed -> "loan_closed" to null
                is MoneyEvent.PremiumDue -> "premium" to e.amount
            }
        }
    }

    fun score(items: List<Item> = load()): Score {
        val misses = items.mapNotNull { item ->
            val (type, amount) = read(item)
            val want = item.amount?.let(SmsParser::amount)
            if (type == item.type && amount == want) null else Miss(item, "$type ${amount ?: "-"}")
        }
        return Score(items.size - misses.size, items.size, misses)
    }
}
