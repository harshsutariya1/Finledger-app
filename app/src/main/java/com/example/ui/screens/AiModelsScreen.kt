package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AiModelOption
import com.example.data.AiModelPreferences
import com.example.data.AiModelUsage
import com.example.data.AiThinkingPreset
import com.example.data.FREE_GEMINI_MODELS
import com.example.data.formatVoiceRelativeTime
import com.example.data.todayDateKey
import com.example.ui.components.FinCircleIconButton
import com.example.ui.components.FinMotion
import com.example.ui.components.FinPulseDot
import com.example.ui.components.FinRevealSection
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
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun AiModelsScreen(
    preferences: AiModelPreferences,
    usageMap: Map<String, AiModelUsage>,
    lastFallbackMessage: String?,
    onSelectModel: (String) -> Unit,
    onSelectThinkingPreset: (AiThinkingPreset) -> Unit,
    onToggleAutoFallback: (Boolean) -> Unit,
    onDismissFallbackNotice: () -> Unit,
    onResetUsageCounters: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    // Tick every second so cooldown timers and RPM windows stay live while open
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    val todayKey = remember(nowMs / 60_000L) { todayDateKey(nowMs) }
    val totalRequestsToday = remember(usageMap, todayKey) {
        usageMap.values.sumOf { it.normalizedForToday(todayKey).requestsToday }
    }
    val totalTokensToday = remember(usageMap, todayKey) {
        usageMap.values.sumOf { it.normalizedForToday(todayKey).tokensToday }
    }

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
                modifier = Modifier.testTag("ai_models_back_btn")
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "AI Models & Limits",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = FinTextPrimary
                )
                Text(
                    text = "Free Gemini models • Auto-fallback",
                    style = MaterialTheme.typography.bodySmall,
                    color = FinTextSecondary
                )
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = FinMintGreenDim
            ) {
                Text(
                    text = "FREE TIER",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = FinMintGreen,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Optional live fallback notice banner
            item {
                FinRevealSection(visible = !lastFallbackMessage.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = FinAmber.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, FinAmber.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SwapHoriz,
                                contentDescription = null,
                                tint = FinAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = lastFallbackMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = FinTextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onDismissFallbackNotice) {
                                Text("OK", color = FinAmber, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Summary + Routing Controls Card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = FinSurface,
                    border = BorderStroke(1.dp, FinBorderSubtle),
                    modifier = Modifier
                        .fillMaxWidth()
                        .finEntrance(index = 0)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(FinVioletBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = FinViolet,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Today's usage (est.)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = FinTextSecondary
                                    )
                                    Text(
                                        text = "$totalRequestsToday ${if (totalRequestsToday == 1) "request" else "requests"}" +
                                            if (totalTokensToday > 0L) " • ${formatCompactTokens(totalTokensToday)} tokens" else "",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = FinTextPrimary
                                    )
                                }
                            }
                        }

                        HorizontalDivider(
                            color = FinBorderSubtle,
                            thickness = 0.75.dp,
                            modifier = Modifier.padding(vertical = 14.dp)
                        )

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.SwapHoriz,
                                contentDescription = null,
                                tint = FinSkyBlue,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Auto-switch on limit",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = FinTextPrimary
                                )
                                Text(
                                    text = "Automatically falls back to another free model if rate-limited, busy, or timed out",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FinTextSecondary
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = preferences.autoFallbackEnabled,
                                onCheckedChange = onToggleAutoFallback,
                                modifier = Modifier.testTag("ai_models_autofallback_switch"),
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

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Speed,
                                contentDescription = null,
                                tint = FinViolet,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Thinking depth",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = FinTextPrimary
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        SegmentedPillBar(
                            items = AiThinkingPreset.entries,
                            selectedItem = preferences.thinkingPreset,
                            labelProvider = { it.label },
                            onItemSelected = onSelectThinkingPreset,
                            testTagPrefix = "ai_thinking"
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = preferences.thinkingPreset.hint,
                            style = MaterialTheme.typography.bodySmall,
                            color = FinTextSecondary
                        )
                    }
                }
            }

            item {
                Text(
                    text = "CHOOSE PRIMARY MODEL",
                    style = MaterialTheme.typography.labelSmall,
                    color = FinTextSecondary,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                )
            }

            itemsIndexed(FREE_GEMINI_MODELS, key = { _, opt -> opt.id }) { idx, option ->
                val isSelected = option.id == preferences.selectedModelId
                val modelUsage = (usageMap[option.id] ?: AiModelUsage(modelId = option.id))
                    .normalizedForToday(todayKey)
                AiModelCard(
                    option = option,
                    usage = modelUsage,
                    isSelected = isSelected,
                    nowMs = nowMs,
                    onClick = { onSelectModel(option.id) },
                    modifier = Modifier.finEntrance(index = idx + 1)
                )
            }

            // Honest tracking explanation card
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
                            text = "How limits are tracked: Firebase AI Logic doesn't expose a live server-side remaining-quota API. Counts and bars above are tracked locally on this device (resets daily) against approximate free-tier guidelines. When a real 429/quota error occurs, the model shows a live cooldown timer and auto-switches immediately.",
                            style = MaterialTheme.typography.bodySmall,
                            color = FinTextSecondary
                        )
                    }
                }
            }

            // Reset local counters
            item {
                OutlinedButton(
                    onClick = onResetUsageCounters,
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, FinBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("ai_models_reset_counters_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = FinTextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Reset local usage counters",
                        color = FinTextPrimary,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun AiModelCard(
    option: AiModelOption,
    usage: AiModelUsage,
    isSelected: Boolean,
    nowMs: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rpmCount = usage.requestsInLastMinute(nowMs)
    val isCooling = usage.isCoolingDown(nowMs)
    val cooldownSec = usage.remainingCooldownSec(nowMs)

    val dayProgressTarget = (usage.requestsToday.toFloat() / option.estRpd.toFloat()).coerceIn(0f, 1f)
    val rpmProgressTarget = (rpmCount.toFloat() / option.estRpm.toFloat()).coerceIn(0f, 1f)

    val dayProgress by animateFloatAsState(
        targetValue = dayProgressTarget,
        animationSpec = tween(durationMillis = FinMotion.STANDARD_MS),
        label = "rpd_${option.id}"
    )
    val rpmProgress by animateFloatAsState(
        targetValue = rpmProgressTarget,
        animationSpec = tween(durationMillis = FinMotion.STANDARD_MS),
        label = "rpm_${option.id}"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isSelected && isCooling -> FinAmber.copy(alpha = 0.65f)
            isSelected -> FinVioletBorder
            isCooling -> FinAmber.copy(alpha = 0.45f)
            else -> FinBorderSubtle
        },
        animationSpec = tween(FinMotion.FAST_MS),
        label = "model_border_${option.id}"
    )

    val dayBarColor = when {
        dayProgressTarget >= 0.9f -> FinCoralRed
        dayProgressTarget >= 0.7f -> FinAmber
        else -> FinSkyBlue
    }
    val rpmBarColor = when {
        rpmProgressTarget >= 0.9f -> FinCoralRed
        rpmProgressTarget >= 0.7f -> FinAmber
        else -> FinMintGreen
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (isSelected) FinSurfaceElevated else FinSurface,
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("ai_model_card_${option.id}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Selected",
                        tint = FinViolet,
                        modifier = Modifier.size(22.dp)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(FinSurfaceMuted)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = option.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = FinTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) FinVioletBg else FinSurfaceMuted
                        ) {
                            Text(
                                text = option.badge,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) FinViolet else FinTextSecondary,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = option.id,
                        style = MaterialTheme.typography.labelSmall,
                        color = FinTextSecondary
                    )
                }
                if (isCooling) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = FinAmber.copy(alpha = 0.16f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = FinAmber,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "${cooldownSec}s",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = FinAmber
                            )
                        }
                    }
                } else if (isSelected) {
                    FinPulseDot(color = FinMintGreen, size = 8.dp)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = option.description,
                style = MaterialTheme.typography.bodySmall,
                color = FinTextSecondary
            )

            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricPill(label = "Speed: ${option.speedLabel}")
                MetricPill(label = "Accuracy: ${option.accuracyLabel}")
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = FinBorderSubtle, thickness = 0.75.dp)
            Spacer(modifier = Modifier.height(10.dp))

            // Daily usage bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Today's requests (est.)",
                    style = MaterialTheme.typography.labelSmall,
                    color = FinTextSecondary
                )
                Text(
                    text = "${usage.requestsToday} / ~${option.estRpd}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = dayBarColor
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { dayProgress },
                color = dayBarColor,
                trackColor = FinSurfaceMuted,
                strokeCap = StrokeCap.Round,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Per-minute usage bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Last 60 sec (RPM est.)",
                    style = MaterialTheme.typography.labelSmall,
                    color = FinTextSecondary
                )
                Text(
                    text = "$rpmCount / ~${option.estRpm}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = rpmBarColor
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { rpmProgress },
                color = rpmBarColor,
                trackColor = FinSurfaceMuted,
                strokeCap = StrokeCap.Round,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Compact footer stats
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Tokens: ${formatCompactTokens(usage.tokensToday)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = FinTextSecondary
                )
                Text(
                    text = "429 hits: ${usage.rateLimitHitsToday}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (usage.rateLimitHitsToday > 0) FontWeight.Bold else FontWeight.Normal,
                    color = if (usage.rateLimitHitsToday > 0) FinCoralRed else FinTextSecondary
                )
                Text(
                    text = if (usage.lastUsedAtMs > 0L) formatVoiceRelativeTime(usage.lastUsedAtMs, nowMs) else "Unused today",
                    style = MaterialTheme.typography.labelSmall,
                    color = FinTextSecondary
                )
            }
        }
    }
}

@Composable
private fun MetricPill(label: String) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = FinBg,
        border = BorderStroke(1.dp, FinBorderSubtle)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = FinTextSecondary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

private fun formatCompactTokens(tokens: Long): String = when {
    tokens >= 1_000_000L -> String.format(Locale.US, "%.1fM", tokens / 1_000_000.0)
    tokens >= 1_000L -> String.format(Locale.US, "%.1fk", tokens / 1_000.0)
    else -> tokens.toString()
}
