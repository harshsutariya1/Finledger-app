package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.TransactionRecord
import com.example.data.TransactionType
import com.example.data.UserProfile
import com.example.data.formatDateShort
import com.example.data.formatDayMonthShort
import com.example.data.formatMoney
import com.example.data.formatMonthYear
import com.example.data.shareCsvExport
import com.example.ui.components.CategoryDonutChart
import com.example.ui.components.DayWiseBarChart
import com.example.ui.components.DonutSlice
import com.example.ui.components.FinCircleIconButton
import com.example.ui.components.SegmentedPillBar
import com.example.ui.components.TrendPoint
import com.example.ui.components.TrendsLineChart
import com.example.ui.components.categoryColor
import com.example.ui.components.categoryIcon
import com.example.ui.components.finEntrance
import com.example.ui.components.rememberAnimatedAmount
import com.example.ui.theme.FinBg
import com.example.ui.theme.FinBorder
import com.example.ui.theme.FinBorderSubtle
import com.example.ui.theme.FinCoralRed
import com.example.ui.theme.FinMintGreen
import com.example.ui.theme.FinSurface
import com.example.ui.theme.FinSurfaceElevated
import com.example.ui.theme.FinTextPrimary
import com.example.ui.theme.FinTextSecondary
import com.example.ui.theme.FinTextTertiary
import com.example.ui.theme.FinWhite
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit

private enum class AnalysisPeriod(val label: String) {
    WEEK("Week"),
    MONTH("Month"),
    YEAR("Year"),
    CUSTOM("Custom")
}

