package com.againstdefault.bounceguard.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.againstdefault.bounceguard.data.MoneyRepository
import com.againstdefault.bounceguard.engine.RawSms
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

/** History read (spec 6.2 step 1): the last 90 days of SMS from the phone's inbox. Read only; never written. */
object SmsInbox {
    fun last90Days(context: Context): List<RawSms> {
        val since = System.currentTimeMillis() - 90L * 24 * 3600 * 1000
        val out = mutableListOf<RawSms>()
        context.contentResolver.query(Telephony.Sms.Inbox.CONTENT_URI, arrayOf(Telephony.Sms._ID, Telephony.Sms.ADDRESS, Telephony.Sms.DATE, Telephony.Sms.BODY),
            "${Telephony.Sms.DATE} >= ?", arrayOf(since.toString()), "${Telephony.Sms.DATE} ASC")?.use { c ->
            while (c.moveToNext()) out += RawSms(c.getLong(0), c.getString(1).orEmpty(), Instant.ofEpochMilli(c.getLong(2)), c.getString(3).orEmpty())
        }
        return out
    }
}

/** Live read (spec 6.2 step 2): each new SMS goes through the same pipeline as the history. */
@AndroidEntryPoint
class SmsReceiver : BroadcastReceiver() {
    @Inject lateinit var repo: MoneyRepository
    @Inject lateinit var brainReader: SmsBrainReader
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val msgs = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        val sender = msgs.firstOrNull()?.originatingAddress.orEmpty()
        val body = msgs.joinToString("") { it.messageBody.orEmpty() }
        val at = msgs.firstOrNull()?.timestampMillis ?: System.currentTimeMillis()
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { repo.ingest(listOf(RawSms(at, sender, Instant.ofEpochMilli(at), body))); repo.reconcileUpiNotifs() }
            // what the regex couldn't read goes to the Money Brain now (the receiver has ~10 s; the app watcher picks up the rest)
            runCatching { kotlinx.coroutines.withTimeoutOrNull(8_000) { brainReader.readWaiting() } }
            pending.finish()
        }
    }
}
