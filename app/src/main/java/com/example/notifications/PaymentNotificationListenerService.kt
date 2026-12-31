package com.example.notifications

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.data.LocalStore
import com.example.widget.WidgetDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class PaymentNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var localStore: LocalStore

    override fun onCreate() {
        super.onCreate()
        localStore = LocalStore(applicationContext)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val posted = sbn ?: return
        val pkg = posted.packageName ?: return

        // Never inspect FinLedger's own notifications
        if (pkg == packageName) return

        // Ignore ongoing notifications (calls, music players, foreground services) & group summaries
        if (posted.isOngoing) return
        val flags = posted.notification.flags
        if ((flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val extras = posted.notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()

        val body = when {
            bigText.length >= text.length && bigText.isNotBlank() -> bigText
            text.isNotBlank() -> text
            else -> subText
        }
        if (title.isBlank() && body.isBlank()) return

        val postTimeMs = posted.postTime.takeIf { it > 0L } ?: System.currentTimeMillis()
        val appLabel = runCatching {
            val info = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(info)?.toString()
        }.getOrNull()

        val alert = PaymentAlertParser.parse(
            title = title,
            body = body,
            packageName = pkg,
            sourceAppLabel = appLabel,
            timestampEpochMs = postTimeMs
        ) ?: return

        serviceScope.launch {
            runCatching {
                val enabled = localStore.autoDetectEnabledFlow.first()
                if (!enabled) return@launch
                val added = localStore.addPendingDetectedAlert(alert)
                if (added) {
                    val profile = localStore.profileFlow.first()
                    AutoDetectNotificationHelper.showDetectedTransactionNotification(
                        context = applicationContext,
                        alert = alert,
                        currencySymbol = profile.currencySymbol
                    )
                    val pendingCount = localStore.pendingDetectedFlow.first().size
                    WidgetDataStore.updatePendingAlertCount(applicationContext, pendingCount)
                }
            }
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
