package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.components.FinCircleIconButton
import com.example.ui.components.FinMotion
import com.example.ui.components.SegmentedPillBar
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
import com.example.ui.theme.FinVioletBorder
import com.example.ui.theme.FinWhite
import com.example.update.AppUpdateInfo
import com.example.update.AppUpdateManager
import com.example.update.AppUpdateUiState
import com.example.update.UpdateSettings
import com.example.update.UpdateSourceType

@Composable
fun AppUpdatesScreen(
    settings: UpdateSettings,
    updateState: AppUpdateUiState,
    onSaveSettings: (UpdateSettings) -> Unit,
    onCheckNow: (UpdateSettings) -> Unit,
    onDownloadUpdate: (AppUpdateInfo) -> Unit,
    onCancelDownload: () -> Unit,
    onInstallApk: (String) -> Unit,
    onClearCachedApk: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var selectedType by remember(settings.sourceType) { mutableStateOf(settings.sourceType) }
    var sourceInput by remember(settings.sourceValue) { mutableStateOf(settings.sourceValue) }
    var canInstall by remember { mutableStateOf(AppUpdateManager.canInstallUnknownApps(context)) }
    var cachedApkSize by remember(updateState) {
        mutableStateOf(AppUpdateManager.getCachedApkFile(context)?.length() ?: 0L)
    }

    LaunchedEffect(updateState) {
        cachedApkSize = AppUpdateManager.getCachedApkFile(context)?.length() ?: 0L
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canInstall = AppUpdateManager.canInstallUnknownApps(context)
                cachedApkSize = AppUpdateManager.getCachedApkFile(context)?.length() ?: 0L
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val currentSettings = settings.copy(
        sourceType = selectedType,
        sourceValue = sourceInput.trim()
    )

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
                modifier = Modifier.testTag("app_updates_back_btn")
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "App Updates",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = FinTextPrimary
                )
                Text(
                    text = "Installed: v${AppUpdateManager.currentVersionName()} (build ${AppUpdateManager.currentVersionCode()})",
                    style = MaterialTheme.typography.bodySmall,
                    color = FinTextSecondary
                )
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = FinSkyBlueDim
            ) {
                Text(
                    text = "v${AppUpdateManager.currentVersionName()}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = FinSkyBlue,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Dynamic status card
            item {
                AnimatedContent(
                    targetState = updateState,
                    transitionSpec = {
                        fadeIn(tween(FinMotion.FAST_MS)) togetherWith fadeOut(tween(FinMotion.FAST_MS))
                    },
                    label = "update_state_card"
                ) { state ->
                    UpdateStatusCard(
                        state = state,
                        lastCheckedMs = settings.lastCheckedAtMs,
                        canInstall = canInstall,
                        onCheckAgain = { onCheckNow(currentSettings) },
                        onDownload = onDownloadUpdate,
                        onCancelDownload = onCancelDownload,
                        onOpenPermissionSettings = {
                            AppUpdateManager.openInstallPermissionSettings(context)
                        },
                        onInstall = onInstallApk,
                        onDeleteCached = onClearCachedApk
                    )
                }
            }

            // Update source configuration
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = FinSurface,
                    border = BorderStroke(1.dp, FinBorderSubtle),
                    modifier = Modifier
                        .fillMaxWidth()
                        .finEntrance(index = 1)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(FinVioletBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SystemUpdate,
                                    contentDescription = null,
                                    tint = FinViolet,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Update source",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = FinTextPrimary
                                )
                                Text(
                                    text = "HTTPS-only • Verified before install",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FinTextSecondary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        SegmentedPillBar(
                            items = UpdateSourceType.entries,
                            selectedItem = selectedType,
                            labelProvider = { it.label },
                            onItemSelected = { selectedType = it },
                            testTagPrefix = "update_source"
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedTextField(
                            value = sourceInput,
                            onValueChange = { sourceInput = it },
                            label = {
                                Text(
                                    if (selectedType == UpdateSourceType.GITHUB_RELEASES) {
                                        "GitHub repository"
                                    } else {
                                        "Update JSON URL"
                                    }
                                )
                            },
                            placeholder = {
                                Text(
                                    if (selectedType == UpdateSourceType.GITHUB_RELEASES) {
                                        "username/finledger"
                                    } else {
                                        "https://example.com/update.json"
                                    },
                                    color = FinTextSecondary.copy(alpha = 0.6f)
                                )
                            },
                            supportingText = {
                                Text(selectedType.hint, color = FinTextSecondary)
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    onSaveSettings(currentSettings)
                                    onCheckNow(currentSettings)
                                }
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = FinViolet,
                                unfocusedBorderColor = FinBorder,
                                focusedTextColor = FinTextPrimary,
                                unfocusedTextColor = FinTextPrimary,
                                focusedContainerColor = FinBg,
                                unfocusedContainerColor = FinBg,
                                focusedLabelColor = FinViolet,
                                unfocusedLabelColor = FinTextSecondary
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("app_updates_source_input")
                        )

                        if (selectedType == UpdateSourceType.CUSTOM_JSON) {
                            Spacer(modifier = Modifier.height(4.dp))
                            TextButton(
                                onClick = { copySampleJson(context) },
                                modifier = Modifier.testTag("app_updates_copy_sample_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = null,
                                    tint = FinSkyBlue,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Copy sample update.json",
                                    color = FinSkyBlue,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Button(
                            onClick = {
                                onSaveSettings(currentSettings)
                                onCheckNow(currentSettings)
                            },
                            enabled = updateState !is AppUpdateUiState.Checking &&
                                updateState !is AppUpdateUiState.Downloading,
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FinWhite,
                                contentColor = FinOnWhite
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("app_updates_check_btn")
                        ) {
                            if (updateState is AppUpdateUiState.Checking) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = FinOnWhite,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Checking...", fontWeight = FontWeight.Bold)
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Save & Check for updates", fontWeight = FontWeight.Bold)
                            }
                        }

                        HorizontalDivider(
                            color = FinBorderSubtle,
                            thickness = 0.75.dp,
                            modifier = Modifier.padding(vertical = 14.dp)
                        )

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Auto-check on launch",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = FinTextPrimary
                                )
                                Text(
                                    text = "Silently checks once a day when a source is set",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FinTextSecondary
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = settings.autoCheckOnLaunch,
                                onCheckedChange = { enabled ->
                                    onSaveSettings(currentSettings.copy(autoCheckOnLaunch = enabled))
                                },
                                modifier = Modifier.testTag("app_updates_auto_check_switch"),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = FinOnWhite,
                                    checkedTrackColor = FinWhite,
                                    uncheckedThumbColor = FinTextSecondary,
                                    uncheckedTrackColor = FinSurfaceMuted,
                                    uncheckedBorderColor = FinBorder
                                )
                            )
                        }
                    }
                }
            }

            // Install permission status (Android 8+)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = FinSurface,
                        border = BorderStroke(
                            1.dp,
                            if (canInstall) FinBorderSubtle else FinAmber.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .finEntrance(index = 2)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = if (canInstall) FinMintGreen else FinAmber,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Install unknown apps",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = FinTextPrimary
                                )
                                Text(
                                    text = if (canInstall) "Allowed — ready for one-tap updates"
                                    else "Needed so Android can install downloaded APKs",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (canInstall) FinTextSecondary else FinAmber
                                )
                            }
                            if (!canInstall) {
                                TextButton(
                                    onClick = { AppUpdateManager.openInstallPermissionSettings(context) },
                                    modifier = Modifier.testTag("app_updates_permission_btn")
                                ) {
                                    Text("Allow", color = FinAmber, fontWeight = FontWeight.Bold)
                                }
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = FinMintGreenDim
                                ) {
                                    Text(
                                        text = "READY",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = FinMintGreen,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Clear cached APK if present
            if (cachedApkSize > 0L && updateState !is AppUpdateUiState.Downloading) {
                item {
                    OutlinedButton(
                        onClick = onClearCachedApk,
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, FinBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("app_updates_clear_cache_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = FinTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Clear cached APK (${AppUpdateManager.formatBytes(cachedApkSize)})",
                            color = FinTextPrimary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Helpful notes card
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = FinSurface,
                    border = BorderStroke(1.dp, FinBorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = FinSkyBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Tips: Bump versionCode/versionName before publishing each new APK, and sign every update with the same keystore so Android updates in place without clearing your data. Every download is checked for HTTPS, package match, valid APK structure, and SHA-256 (when provided). For personal sideloaded installs only.",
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
private fun UpdateStatusCard(
    state: AppUpdateUiState,
    lastCheckedMs: Long,
    canInstall: Boolean,
    onCheckAgain: () -> Unit,
    onDownload: (AppUpdateInfo) -> Unit,
    onCancelDownload: () -> Unit,
    onOpenPermissionSettings: () -> Unit,
    onInstall: (String) -> Unit,
    onDeleteCached: () -> Unit
) {
    when (state) {
        AppUpdateUiState.Idle -> {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = FinSurface,
                border = BorderStroke(1.dp, FinBorderSubtle),
                modifier = Modifier
                    .fillMaxWidth()
                    .finEntrance(index = 0)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(FinSkyBlueDim),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = FinSkyBlue,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Update directly on your phone",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = FinTextPrimary
                        )
                        Text(
                            text = "Last checked: ${AppUpdateManager.formatLastChecked(lastCheckedMs)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = FinTextSecondary
                        )
                    }
                }
            }
        }

        AppUpdateUiState.Checking -> {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = FinSurface,
                border = BorderStroke(1.dp, FinVioletBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = FinViolet,
                        strokeWidth = 2.5.dp
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column {
                        Text(
                            text = "Checking for updates...",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = FinTextPrimary
                        )
                        Text(
                            text = "Contacting your configured HTTPS source",
                            style = MaterialTheme.typography.bodySmall,
                            color = FinTextSecondary
                        )
                    }
                }
            }
        }

        is AppUpdateUiState.UpToDate -> {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = FinSurface,
                border = BorderStroke(1.dp, FinMintGreen.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = FinMintGreen,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "You're up to date",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = FinTextPrimary
                        )
                        Text(
                            text = "Latest version: ${state.checkedVersion} • Checked ${AppUpdateManager.formatLastChecked(lastCheckedMs)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = FinTextSecondary
                        )
                    }
                }
            }
        }

        is AppUpdateUiState.UpdateAvailable -> {
            val info = state.info
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = FinSurfaceElevated,
                border = BorderStroke(1.5.dp, FinVioletBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(FinVioletBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                tint = FinViolet,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Update available: ${info.versionName}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = FinTextPrimary
                            )
                            Text(
                                text = buildString {
                                    append(info.sourceLabel)
                                    if (info.expectedSizeBytes > 0L) {
                                        append(" • ${AppUpdateManager.formatBytes(info.expectedSizeBytes)}")
                                    }
                                    append(" • ${info.publishedLabel}")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = FinTextSecondary
                            )
                        }
                    }

                    if (!info.sha256Hex.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = FinMintGreenDim
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.VerifiedUser,
                                    contentDescription = null,
                                    tint = FinMintGreen,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "SHA-256 verification included",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = FinMintGreen
                                )
                            }
                        }
                    }

                    if (info.releaseNotes.isNotBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = FinBg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = info.releaseNotes,
                                style = MaterialTheme.typography.bodySmall,
                                color = FinTextSecondary,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = { onDownload(info) },
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FinViolet,
                            contentColor = FinWhite
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("app_updates_download_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Download update", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        is AppUpdateUiState.Downloading -> {
            val pctTarget = state.progress ?: 0f
            val animatedPct by animateFloatAsState(
                targetValue = pctTarget,
                animationSpec = tween(durationMillis = FinMotion.FAST_MS),
                label = "apk_download_progress"
            )
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = FinSurfaceElevated,
                border = BorderStroke(1.dp, FinSkyBlue.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Downloading ${state.info.versionName}...",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = FinTextPrimary
                            )
                            Text(
                                text = if (state.totalBytes > 0L) {
                                    "${AppUpdateManager.formatBytes(state.bytesDownloaded)} / ${AppUpdateManager.formatBytes(state.totalBytes)}"
                                } else {
                                    AppUpdateManager.formatBytes(state.bytesDownloaded)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = FinTextSecondary
                            )
                        }
                        if (state.progress != null) {
                            Text(
                                text = "${(pctTarget * 100).toInt()}%",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = FinSkyBlue
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    if (state.progress != null) {
                        LinearProgressIndicator(
                            progress = { animatedPct },
                            color = FinSkyBlue,
                            trackColor = FinSurfaceMuted,
                            strokeCap = StrokeCap.Round,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    } else {
                        LinearProgressIndicator(
                            color = FinSkyBlue,
                            trackColor = FinSurfaceMuted,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    TextButton(
                        onClick = onCancelDownload,
                        modifier = Modifier
                            .align(Alignment.End)
                            .testTag("app_updates_cancel_download_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = null,
                            tint = FinCoralRed,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Cancel download", color = FinCoralRed, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        is AppUpdateUiState.ReadyToInstall -> {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = FinSurfaceElevated,
                border = BorderStroke(1.5.dp, FinMintGreen.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(FinMintGreenDim),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.InstallMobile,
                                contentDescription = null,
                                tint = FinMintGreen,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Ready to install ${state.info.versionName}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = FinTextPrimary
                            )
                            Text(
                                text = buildString {
                                    append(AppUpdateManager.formatBytes(state.fileSizeBytes))
                                    append(" • Package verified")
                                    if (state.checksumVerified) append(" • SHA-256 OK")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = FinMintGreen
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    if (!canInstall) {
                        Button(
                            onClick = onOpenPermissionSettings,
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FinAmber,
                                contentColor = FinOnWhite
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("app_updates_grant_install_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Allow installing updates", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Button(
                            onClick = { onInstall(state.apkFilePath) },
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FinMintGreen,
                                contentColor = FinOnWhite
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("app_updates_install_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.InstallMobile,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Install update", fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    TextButton(
                        onClick = onDeleteCached,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .testTag("app_updates_discard_apk_btn")
                    ) {
                        Text("Discard downloaded APK", color = FinTextSecondary)
                    }
                }
            }
        }

        is AppUpdateUiState.Error -> {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = FinSurface,
                border = BorderStroke(1.dp, FinCoralRed.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = FinCoralRed,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Update check failed",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = FinCoralRed
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = FinTextSecondary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    TextButton(
                        onClick = onCheckAgain,
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("Try again", color = FinSkyBlue, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private fun copySampleJson(context: Context) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("FinLedger Update JSON", AppUpdateManager.SAMPLE_UPDATE_JSON))
    Toast.makeText(context, "Sample update.json copied", Toast.LENGTH_SHORT).show()
}
