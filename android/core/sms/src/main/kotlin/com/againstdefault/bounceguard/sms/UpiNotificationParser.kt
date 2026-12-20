package com.againstdefault.bounceguard.sms

import com.againstdefault.bounceguard.engine.AccountRef
import com.againstdefault.bounceguard.engine.Channel
import com.againstdefault.bounceguard.engine.Direction
import com.againstdefault.bounceguard.engine.MoneyEvent
import com.againstdefault.bounceguard.engine.Paise
import java.time.Instant
import kotlin.math.abs

/**
 * Reads payment notifications from UPI apps (spec 9: Google Pay, PhonePe, Paytm, BHIM): small UPI payments often get no bank SMS.
 * Only the parsed numbers are kept; the notification text is never stored.
 */
object UpiNotificationParser {

    const val SOURCE = "upi_notif"

    /** Package name -> app name. Only these apps are read. */
    val APPS = mapOf(
        "com.google.android.apps.nbu.paisa.user" to "Google Pay",
        "com.phonepe.app" to "PhonePe",
        "net.one97.paytm" to "Paytm",
        "in.org.npci.upiapp" to "BHIM",
    )

    /** One notification as the phone posts it. Parsed, then thrown away. */
    data class Notif(val packageName: String, val title: String, val text: String, val postTime: Instant)

    /** What one UPI app notification said, after parsing. */
    data class UpiPayment(
        val app: String, val direction: Direction, val amount: Paise, val payee: String, val at: Instant,
        /** For the duplicate guard: same app + money + payee + minute = same payment (apps re-post notifications). */
        val hash: String,
    ) {
        /** Negative id so it never collides with an SMS id (Ledger keeps one event per id). */
        val eventId: Long get() = -(hash.take(15).toLong(16) + 1)

        /** The same event type the SMS pipeline makes, so ledger, forecast and spending count it. */
        fun toEvent(account: AccountRef): MoneyEvent.AccountTxn =
            MoneyEvent.AccountTxn(eventId, at, account, direction, amount, payee, Channel.UPI, balanceAfter = null)
    }

    private const val AMT = """([\d,]+(?:\.\d{1,2})?)"""
    private val AMOUNT = Regex("""(?:Rs\.?|INR|रु\.?|₹)\s?$AMT""", RegexOption.IGNORE_CASE)

    /** Offers, requests, reminders, failed payments: not money that moved. */
    private val IGNORE = Regex(
        """request|cashback|cash back|offer|pay now|remind|\bdue\b|added to (?:your )?wallet|failed|declined|pending|unsuccessful|""" +
            """reward|scratch|coupon|recharge now|expir|win |won |अनुरोध|विफल|ऑफ़र|ऑफर|कैशबैक|रिमाइंडर|लंबित""",
        RegexOption.IGNORE_CASE,
    )
    private val IN_WORDS = Regex("""received|credited|paid you|sent you|मिले|प्राप्त|जमा""", RegexOption.IGNORE_CASE)
    private val OUT_WORDS = Regex("""paid|sent|debited|payment of|payment successful|transferred|भुगतान|भेजे""", RegexOption.IGNORE_CASE)

    private const val END = """(?=\s*(?:\.|,|!|\||via\b|on\b|using\b|successfully\b|from your\b|in your\b|to your\b|for\b|UPI\b|$))"""
    private val PAYEE_OUT = listOf(
        Regex("""\bto\s+(.+?)$END""", RegexOption.IGNORE_CASE),
        Regex("""आपने\s+(.+?)\s+को"""),
        Regex("""(?:भुगतान|भेजे)\s+(.+?)\s+को"""),
        Regex("""(?:^|\s)(\S.*?)\s+को\s"""),
    )
    private val PAYEE_IN = listOf(
        Regex("""\bfrom\s+(.+?)$END""", RegexOption.IGNORE_CASE),
        Regex("""^(.+?)\s+(?:paid|sent) you""", RegexOption.IGNORE_CASE),
        Regex("""आपको\s+(.+?)\s+से"""),
        Regex("""(\S.*?)\s+से\s"""),
    )

    private fun toPaise(s: String): Paise {
        val parts = s.replace(",", "").split(".")
        val frac = parts.getOrNull(1)?.padEnd(2, '0')?.take(2)?.toLong() ?: 0
        return parts[0].toLong() * 100 + frac
    }

    /** Returns null for anything that is not a finished payment (offers, requests, reminders, failed, other apps). */
    fun parse(n: Notif): UpiPayment? {
        val app = APPS[n.packageName] ?: return null
        val text = "${n.title}. ${n.text}".replace('\n', ' ').replace(Regex("""\s+"""), " ").trim()
        if (IGNORE.containsMatchIn(text)) return null
        val amount = AMOUNT.find(text)?.groupValues?.get(1)?.let(::toPaise)?.takeIf { it > 0 } ?: return null
        val direction = when {
            IN_WORDS.containsMatchIn(text) -> Direction.IN
            OUT_WORDS.containsMatchIn(text) -> Direction.OUT
            else -> return null
        }
        val payee = (if (direction == Direction.OUT) PAYEE_OUT else PAYEE_IN).firstNotNullOfOrNull { r ->
            r.find(text)?.groupValues?.get(1)?.let(::cleanPayee)?.takeIf { it.isNotBlank() }
        } ?: ""
        return UpiPayment(app, direction, amount, payee, n.postTime, hash(n.packageName, direction, amount, payee, n.postTime))
    }

    private fun cleanPayee(s: String): String =
        s.replace(AMOUNT, "").replace(Regex("""^(?:you\b|the\b|\.|\s)+""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*(?:का|के|की)\s*$"""), "").trim().trimEnd('.', ',', '!').trim()

    private fun hash(pkg: String, d: Direction, amount: Paise, payee: String, at: Instant): String {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        return md.digest("$pkg|$d|$amount|${payee.lowercase()}|${at.toEpochMilli() / 60_000}".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }
}

/**
 * The same payment often comes twice: a bank SMS and a UPI app notification. Rule: same direction, same amount,
 * within ±10 minutes = one payment. The bank SMS wins (it names the account and balance), so the notification is dropped.
 */
object UpiDedup {
    const val WINDOW_MS = 10 * 60 * 1000L

    data class Item(val id: Long, val direction: Direction, val amount: Paise, val at: Instant)

    fun isTwin(a: Item, b: Item): Boolean =
        a.direction == b.direction && a.amount == b.amount && abs(a.at.toEpochMilli() - b.at.toEpochMilli()) <= WINDOW_MS

    /**
     * Pairs each notification item with a bank-SMS twin: notification id -> SMS id. One SMS cancels at most one
     * notification, so two ₹20 teas within ten minutes and one SMS still count as two payments. [usedSms] = SMS already
     * paired on an earlier run (so a second call never re-uses them). Order of arrival does not matter.
     */
    fun matchTwins(sms: List<Item>, notifs: List<Item>, usedSms: Set<Long> = emptySet()): Map<Long, Long> {
        val used = HashSet(usedSms)
        val pairs = LinkedHashMap<Long, Long>()
        for (n in notifs.sortedBy { it.at }) {
            val twin = sms.filter { it.id !in used && isTwin(it, n) }
                .minByOrNull { abs(it.at.toEpochMilli() - n.at.toEpochMilli()) } ?: continue
            used += twin.id; pairs[n.id] = twin.id
        }
        return pairs
    }

    fun notifDuplicates(sms: List<Item>, notifs: List<Item>, usedSms: Set<Long> = emptySet()): Set<Long> =
        matchTwins(sms, notifs, usedSms).keys
}
