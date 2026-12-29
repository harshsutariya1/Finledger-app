package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.Account
import com.example.data.TransactionType
import com.example.data.formatDateShort
import com.example.data.formatMoney
import com.example.data.formatTime12h
import com.example.notifications.AutoDetectNotificationHelper
import com.example.notifications.DetectedTransactionAlert
import com.example.notifications.PaymentAlertParser
import com.example.notifications.SAMPLE_PAYMENT_ALERTS
import com.example.ui.components.FinCircleIconButton
import com.example.ui.components.FinPulseDot
import com.example.ui.components.FinRevealSection
import com.example.ui.components.categoryColor
import com.example.ui.components.categoryIcon
import com.example.ui.components.finEntrance
import com.example.ui.theme.FinAmber
import com.example.ui.theme.FinBg
import com.example.ui.theme.FinBorder
import com.example.ui.theme.FinBorderSubtle
import com.example.ui.theme.FinCoralRed
import com.example.ui.theme.FinMintGreen
import com.example.ui.theme.FinMintGreenDim
import com.example.ui.theme.FinOnWhite
import com.example.ui.theme.FinSkyBlue
import com.example.ui.theme.FinSkyBlueDim
import com.example.ui.theme.FinSurface
import com.example.ui.theme.FinSurfaceElevated
import com.example.ui.theme.FinSurfaceMuted
import com.example.ui.theme.FinTextPrimary
import com.example.ui.theme.FinTextSecondary
import com.example.ui.theme.FinViolet
import com.example.ui.theme.FinVioletBg
import com.example.ui.theme.FinWhite

