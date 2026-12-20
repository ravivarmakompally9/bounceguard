package com.againstdefault.bounceguard.sms

import com.againstdefault.bounceguard.engine.AccountRef
import com.againstdefault.bounceguard.engine.BounceReason
import com.againstdefault.bounceguard.engine.Channel
import com.againstdefault.bounceguard.engine.Direction
import com.againstdefault.bounceguard.engine.MoneyEvent
import com.againstdefault.bounceguard.engine.Paise
import com.againstdefault.bounceguard.engine.RawSms
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Regex parser for bank SMS (spec 6.2 step 4), English and Hindi script.
 * Returns null when the SMS is not understood; those go to the Money Brain fallback / "Check these".
 * Dates come from the SMS's received time; amounts are exact paise.
 */
object SmsParser {

    sealed interface Result {
        data class Parsed(val event: MoneyEvent) : Result
        data object Ignored : Result          // promotional, OTP, unknown sender
        data class NotUnderstood(val sms: RawSms) : Result
    }

    // ---------- pieces ----------
    private const val AMT = """([\d,]+(?:\.\d{1,2})?)"""
    private val AMOUNT = Regex("""(?:Rs\.?|INR|रु\.?|₹)\s?$AMT""", RegexOption.IGNORE_CASE)
    private val BALANCE = Regex("""(?:Avl\.?\s*Bal(?:ance)?|Available\s+Balance|उपलब्ध\s+शेष)\s*:?\s*(?:Rs\.?|INR|रु\.?|₹)?\s?$AMT""", RegexOption.IGNORE_CASE)
    // "A/c XX1234", "Acct XX1234", "AC X3344" (Kotak), "Ac XX2233" (BOI), "A/C *4521" (HDFC), "खाते XX5678"
    private val ACCOUNT = Regex("""(?:A/c|Acct|Account|\bAc|खाते)\s*(?:No\.?\s*)?[X*x]+(\d{3,4})""", RegexOption.IGNORE_CASE)
    // "Card XX9012", "Card 4521" (HDFC), "Card no. XX3311" (Axis), "Card ending 7788" (SBI Card), "कार्ड XX9012"
    private val CARD = Regex("""(?:Card|कार्ड)\s+(?:no\.?\s*|ending\s+)?[X*x]*(\d{4})(?!\d)""", RegexOption.IGNORE_CASE)
    private const val DATE = """(\d{1,2}-[A-Za-z]{3}-\d{2,4}|\d{1,2}[-/]\d{1,2}[-/]\d{2,4})"""
    private val DUE_DATE = Regex("""(?:due\s+(?:date|on|by)|pay\s+by|अंतिम\s+तिथि|दिनांक)\s*:?\s*$DATE""", RegexOption.IGNORE_CASE)
    // Statement totals: "Total due", "Total Amt Due:", "Total Amount Due", "कुल देय राशि"; same for the minimum.
    private const val CUR = """(?:INR|Rs\.?|रु\.?|₹)"""
    private val TOTAL_DUE = Regex("""(?:Total\s+(?:Amt\.?\s+|Amount\s+)?Due|कुल\s+देय(?:\s+राशि)?)\s*:?\s*$CUR\s?$AMT""", RegexOption.IGNORE_CASE)
    private val MIN_DUE = Regex("""(?:Min(?:imum)?\.?\s+(?:Amt\.?\s+|Amount\s+)?Due|न्यूनतम\s+देय(?:\s+राशि)?)\s*:?\s*$CUR\s?$AMT""", RegexOption.IGNORE_CASE)
    // Offers from bank -S headers that carry amounts but are not transactions (no \b next to Hindi words).
    private val PROMO = Regex("""pre-?approved|exclusive offer|cashback offer|apply now|apply in \d|shop now|t&c apply|कैशबैक|ऑफर|शर्तें लागू""", RegexOption.IGNORE_CASE)
    private val TXN_WORDS = Regex("""debited|credited|spent|deducted|withdrawn|डेबिट|जमा|खर्च""", RegexOption.IGNORE_CASE)

