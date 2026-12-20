package com.againstdefault.bounceguard.data

import android.content.Context
import com.againstdefault.bounceguard.engine.AccountRef
import com.againstdefault.bounceguard.engine.Goal
import com.againstdefault.bounceguard.engine.Profile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Talk-to-Start answers (spec 9). Kept on the phone only; skipped answers stay null ("unknown", never red). */
@Singleton
class ProfileStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("bg_profile", Context.MODE_PRIVATE)
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version

    var onboarded: Boolean
        get() = prefs.getBoolean("onboarded", false)
        set(v) { prefs.edit().putBoolean("onboarded", v).apply(); _version.value++ }

    private fun json() = JSONObject(prefs.getString("answers", "{}")!!)
    private fun save(j: JSONObject) { prefs.edit().putString("answers", j.toString()).apply(); _version.value++ }
    fun set(key: String, value: Any?) = save(json().apply { if (value == null) remove(key) else put(key, value) })
    fun get(key: String): Any? = json().opt(key)?.takeIf { it != JSONObject.NULL }
    fun has(key: String) = json().has(key)

    fun nickname(a: AccountRef): String? = get("nick:$a") as? String
    fun bankApp(a: AccountRef): String? = get("app:$a") as? String

    /** Answers laid over a base profile (the demo persona or an empty one). */
    fun apply(p: Profile): Profile {
        val j = json()
        fun int(k: String) = if (j.has(k)) j.optInt(k) else null
        fun bool(k: String) = if (j.has(k)) j.optBoolean(k) else null
        fun str(k: String) = if (j.has(k)) j.optString(k) else null
        var out = p.copy(
            language = str("language") ?: p.language,
            age = int("age") ?: p.age, job = str("job") ?: p.job, dependants = int("dependants") ?: p.dependants,
            hasHealthCover = bool("health_ins") ?: p.hasHealthCover, hasTermCover = bool("term_ins") ?: p.hasTermCover,
            investsMonthly = bool("invests_monthly") ?: p.investsMonthly, tone = str("tone") ?: p.tone,
            rent = if (j.has("rent")) j.optLong("rent").takeIf { it > 0 } else p.rent,
            salaryFix = if (j.has("salary_fix")) j.optLong("salary_fix").takeIf { it > 0 } else p.salaryFix,
            salaryFixFor = if (j.has("salary_fix_for")) LocalDate.ofEpochDay(j.optLong("salary_fix_for")) else p.salaryFixFor,
        )
        if (j.has("goal_name")) {
            val name = j.getString("goal_name")
            fun same(o: Goal) = o.name.equals(name, true) || o.name.split(" ").first().equals(name.split(" ").first(), true)
            val old = out.goals.firstOrNull(::same)
            // the same goal said again keeps what was already saved towards it
            val g = (old ?: Goal(name, 0, 0, LocalDate.ofEpochDay(j.optLong("goal_by")), 0)).copy(
                target = j.optLong("goal_target").takeIf { it > 0 } ?: old?.target ?: 0, byDate = LocalDate.ofEpochDay(j.optLong("goal_by")))
            out = out.copy(goals = listOf(g) + out.goals.filterNot(::same))
        }
        return out
    }

    fun clear() { prefs.edit().clear().apply(); _version.value++ }
}
