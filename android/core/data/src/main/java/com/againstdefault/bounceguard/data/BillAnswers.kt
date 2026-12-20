package com.againstdefault.bounceguard.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** The user's answers on the Bills screens, remembered on the phone (spec 11.3.1 step 6, 11.3.8). */
@Singleton
class BillAnswers @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("bg_bills", Context.MODE_PRIVATE)
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version
    private fun set(k: String) = prefs.getStringSet(k, emptySet())!!.toSet()
    private fun add(k: String, v: String) { prefs.edit().putStringSet(k, set(k) + v).apply(); _version.value++ }

    val confirmed get() = set("confirmed")
    val rejected get() = set("rejected")
    fun confirm(key: String) = add("confirmed", key)
    fun reject(key: String) = add("rejected", key)

    /** "Who charged me?": the user knows this debit. */
    fun knows(key: String) = key in set("known")
    fun markKnown(key: String) = add("known", key)
    fun disowned(key: String) = key in set("disowned")
    fun markDisowned(key: String) = add("disowned", key)

    /** "Still using it?" is asked again 90 days after the last answer. */
    fun stillUsingDue(key: String, today: LocalDate): Boolean {
        val at = prefs.getLong("using:$key", -1L)
        return at < 0 || today.toEpochDay() - at >= 90
    }
    fun answeredStillUsing(key: String, today: LocalDate) { prefs.edit().putLong("using:$key", today.toEpochDay()).apply(); _version.value++ }

    fun trialEnd(key: String): LocalDate? = prefs.getLong("trial:$key", -1L).takeIf { it >= 0 }?.let(LocalDate::ofEpochDay)
    fun setTrialEnd(key: String, d: LocalDate) { prefs.edit().putLong("trial:$key", d.toEpochDay()).apply(); _version.value++ }

    /** "People who depend on you" from the Health screen (changes buffer and insurance targets). */
    var dependants: Int?
        get() = prefs.getInt("dependants", -1).takeIf { it >= 0 }
        set(v) { prefs.edit().putInt("dependants", v ?: -1).apply(); _version.value++ }

    // ---- Goals (spec 14): new goals, Sunday "money aside" answers, photo and coach tone ----
    data class NewGoal(val name: String, val target: Long, val byEpochDay: Long)

    val addedGoals: List<NewGoal> get() = runCatching {
        val a = org.json.JSONArray(prefs.getString("goals", "[]")); (0 until a.length()).map { i ->
            a.getJSONObject(i).let { NewGoal(it.getString("n"), it.getLong("t"), it.getLong("d")) } }
    }.getOrDefault(emptyList())
    fun addGoal(g: NewGoal) {
        val a = org.json.JSONArray(prefs.getString("goals", "[]"))
        a.put(org.json.JSONObject().put("n", g.name).put("t", g.target).put("d", g.byEpochDay))
        prefs.edit().putString("goals", a.toString()).apply(); _version.value++
    }

    /** (epochDay, paise) answers per goal. */
    fun saves(goal: String): List<Pair<Long, Long>> = runCatching {
        val a = org.json.JSONArray(prefs.getString("saves:$goal", "[]")); (0 until a.length()).map { i -> a.getJSONArray(i).let { it.getLong(0) to it.getLong(1) } }
    }.getOrDefault(emptyList())
    fun addSave(goal: String, day: LocalDate, paise: Long) {
        val a = org.json.JSONArray(prefs.getString("saves:$goal", "[]")); a.put(org.json.JSONArray().put(day.toEpochDay()).put(paise))
        prefs.edit().putString("saves:$goal", a.toString()).putLong("asked:$goal", day.toEpochDay()).apply(); _version.value++
    }
    /** The month's "Did you put money aside?" was answered (yes, some or no). */
    fun answeredThisMonth(goal: String, today: LocalDate): Boolean =
        prefs.getLong("asked:$goal", -1).takeIf { it >= 0 }?.let { LocalDate.ofEpochDay(it).withDayOfMonth(1) == today.withDayOfMonth(1) } == true
    fun answerNo(goal: String, today: LocalDate) { prefs.edit().putLong("asked:$goal", today.toEpochDay()).apply(); _version.value++ }

    fun photo(goal: String): String? = prefs.getString("photo:$goal", null)
    fun setPhoto(goal: String, uri: String) { prefs.edit().putString("photo:$goal", uri).apply(); _version.value++ }

    var tone: String?
        get() = prefs.getString("tone", null)
        set(v) { prefs.edit().putString("tone", v).apply(); _version.value++ }

    // ---- Salary-Day Plan (spec 13): choices per salary date, and if-then reminder rules ----
    fun planChoice(salaryDay: LocalDate): com.againstdefault.bounceguard.engine.PlanChoice? = prefs.getString("plan:$salaryDay", null)?.let {
        val j = org.json.JSONObject(it)
        com.againstdefault.bounceguard.engine.PlanChoice(j.optLong("goal", -1).takeIf { v -> v >= 0 }, j.optLong("buffer", -1).takeIf { v -> v >= 0 }, j.optBoolean("locked"))
    }
    fun setPlanChoice(salaryDay: LocalDate, c: com.againstdefault.bounceguard.engine.PlanChoice) {
        val j = org.json.JSONObject().put("locked", c.locked); c.goalPot?.let { j.put("goal", it) }; c.bufferPot?.let { j.put("buffer", it) }
        prefs.edit().putString("plan:$salaryDay", j.toString()).apply(); _version.value++
    }

    data class Rule(val id: Long, val text: String, val amount: Long?, val enabled: Boolean)
    val rules: List<Rule> get() = runCatching {
        val a = org.json.JSONArray(prefs.getString("rules", "[]")); (0 until a.length()).map { i -> a.getJSONObject(i).let {
            Rule(it.getLong("id"), it.getString("text"), it.optLong("amount", -1).takeIf { v -> v >= 0 }, it.optBoolean("on", true)) } }
    }.getOrDefault(emptyList())
    private fun saveRules(r: List<Rule>) {
        val a = org.json.JSONArray(); r.forEach { a.put(org.json.JSONObject().put("id", it.id).put("text", it.text).put("on", it.enabled).apply { it.amount?.let { v -> put("amount", v) } }) }
        prefs.edit().putString("rules", a.toString()).apply(); _version.value++
    }
    fun addRule(text: String, amount: Long?) = saveRules(rules + Rule(System.currentTimeMillis(), text, amount, true))
    fun toggleRule(id: Long) = saveRules(rules.map { if (it.id == id) it.copy(enabled = !it.enabled) else it })
    /** The salary (by its SMS id) whose plan notice and reminders were already sent. */
    var salaryHandled: Long
        get() = prefs.getLong("salaryHandled", -1)
        set(v) { prefs.edit().putLong("salaryHandled", v).apply() }

    // ---- the user's own money facts (Bills tab "Add a bill", Goals tab money profile); cleared with the rest

    val userBills: List<com.againstdefault.bounceguard.engine.UserBill> get() = runCatching {
        val a = org.json.JSONArray(prefs.getString("userBills", "[]"))
        (0 until a.length()).map { i -> a.getJSONObject(i).let { j ->
            com.againstdefault.bounceguard.engine.UserBill(
                j.getLong("id"), j.getString("name"), com.againstdefault.bounceguard.engine.BillKind.valueOf(j.getString("kind")),
                j.getLong("amount"), j.getInt("day"),
                if (j.has("bank")) com.againstdefault.bounceguard.engine.AccountRef(j.getString("bank"), j.getString("last4")) else null,
                java.time.LocalDate.ofEpochDay(j.getLong("added")),
            )
        } }
    }.getOrDefault(emptyList())

    fun addUserBill(b: com.againstdefault.bounceguard.engine.UserBill) {
        val a = org.json.JSONArray(prefs.getString("userBills", "[]"))
        val j = org.json.JSONObject().put("id", b.id).put("name", b.name).put("kind", b.kind.name).put("amount", b.amount).put("day", b.day)
            .put("added", b.addedOn.toEpochDay())
        b.account?.let { j.put("bank", it.bank).put("last4", it.last4) }
        a.put(j); prefs.edit().putString("userBills", a.toString()).apply(); _version.value++
    }

    fun removeUserBill(id: Long) {
        val a = org.json.JSONArray(prefs.getString("userBills", "[]")); val out = org.json.JSONArray()
        for (i in 0 until a.length()) a.getJSONObject(i).let { if (it.getLong("id") != id) out.put(it) }
        prefs.edit().putString("userBills", out.toString()).apply(); _version.value++
    }

    var statedSalary: com.againstdefault.bounceguard.engine.StatedSalary?
        get() = prefs.getString("statedSalary", null)?.let { runCatching { org.json.JSONObject(it) }.getOrNull() }?.let { j ->
            com.againstdefault.bounceguard.engine.StatedSalary(j.getLong("amount"), j.getInt("day"),
                if (j.has("bank")) com.againstdefault.bounceguard.engine.AccountRef(j.getString("bank"), j.getString("last4")) else null)
        }
        set(v) {
            prefs.edit().apply {
                if (v == null) remove("statedSalary") else putString("statedSalary", org.json.JSONObject().put("amount", v.amount).put("day", v.day)
                    .apply { v.account?.let { put("bank", it.bank).put("last4", it.last4) } }.toString())
            }.apply(); _version.value++
        }

    var savingStyle: com.againstdefault.bounceguard.engine.SavingStyle?
        get() = prefs.getString("savingStyle", null)?.let { runCatching { com.againstdefault.bounceguard.engine.SavingStyle.valueOf(it) }.getOrNull() }
        set(v) { prefs.edit().putString("savingStyle", v?.name).apply(); _version.value++ }

    fun clear() { prefs.edit().clear().apply(); _version.value++ }
}