    private val COUNTERPARTY = listOf(
        Regex("""trf to (.+?) Refno""", RegexOption.IGNORE_CASE),
        Regex("""को (.+?) को UPI"""),
        Regex("""; (.+?) credited\.""", RegexOption.IGNORE_CASE),
        Regex("""withdrawn at (ATM .+?) from""", RegexOption.IGNORE_CASE),
        Regex("""transfer from (.+?)\.\s*Avl""", RegexOption.IGNORE_CASE),
        Regex(""" by ([A-Z][^.]*?)\.\s*Avl"""),
        Regex("""(?:towards|for) (.+?)\.\s*Avl""", RegexOption.IGNORE_CASE),
    )

    private val SENT_OR_DEBIT = Regex("""^sent\b|\bsent rs|has a debit by|\bdebit by transfer""")
    private val SPEND_MERCHANT = listOf(
        Regex("""on \d{1,2}-[A-Za-z]{3}-\d{2} (?:on|at) (.+?)\.\s*Avl""", RegexOption.IGNORE_CASE),
        Regex("""\bAt (.+?) On \d"""),                                  // HDFC
        Regex("""\bat (.+?) on (?:your|\d)""", RegexOption.IGNORE_CASE),  // SBI Card, Kotak
        Regex("""\d{2}:\d{2}:\d{2} (.+?) Avl"""),                       // Axis (multi-line)
        Regex("""को (.+?) पर"""),                                        // Hindi
    )
    private val MANDATE_MERCHANT = listOf(
        Regex("""mandate created for (.+?),""", RegexOption.IGNORE_CASE),
        Regex("""created towards (.+?) for""", RegexOption.IGNORE_CASE),
        Regex("""registered for (.+?) for""", RegexOption.IGNORE_CASE),
        Regex("""पर (.+?) के लिए"""),
    )

    private val BANK_BY_HEADER = mapOf(
        "ICICIT" to "ICICI", "ICICIB" to "ICICI", "ICICIC" to "ICICI", "ICICIO" to "ICICI",
        "SBIUPI" to "SBI", "SBIINB" to "SBI", "SBIATM" to "SBI", "SBICRD" to "SBI",
        "HDFCBK" to "HDFC", "AXISBK" to "Axis", "KOTAKB" to "Kotak", "IDFCFB" to "IDFC", "YESBNK" to "Yes",
        "PNBSMS" to "PNB", "CANBNK" to "Canara", "BOIIND" to "BOI", "UNIONB" to "Union",
        "FEDBNK" to "Federal", "INDUSB" to "IndusInd", "BOBTXN" to "BoB", "BOBSMS" to "BoB", "SBMSMS" to "SBI",
    )
    private val LENDER_BY_HEADER = mapOf("BAJAJF" to "Bajaj Finance", "FSTCRD" to "FastCredit", "HDBFIN" to "HDB Financial")
    private val INSURER_BY_HEADER = mapOf("STARHL" to "Star Health")

    private val DATE_FORMATS = listOf("d-MMM-yy", "d-MMM-yyyy", "d-M-yy", "d-M-yyyy", "d/M/yy", "d/M/yyyy").map { DateTimeFormatter.ofPattern(it, Locale.ENGLISH) }

    fun header(sender: String): String = sender.trim().uppercase().split("-").getOrElse(1) { sender }

    fun amount(text: String): Paise = toPaise(text)
    private fun toPaise(s: String): Paise {
        val clean = s.replace(",", "")
        val parts = clean.split(".")
        val whole = parts[0].toLong()
        val frac = parts.getOrNull(1)?.padEnd(2, '0')?.take(2)?.toLong() ?: 0
        return whole * 100 + frac
    }

