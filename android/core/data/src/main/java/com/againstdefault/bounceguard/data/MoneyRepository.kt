package com.againstdefault.bounceguard.data

import android.content.Context
import androidx.room.withTransaction
import com.againstdefault.bounceguard.engine.DemoTime
import com.againstdefault.bounceguard.engine.MovableClock
import com.againstdefault.bounceguard.engine.Profile
import com.againstdefault.bounceguard.engine.Snapshot
import com.againstdefault.bounceguard.sms.DemoInbox
import com.againstdefault.bounceguard.sms.DemoInbox.toRawSms
import com.againstdefault.bounceguard.sms.DemoProfile
import com.againstdefault.bounceguard.sms.SmsPipeline
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The one place screens get money facts from. Builds a fresh [Snapshot] whenever the stored events change,
 * the clock moves (demo, fast-forward) or a minute passes.
 */
@Singleton
class MoneyRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: BounceGuardDatabase,
    private val clock: MovableClock,
    val answers: BillAnswers,
    val profileStore: ProfileStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val prefs = context.getSharedPreferences("bg_state", Context.MODE_PRIVATE)
    private val tick = MutableStateFlow(0L)

    val demoMode = MutableStateFlow(prefs.getBoolean("demo", false))

    init {
        restoreDemoClock()
        scope.launch { while (true) { delay(60_000); tick.value++ } }
    }

    val snapshot: StateFlow<Snapshot?> = combine(db.txns().observeAll(), tick, demoMode, answers.version, profileStore.version) { rows, _, demo, _, _ ->
        val events = rows.mapNotNull(EventMapper::toEvent)
        lastRows = events
        Snapshot(events, profile(demo), clock)
    }.flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.Eagerly, null)

    fun profile(demo: Boolean = demoMode.value): Profile =
        profileStore.apply(if (demo) DemoProfile.profile else Profile()).let { p ->
            val today = java.time.LocalDate.now(clock)
            val goals = (p.goals + answers.addedGoals.map { n ->
                com.againstdefault.bounceguard.engine.Goal(n.name, n.target, 0, java.time.LocalDate.ofEpochDay(n.byEpochDay), 0)
            }).map { g ->
                val extra = answers.saves(g.name).map { (d, a) -> java.time.LocalDate.ofEpochDay(d) to a }
                val all = g.saves + extra
                val saved = g.saved + extra.sumOf { it.second }
                val withSaved = g.copy(saved = saved, saves = all, photoUri = answers.photo(g.name))
                withSaved.copy(monthly = com.againstdefault.bounceguard.engine.GoalMath.monthlyNeeded(withSaved.copy(saved = saved - extra.filter { it.first.withDayOfMonth(1) == today.withDayOfMonth(1) }.sumOf { it.second }), today),
                    savedThisMonth = extra.filter { it.first.withDayOfMonth(1) == today.withDayOfMonth(1) }.sumOf { it.second })
            }
            p.copy(confirmedBills = answers.confirmed, rejectedBills = answers.rejected, dependants = answers.dependants ?: p.dependants,
                userBills = answers.userBills, statedSalary = answers.statedSalary, savingStyle = answers.savingStyle,
                goals = goals, tone = answers.tone ?: p.tone, lockedPlan = lockedPlanFor(p))
        }

    /** Settings → Demo mode on: ~120 sample SMS, stored only in this database with source = demo. */
    suspend fun enterDemo() {
        val file = DemoInbox.load()
        val raw = file.toRawSms()
        val out = SmsPipeline.run(raw)
        db.withTransaction {
            db.txns().deleteDemo(); db.smsSeen().deleteDemo()
            db.smsSeen().insertAll(raw.filter { out.hashes.containsKey(it.id) }.map {
                SmsSeenEntity(smsHash = out.hashes[it.id]!!, sender = it.sender, receivedAt = it.receivedAt.toEpochMilli(),
                    parseStatus = if (out.notUnderstood.contains(it)) "unknown" else "regex", source = "demo")
            })
            db.txns().insertAll(out.events.map { EventMapper.toEntity(it, "demo") })
            db.smsCheck().deleteDemo(); db.smsCheck().insertAll(listOf(demoCheckRow()))
        }
        moveClock(DemoTime.TODAY.toInstant())
        prefs.edit().putBoolean("demo", true).apply()
        demoMode.value = true
    }

    /** Wed 3 Feb, 7 pm: two days before the bike EMI, when the call rings. */
    fun fastForward() = moveClock(DemoTime.FAST_FORWARD.toInstant())

    /** "Exit demo mode" deletes all demo data and returns to phone time. */
    suspend fun exitDemo() {
        db.withTransaction { db.txns().deleteDemo(); db.smsSeen().deleteDemo(); db.smsCheck().deleteDemo() }
        answers.clear()
        clock.reset()
        prefs.edit().putBoolean("demo", false).remove("clockTarget").remove("clockSetAt").apply()
        demoMode.value = false
        tick.value++
    }

    private fun moveClock(to: Instant) {
        clock.moveTo(to)
        prefs.edit().putLong("clockTarget", to.toEpochMilli()).putLong("clockSetAt", System.currentTimeMillis()).apply()
        tick.value++
    }

    /** After a restart, demo time carries on from where it was. */
    private fun restoreDemoClock() {
        if (!prefs.getBoolean("demo", false)) return
        val target = prefs.getLong("clockTarget", 0); val setAt = prefs.getLong("clockSetAt", 0)
        if (target > 0 && setAt > 0) clock.moveTo(Instant.ofEpochMilli(target)) // demo time restarts from the saved moment
    }

    fun refresh() { tick.value++ }

    /** The locked plan of the current pay cycle (keyed by its salary date, found from a quick snapshot without a plan). */
    private fun lockedPlanFor(p: com.againstdefault.bounceguard.engine.Profile): com.againstdefault.bounceguard.engine.PlanChoice? {
        val rows = lastRows ?: return null
        val snap = Snapshot(rows, p, clock)
        val sal = snap.salary ?: return null
        return answers.planChoice(sal.lastDate(snap.today))?.takeIf { it.locked }
    }
    @Volatile private var lastRows: List<com.againstdefault.bounceguard.engine.MoneyEvent>? = null

    /**
     * Reads SMS into the database (spec 6): sender filter, duplicate guard against everything seen before,
     * regex parser. The SMS text is not stored; only the parsed numbers. Returns what was found.
     */
    suspend fun ingest(raw: List<com.againstdefault.bounceguard.engine.RawSms>, source: String = "sms"): SmsPipeline.Output {
        val seen = db.smsSeen().allHashes().toSet()
        val out = SmsPipeline.run(raw, seen)
        db.withTransaction {
            db.smsSeen().insertAll(raw.filter { out.hashes.containsKey(it.id) }.map {
                SmsSeenEntity(smsHash = out.hashes[it.id]!!, sender = it.sender, receivedAt = it.receivedAt.toEpochMilli(),
                    parseStatus = if (out.notUnderstood.contains(it)) "unknown" else "regex", source = source)
            })
            db.txns().insertAll(out.events.map { EventMapper.toEntity(it, source) })
        }
        keepForCheck(out, source) // what the regex can't read waits for the Money Brain, then "Check these"
        return out
    }

    /**
     * Ask → "₹200 cash on auto" (after the user said Yes): a cash spend written as money out of the spending account,
     * so free to spend drops at once. Uses the app clock (demo time too); demo rows go with the demo data. Returns false if no account.
     * "ATM" in the name puts it in the cash category, so it is never a bill or a "new merchant" alert.
     */
    suspend fun logCash(amount: com.againstdefault.bounceguard.engine.Paise, note: String): Boolean {
        val snap = snapshot.value ?: return false
        val acct = com.againstdefault.bounceguard.engine.SpendCheck.spendingAccount(snap, null) ?: return false
        val bal = snap.ledger.latestBalance[acct]?.amount ?: return false
        val e = com.againstdefault.bounceguard.engine.MoneyEvent.AccountTxn(-System.currentTimeMillis(), Instant.now(clock), acct,
            com.againstdefault.bounceguard.engine.Direction.OUT, amount, "CASH ${note.uppercase()} ATM", com.againstdefault.bounceguard.engine.Channel.OTHER, bal - amount)
        db.txns().insertAll(listOf(EventMapper.toEntity(e, if (demoMode.value) "demo" else "voice")))
        tick.value++
        return true
    }

    /**
     * A payment read from a UPI app notification (spec 9). Only the parsed numbers + a hash are stored, never the text.
     * Dropped if a bank SMS already has it (same amount, ±10 min). Lands on the spending account; the balance moves at once
     * (like [logCash]) when it is newer than the last bank balance. In demo mode it is stamped with demo time and goes with the demo data.
     * Returns false when it was a duplicate.
     */
    suspend fun addUpiPayment(p: com.againstdefault.bounceguard.sms.UpiNotificationParser.UpiPayment): Boolean {
        if (db.smsSeen().seen(p.hash)) return false
        val demo = demoMode.value
        val src = if (demo) "demo" else com.againstdefault.bounceguard.sms.UpiNotificationParser.SOURCE
        val at = if (demo) Instant.now(clock) else p.at
        val snap = snapshot.value
        val rows = db.txns().all()
        // the app re-posted the same notification a minute later: same money, same payee, within 2 minutes
        if (rows.any { it.smsId < 0 && it.channel == "UPI" && it.direction == p.direction.name && it.amountPaise == p.amount &&
                it.counterparty.orEmpty().equals(p.payee, ignoreCase = true) && kotlin.math.abs(it.date - at.toEpochMilli()) <= 120_000 }) return false
        val acct = snap?.let { com.againstdefault.bounceguard.engine.SpendCheck.spendingAccount(it, null) }
            ?: rows.lastOrNull { it.type == "txn" && it.smsId >= 0 && it.channel == "UPI" && it.bank != null && it.last4 != null }?.let { com.againstdefault.bounceguard.engine.AccountRef(it.bank!!, it.last4!!) }
            ?: rows.lastOrNull { it.type == "txn" && it.bank != null && it.last4 != null }?.let { com.againstdefault.bounceguard.engine.AccountRef(it.bank!!, it.last4!!) }
            ?: com.againstdefault.bounceguard.engine.AccountRef("UPI", "0000")
        val last = snap?.ledger?.latestBalance?.get(acct)
        val bal = last?.takeIf { !at.isBefore(it.seenAt) }?.amount?.let {
            if (p.direction == com.againstdefault.bounceguard.engine.Direction.OUT) it - p.amount else it + p.amount
        }
        val e = p.copy(at = at).toEvent(acct).copy(balanceAfter = bal)
        db.withTransaction {
            db.smsSeen().insert(SmsSeenEntity(smsHash = p.hash, sender = p.app, receivedAt = at.toEpochMilli(), parseStatus = "regex", source = src))
            db.txns().insertAll(listOf(EventMapper.toEntity(e, src)))
            dropUpiTwins()
        }
        tick.value++
        return true
    }

    /** Call after new bank SMS too: a UPI-notification row whose bank SMS has now arrived stops counting (the SMS wins). */
    suspend fun reconcileUpiNotifs() {
        db.withTransaction { dropUpiTwins() }
    }

    /**
     * UPI-notification rows = negative id + UPI channel; bank-SMS rows = positive id. Rule in [com.againstdefault.bounceguard.sms.UpiDedup].
     * A twin is not deleted but marked type = "upi_dup" with the matched SMS row id in extraPaise, so that SMS never cancels
     * a second payment later. "upi_dup" rows are skipped by [EventMapper.toEvent], so nothing counts them.
     */
    private suspend fun dropUpiTwins() {
        val all = db.txns().all()
        val usedSms = all.filter { it.type == "upi_dup" }.mapNotNull { it.extraPaise }.toSet()
        val rows = all.filter { it.type == "txn" && it.amountPaise != null && it.direction != null }
        fun item(t: TxnEntity) = com.againstdefault.bounceguard.sms.UpiDedup.Item(t.id,
            com.againstdefault.bounceguard.engine.Direction.valueOf(t.direction!!), t.amountPaise!!, Instant.ofEpochMilli(t.date))
        val notifs = rows.filter { it.smsId < 0 && it.channel == "UPI" }.map(::item)
        if (notifs.isEmpty()) return
        val sms = rows.filter { it.smsId >= 0 }.map(::item)
        val pairs = com.againstdefault.bounceguard.sms.UpiDedup.matchTwins(sms, notifs, usedSms)
        val w = db.openHelper.writableDatabase
        pairs.forEach { (notifId, smsId) -> w.execSQL("UPDATE txn SET type = 'upi_dup', extraPaise = $smsId WHERE id = $notifId") }
    }

    // ---------------------------------------------------------------- "Check these" (spec 2.1 / 2.2)
    // Unreadable bank SMS → Money Brain → if still unsure, the user decides. The SMS text is held in memory only
    // (for the Money Brain); the database keeps a short masked preview, deleted as soon as the user decides.

    /** SMS text waiting for the Money Brain, by hash. RAM only: never written anywhere, gone after a restart. */
    private val unreadBodies = java.util.concurrent.ConcurrentHashMap<String, com.againstdefault.bounceguard.engine.RawSms>()

    /** Everything waiting in "Check these", newest first. */
    fun checkThese(): kotlinx.coroutines.flow.Flow<List<SmsCheckEntity>> = db.smsCheck().observeAll()

    private suspend fun keepForCheck(out: SmsPipeline.Output, source: String) {
        if (out.notUnderstood.isEmpty()) return
        val rows = out.notUnderstood.mapNotNull { sms ->
            val hash = out.hashes[sms.id] ?: return@mapNotNull null
            unreadBodies[hash] = sms
            SmsCheckEntity(smsHash = hash, smsId = sms.id, sender = sms.sender, receivedAt = sms.receivedAt.toEpochMilli(),
                preview = SmsMask.preview(sms.body), last4 = SmsMask.last4(sms.body), source = source)
        }
        db.smsCheck().insertAll(rows)
    }

    /** Items the Money Brain has not looked at yet, with their SMS text (only while it is still in memory). */
    suspend fun waitingForBrain(): List<Pair<SmsCheckEntity, com.againstdefault.bounceguard.engine.RawSms>> =
        db.smsCheck().all().filter { !it.brainTried }.mapNotNull { r -> unreadBodies[r.smsHash]?.let { r to it } }

    /**
     * The Money Brain read it (record_transaction, amount checked against the SMS text by the caller): stored like a
     * regex-read SMS, with source and parse status "ai" (demo rows keep source "demo" so they go with the demo data).
     */
    suspend fun saveBrainRead(item: SmsCheckEntity, direction: com.againstdefault.bounceguard.engine.Direction,
                              amount: com.againstdefault.bounceguard.engine.Paise, merchant: String?, balance: com.againstdefault.bounceguard.engine.Paise?) =
        writeCheck(item, direction, amount, merchant, balance, if (item.source == "demo") "demo" else "ai", "ai")

    /** The Money Brain wasn't sure: keep its guess (if any) for the user, and forget the SMS text. */
    suspend fun saveBrainGuess(item: SmsCheckEntity, type: String?, amount: com.againstdefault.bounceguard.engine.Paise?, merchant: String?) {
        db.smsCheck().setGuess(item.id, type, amount, merchant)
        unreadBodies.remove(item.smsHash)
    }

    /** "It's a payment ₹X": the user confirmed it. Written as a normal account debit / credit, then the item goes. */
    suspend fun confirmCheck(item: SmsCheckEntity, direction: com.againstdefault.bounceguard.engine.Direction, amount: com.againstdefault.bounceguard.engine.Paise) =
        writeCheck(item, direction, amount, item.brainMerchant, null, if (item.source == "demo") "demo" else "manual", "manual")

    /** "Not money" (marked ignored) or "Skip" (left unknown): either way the preview is deleted. */
    suspend fun dismissCheck(item: SmsCheckEntity, notMoney: Boolean) {
        db.withTransaction {
            if (notMoney) db.smsCheck().setParseStatus(item.smsHash, "ignored")
            db.smsCheck().delete(item.id)
        }
        unreadBodies.remove(item.smsHash)
    }

    private suspend fun writeCheck(item: SmsCheckEntity, direction: com.againstdefault.bounceguard.engine.Direction, amount: com.againstdefault.bounceguard.engine.Paise,
                                   merchant: String?, balance: com.againstdefault.bounceguard.engine.Paise?, txnSource: String, status: String) {
        val at = Instant.ofEpochMilli(item.receivedAt)
        val acct = checkAccount(item)
        val last = snapshot.value?.ledger?.latestBalance?.get(acct)
        // plain code moves the last known balance, as for UPI notifications; an older SMS leaves the balance alone
        val bal = balance ?: last?.takeIf { !at.isBefore(it.seenAt) }?.amount?.let {
            if (direction == com.againstdefault.bounceguard.engine.Direction.OUT) it - amount else it + amount
        }
        val e = com.againstdefault.bounceguard.engine.MoneyEvent.AccountTxn(item.smsId, at, acct, direction, amount,
            merchant.orEmpty().trim().uppercase(), com.againstdefault.bounceguard.engine.Channel.OTHER, bal)
        db.withTransaction {
            db.txns().insertAll(listOf(EventMapper.toEntity(e, txnSource)))
            db.smsCheck().setParseStatus(item.smsHash, status)
            db.smsCheck().delete(item.id)
        }
        unreadBodies.remove(item.smsHash)
        tick.value++
    }

    /** The account the SMS named (by its last digits), else the spending account, else a new one from the sender. */
    private suspend fun checkAccount(item: SmsCheckEntity): com.againstdefault.bounceguard.engine.AccountRef {
        val known = db.txns().all().filter { it.bank != null && it.last4 != null && it.type in setOf("txn", "bounce") }
            .map { com.againstdefault.bounceguard.engine.AccountRef(it.bank!!, it.last4!!) }.distinct()
        item.last4?.let { d -> (known.firstOrNull { it.last4 == d } ?: known.firstOrNull { it.last4.endsWith(d) || d.endsWith(it.last4) })?.let { return it } }
        if (item.last4 == null) snapshot.value?.let { com.againstdefault.bounceguard.engine.SpendCheck.spendingAccount(it, null) }?.let { return it }
        return com.againstdefault.bounceguard.engine.AccountRef(com.againstdefault.bounceguard.sms.SmsParser.header(item.sender), item.last4 ?: "0000")
    }

    /**
     * Talk-to-Start manual entry (SMS refused or none found): a hand-made account "<bank> ••0000" with the balance the user
     * typed, written as one zero-amount opening-balance row so the ledger knows the account and its balance. Source "manual"
     * (or "demo" in demo mode). Returns the account so salary and bills can point at it.
     */
    suspend fun addManualAccount(bank: String, balance: com.againstdefault.bounceguard.engine.Paise): com.againstdefault.bounceguard.engine.AccountRef {
        val acct = com.againstdefault.bounceguard.engine.AccountRef(bank.trim().ifBlank { "My bank" }.take(20), "0000")
        val e = com.againstdefault.bounceguard.engine.MoneyEvent.AccountTxn(-System.currentTimeMillis(), Instant.now(clock), acct,
            com.againstdefault.bounceguard.engine.Direction.IN, 0, "OPENING BALANCE", com.againstdefault.bounceguard.engine.Channel.OTHER, balance)
        db.txns().insertAll(listOf(EventMapper.toEntity(e, if (demoMode.value) "demo" else "manual")))
        tick.value++
        return acct
    }

    /**
     * Demo "Check these · 1": one odd-format bank SMS the rules can't read, kept only as a masked preview (source demo,
     * deleted on exit). Not in [unreadBodies], so the Money Brain leaves it for the user. Dated before the demo's latest
     * balance, so confirming it doesn't move the EMI story.
     */
    private fun demoCheckRow(): SmsCheckEntity {
        val body = "Acct XX5678 debited by INR 1,250.00 towards POS PURCHASE at RELIANCE SMART on 01-02-27. Not you? Call 1800 1234 -SBI"
        return SmsCheckEntity(smsHash = "demo-check-1", smsId = 900_001L, sender = "VM-SBIINB",
            receivedAt = DemoTime.TODAY.minusDays(2).withHour(13).withMinute(40).toInstant().toEpochMilli(),
            preview = SmsMask.preview(body), last4 = SmsMask.last4(body), source = "demo")
    }
}

/** The short preview kept for "Check these": account and long reference / phone digits masked, at most 200 characters. */
object SmsMask {
    private val ACCT = Regex("""(?i)(\b(?:a/c|acct|account|ac|card)|खाते)(\s*(?:no\.?|number)?\s*[:.\-]?\s*)([x*]*\d[\dx*]*)""")
    private val LONG = Regex("""(?i)(rs\.?|inr|₹)?(\s?)(\d{6,})""")

    fun last4(body: String): String? = ACCT.find(body)?.groupValues?.get(3)?.filter { it.isDigit() }?.takeIf { it.isNotEmpty() }?.takeLast(4)

    fun preview(body: String): String {
        var s = body.replace(Regex("""\s+"""), " ").trim()
        s = ACCT.replace(s) { m -> m.groupValues[1] + m.groupValues[2] + m.groupValues[3].map { if (it.isDigit()) 'X' else it.uppercaseChar() }.joinToString("") }
        s = LONG.replace(s) { m -> if (m.groupValues[1].isNotEmpty()) m.value else m.groupValues[2] + "X".repeat(m.groupValues[3].length) }
        return if (s.length <= 200) s else s.take(199).trimEnd() + "…"
    }
}
