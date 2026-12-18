package com.androidwalesir.accuratemoneytracker.detection

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionSource
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

/** foss only: incoming SMS go to the parser (when detection and SMS reading are both on). */
@AndroidEntryPoint
class SmsReceiver : BroadcastReceiver() {
    @Inject lateinit var repo: DetectionRepository

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        // A long SMS arrives in parts: join them per sender.
        val messages = parts.filterNotNull().groupBy { it.originatingAddress.orEmpty() }
            .map { (sender, ps) -> Triple(sender, ps.joinToString("") { it.messageBody.orEmpty() }, ps.minOf { it.timestampMillis }) }
            .filter { it.second.isNotBlank() }
        if (messages.isEmpty()) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                for ((sender, text, at) in messages) runCatching { repo.ingest(text, sender, TransactionSource.SMS, at) }
            } finally {
                pending.finish()
            }
        }
    }
}