    private val DEBITED_BY = Regex("""(?:debited|credited) by\s*(?:Rs\.?|INR)?\s?$AMT""", RegexOption.IGNORE_CASE)
    private fun firstAmount(body: String): Paise? =
        (DEBITED_BY.find(body) ?: AMOUNT.find(body))?.let { toPaise(it.groupValues[1]) }
    private fun balance(body: String): Paise? = BALANCE.find(body)?.let { toPaise(it.groupValues[1]) }
    private fun counterparty(body: String): String =
        COUNTERPARTY.firstNotNullOfOrNull { it.find(body)?.groupValues?.get(1)?.trim() } ?: ""
    private fun dueDate(body: String): LocalDate? =
        DUE_DATE.find(body)?.groupValues?.get(1)?.let(::titleMonth)?.let { s -> DATE_FORMATS.firstNotNullOfOrNull { f -> runCatching { LocalDate.parse(s, f) }.getOrNull() } }
    private fun titleMonth(s: String): String = // "20-FEB-27" -> "20-Feb-27"; numeric dates unchanged
        s.lowercase().replace(Regex("""[a-z]+""")) { m -> m.value.replaceFirstChar { it.uppercase() } }

    private fun channel(body: String, counterparty: String): Channel {
        val b = body.uppercase()
        return when {
            "CC PAYMENT" in b || "CREDIT CARD" in b && "PAYMENT" in b -> Channel.CARD_PAYMENT
            "AUTOPAY" in b -> Channel.AUTOPAY
            Regex("""\b(NACH|ACH|ECS)\b""").containsMatchIn(b) -> Channel.NACH
            "ATM" in counterparty.uppercase() || "WITHDRAWN AT ATM" in b -> Channel.ATM
            "IMPS" in b || "NEFT" in b || "RTGS" in b -> Channel.TRANSFER
            "UPI" in b -> Channel.UPI
            else -> Channel.OTHER
        }
    }

    // ---------- main ----------
    /** Offers from bank -S headers are dropped only when nothing else understood the SMS (so "loan closed … apply now" still counts). */
    fun parse(sms: RawSms): Result {
        val r = parseInner(sms)
        return if (r is Result.NotUnderstood && PROMO.containsMatchIn(sms.body) && !TXN_WORDS.containsMatchIn(sms.body)) Result.Ignored else r
    }

