package com.againstdefault.bounceguard.sms

import com.againstdefault.bounceguard.ask.Answers
import com.againstdefault.bounceguard.brain.MoneyBrain
import com.againstdefault.bounceguard.data.MoneyRepository
import com.againstdefault.bounceguard.engine.Direction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Spec 2.1 / 2.2: a bank SMS the rules can't read goes to the Money Brain. If it answers record_transaction with an
 * amount that is written in the SMS (the AI never invents numbers), it is stored like a regex-read SMS (status "ai").
 * Otherwise it waits in "Check these" with the Money Brain's guess, for the user to decide.
 */
@Singleton
class SmsBrainReader @Inject constructor(private val repo: MoneyRepository, private val brain: MoneyBrain) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Mutex()
    private val started = AtomicBoolean(false)

    /** Watches "Check these": whatever lands there (live SMS, the 90-day scan) is read as soon as it arrives. */
    fun start() {
        if (!started.compareAndSet(false, true)) return
        scope.launch { repo.checkThese().collect { if (it.any { r -> !r.brainTried }) runCatching { readWaiting() } } }
    }

    suspend fun readWaiting() = lock.withLock {
        val waiting = repo.waitingForBrain()
        if (waiting.isEmpty()) return@withLock
        brain.load()   // no-op once loaded; waits if it is still loading
        val ready = brain.state.value is MoneyBrain.State.Ready
        var stored = false
        for ((item, sms) in waiting) {
            val call = if (ready) runCatching { brain.understand(sms.body, private = true) }.getOrNull()?.takeIf { it.fromModel && it.call.name == "record_transaction" }?.call else null
            val written = Answers.amountsIn(sms.body)
            val amount = call?.paise("amount")?.takeIf { it > 0 && it in written }
            val type = (call?.string("type") ?: call?.string("direction"))?.lowercase()?.takeIf { it == "debit" || it == "credit" }
            val merchant = call?.string("merchant")?.trim()?.takeIf { it.isNotEmpty() }
            val balance = call?.paise("balance")?.takeIf { it in written }
            if (amount != null && type != null) {
                repo.saveBrainRead(item, if (type == "debit") Direction.OUT else Direction.IN, amount, merchant, balance)
                stored = true
            } else {
                repo.saveBrainGuess(item, type, amount, merchant)
            }
        }
        if (stored) repo.reconcileUpiNotifs() // a bank SMS read now wins over its UPI-notification twin, as for regex-read SMS
    }
}