@Composable
fun AutoDetectScreen(
    autoDetectEnabled: Boolean,
    pendingAlerts: List<DetectedTransactionAlert>,
    accounts: List<Account>,
    currencySymbol: String,
    onToggleEnabled: (Boolean) -> Unit,
    onReviewAlert: (DetectedTransactionAlert) -> Unit,
    onDismissAlert: (DetectedTransactionAlert) -> Unit,
    onClearAllAlerts: () -> Unit,
    onSimulateAlert: (sourceApp: String, text: String, onResult: (String) -> Unit) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var listenerEnabled by remember {
        mutableStateOf(AutoDetectNotificationHelper.isNotificationListenerEnabled(context))
    }
    var postNotificationsAllowed by remember {
        mutableStateOf(AutoDetectNotificationHelper.hasPostNotificationsPermission(context))
    }

    var testText by remember { mutableStateOf(SAMPLE_PAYMENT_ALERTS.first().text) }
    var testSourceApp by remember { mutableStateOf(SAMPLE_PAYMENT_ALERTS.first().sourceApp) }
    var testFeedback by remember { mutableStateOf<String?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        postNotificationsAllowed = granted || AutoDetectNotificationHelper.hasPostNotificationsPermission(context)
    }

    // Refresh permission states whenever user returns from Android Settings
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                listenerEnabled = AutoDetectNotificationHelper.isNotificationListenerEnabled(context)
                postNotificationsAllowed = AutoDetectNotificationHelper.hasPostNotificationsPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val isFullyActive = autoDetectEnabled && listenerEnabled && postNotificationsAllowed

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FinBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FinCircleIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                onClick = onBack,
                modifier = Modifier.testTag("autodetect_back_btn")
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Auto-detect",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = FinTextPrimary
                )
                Text(
                    text = "Detect bank & UPI payment alerts",
                    style = MaterialTheme.typography.bodySmall,
                    color = FinTextSecondary
                )
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = FinMintGreenDim
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = FinMintGreen,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "ON-DEVICE",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = FinMintGreen
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Master Toggle & Status Card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = FinSurface,
                    border = BorderStroke(
                        1.dp,
                        when {
                            isFullyActive -> FinMintGreen.copy(alpha = 0.45f)
                            autoDetectEnabled -> FinAmber.copy(alpha = 0.45f)
                            else -> FinBorderSubtle
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .finEntrance(index = 0)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        when {
                                            isFullyActive -> FinMintGreenDim
                                            autoDetectEnabled -> FinAmber.copy(alpha = 0.16f)
                                            else -> FinVioletBg
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsActive,
                                    contentDescription = null,
                                    tint = when {
                                        isFullyActive -> FinMintGreen
                                        autoDetectEnabled -> FinAmber
                                        else -> FinViolet
                                    },
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Auto-detect transactions",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = FinTextPrimary
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (isFullyActive) {
                                        FinPulseDot(color = FinMintGreen, size = 7.dp)
                                    }
                                    Text(
                                        text = when {
                                            isFullyActive -> "Listening locally for payment alerts"
                                            autoDetectEnabled && !listenerEnabled -> "Enable Notification Access below"
                                            autoDetectEnabled && !postNotificationsAllowed -> "Allow Notifications below"
                                            else -> "Off • Won't inspect incoming alerts"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = when {
                                            isFullyActive -> FinMintGreen
                                            autoDetectEnabled -> FinAmber
                                            else -> FinTextSecondary
                                        }
                                    )
                                }
                            }
                            Switch(
                                checked = autoDetectEnabled,
                                onCheckedChange = { enable ->
                                    onToggleEnabled(enable)
                                    if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !postNotificationsAllowed) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                },
                                modifier = Modifier.testTag("autodetect_master_switch"),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = FinOnWhite,
                                    checkedTrackColor = FinWhite,
                                    uncheckedThumbColor = FinTextSecondary,
                                    uncheckedTrackColor = FinSurfaceMuted,
                                    uncheckedBorderColor = FinBorder
                                )
                            )
                        }

                        HorizontalDivider(
                            color = FinBorderSubtle,
                            thickness = 0.75.dp,
                            modifier = Modifier.padding(vertical = 14.dp)
                        )

                        PermissionRow(
                            title = "Notification access",
                            subtitle = if (listenerEnabled) {
                                "Granted • Can read bank & UPI alerts"
                            } else {
                                "Required to detect payment notifications"
                            },
                            granted = listenerEnabled,
                            actionLabel = "Open settings",
                            testTag = "autodetect_listener_settings_btn",
                            onAction = { AutoDetectNotificationHelper.openNotificationListenerSettings(context) }
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        PermissionRow(
                            title = "App notifications",
                            subtitle = if (postNotificationsAllowed) {
                                "Allowed • Shows Add / Dismiss alerts"
                            } else {
                                "Needed to notify you when payments arrive"
                            },
                            granted = postNotificationsAllowed,
                            actionLabel = "Allow",
                            testTag = "autodetect_post_notif_btn",
                            onAction = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    AutoDetectNotificationHelper.openAppDetailsSettings(context)
                                }
                            }
                        )

                        if (!listenerEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = FinBg,
                                border = BorderStroke(1.dp, FinBorderSubtle),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Settings,
                                        contentDescription = null,
                                        tint = FinSkyBlue,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "On Android 13+, if the toggle appears grayed out for a sideloaded APK, open App Info → ⋮ → Allow restricted settings.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = FinTextSecondary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = { AutoDetectNotificationHelper.openAppDetailsSettings(context) }
                                    ) {
                                        Text("App Info", color = FinSkyBlue, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Pending Detected Alerts
            if (pendingAlerts.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Waiting to review (${pendingAlerts.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = FinTextPrimary
                        )
                        TextButton(
                            onClick = onClearAllAlerts,
                            modifier = Modifier.testTag("autodetect_clear_all_btn")
                        ) {
                            Text("Clear all", color = FinCoralRed)
                        }
                    }
                }

                items(pendingAlerts, key = { it.id }) { alert ->
                    DetectedAlertCard(
                        alert = alert,
                        matchedAccount = remember(alert, accounts) {
                            PaymentAlertParser.matchAccount(alert, accounts)
                        },
                        currencySymbol = currencySymbol,
                        onAdd = { onReviewAlert(alert) },
                        onDismiss = { onDismissAlert(alert) },
                        modifier = Modifier.animateItem()
                    )
                }
            }

            // Test Detection Card (works on emulator & physical devices)
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = FinSurface,
                    border = BorderStroke(1.dp, FinBorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Test detection",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = FinTextPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Try a sample bank or UPI alert to preview the parser and notification.",
                            style = MaterialTheme.typography.bodySmall,
                            color = FinTextSecondary
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(SAMPLE_PAYMENT_ALERTS) { sample ->
                                Surface(
                                    onClick = {
                                        testText = sample.text
                                        testSourceApp = sample.sourceApp
                                        testFeedback = null
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (testText == sample.text) FinSkyBlueDim else FinSurfaceElevated,
                                    border = BorderStroke(
                                        1.dp,
                                        if (testText == sample.text) FinSkyBlue.copy(alpha = 0.6f) else FinBorderSubtle
                                    )
                                ) {
                                    Text(
                                        text = sample.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (testText == sample.text) FinSkyBlue else FinTextPrimary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = testText,
                            onValueChange = {
                                testText = it
                                testFeedback = null
                            },
                            label = { Text("Sample notification / SMS text") },
                            minLines = 2,
                            maxLines = 4,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = FinSkyBlue,
                                unfocusedBorderColor = FinBorder,
                                focusedTextColor = FinTextPrimary,
                                unfocusedTextColor = FinTextPrimary,
                                focusedContainerColor = FinBg,
                                unfocusedContainerColor = FinBg
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("autodetect_test_input")
                        )
                        FinRevealSection(visible = !testFeedback.isNullOrBlank()) {
                            Column {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = testFeedback.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FinSkyBlue
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !postNotificationsAllowed) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                onSimulateAlert(testSourceApp, testText) { result ->
                                    testFeedback = result
                                }
                            },
                            enabled = testText.isNotBlank(),
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FinWhite,
                                contentColor = FinOnWhite
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("autodetect_simulate_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Detect & notify", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Privacy & Coverage Card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = FinSurface,
                    border = BorderStroke(1.dp, FinBorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = FinMintGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Private by design",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = FinTextPrimary
                            )
                        }
                        Text(
                            text = "• Parsing runs 100% locally on your device — raw alerts are never uploaded to AI or cloud servers.\n" +
                                "• OTPs, promo offers, failed payments, and bill reminders are automatically skipped.\n" +
                                "• Duplicate alerts (like a bank SMS plus a UPI notification for the same amount within 3 minutes) are filtered out.\n" +
                                "• Supports Google Pay, PhonePe, Paytm, BHIM, Amazon Pay, CRED, bank SMS alerts, and major banking apps.",
                            style = MaterialTheme.typography.bodySmall,
                            color = FinTextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    testTag: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
            contentDescription = null,
            tint = if (granted) FinMintGreen else FinAmber,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = FinTextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = FinTextSecondary
            )
        }
        if (!granted) {
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedButton(
                onClick = onAction,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, FinAmber.copy(alpha = 0.55f)),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag(testTag)
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = FinAmber
                )
            }
        }
    }
}