    private fun parseInner(sms: RawSms): Result {
        if (SenderFilter.check(sms.sender) != SenderFilter.Verdict.KEEP || SenderFilter.isOtp(sms.body)) return Result.Ignored
        val body = sms.body.replace('\n', ' ')
        val b = body.lowercase()
        val head = header(sms.sender)
        val bank = BANK_BY_HEADER[head]
        val id = sms.smsId()
        val at = sms.receivedAt

        fun parsed(e: MoneyEvent) = Result.Parsed(e)

        // Card statement / payment / spend
        if (("statement" in b || "स्टेटमेंट" in body) && TOTAL_DUE.containsMatchIn(body)) {
            val card = CARD.find(body)?.groupValues?.get(1) ?: return Result.NotUnderstood(sms)
            val total = TOTAL_DUE.find(body)?.groupValues?.get(1)?.let(::toPaise) ?: return Result.NotUnderstood(sms)
            val min = MIN_DUE.find(body)?.groupValues?.get(1)?.let(::toPaise) ?: return Result.NotUnderstood(sms)
            val due = dueDate(body) ?: return Result.NotUnderstood(sms)
            return parsed(MoneyEvent.CardStatement(id, at, bank ?: "Card", card, total, min, due))
        }
        if ("received" in b && "credit card" in b && "payment" in b) {
            val card = CARD.find(body)?.groupValues?.get(1) ?: return Result.NotUnderstood(sms)
            return parsed(MoneyEvent.CardPayment(id, at, bank ?: "Card", card, firstAmount(body) ?: return Result.NotUnderstood(sms)))
        }
        if (("spent" in b || "खर्च" in body || ("transaction of" in b && "card" in b)) && CARD.containsMatchIn(body)) {
            val card = CARD.find(body)!!.groupValues[1]
            val merchant = SPEND_MERCHANT.firstNotNullOfOrNull { it.find(body)?.groupValues?.get(1)?.trim() } ?: ""
            return parsed(MoneyEvent.CardSpend(id, at, bank ?: "Card", card, firstAmount(body) ?: return Result.NotUnderstood(sms), merchant))
        }
        // Mandate created, loan closed, premium due, lender notice
        if ("mandate created" in b || ("mandate" in b || "मैंडेट" in body) && ("created" in b || "registered" in b || "बनाया" in body)) {
            val merchant = MANDATE_MERCHANT.firstNotNullOfOrNull { it.find(body)?.groupValues?.get(1)?.trim() } ?: ""
            val acct = ACCOUNT.find(body)?.groupValues?.get(1)
            return parsed(MoneyEvent.MandateCreated(id, at, if (bank != null && acct != null) AccountRef(bank, acct) else null, merchant, firstAmount(body)))
        }
        if ("closed" in b && "loan" in b) {
            return parsed(MoneyEvent.LoanClosed(id, at, LENDER_BY_HEADER[head] ?: head))
        }
        if (("premium" in b || "प्रीमियम" in body) && ("due" in b || "देय" in body)) {
            val due = dueDate(body) ?: return Result.NotUnderstood(sms)
            return parsed(MoneyEvent.PremiumDue(id, at, INSURER_BY_HEADER[head] ?: head, firstAmount(body) ?: return Result.NotUnderstood(sms), due))
        }
        if (bank == null && ("unpaid" in b || "overdue" in b || "not paid" in b)) {
            val charge = Regex("""(?:bounce|late) charge\s*(?:of\s*)?(?:Rs\.?|INR)\s?$AMT""", RegexOption.IGNORE_CASE).find(body)?.groupValues?.get(1)?.let(::toPaise)
            return parsed(MoneyEvent.LenderNotice(id, at, LENDER_BY_HEADER[head] ?: head, firstAmount(body), charge))
        }
        if (bank == null) return Result.NotUnderstood(sms)

        // Bank account events
        val acct = ACCOUNT.find(body)?.groupValues?.get(1) ?: return Result.NotUnderstood(sms)
        val account = AccountRef(bank, acct)
        val amount = firstAmount(body) ?: return Result.NotUnderstood(sms)
        val bal = balance(body)

        if ("returned" in b || "dishonour" in b || "insufficient funds" in b || "nach return" in b || "अपर्याप्त" in body || "वापस हो गया" in body) {
            val reason = if ("insufficient" in b || "funds" in b || "अपर्याप्त" in body) BounceReason.FUNDS else BounceReason.TECHNICAL
            val cp = Regex("""towards (.+?) on """, RegexOption.IGNORE_CASE).find(body)?.groupValues?.get(1)
                ?: Regex("""से ([A-Za-z][A-Za-z0-9 ]*?) को""").find(body)?.groupValues?.get(1) ?: counterparty(body)
            return parsed(MoneyEvent.Bounce(id, at, account, amount, cp, reason, bal))
        }
        val direction = when {
            "debited" in b || "withdrawn" in b || "डेबिट" in body || "spent" in b || SENT_OR_DEBIT.containsMatchIn(b) -> Direction.OUT
            "credited" in b || "जमा" in body || "received" in b || "deposited" in b -> Direction.IN
            else -> return Result.NotUnderstood(sms)
        }
        val cp = counterparty(body)
        return parsed(MoneyEvent.AccountTxn(id, at, account, direction, amount, cp, channel(body, cp), bal))
    }
}

/** Stable id for the duplicate guard: same sender + time + text = same SMS. */
fun RawSms.smsHash(): String {
    val md = java.security.MessageDigest.getInstance("SHA-256")
    val bytes = md.digest("$sender|${receivedAt.epochSecond}|$body".toByteArray(Charsets.UTF_8))
    return bytes.joinToString("") { "%02x".format(it) }
}

private fun RawSms.smsId(): Long = id
