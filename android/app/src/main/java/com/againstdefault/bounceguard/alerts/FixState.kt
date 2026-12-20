package com.againstdefault.bounceguard.alerts

import android.content.Context
import com.againstdefault.bounceguard.engine.Shortfall
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** What the user did about a shortfall, and which alerts already went out (so nothing repeats). */
@Singleton
class FixState @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("bg_fix", Context.MODE_PRIVATE)
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version

    enum class Action { NONE, DONE, NOT_NEEDED }

    fun key(s: Shortfall) = "${s.bill.merchantKey}@${s.due}"

    fun action(s: Shortfall): Action = runCatching { Action.valueOf(prefs.getString("act:${key(s)}", "NONE")!!) }.getOrDefault(Action.NONE)
    /** "Done, I moved it": kept for 24 hours (spec 11.6), then we ask again unless a balance SMS shows it. */
    fun doneAt(s: Shortfall): Long = prefs.getLong("doneAt:${key(s)}", 0)
    fun set(s: Shortfall, a: Action, nowMillis: Long) {
        prefs.edit().putString("act:${key(s)}", a.name).putLong("doneAt:${key(s)}", nowMillis).apply(); _version.value++
        // accuracy check (spec 9): remember the ₹ moved, once per warning, only if marked before the due date
        if (a == Action.DONE && java.time.Instant.ofEpochMilli(nowMillis).atZone(java.time.ZoneId.systemDefault()).toLocalDate().isBefore(s.due))
            prefs.edit().putLong("moved:${key(s)}", s.amount).apply()
    }

    /** Accuracy check (spec 9): warnings sent, warnings the user acted on ("Done, I moved it"), and ₹ moved before the due date. */
    fun warningsSent(): Int = prefs.all.keys.filter { it.startsWith("sent:note:") || it.startsWith("sent:call:") }.map { it.split(":").getOrElse(2) { "" } }.toSet().size
    fun actedOn(): Int = prefs.all.count { (k, v) -> k.startsWith("act:") && v == Action.DONE.name }
    fun movedInTime(): Long = prefs.all.entries.filter { (k, _) -> k.startsWith("moved:") && prefs.getString("act:" + k.removePrefix("moved:"), "") == Action.DONE.name }
        .sumOf { (it.value as? Long) ?: 0L }

    fun sent(tag: String): Boolean = prefs.getBoolean("sent:$tag", false)
    fun markSent(tag: String) { prefs.edit().putBoolean("sent:$tag", true).apply() }

    /** A stored number (first-seen dates, the after-salary reminder time). */
    fun long(key: String): Long = prefs.getLong("n:$key", 0)
    fun setLong(key: String, v: Long) { prefs.edit().putLong("n:$key", v).apply() }

    var callsOn: Boolean
        get() = prefs.getBoolean("callsOn", true)
        set(v) { prefs.edit().putBoolean("callsOn", v).apply(); _version.value++ }

    fun clear() { prefs.edit().clear().apply(); _version.value++ }
}