private enum class AnalysisFlowMode(val label: String) {
    SPENDING("Spending"),
    INCOME("Income")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalysisScreen(
    profile: UserProfile?,
    transactions: List<TransactionRecord>,
    onCategoryClick: (category: String, type: TransactionType) -> Unit,
    contentPadding: PaddingValues
) {
    val context = LocalContext.current
    val currency = profile?.currencySymbol ?: "₹"

    var selectedPeriod by remember { mutableStateOf(AnalysisPeriod.MONTH) }
    var periodOffset by remember { mutableIntStateOf(0) }
    var showCustomPicker by remember { mutableStateOf(false) }
    var customStartMs by remember {
        mutableStateOf(
            Calendar.getInstance().apply {
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
            }.timeInMillis
        )
    }
    var customEndMs by remember { mutableStateOf(System.currentTimeMillis()) }

    var categoryMode by remember { mutableStateOf(AnalysisFlowMode.SPENDING) }
    var trendsMode by remember { mutableStateOf(AnalysisFlowMode.SPENDING) }

    val (rangeStart, rangeEnd, periodLabel) = remember(selectedPeriod, periodOffset, customStartMs, customEndMs) {
        computeDateRange(selectedPeriod, periodOffset, customStartMs, customEndMs)
    }

    val periodTransactions = remember(transactions, rangeStart, rangeEnd) {
        transactions.filter { tx ->
            tx.timestampEpochMs in rangeStart..rangeEnd &&
                (tx.transactionType == TransactionType.EXPENSE || tx.transactionType == TransactionType.INCOME)
        }
    }

    val totalSpending = remember(periodTransactions) {
        periodTransactions.filter { it.transactionType == TransactionType.EXPENSE }.sumOf { it.amount }
    }
    val totalIncome = remember(periodTransactions) {
        periodTransactions.filter { it.transactionType == TransactionType.INCOME }.sumOf { it.amount }
    }
    val netBalance = totalIncome - totalSpending
    val animatedSpending = rememberAnimatedAmount(totalSpending)
    val animatedIncome = rememberAnimatedAmount(totalIncome)
    val animatedNetBalance = rememberAnimatedAmount(netBalance)

    // Category breakdown
    val categoryTotals = remember(periodTransactions, categoryMode) {
        val targetType = if (categoryMode == AnalysisFlowMode.SPENDING) TransactionType.EXPENSE else TransactionType.INCOME
        periodTransactions
            .filter { it.transactionType == targetType }
            .groupBy { it.category }
            .mapValues { entry -> entry.value.sumOf { it.amount } }
            .entries
            .sortedByDescending { it.value }
            .mapIndexed { idx, entry ->
                DonutSlice(
                    label = entry.key,
                    value = entry.value,
                    color = categoryColor(entry.key, idx)
                )
            }
    }

    // Trends (Cumulative Line + Day-wise Bars)
    val (trendPoints, dayWisePoints, projectionPoint) = remember(periodTransactions, trendsMode, rangeStart, rangeEnd, selectedPeriod) {
        val targetType = if (trendsMode == AnalysisFlowMode.SPENDING) TransactionType.EXPENSE else TransactionType.INCOME
        val relevant = periodTransactions.filter { it.transactionType == targetType }
        buildTrendSeries(relevant, rangeStart, rangeEnd, selectedPeriod)
    }

    val trendsColor = if (trendsMode == AnalysisFlowMode.SPENDING) FinCoralRed else FinMintGreen

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(FinBg),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 14.dp,
            bottom = contentPadding.calculateBottomPadding() + 100.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header matching Screenshot 5
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Analysis",
                    style = MaterialTheme.typography.headlineLarge,
                    fontSize = 32.sp,
                    color = FinTextPrimary
                )
                FinCircleIconButton(
                    icon = Icons.Rounded.Download,
                    contentDescription = "Export CSV",
                    onClick = {
                        shareCsvExport(context, periodTransactions, periodLabel, currency)
                    },
                    modifier = Modifier.testTag("analysis_export_btn")
                )
            }
        }

        // Segmented Pill: Week | Month | Year | Custom
        item {
            SegmentedPillBar(
                items = AnalysisPeriod.entries,
                selectedItem = selectedPeriod,
                labelProvider = { it.label },
                onItemSelected = { period ->
                    selectedPeriod = period
                    periodOffset = 0
                    if (period == AnalysisPeriod.CUSTOM) showCustomPicker = true
                },
                testTagPrefix = "period"
            )
        }

        // Date Navigator Card matching Screenshot 5
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = FinSurface,
                border = BorderStroke(1.dp, FinBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = {
                            if (selectedPeriod == AnalysisPeriod.CUSTOM) showCustomPicker = true
                            else periodOffset -= 1
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = "Previous period",
                            tint = FinTextPrimary
                        )
                    }
                    AnimatedContent(
                        targetState = periodOffset to periodLabel,
                        transitionSpec = {
                            val forward = targetState.first >= initialState.first
                            (slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) {
                                if (forward) it / 3 else -it / 3
                            } + fadeIn(tween(180))) togetherWith
                                (slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) {
                                    if (forward) -it / 3 else it / 3
                                } + fadeOut(tween(140)))
                        },
                        label = "analysis_period_label"
                    ) { (_, label) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.titleLarge,
                                color = FinTextPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            val count = periodTransactions.size
                            Text(
                                text = "$count ${if (count == 1) "TRANSACTION" else "TRANSACTIONS"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = FinTextSecondary
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            if (selectedPeriod == AnalysisPeriod.CUSTOM) showCustomPicker = true
                            else periodOffset += 1
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Next period",
                            tint = FinTextPrimary
                        )
                    }
                }
            }
        }

        // Gradient Summary Card (SPENDING / INCOME / Net Balance) matching Screenshot 5
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .finEntrance(index = 0, initialOffsetY = 20f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                FinCoralRed.copy(alpha = 0.14f),
                                FinSurfaceElevated,
                                FinMintGreen.copy(alpha = 0.14f)
                            )
                        )
                    )
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, FinBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "SPENDING",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp,
                                    color = FinCoralRed
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                AutoResizeAmountText(
                                    text = formatMoney(animatedSpending, currency),
                                    baseStyle = MaterialTheme.typography.headlineLarge.copy(
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = FinTextPrimary,
                                    textAlign = TextAlign.Start,
                                    minFontSize = 10.sp,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.End
                            ) {
                                Text(
                                    text = "INCOME",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp,
                                    color = FinMintGreen
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                AutoResizeAmountText(
                                    text = formatMoney(animatedIncome, currency),
                                    baseStyle = MaterialTheme.typography.headlineLarge.copy(
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = FinTextPrimary,
                                    textAlign = TextAlign.End,
                                    minFontSize = 10.sp,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(18.dp))
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = FinBg.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Net Balance",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = FinTextSecondary,
                                    maxLines = 1
                                )
                                AutoResizeAmountText(
                                    text = formatMoney(animatedNetBalance, currency),
                                    baseStyle = MaterialTheme.typography.titleLarge.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (netBalance > 0.001) FinMintGreen else FinTextPrimary,
                                    textAlign = TextAlign.End,
                                    minFontSize = 10.sp,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Categories Section matching Screenshots 3 & 5
        item {
            Text(
                text = "Categories",
                style = MaterialTheme.typography.headlineMedium,
                color = FinTextPrimary,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = FinSurface,
                border = BorderStroke(1.dp, FinBorderSubtle),
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(tween(280, easing = FastOutSlowInEasing))
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    SegmentedPillBar(
                        items = AnalysisFlowMode.entries,
                        selectedItem = categoryMode,
                        labelProvider = { it.label },
                        onItemSelected = { categoryMode = it },
                        testTagPrefix = "cat_mode",
                        modifier = Modifier.fillMaxWidth(0.75f)
                    )
                    Spacer(modifier = Modifier.height(22.dp))
                    CategoryDonutChart(slices = categoryTotals)
                    Spacer(modifier = Modifier.height(22.dp))

                    if (categoryTotals.isEmpty()) {
                        Text(
                            text = "No ${categoryMode.label.lowercase()} data for this period",
                            style = MaterialTheme.typography.bodyMedium,
                            color = FinTextTertiary
                        )
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val selectedType = if (categoryMode == AnalysisFlowMode.SPENDING) {
                                TransactionType.EXPENSE
                            } else {
                                TransactionType.INCOME
                            }
                            categoryTotals.forEachIndexed { idx, slice ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { onCategoryClick(slice.label, selectedType) }
                                        .padding(horizontal = 6.dp, vertical = 8.dp)
                                        .testTag("analysis_category_${slice.label.lowercase().replace(" ", "_")}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(FinSurfaceElevated),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = categoryIcon(slice.label),
                                            contentDescription = null,
                                            tint = slice.color,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Text(
                                        text = slice.label,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = FinTextPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = formatMoney(slice.value, currency),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = FinTextPrimary
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = "View ${slice.label} transactions",
                                        tint = FinTextTertiary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                if (idx < categoryTotals.lastIndex) {
                                    HorizontalDivider(color = FinBorderSubtle, thickness = 0.5.dp)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Trends Section matching Screenshot 3
        item {
            Text(
                text = "Trends",
                style = MaterialTheme.typography.headlineMedium,
                color = FinTextPrimary,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = FinSurface,
                border = BorderStroke(1.dp, FinBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        SegmentedPillBar(
                            items = AnalysisFlowMode.entries,
                            selectedItem = trendsMode,
                            labelProvider = { it.label },
                            onItemSelected = { trendsMode = it },
                            testTagPrefix = "trend_mode",
                            modifier = Modifier.fillMaxWidth(0.75f)
                        )
                    }
                    Spacer(modifier = Modifier.height(22.dp))
                    Text(
                        text = "Total",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = FinTextPrimary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    TrendsLineChart(
                        points = trendPoints,
                        lineColor = trendsColor,
                        projectionPoint = projectionPoint
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Text(
                        text = "Day-wise",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = FinTextPrimary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    DayWiseBarChart(
                        points = dayWisePoints,
                        barColor = trendsColor
                    )
                }
            }
        }
    }

    if (showCustomPicker) {
        val initialStartUtc = remember(customStartMs) {
            val local = Calendar.getInstance().apply { timeInMillis = customStartMs }
            Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                clear()
                set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
            }.timeInMillis
        }
        val initialEndUtc = remember(customEndMs) {
            val local = Calendar.getInstance().apply { timeInMillis = customEndMs }
            Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                clear()
                set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
            }.timeInMillis
        }
        val state = rememberDateRangePickerState(
            initialSelectedStartDateMillis = initialStartUtc,
            initialSelectedEndDateMillis = initialEndUtc
        )
        DatePickerDialog(
            onDismissRequest = { showCustomPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val sUtc = state.selectedStartDateMillis
                        val eUtc = state.selectedEndDateMillis
                        if (sUtc != null && eUtc != null) {
                            val startUtcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = sUtc }
                            val endUtcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = eUtc }
                            val localStart = Calendar.getInstance().apply {
                                set(startUtcCal.get(Calendar.YEAR), startUtcCal.get(Calendar.MONTH), startUtcCal.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
                                set(Calendar.MILLISECOND, 0)
                            }.timeInMillis
                            val localEnd = Calendar.getInstance().apply {
                                set(endUtcCal.get(Calendar.YEAR), endUtcCal.get(Calendar.MONTH), endUtcCal.get(Calendar.DAY_OF_MONTH), 23, 59, 59)
                                set(Calendar.MILLISECOND, 999)
                            }.timeInMillis
                            customStartMs = minOf(localStart, localEnd)
                            customEndMs = maxOf(localStart, localEnd)
                        }
                        showCustomPicker = false
                    }
                ) {
                    Text("Apply", color = FinWhite)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomPicker = false }) {
                    Text("Cancel", color = FinTextSecondary)
                }
            }
        ) {
            DateRangePicker(state = state)
        }
    }
}

private fun computeDateRange(
    period: AnalysisPeriod,
    offset: Int,
    customStartMs: Long,
    customEndMs: Long
): Triple<Long, Long, String> {
    val cal = Calendar.getInstance()
    return when (period) {
        AnalysisPeriod.WEEK -> {
            cal.add(Calendar.WEEK_OF_YEAR, offset)
            cal.set(Calendar.DAY_OF_WEEK, cal.firstDayOfWeek)
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            val start = cal.timeInMillis
            cal.add(Calendar.DAY_OF_YEAR, 6)
            cal.set(Calendar.HOUR_OF_DAY, 23)
            cal.set(Calendar.MINUTE, 59)
            cal.set(Calendar.SECOND, 59)
            val end = cal.timeInMillis
            Triple(start, end, "${formatDateShort(start)} - ${formatDateShort(end)}")
        }
        AnalysisPeriod.MONTH -> {
            cal.set(Calendar.DAY_OF_MONTH, 1)
            cal.add(Calendar.MONTH, offset)
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            val start = cal.timeInMillis
            val label = formatMonthYear(start)
            cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
            cal.set(Calendar.HOUR_OF_DAY, 23)
            cal.set(Calendar.MINUTE, 59)
            cal.set(Calendar.SECOND, 59)
            val end = cal.timeInMillis
            Triple(start, end, label)
        }
        AnalysisPeriod.YEAR -> {
            cal.add(Calendar.YEAR, offset)
            val year = cal.get(Calendar.YEAR)
            cal.set(year, Calendar.JANUARY, 1, 0, 0, 0)
            cal.set(Calendar.MILLISECOND, 0)
            val start = cal.timeInMillis
            cal.set(year, Calendar.DECEMBER, 31, 23, 59, 59)
            val end = cal.timeInMillis
            Triple(start, end, year.toString())
        }
        AnalysisPeriod.CUSTOM -> {
            Triple(customStartMs, customEndMs, "${formatDateShort(customStartMs)} - ${formatDateShort(customEndMs)}")
        }
    }
}

private fun buildTrendSeries(
    transactions: List<TransactionRecord>,
    rangeStart: Long,
    rangeEnd: Long,
    period: AnalysisPeriod
): Triple<List<TrendPoint>, List<TrendPoint>, TrendPoint?> {
    if (period == AnalysisPeriod.YEAR) {
        val monthBuckets = DoubleArray(12)
        val cal = Calendar.getInstance()
        transactions.forEach { tx ->
            cal.timeInMillis = tx.timestampEpochMs
            monthBuckets[cal.get(Calendar.MONTH)] += tx.amount
        }
        val monthLabels = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        var running = 0.0
        val cum = monthBuckets.mapIndexed { idx, amt ->
            running += amt
            TrendPoint(monthLabels[idx], running)
        }
        val bars = monthBuckets.mapIndexed { idx, amt -> TrendPoint(monthLabels[idx], amt) }
        return Triple(cum, bars, null)
    }

    val spanMs = (rangeEnd - rangeStart).coerceAtLeast(1L)
    val rawDays = ((spanMs / TimeUnit.DAYS.toMillis(1)).toInt() + 1).coerceAtLeast(1)
    val bucketCount = rawDays.coerceAtMost(31)
    val bucketSpanMs = (spanMs + 1L).toDouble() / bucketCount.toDouble()
    val buckets = DoubleArray(bucketCount)
    val labels = Array(bucketCount) { "" }
    val cal = Calendar.getInstance()
    for (i in 0 until bucketCount) {
        cal.timeInMillis = rangeStart + (i * bucketSpanMs).toLong()
        labels[i] = formatDayMonthShort(cal.timeInMillis)
    }
    transactions.forEach { tx ->
        if (tx.timestampEpochMs in rangeStart..rangeEnd) {
            val idx = ((tx.timestampEpochMs - rangeStart).toDouble() / bucketSpanMs)
                .toInt()
                .coerceIn(0, bucketCount - 1)
            buckets[idx] += tx.amount
        }
    }
    var running = 0.0
    val nowMs = System.currentTimeMillis()
    val todayIdx = if (nowMs in rangeStart..rangeEnd) {
        ((nowMs - rangeStart).toDouble() / bucketSpanMs).toInt().coerceIn(0, bucketCount - 1)
    } else {
        bucketCount - 1
    }

    val cum = mutableListOf<TrendPoint>()
    for (i in 0..todayIdx) {
        running += buckets[i]
        cum.add(TrendPoint(labels[i], running))
    }
    val bars = buckets.mapIndexed { i, v -> TrendPoint(labels[i], v) }

    val projection = if (todayIdx < bucketCount - 1 && running > 0.0) {
        val elapsedBuckets = (todayIdx + 1).coerceAtLeast(1)
        val projectedEnd = running * (bucketCount.toDouble() / elapsedBuckets.toDouble())
        TrendPoint(labels[bucketCount - 1], projectedEnd)
    } else null

    return Triple(cum, bars, projection)
}

@Composable
private fun AutoResizeAmountText(
    text: String,
    baseStyle: TextStyle,
    color: Color,
    textAlign: TextAlign,
    minFontSize: TextUnit = 10.sp,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current

    BoxWithConstraints(modifier = modifier) {
        val maxWidthPx = with(density) { maxWidth.roundToPx() }
        val safetyPx = with(density) { 4.dp.roundToPx() }
        val targetWidthPx = (maxWidthPx - safetyPx).coerceAtLeast(1)
        val baseSize = if (baseStyle.fontSize != TextUnit.Unspecified) baseStyle.fontSize else 28.sp

        val fittedSize = remember(text, targetWidthPx, baseSize, minFontSize, baseStyle.fontWeight, density.fontScale) {
            var candidateSp = baseSize.value
            val minSp = minFontSize.value.coerceAtMost(candidateSp)
            while (candidateSp > minSp) {
                val style = baseStyle.copy(
                    fontSize = candidateSp.sp,
                    lineHeight = (candidateSp * 1.15f).sp
                )
                val measured = textMeasurer.measure(
                    text = text,
                    style = style,
                    maxLines = 1,
                    softWrap = false,
                    constraints = Constraints(maxWidth = Constraints.Infinity)
                )
                if (measured.size.width <= targetWidthPx) {
                    break
                }
                candidateSp = (candidateSp - 0.5f).coerceAtLeast(minSp)
            }
            candidateSp.sp
        }

        Text(
            text = text,
            style = baseStyle.copy(
                fontSize = fittedSize,
                lineHeight = fittedSize * 1.15f
            ),
            color = color,
            textAlign = textAlign,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
