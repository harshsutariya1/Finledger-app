package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.TransactionType
import com.example.data.formatMoney

object AutoDetectNotificationHelper {
    const val CHANNEL_ID = "finledger_detected_tx"
    const val ACTION_DISMISS_DETECTED = "com.aistudio.finledger.ACTION_DISMISS_DETECTED"
    const val EXTRA_DETECTED_ALERT_ID = "extra_detected_alert_id"

    fun isNotificationListenerEnabled(context: Context): Boolean {
        return runCatching {
            NotificationManagerCompat.getEnabledListenerPackages(context)
                .contains(context.packageName)
        }.getOrDefault(false)
    }

    fun hasPostNotificationsPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun openNotificationListenerSettings(context: Context) {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launched = runCatching { context.startActivity(intent); true }.getOrDefault(false)
        if (!launched) {
            openAppDetailsSettings(context)
        }
    }

    fun openAppDetailsSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.detected_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.detected_channel_desc)
            enableVibration(true)
        }
        manager.createNotificationChannel(channel)
    }

    fun showDetectedTransactionNotification(
        context: Context,
        alert: DetectedTransactionAlert,
        currencySymbol: String
    ): Boolean {
        if (!hasPostNotificationsPermission(context)) return false
        ensureChannel(context)

        val isIncome = alert.transactionType == TransactionType.INCOME
        val amountFormatted = formatMoney(alert.amount, currencySymbol)
        val title = if (isIncome) {
            "Income detected • +$amountFormatted"
        } else {
            "Expense detected • $amountFormatted"
        }
        val merchantPart = alert.merchant.ifBlank { alert.sourceApp }
        val body = buildString {
            append(merchantPart)
            if (!alert.accountHint.isNullOrBlank()) append(" • ${alert.accountHint}")
            append(" • Tap to add")
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_DETECTED_ALERT_ID, alert.id)
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            alert.notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = Intent(context, DetectedTransactionActionReceiver::class.java).apply {
            action = ACTION_DISMISS_DETECTED
            putExtra(EXTRA_DETECTED_ALERT_ID, alert.id)
        }
        val dismissPendingIntent = PendingIntent.getBroadcast(
            context,
            alert.notificationId + 1,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_finledger)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$body\nCategory: ${alert.suggestedCategory}"))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setAutoCancel(true)
            .setContentIntent(openPendingIntent)
            .addAction(0, "Add", openPendingIntent)
            .addAction(0, "Dismiss", dismissPendingIntent)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(alert.notificationId, notification)
            true
        }.getOrDefault(false)
    }

    fun cancelNotification(context: Context, alertId: String) {
        val id = 40_000 + (alertId.hashCode() and 0x3FFF)
        runCatching { NotificationManagerCompat.from(context).cancel(id) }
    }
}
