package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.LocalStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class DetectedTransactionActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AutoDetectNotificationHelper.ACTION_DISMISS_DETECTED) return
        val alertId = intent.getStringExtra(AutoDetectNotificationHelper.EXTRA_DETECTED_ALERT_ID) ?: return

        AutoDetectNotificationHelper.cancelNotification(context, alertId)

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                LocalStore(context.applicationContext).dismissPendingDetectedAlert(alertId)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
