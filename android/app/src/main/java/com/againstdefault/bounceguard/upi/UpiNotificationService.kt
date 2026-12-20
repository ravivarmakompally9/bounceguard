package com.againstdefault.bounceguard.upi

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import com.againstdefault.bounceguard.data.MoneyRepository
import com.againstdefault.bounceguard.sms.UpiNotificationParser
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

/**
 * Reads payment notifications from UPI apps only (Google Pay, PhonePe, Paytm, BHIM), with the user's permission.
 * Small UPI payments often get no bank SMS. The text is parsed on the phone and thrown away; only the numbers are kept.
 */
@AndroidEntryPoint
class UpiNotificationService : NotificationListenerService() {
    @Inject lateinit var repo: MoneyRepository
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val n = sbn ?: return
        if (n.packageName !in UpiNotificationParser.APPS) return
        val notif = n.notification ?: return
        if (notif.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val ex = notif.extras ?: return
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        val payment = UpiNotificationParser.parse(UpiNotificationParser.Notif(n.packageName, title, text, Instant.ofEpochMilli(n.postTime))) ?: return
        scope.launch { runCatching { repo.addUpiPayment(payment) } }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        fun isGranted(ctx: Context): Boolean = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
        fun openSettings(ctx: Context) {
            ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
