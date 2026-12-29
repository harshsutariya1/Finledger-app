package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.Account
import com.example.data.PdfAccentColor
import com.example.data.PdfExportOptions
import com.example.data.PdfReportGenerator
import com.example.data.PdfSortOption
import com.example.data.PdfTemplateStyle
import com.example.data.TransactionRecord
import com.example.data.TransactionType
import com.example.ui.components.FinCircleIconButton
import com.example.ui.theme.FinBg
import com.example.ui.theme.FinBorder
import com.example.ui.theme.FinBorderSubtle
import com.example.ui.theme.FinCoralRed
import com.example.ui.theme.FinOnWhite
import com.example.ui.theme.FinSkyBlue
import com.example.ui.theme.FinSkyBlueDim
import com.example.ui.theme.FinSurface
import com.example.ui.theme.FinSurfaceMuted
import com.example.ui.theme.FinTextPrimary
import com.example.ui.theme.FinTextSecondary
import com.example.ui.theme.FinTextTertiary
import com.example.ui.theme.FinWhite
import kotlinx.coroutines.launch
import java.util.Calendar

private enum class PdfDatePreset(val label: String) {
    ALL_TIME("All time"),
    THIS_MONTH("This month"),
    LAST_MONTH("Last month"),
    LAST_3_MONTHS("Last 3 months"),
    THIS_YEAR("This year")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PdfExportSheet(
    transactions: List<TransactionRecord>,
    accounts: List<Account>,
    currencySymbol: String,
    initialPeriodLabel: String? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var title by remember { mutableStateOf("FinLedger Statement") }
    var subtitle by remember { mutableStateOf("Personal Finance Report") }
    var selectedPeriod by remember { mutableStateOf(PdfDatePreset.ALL_TIME) }
    var selectedTypes by remember {
        mutableStateOf(setOf(TransactionType.EXPENSE, TransactionType.INCOME, TransactionType.TRANSFER))
    }
    var selectedAccountIds by remember { mutableStateOf<Set<String>>(emptySet()) } // empty = all
    var templateStyle by remember { mutableStateOf(PdfTemplateStyle.EXECUTIVE) }
    var accentColor by remember { mutableStateOf(PdfAccentColor.INDIGO) }
    var sortOption by remember { mutableStateOf(PdfSortOption.NEWEST) }
    var includeSummary by remember { mutableStateOf(true) }
    var includeBreakdown by remember { mutableStateOf(true) }
    var includeAccountCol by remember { mutableStateOf(true) }
    var includeNotesCol by remember { mutableStateOf(true) }

    var isGenerating by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val filtered = remember(transactions, selectedPeriod, selectedTypes, selectedAccountIds) {
        val range = resolvePresetRange(selectedPeriod)
        transactions.filter { tx ->
            if (tx.transactionType == TransactionType.ADJUSTMENT) return@filter false
            if (tx.transactionType !in selectedTypes) return@filter false
            if (range != null && (tx.timestampEpochMs < range.first || tx.timestampEpochMs > range.second)) return@filter false
            if (selectedAccountIds.isNotEmpty()) {
                val matchSrc = tx.accountId in selectedAccountIds
                val matchDst = tx.toAccountId != null && tx.toAccountId in selectedAccountIds
                if (!matchSrc && !matchDst) return@filter false
            }
            true
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isGenerating) onDismiss() },
        sheetState = sheetState,
        containerColor = FinSurface,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Export PDF Report", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = FinTextPrimary)
                    Text("Customize layout, filters & columns", style = MaterialTheme.typography.bodySmall, color = FinTextSecondary)
                }
                FinCircleIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Close",
                    onClick = { if (!isGenerating) onDismiss() }
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Report Title & Subtitle
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { if (it.length <= 50) title = it },
                        label = { Text("Report title") },
                        singleLine = true,
                        colors = pdfFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("pdf_title_input")
                    )
                    OutlinedTextField(
                        value = subtitle,
                        onValueChange = { if (it.length <= 80) subtitle = it },
                        label = { Text("Subtitle / note") },
                        singleLine = true,
                        colors = pdfFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Template Style Selector
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Template design", style = MaterialTheme.typography.labelLarge, color = FinTextSecondary)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PdfTemplateStyle.entries.forEach { style ->
                            val active = templateStyle == style
                            Surface(
                                onClick = { templateStyle = style },
                                shape = RoundedCornerShape(14.dp),
                                color = if (active) FinSkyBlueDim else FinSurfaceMuted,
                                border = BorderStroke(1.dp, if (active) FinSkyBlue else FinBorderSubtle),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Mini visual swatch of template
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (style == PdfTemplateStyle.MODERN_DARK) Color(0xFF0C0D11) else Color.White,
                                        border = BorderStroke(1.dp, if (style == PdfTemplateStyle.EXECUTIVE) Color(accentColor.hex) else FinBorder),
                                        modifier = Modifier.size(width = 28.dp, height = 34.dp)
                                    ) {
                                        Box(modifier = Modifier.padding(3.dp)) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(7.dp)
                                                    .clip(RoundedCornerShape(2.dp))
                                                    .background(
                                                        when (style) {
                                                            PdfTemplateStyle.EXECUTIVE -> Color(accentColor.hex)
                                                            PdfTemplateStyle.MINIMAL -> Color(0xFF111827)
                                                            PdfTemplateStyle.MODERN_DARK -> Color(accentColor.hex)
                                                        }
                                                    )
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(style.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = FinTextPrimary)
                                        Text(style.subtitle, style = MaterialTheme.typography.bodySmall, color = FinTextSecondary)
                                    }
                                    if (active) {
                                        Icon(Icons.Rounded.Check, contentDescription = null, tint = FinSkyBlue, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                // Accent Color Swatches
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Accent color", style = MaterialTheme.typography.labelLarge, color = FinTextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PdfAccentColor.entries.forEach { swatch ->
                            val selected = accentColor == swatch
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable { accentColor = swatch }
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color(swatch.hex))
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = swatch.label,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = FinBorderSubtle, thickness = 0.5.dp)

                // Period
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Date range", style = MaterialTheme.typography.labelLarge, color = FinTextSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PdfDatePreset.entries.forEach { p ->
                            val active = selectedPeriod == p
                            Surface(
                                onClick = { selectedPeriod = p },
                                shape = RoundedCornerShape(16.dp),
                                color = if (active) FinSkyBlueDim else FinSurfaceMuted,
                                border = BorderStroke(1.dp, if (active) FinSkyBlue else FinBorderSubtle)
                            ) {
                                Text(
                                    text = p.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) FinSkyBlue else FinTextSecondary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }

                // Types
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Include transaction types", style = MaterialTheme.typography.labelLarge, color = FinTextSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(TransactionType.EXPENSE, TransactionType.INCOME, TransactionType.TRANSFER).forEach { t ->
                            val active = t in selectedTypes
                            Surface(
                                onClick = {
                                    selectedTypes = if (active && selectedTypes.size > 1) selectedTypes - t else selectedTypes + t
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = if (active) FinSkyBlueDim else FinSurfaceMuted,
                                border = BorderStroke(1.dp, if (active) FinSkyBlue else FinBorderSubtle)
                            ) {
                                Text(
                                    text = t.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) FinSkyBlue else FinTextSecondary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }

                // Optional Account filter
                if (accounts.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Accounts (${if (selectedAccountIds.isEmpty()) "All" else "${selectedAccountIds.size} selected"})", style = MaterialTheme.typography.labelLarge, color = FinTextSecondary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                onClick = { selectedAccountIds = emptySet() },
                                shape = RoundedCornerShape(16.dp),
                                color = if (selectedAccountIds.isEmpty()) FinSkyBlueDim else FinSurfaceMuted,
                                border = BorderStroke(1.dp, if (selectedAccountIds.isEmpty()) FinSkyBlue else FinBorderSubtle)
                            ) {
                                Text(
                                    text = "All",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selectedAccountIds.isEmpty()) FinSkyBlue else FinTextSecondary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                            accounts.forEach { acc ->
                                val active = acc.id in selectedAccountIds
                                Surface(
                                    onClick = {
                                        selectedAccountIds = if (active) selectedAccountIds - acc.id else selectedAccountIds + acc.id
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (active) FinSkyBlueDim else FinSurfaceMuted,
                                    border = BorderStroke(1.dp, if (active) FinSkyBlue else FinBorderSubtle)
                                ) {
                                    Text(
                                        text = acc.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (active) FinSkyBlue else FinTextSecondary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Sort
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Sort order", style = MaterialTheme.typography.labelLarge, color = FinTextSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PdfSortOption.entries.forEach { opt ->
                            val active = sortOption == opt
                            Surface(
                                onClick = { sortOption = opt },
                                shape = RoundedCornerShape(16.dp),
                                color = if (active) FinSkyBlueDim else FinSurfaceMuted,
                                border = BorderStroke(1.dp, if (active) FinSkyBlue else FinBorderSubtle)
                            ) {
                                Text(
                                    text = opt.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (active) FinSkyBlue else FinTextSecondary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }

                // Sections & Columns
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Report sections & columns", style = MaterialTheme.typography.labelLarge, color = FinTextSecondary)
                    PdfToggleRow("Summary totals card", includeSummary) { includeSummary = it }
                    PdfToggleRow("Top expense categories chart", includeBreakdown) { includeBreakdown = it }
                    PdfToggleRow("Account column", includeAccountCol) { includeAccountCol = it }
                    PdfToggleRow("Notes / details column", includeNotesCol) { includeNotesCol = it }
                }
            }

            errorMsg?.let {
                Spacer(modifier = Modifier.height(8.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = FinCoralRed)
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "${filtered.size} ${if (filtered.size == 1) "transaction" else "transactions"} will be included",
                style = MaterialTheme.typography.labelSmall,
                color = FinTextTertiary,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            Button(
                onClick = {
                    if (isGenerating) return@Button
                    errorMsg = null
                    isGenerating = true
                    val effectivePeriod = if (selectedPeriod == PdfDatePreset.ALL_TIME && !initialPeriodLabel.isNullOrBlank()) {
                        initialPeriodLabel
                    } else selectedPeriod.label
                    val opts = PdfExportOptions(
                        title = title.trim().ifBlank { "FinLedger Statement" },
                        subtitle = subtitle.trim().ifBlank { "Personal Finance Report" },
                        periodLabel = effectivePeriod,
                        templateStyle = templateStyle,
                        accentColor = accentColor,
                        includeSummary = includeSummary,
                        includeCategoryBreakdown = includeBreakdown,
                        includeAccountColumn = includeAccountCol,
                        includeNotesColumn = includeNotesCol,
                        sortOption = sortOption,
                        currencySymbol = currencySymbol
                    )
                    scope.launch {
                        PdfReportGenerator.generateAndShare(context, filtered, opts)
                            .onSuccess { file ->
                                isGenerating = false
                                PdfReportGenerator.sharePdfFile(context, file, opts.title)
                                onDismiss()
                            }
                            .onFailure { err ->
                                isGenerating = false
                                errorMsg = err.localizedMessage ?: "Failed to generate PDF report."
                            }
                    }
                },
                enabled = !isGenerating && filtered.isNotEmpty(),
                shape = RoundedCornerShape(26.dp),
                colors = ButtonDefaults.buttonColors(containerColor = FinWhite, contentColor = FinOnWhite),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("pdf_generate_share_btn")
            ) {
                if (isGenerating) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = FinOnWhite, strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Generating PDF...", fontWeight = FontWeight.Bold)
                } else {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Generate & Share PDF", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun PdfToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = FinTextPrimary)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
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

@Composable
private fun pdfFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = FinSkyBlue,
    unfocusedBorderColor = FinBorder,
    focusedTextColor = FinTextPrimary,
    unfocusedTextColor = FinTextPrimary,
    focusedContainerColor = FinBg,
    unfocusedContainerColor = FinBg
)

private fun resolvePresetRange(preset: PdfDatePreset): Pair<Long, Long>? {
    if (preset == PdfDatePreset.ALL_TIME) return null
    val now = Calendar.getInstance()
    val end = Calendar.getInstance().apply {
        timeInMillis = now.timeInMillis
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }.timeInMillis
    return when (preset) {
        PdfDatePreset.ALL_TIME -> null
        PdfDatePreset.THIS_MONTH -> {
            val start = Calendar.getInstance().apply {
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            start to end
        }
        PdfDatePreset.LAST_MONTH -> {
            val s = Calendar.getInstance().apply {
                add(Calendar.MONTH, -1)
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val e = Calendar.getInstance().apply {
                timeInMillis = s.timeInMillis
                set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59)
                set(Calendar.MILLISECOND, 999)
            }
            s.timeInMillis to e.timeInMillis
        }
        PdfDatePreset.LAST_3_MONTHS -> {
            val start = Calendar.getInstance().apply {
                add(Calendar.MONTH, -3)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            start to end
        }
        PdfDatePreset.THIS_YEAR -> {
            val start = Calendar.getInstance().apply {
                set(Calendar.MONTH, Calendar.JANUARY)
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            start to end
        }
    }
}
