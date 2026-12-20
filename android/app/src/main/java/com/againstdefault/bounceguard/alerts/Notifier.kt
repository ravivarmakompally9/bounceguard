package com.againstdefault.bounceguard.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import com.againstdefault.bounceguard.MainActivity
import com.againstdefault.bounceguard.R

/** Local notifications only. Nothing leaves the phone. */
object Notifier {
    const val CH_ALERTS = "alerts"
    /** v2: the old "call" channel had no sound, and channel sound can't change after creation. "call" is left unused. */
    const val CH_CALL = "call"
    const val ID_SHORTFALL = 10
    const val ID_CALL = 11

    fun channels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_ALERTS, "Bill warnings", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "When an account is short before a bill"
        })
        nm.createNotificationChannel(NotificationChannel(CH_CALL, "BounceGuard calls", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "The local call two days before an EMI, card or insurance bill"
            // silent channel: the call screen plays its own ringtone (a channel sound would ring twice)
            setSound(null, null)
        })
        nm.createNotificationChannel(NotificationChannel(CH_COACH, "Reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Sunday check-in, goal, fresh-start and bill reminders"
        })
    }

    private fun allowed(context: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun openApp(context: Context, screen: String) = PendingIntent.getActivity(
        context, screen.hashCode(), Intent(context, MainActivity::class.java).putExtra("screen", screen).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** @return false if notifications are not allowed (then we try again on the next check). */
    fun shortfall(context: Context, title: String, text: String): Boolean {
        if (!allowed(context)) return false
        val n = NotificationCompat.Builder(context, CH_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_shield).setColor(0xFF6C2BD9.toInt())
            .setContentTitle(title).setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH).setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(openApp(context, "fix")).setAutoCancel(true).build()
        NotificationManagerCompat.from(context).notify(ID_SHORTFALL, n)
        return true
    }

    /** CallStyle notification with a full-screen intent; if full-screen is refused it is a loud heads-up. */
    fun call(context: Context, subtitle: String) {
        if (!allowed(context)) return
        val full = PendingIntent.getActivity(context, 1, Intent(context, CallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val caller = Person.Builder().setName("BounceGuard").setImportant(true).build()
        val n = NotificationCompat.Builder(context, CH_CALL)
            .setSmallIcon(R.drawable.ic_stat_shield).setColor(0xFF6C2BD9.toInt())
            .setStyle(NotificationCompat.CallStyle.forIncomingCall(caller, full, full))
            .setContentText(subtitle).setCategory(NotificationCompat.CATEGORY_CALL).setPriority(NotificationCompat.PRIORITY_MAX)
            .setFullScreenIntent(full, true).setOngoing(true).setTimeoutAfter(60_000).build()
        NotificationManagerCompat.from(context).notify(ID_CALL, n)
    }

    fun cancelCall(context: Context) = NotificationManagerCompat.from(context).cancel(ID_CALL)

    const val ID_PLAN = 12
    const val ID_RULE = 13

    /** "Salary ₹42,000 is in. Here's a plan." (spec 13.2 step 1) */
    fun salaryPlan(context: Context, title: String, text: String): Boolean {
        if (!allowed(context)) return false
        val n = NotificationCompat.Builder(context, CH_ALERTS).setSmallIcon(R.drawable.ic_stat_shield).setColor(0xFF6C2BD9.toInt())
            .setContentTitle(title).setContentText(text).setContentIntent(openApp(context, "plan")).setAutoCancel(true).build()
        NotificationManagerCompat.from(context).notify(ID_PLAN, n); return true
    }

    /** If-then reminder with a Done button (spec 13.3). */
    fun rule(context: Context, text: String) {
        if (!allowed(context)) return
        com.againstdefault.bounceguard.widget.WidgetSync.applyLanguage(context)
        val done = PendingIntent.getBroadcast(context, 3, Intent(context, AlertAlarmReceiver::class.java).putExtra("done", ID_RULE), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(context, CH_ALERTS).setSmallIcon(R.drawable.ic_stat_shield).setColor(0xFF6C2BD9.toInt())
            .setContentTitle(com.againstdefault.bounceguard.ui.i18n.tr("Salary reminder")).setContentText(com.againstdefault.bounceguard.ui.i18n.tr("Time to {0}.", com.againstdefault.bounceguard.ui.i18n.tr(text))).setContentIntent(openApp(context, "plan"))
            .addAction(0, com.againstdefault.bounceguard.ui.i18n.tr("Done"), done).setAutoCancel(true).build()
        NotificationManagerCompat.from(context).notify(ID_RULE, n)
    }

    const val CH_COACH = "coach"
    const val ID_CHECKIN = 20
    const val ID_GOAL = 21
    const val ID_FRESH = 22
    const val ID_TRIAL = 23
    const val ID_HIKE = 24
    const val ID_STILL_USING = 25

    /** A plain reminder (check-in, goal, fresh start, bills). Texts are already in the app language. */
    fun coach(context: Context, id: Int, title: String, text: String, screen: String = "home"): Boolean {
        if (!allowed(context)) return false
        val n = NotificationCompat.Builder(context, CH_COACH).setSmallIcon(R.drawable.ic_stat_shield).setColor(0xFF6C2BD9.toInt())
            .setContentTitle(title).setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER).setContentIntent(openApp(context, screen)).setAutoCancel(true).build()
        NotificationManagerCompat.from(context).notify(id, n); return true
    }
}
