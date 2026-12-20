package com.againstdefault.bounceguard.alerts

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import com.againstdefault.bounceguard.data.MoneyRepository
import com.againstdefault.bounceguard.engine.AlertLevel
import com.againstdefault.bounceguard.engine.MovableClock
import com.againstdefault.bounceguard.engine.Snapshot
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.LocalTime
import javax.inject.Inject
import com.againstdefault.bounceguard.ui.i18n.tr
import javax.inject.Singleton

/**
 * Watches every new snapshot and escalates a shortfall (spec 11.3.5): card → notification → call → final.
 * Also sets an alarm for the next moment the level can change (7 pm two days before, 7 am on the due day).
 */
@Singleton
class AlertWatcher @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repo: MoneyRepository,
    private val fix: FixState,
    private val answers: com.againstdefault.bounceguard.data.BillAnswers,
    private val clock: MovableClock,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun start() {
        Notifier.channels(context)
        // only new snapshots can raise an alert; user actions (done, not needed) only ever silence one
        scope.launch { repo.snapshot.filterNotNull().collect { evaluate(it) } }
    }

    private fun evaluate(s: Snapshot) {
        salaryArrived(s)
        demoSalaryPlan(s)
        runCatching { coach(s) }
        if (!repo.demoMode.value) scheduleCoach(s)
        val sf = s.forecast.shortfalls.firstOrNull() ?: return
        val key = fix.key(sf)
        val action = fix.action(sf)
        if (action == FixState.Action.NOT_NEEDED) return
        if (action == FixState.Action.DONE && System.currentTimeMillis() - fix.doneAt(sf) < 24 * 3600_000L) return
        val today = s.today
        val calledToday = fix.sent("call:$key:$today")
        val level = s.shortfallLevel(fix.callsOn, calledToday)?.second ?: return
        val lang = s.profile.language
        when (level) {
            AlertLevel.NOTIFICATION, AlertLevel.FINAL -> {
                val tag = "note:$key:$level:$today"
                if (!fix.sent(tag)) {
                    val (t, b) = AlertTexts.notification(lang, sf, s.forecast.fix)
                    if (Notifier.shortfall(context, t, b)) fix.markSent(tag) // only once it really showed
                }
            }
            AlertLevel.CALL -> {
                fix.markSent("call:$key:$today")
                ring(sf.bill.name)
            }
            else -> Unit
        }
        if (!repo.demoMode.value) scheduleNext(s)
    }

    private fun ring(billName: String) {
        val foreground = ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        if (foreground) context.startActivity(Intent(context, CallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        else { com.againstdefault.bounceguard.widget.WidgetSync.applyLanguage(context); Notifier.call(context, com.againstdefault.bounceguard.ui.i18n.tr("{0} · tap to hear the alert", com.againstdefault.bounceguard.ui.i18n.tr(billName))) }
    }

    /**
     * A new salary SMS (spec 13): the plan notice now, and each if-then rule 1 hour after the salary SMS.
     * Only for a salary seen in the last day, so old salaries in the history don't ring.
     */
    private fun salaryArrived(s: Snapshot) {
        val credit = s.ledger.txns.lastOrNull { it.direction == com.againstdefault.bounceguard.engine.Direction.IN && "SALARY" in it.counterparty.uppercase() } ?: return
        if (credit.smsId == answers.salaryHandled) return
        if (java.time.Duration.between(credit.at, s.now.atZone(clock.zone).toInstant()).toHours() > 24) return
        answers.salaryHandled = credit.smsId
        com.againstdefault.bounceguard.widget.WidgetSync.applyLanguage(context)
        Notifier.salaryPlan(context, com.againstdefault.bounceguard.ui.i18n.tr("Salary {0} is in.", com.againstdefault.bounceguard.engine.Money.whole(credit.amount)), com.againstdefault.bounceguard.ui.i18n.tr("Here's a plan: give every rupee a job."))
        answers.rules.filter { it.enabled }.forEachIndexed { i, r ->
            scheduleRule(r.text, clock.toSystem(credit.at.plusSeconds(3600)).toEpochMilli(), 10 + i)
        }
    }

    /**
     * Demo only: the demo salary is two days old, so [salaryArrived] never rings. After Fast-forward (demo time at or past
     * Wed 3 Feb 7 pm) the plan notice goes out once; Fast-forward clears FixState, so each tap shows it again.
     */
    private fun demoSalaryPlan(s: Snapshot) {
        if (!repo.demoMode.value || s.now.isBefore(com.againstdefault.bounceguard.engine.DemoTime.FAST_FORWARD.toLocalDateTime())) return
        val tag = "salary:demo"
        if (fix.sent(tag)) return
        val credit = s.ledger.txns.lastOrNull { it.direction == com.againstdefault.bounceguard.engine.Direction.IN && "SALARY" in it.counterparty.uppercase() } ?: return
        com.againstdefault.bounceguard.widget.WidgetSync.applyLanguage(context)
        if (Notifier.salaryPlan(context, tr("Salary {0} is in.", com.againstdefault.bounceguard.engine.Money.whole(credit.amount)), tr("Here's a plan: give every rupee a job."))) fix.markSent(tag)
    }

    fun scheduleRule(text: String, atMillis: Long, code: Int = 10) {
        val pi = PendingIntent.getBroadcast(context, code, Intent(context, AlertAlarmReceiver::class.java).putExtra("rule", text), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        context.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, maxOf(atMillis, System.currentTimeMillis() + 5_000), pi)
    }

    /** "Remind me tonight": the shortfall notification again at 8 pm (in demo time). */
    fun remindTonight() {
        val s = repo.snapshot.value ?: return
        val at8 = LocalDateTime.of(s.today, LocalTime.of(20, 0)).let { if (it.isAfter(s.now)) it else s.now.plusMinutes(1) }
        val at = clock.toSystem(at8.atZone(clock.zone).toInstant()).toEpochMilli()
        val pi = PendingIntent.getBroadcast(context, 2, Intent(context, AlertAlarmReceiver::class.java).putExtra("remind", true), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        context.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    /** Waits for the first snapshot: the alarm may have just started the app (cold process). */
    fun postReminder() {
        scope.launch {
            val s = repo.snapshot.filterNotNull().first()
            val sf = s.forecast.shortfalls.firstOrNull() ?: return@launch
            val (t, b) = AlertTexts.notification(s.profile.language, sf, s.forecast.fix)
            Notifier.shortfall(context, t, b)
        }
    }

    /** Next check: 7 pm two days before, 7 am on the due day, or 9 am tomorrow. In demo time, converted to phone time. */
    private fun scheduleNext(s: Snapshot) {
        val sf = s.forecast.shortfalls.firstOrNull() ?: return
        val now = s.now
        val candidates = listOf(
            LocalDateTime.of(sf.due.minusDays(2), LocalTime.of(19, 0)),
            LocalDateTime.of(sf.due, LocalTime.of(7, 0)),
            LocalDateTime.of(now.toLocalDate().plusDays(1), LocalTime.of(9, 0)),
        ).filter { it.isAfter(now) }
        val next = candidates.minOrNull() ?: return
        val at = clock.toSystem(next.atZone(clock.zone).toInstant()).toEpochMilli()
        wakeAt(0, at)
    }

    /** Exact alarm when allowed, else a normal one. No extras = wake up and re-check (the receiver's refresh). */
    private fun wakeAt(code: Int, atMillis: Long, intent: Intent = Intent(context, AlertAlarmReceiver::class.java)) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(context, code, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        if (android.os.Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
    }

    private fun millis(t: LocalDateTime) = clock.toSystem(t.atZone(clock.zone).toInstant()).toEpochMilli()

    // ------------------------------------------------------------ coach reminders (spec 5.1, 7, 8)
    // Request codes: 50 = next Sunday 7 pm (check-in), 51 = tomorrow 9 am (daily reminders), 52 = salary-day morning (call screen).
    // Notification ids 20-25 (Notifier.ID_CHECKIN ... ID_STILL_USING). Each reminder goes out once (FixState tags).

    /** Wake-ups for the reminders: the Sunday 7 pm check-in and a daily 9 am check. */
    private fun scheduleCoach(s: Snapshot) {
        wakeAt(50, millis(com.againstdefault.bounceguard.engine.GoalMath.lastCheckin(s.now).plusWeeks(1)))
        wakeAt(51, millis(LocalDateTime.of(s.today, LocalTime.of(9, 0)).let { if (it.isAfter(s.now)) it else it.plusDays(1) }))
    }

    /** Posts the reminders due today. Nothing rings in quiet hours (9 pm to 8 am). */
    private fun coach(s: Snapshot) {
        if (s.isEmpty || s.now.hour < 8 || s.now.hour >= 21) return
        com.againstdefault.bounceguard.widget.WidgetSync.applyLanguage(context)
        val today = s.today
        fun once(tag: String, post: () -> Boolean) { if (!fix.sent(tag) && post()) fix.markSent(tag) }
        val g = s.profile.goals.firstOrNull { !com.againstdefault.bounceguard.engine.GoalMath.reached(it) }
        val goalName = g?.let { tr(it.name) }
        val goalWeek = g?.let { com.againstdefault.bounceguard.engine.UserMoney.weekly(com.againstdefault.bounceguard.engine.GoalMath.monthlyNeeded(it, today)) } ?: 0
        val salaryDay = s.salary?.lastDate(today) == today

        // 1. Sunday 7 pm check-in (spec 8)
        if (today.dayOfWeek == java.time.DayOfWeek.SUNDAY && s.now.hour >= 19) once("checkin:$today") {
            Notifier.coach(context, Notifier.ID_CHECKIN, tr("Sunday check-in"),
                if (goalName != null) tr("Your 30-second week: spending, {0} and next week's bills. Tap to listen.", goalName)
                else tr("Your 30-second week: spending and next week's bills. Tap to listen."), "checkin")
        }
        // 2. Fresh start: salary day, the 1st, festivals (spec 7)
        val fresh = com.againstdefault.bounceguard.engine.FreshStart.reason(today, s.salary?.lastDate(today))
        fresh?.let { why ->
            once("fresh:$today") {
                Notifier.coach(context, Notifier.ID_FRESH, tr("{0}, fresh start", tr(why)),
                    if (goalName != null && goalWeek > 0) tr("A good day to start again: put {0} aside for {1} this week.", com.againstdefault.bounceguard.engine.Money.whole(goalWeek), goalName)
                    else tr("A good day to start again: look at this month's plan."), "plan")
            }
        }
        // 3. Goal reminder, always naming the goal: on salary day, and on Monday if last week's saving was short (spec 8).
        //    Not on a fresh-start day: that notice already names the goal and the amount.
        if (g != null && goalWeek > 0 && (fresh == null || goalName == null)) {
            val behind = today.dayOfWeek == java.time.DayOfWeek.MONDAY && g.savedBetween(today.minusDays(7), today) < goalWeek
            if (salaryDay || behind) once("goal:$today") {
                Notifier.coach(context, Notifier.ID_GOAL, tr("Goal reminder"), tr("{0}: put {1} aside this week", goalName, com.againstdefault.bounceguard.engine.Money.whole(goalWeek)), "plan")
            }
        }
        // 4. Bills (spec 5.1): free trial 2 days before it turns paid, price hike once, "still using it?" every 90 days
        s.billEngine.trials.filter { !it.turnsPaidOn.isBefore(today) && !it.turnsPaidOn.isAfter(today.plusDays(2)) }.forEach { t ->
            once("trial:${t.merchantKey}:${t.turnsPaidOn}") {
                Notifier.coach(context, Notifier.ID_TRIAL, tr("Free trial ends soon"),
                    t.paidAmount?.let { paid -> tr("{0} turns paid on {1}: {2}. Cancel before then if you don't want it.", tr(t.name), com.againstdefault.bounceguard.ui.Fmt.dm(t.turnsPaidOn), com.againstdefault.bounceguard.engine.Money.whole(paid)) }
                    ?: tr("{0} turns paid on {1}. Cancel before then if you don't want it.", tr(t.name), com.againstdefault.bounceguard.ui.Fmt.dm(t.turnsPaidOn)))
            }
        }
        s.bills.filter { it.priceUp && it.lastPaid?.isBefore(today.minusDays(30)) == false }.forEach { b ->
            once("hike:${b.merchantKey}:${b.amount}") {
                Notifier.coach(context, Notifier.ID_HIKE, tr("Price went up"),
                    tr("{0} went up from {1} to {2}.", tr(b.name), com.againstdefault.bounceguard.engine.Money.whole(b.previousAmount ?: 0), com.againstdefault.bounceguard.engine.Money.whole(b.amount)))
            }
        }
        if (!repo.demoMode.value) {
            val subs = s.bills.filter { it.kind == com.againstdefault.bounceguard.engine.BillKind.SUBSCRIPTION }
            val due = subs.filter { b ->
                val seen = fix.long("seen:${b.merchantKey}").takeIf { it > 0 } ?: today.toEpochDay().also { fix.setLong("seen:${b.merchantKey}", it) }
                val days = today.toEpochDay() - seen
                days >= 90 && !fix.sent("using:${b.merchantKey}:${days / 90}")
            }
            if (due.isNotEmpty() && Notifier.coach(context, Notifier.ID_STILL_USING, tr("Still using these?"),
                    tr("{0}. If not, cancel and keep the money.", due.joinToString(", ") { tr(it.name) }))) {
                due.forEach { b -> fix.markSent("using:${b.merchantKey}:${(today.toEpochDay() - fix.long("seen:${b.merchantKey}")) / 90}") }
            }
        }
    }

    /** Call screen "Remind me after salary": the shortfall notice again at 9 am on the next salary day (code 52). */
    fun remindAfterSalary(): Boolean {
        val s = repo.snapshot.value ?: return false
        val day = s.salary?.nextDate(s.today) ?: return false
        val at = LocalDateTime.of(day, LocalTime.of(9, 0)).let { if (it.isAfter(s.now)) it else s.now.plusMinutes(1) }
        val ms = millis(at)
        fix.setLong("afterSalaryAt", ms)
        wakeAt(52, ms, Intent(context, AlertAlarmReceiver::class.java).putExtra("remind", true))
        return true
    }

    /** After a reboot all alarms are gone: re-check now (that re-arms 0, 50, 51) and re-arm the salary-day reminder. */
    fun afterBoot() {
        repo.refresh()
        val at = fix.long("afterSalaryAt")
        if (at > System.currentTimeMillis()) wakeAt(52, at, Intent(context, AlertAlarmReceiver::class.java).putExtra("remind", true))
    }
}

/** Re-sets the alarms after the phone restarts (they are lost on reboot). */
@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {
    @Inject lateinit var watcher: AlertWatcher
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == "android.intent.action.MY_PACKAGE_REPLACED") watcher.afterBoot()
    }
}

/** Wakes the app at the scheduled time; the watcher then re-checks with a fresh snapshot. */
@AndroidEntryPoint
class AlertAlarmReceiver : BroadcastReceiver() {
    @Inject lateinit var repo: MoneyRepository
    @Inject lateinit var watcher: AlertWatcher
    override fun onReceive(context: Context, intent: Intent) {
        when {
            intent.hasExtra("rule") -> Notifier.rule(context, intent.getStringExtra("rule").orEmpty())
            intent.hasExtra("done") -> androidx.core.app.NotificationManagerCompat.from(context).cancel(intent.getIntExtra("done", 0))
            intent.getBooleanExtra("remind", false) -> watcher.postReminder()
            else -> repo.refresh()
        }
    }
}