@Composable
private fun DetectedAlertCard(
    alert: DetectedTransactionAlert,
    matchedAccount: Account?,
    currencySymbol: String,
    onAdd: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isIncome = alert.transactionType == TransactionType.INCOME
    val amountColor = if (isIncome) FinMintGreen else FinCoralRed
    val prefix = if (isIncome) "+" else "-"
    val catColor = categoryColor(alert.suggestedCategory)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = FinSurface,
        border = BorderStroke(1.dp, FinAmber.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("detected_alert_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(catColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = categoryIcon(alert.suggestedCategory),
                        contentDescription = null,
                        tint = catColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = alert.merchant.ifBlank { alert.suggestedCategory },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = FinTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(alert.suggestedCategory)
                            append(" • ")
                            append(matchedAccount?.name ?: alert.accountHint ?: alert.sourceApp)
                            append(" • ")
                            append(formatTime12h(alert.timestampEpochMs))
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = FinTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "$prefix${formatMoney(alert.amount, currencySymbol)}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = amountColor
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "${alert.sourceApp} • ${formatDateShort(alert.timestampEpochMs)} — ${alert.rawSnippet}",
                style = MaterialTheme.typography.labelSmall,
                color = FinTextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, FinBorder),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("detected_alert_dismiss_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        tint = FinTextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Dismiss", color = FinTextSecondary)
                }
                Button(
                    onClick = onAdd,
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FinWhite,
                        contentColor = FinOnWhite
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("detected_alert_add_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add entry", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
