package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FilterListOff
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Account
import com.example.data.TransactionRecord
import com.example.data.TransactionType
import com.example.data.formatDateFull
import com.example.data.formatDateShort
import com.example.data.formatMoney
import com.example.data.shareCsvExport
import com.example.ui.components.EmptyLedgerCard
import com.example.ui.components.FinCircleIconButton
import com.example.ui.components.finEntrance
import com.example.ui.components.rememberAnimatedAmount
import com.example.ui.theme.FinBg
import com.example.ui.theme.FinBorder
import com.example.ui.theme.FinBorderSubtle
import com.example.ui.theme.FinCoralRed
import com.example.ui.theme.FinMintGreen
import com.example.ui.theme.FinOnWhite
import com.example.ui.theme.FinSkyBlue
import com.example.ui.theme.FinSkyBlueDim
import com.example.ui.theme.FinSurface
import com.example.ui.theme.FinSurfaceElevated
import com.example.ui.theme.FinSurfaceMuted
import com.example.ui.theme.FinTextPrimary
import com.example.ui.theme.FinTextSecondary
import com.example.ui.theme.FinTextTertiary
import com.example.ui.theme.FinViolet
import com.example.ui.theme.FinVioletBg
import com.example.ui.theme.FinVioletBorder
import com.example.ui.theme.FinWhite
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

enum class TxDateFilter(val label: String) {
    ALL_TIME("All time"),
    TODAY("Today"),
    YESTERDAY("Yesterday"),
    LAST_7_DAYS("Last 7 days"),
    THIS_MONTH("This month"),
    LAST_MONTH("Last month"),
    LAST_3_MONTHS("Last 3 months"),
    CUSTOM("Custom")
}

enum class TxSortOrder(val label: String) {
    NEWEST("Newest first"),
    OLDEST("Oldest first"),
    HIGHEST_AMOUNT("Highest amount"),
    LOWEST_AMOUNT("Lowest amount")
}

private data class TxDateGroup(
    val key: String,
    val label: String,
    val entries: List<TransactionRecord>,
    val expenseTotal: Double,
    val incomeTotal: Double
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllTransactionsScreen(
    transactions: List<TransactionRecord>,
    accounts: List<Account>,
    currencySymbol: String,
    showBalance: Boolean,
    initialCategory: String? = null,
    initialType: TransactionType? = null,
    onEditTransaction: (TransactionRecord) -> Unit,
    onCopyTransaction: (TransactionRecord) -> Unit = {},
    onDeleteTransaction: (TransactionRecord) -> Unit,
    onAddTransactionClick: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current

    var searchQuery by remember { mutableStateOf("") }
    var selectedType by remember(initialType) { mutableStateOf(initialType) }
    var selectedDateFilter by remember { mutableStateOf(TxDateFilter.ALL_TIME) }
    var customStartMs by remember { mutableStateOf<Long?>(null) }
    var customEndMs by remember { mutableStateOf<Long?>(null) }
    var selectedAccountIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedCategories by remember(initialCategory) {
        mutableStateOf(
            if (!initialCategory.isNullOrBlank()) setOf(initialCategory) else emptySet()
        )
    }
    var minAmountText by remember { mutableStateOf("") }
    var maxAmountText by remember { mutableStateOf("") }
    var sortOrder by remember { mutableStateOf(TxSortOrder.NEWEST) }

    var showFilterSheet by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var selectedTxForDetail by remember { mutableStateOf<TransactionRecord?>(null) }

    val visibleTransactions = remember(transactions) {
        transactions.filter { it.transactionType != TransactionType.ADJUSTMENT }
    }

    val availableCategories = remember(visibleTransactions) {
        visibleTransactions.map { it.category.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
    }

    val minAmount = remember(minAmountText) { minAmountText.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } }
    val maxAmount = remember(maxAmountText) { maxAmountText.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } }

    val activeFilterCount = remember(
        selectedType,
        selectedDateFilter,
        selectedAccountIds,
        selectedCategories,
        minAmount,
        maxAmount
    ) {
        var count = 0
        if (selectedType != null) count++
        if (selectedDateFilter != TxDateFilter.ALL_TIME) count++
        if (selectedAccountIds.isNotEmpty()) count++
        if (selectedCategories.isNotEmpty()) count++
        if (minAmount != null || maxAmount != null) count++
        count
    }

    val hasAnyFilterOrSearch = activeFilterCount > 0 || searchQuery.isNotBlank()

    fun clearAllFilters() {
        searchQuery = ""
        selectedType = null
        selectedDateFilter = TxDateFilter.ALL_TIME
        customStartMs = null
        customEndMs = null
        selectedAccountIds = emptySet()
        selectedCategories = emptySet()
        minAmountText = ""
        maxAmountText = ""
    }

    val filteredTransactions = remember(
        visibleTransactions,
        searchQuery,
        selectedType,
        selectedDateFilter,
        customStartMs,
        customEndMs,
        selectedAccountIds,
        selectedCategories,
        minAmount,
        maxAmount,
        sortOrder
    ) {
        val range = resolveDateRange(selectedDateFilter, customStartMs, customEndMs)
        val q = searchQuery.trim().lowercase(Locale.getDefault())

        val matched = visibleTransactions.filter { tx ->
            if (selectedType != null && tx.transactionType != selectedType) return@filter false
            if (range != null && (tx.timestampEpochMs < range.first || tx.timestampEpochMs > range.second)) {
                return@filter false
            }
            if (selectedAccountIds.isNotEmpty()) {
                val matchesSrc = tx.accountId in selectedAccountIds
                val matchesDst = tx.toAccountId != null && tx.toAccountId in selectedAccountIds
                if (!matchesSrc && !matchesDst) return@filter false
            }
            if (selectedCategories.isNotEmpty() && tx.category !in selectedCategories) {
                return@filter false
            }
            if (minAmount != null && tx.amount < minAmount) return@filter false
            if (maxAmount != null && tx.amount > maxAmount) return@filter false

            if (q.isNotEmpty()) {
                val rawAmt = if (tx.amount % 1.0 == 0.0) tx.amount.toLong().toString() else String.format(Locale.US, "%.2f", tx.amount)
                val matchesText = tx.note?.lowercase(Locale.getDefault())?.contains(q) == true ||
                    tx.category.lowercase(Locale.getDefault()).contains(q) ||
                    tx.accountName.lowercase(Locale.getDefault()).contains(q) ||
                    tx.toAccountName?.lowercase(Locale.getDefault())?.contains(q) == true ||
                    tx.paymentModeLabel?.lowercase(Locale.getDefault())?.contains(q) == true ||
                    rawAmt.contains(q)
                if (!matchesText) return@filter false
            }
            true
        }

        when (sortOrder) {
            TxSortOrder.NEWEST -> matched.sortedByDescending { it.timestampEpochMs }
            TxSortOrder.OLDEST -> matched.sortedBy { it.timestampEpochMs }
            TxSortOrder.HIGHEST_AMOUNT -> matched.sortedWith(compareByDescending<TransactionRecord> { it.amount }.thenByDescending { it.timestampEpochMs })
            TxSortOrder.LOWEST_AMOUNT -> matched.sortedWith(compareBy<TransactionRecord> { it.amount }.thenByDescending { it.timestampEpochMs })
        }
    }

    val totalExpense = remember(filteredTransactions) {
        filteredTransactions.filter { it.transactionType == TransactionType.EXPENSE }.sumOf { it.amount }
    }
    val totalIncome = remember(filteredTransactions) {
        filteredTransactions.filter { it.transactionType == TransactionType.INCOME }.sumOf { it.amount }
    }
    val netAmount = totalIncome - totalExpense
    val animatedExpense = rememberAnimatedAmount(totalExpense)
    val animatedIncome = rememberAnimatedAmount(totalIncome)
    val animatedNet = rememberAnimatedAmount(netAmount)

    val dateGroups = remember(filteredTransactions, sortOrder) {
        if (sortOrder == TxSortOrder.HIGHEST_AMOUNT || sortOrder == TxSortOrder.LOWEST_AMOUNT) {
            emptyList()
        } else {
            val cal = Calendar.getInstance()
            val todayKey = dayKey(cal)
            cal.add(Calendar.DAY_OF_YEAR, -1)
            val yesterdayKey = dayKey(cal)

            val grouped = LinkedHashMap<String, MutableList<TransactionRecord>>()
            filteredTransactions.forEach { tx ->
                val c = Calendar.getInstance().apply { timeInMillis = tx.timestampEpochMs }
                val k = dayKey(c)
                grouped.getOrPut(k) { mutableListOf() }.add(tx)
            }

            grouped.entries.map { (key, list) ->
                val sampleTs = list.first().timestampEpochMs
                val label = when (key) {
                    todayKey -> "Today"
                    yesterdayKey -> "Yesterday"
                    else -> formatDateFull(sampleTs)
                }
                TxDateGroup(
                    key = key,
                    label = label,
                    entries = list,
                    expenseTotal = list.filter { it.transactionType == TransactionType.EXPENSE }.sumOf { it.amount },
                    incomeTotal = list.filter { it.transactionType == TransactionType.INCOME }.sumOf { it.amount }
                )
            }
        }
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
                modifier = Modifier.testTag("all_tx_back_btn")
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                val screenTitle = if (selectedCategories.size == 1) {
                    selectedCategories.first()
                } else {
                    "All transactions"
                }
                Text(
                    text = screenTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = FinTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${filteredTransactions.size} of ${visibleTransactions.size} entries",
                    style = MaterialTheme.typography.bodySmall,
                    color = FinTextSecondary
                )
            }
            if (filteredTransactions.isNotEmpty()) {
                FinCircleIconButton(
                    icon = Icons.Rounded.Download,
                    contentDescription = "Export filtered CSV",
                    onClick = {
                        shareCsvExport(
                            context = context,
                            transactions = filteredTransactions,
                            periodLabel = selectedDateFilter.label,
                            currencySymbol = currencySymbol
                        )
                    },
                    modifier = Modifier.testTag("all_tx_export_btn")
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Box {
                FinCircleIconButton(
                    icon = Icons.Rounded.Tune,
                    contentDescription = "Open filters",
                    onClick = { showFilterSheet = true },
                    modifier = Modifier.testTag("all_tx_filter_btn")
                )
                if (activeFilterCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = (-2).dp, y = 2.dp)
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(FinSkyBlue),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = activeFilterCount.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = FinOnWhite
                        )
                    }
                }
            }
        }

        // Search bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = {
                Text(
                    "Search note, category, account, amount...",
                    color = FinTextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = FinTextSecondary
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear search",
                            tint = FinTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = FinSurface,
                unfocusedContainerColor = FinSurface,
                focusedBorderColor = FinSkyBlue,
                unfocusedBorderColor = FinBorder,
                focusedTextColor = FinTextPrimary,
                unfocusedTextColor = FinTextPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("all_tx_search_input")
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Quick filter chips row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Date quick pill
            val dateLabel = if (selectedDateFilter == TxDateFilter.CUSTOM && customStartMs != null && customEndMs != null) {
                "${formatDateShort(customStartMs!!)} – ${formatDateShort(customEndMs!!)}"
            } else {
                selectedDateFilter.label
            }
            QuickFilterChip(
                label = dateLabel,
                selected = selectedDateFilter != TxDateFilter.ALL_TIME,
                accentColor = FinViolet,
                leadingIcon = Icons.Rounded.CalendarMonth,
                onClick = { showFilterSheet = true }
            )

            // Type quick pills
            QuickFilterChip(
                label = "All",
                selected = selectedType == null,
                accentColor = FinWhite,
                onClick = { selectedType = null }
            )
            TransactionType.entries.filter { it != TransactionType.ADJUSTMENT }.forEach { t ->
                val accent = when (t) {
                    TransactionType.EXPENSE -> FinCoralRed
                    TransactionType.INCOME -> FinMintGreen
                    TransactionType.TRANSFER -> FinSkyBlue
                    TransactionType.ADJUSTMENT -> FinViolet
                }
                QuickFilterChip(
                    label = t.label,
                    selected = selectedType == t,
                    accentColor = accent,
                    onClick = { selectedType = if (selectedType == t) null else t }
                )
            }

            if (hasAnyFilterOrSearch) {
                QuickFilterChip(
                    label = "Clear",
                    selected = false,
                    accentColor = FinCoralRed,
                    leadingIcon = Icons.Rounded.FilterListOff,
                    onClick = { clearAllFilters() }
                )
            }
        }

        // Active extra filters preview (accounts / categories / amount)
        AnimatedVisibility(
            visible = selectedAccountIds.isNotEmpty() ||
                selectedCategories.isNotEmpty() ||
                minAmount != null ||
                maxAmount != null
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                selectedAccountIds.forEach { accId ->
                    val name = accounts.firstOrNull { it.id == accId }?.name ?: "Account"
                    RemovableFilterPill(label = name) {
                        selectedAccountIds = selectedAccountIds - accId
                    }
                }
                selectedCategories.forEach { cat ->
                    RemovableFilterPill(label = cat) {
                        selectedCategories = selectedCategories - cat
                    }
                }
                if (minAmount != null || maxAmount != null) {
                    val rangeLabel = when {
                        minAmount != null && maxAmount != null -> "${formatMoney(minAmount, currencySymbol)}–${formatMoney(maxAmount, currencySymbol)}"
                        minAmount != null -> "≥ ${formatMoney(minAmount, currencySymbol)}"
                        else -> "≤ ${formatMoney(maxAmount!!, currencySymbol)}"
                    }
                    RemovableFilterPill(label = rangeLabel) {
                        minAmountText = ""
                        maxAmountText = ""
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Summary + Sort row
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Live summary strip
            item(key = "summary_strip") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = FinSurface,
                    border = BorderStroke(1.dp, FinBorderSubtle),
                    modifier = Modifier
                        .fillMaxWidth()
                        .finEntrance(index = 0)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            SummaryMetric(
                                label = "SPENT",
                                value = if (showBalance) formatMoney(animatedExpense, currencySymbol) else "$currencySymbol•••",
                                color = FinCoralRed,
                                modifier = Modifier.weight(1f)
                            )
                            SummaryMetric(
                                label = "INCOME",
                                value = if (showBalance) formatMoney(animatedIncome, currencySymbol) else "$currencySymbol•••",
                                color = FinMintGreen,
                                alignment = Alignment.CenterHorizontally,
                                modifier = Modifier.weight(1f)
                            )
                            SummaryMetric(
                                label = "NET",
                                value = if (showBalance) formatMoney(animatedNet, currencySymbol, showSign = true) else "$currencySymbol•••",
                                color = if (netAmount >= 0) FinSkyBlue else FinCoralRed,
                                alignment = Alignment.End,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Sort bar
            item(key = "sort_bar") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (filteredTransactions.size == 1) "1 transaction" else "${filteredTransactions.size} transactions",
                        style = MaterialTheme.typography.labelLarge,
                        color = FinTextSecondary
                    )
                    Box {
                        Surface(
                            onClick = { showSortMenu = true },
                            shape = RoundedCornerShape(16.dp),
                            color = FinSurfaceElevated,
                            border = BorderStroke(1.dp, FinBorderSubtle),
                            modifier = Modifier.testTag("all_tx_sort_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Sort,
                                    contentDescription = null,
                                    tint = FinSkyBlue,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = sortOrder.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = FinTextPrimary
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            TxSortOrder.entries.forEach { order ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = order.label,
                                            fontWeight = if (order == sortOrder) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        sortOrder = order
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (filteredTransactions.isEmpty()) {
                item(key = "empty_state") {
                    if (visibleTransactions.isEmpty()) {
                        EmptyLedgerCard(
                            icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                            title = "No transactions yet",
                            subtitle = "Add your first income, expense, or transfer to start tracking.",
                            actionLabel = "Add transaction",
                            onAction = onAddTransactionClick
                        )
                    } else {
                        EmptyLedgerCard(
                            icon = Icons.Rounded.Search,
                            title = "No matching transactions",
                            subtitle = "Try adjusting your search or clearing active filters.",
                            actionLabel = "Clear filters",
                            onAction = { clearAllFilters() }
                        )
                    }
                }
            } else if (dateGroups.isNotEmpty()) {
                dateGroups.forEach { group ->
                    item(key = "hdr_${group.key}") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp, bottom = 2.dp, start = 2.dp, end = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = group.label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = FinTextPrimary
                            )
                            val dayNet = group.incomeTotal - group.expenseTotal
                            if (showBalance && (group.expenseTotal > 0.0 || group.incomeTotal > 0.0)) {
                                Text(
                                    text = buildString {
                                        append("${group.entries.size} ")
                                        append(if (group.entries.size == 1) "entry" else "entries")
                                        append(" • ")
                                        append(formatMoney(dayNet, currencySymbol, showSign = true))
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (dayNet >= 0) FinMintGreen else FinCoralRed
                                )
                            } else {
                                Text(
                                    text = "${group.entries.size} ${if (group.entries.size == 1) "entry" else "entries"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FinTextSecondary
                                )
                            }
                        }
                    }
                    items(group.entries, key = { it.id }) { tx ->
                        Box(modifier = Modifier.animateItem()) {
                            TransactionRowCard(
                                tx = tx,
                                currency = currencySymbol,
                                showBalance = showBalance,
                                onClick = { selectedTxForDetail = tx }
                            )
                        }
                    }
                }
            } else {
                items(filteredTransactions, key = { it.id }) { tx ->
                    Box(modifier = Modifier.animateItem()) {
                        TransactionRowCard(
                            tx = tx,
                            currency = currencySymbol,
                            showBalance = showBalance,
                            onClick = { selectedTxForDetail = tx }
                        )
                    }
                }
            }
        }
    }

    if (showFilterSheet) {
        TransactionFilterSheet(
            accounts = accounts,
            availableCategories = availableCategories,
            currencySymbol = currencySymbol,
            selectedType = selectedType,
            selectedDateFilter = selectedDateFilter,
            customStartMs = customStartMs,
            customEndMs = customEndMs,
            selectedAccountIds = selectedAccountIds,
            selectedCategories = selectedCategories,
            minAmountText = minAmountText,
            maxAmountText = maxAmountText,
            onDismiss = { showFilterSheet = false },
            onApply = { type, dateFilter, cStart, cEnd, accIds, cats, minTxt, maxTxt ->
                selectedType = type
                selectedDateFilter = dateFilter
                customStartMs = cStart
                customEndMs = cEnd
                selectedAccountIds = accIds
                selectedCategories = cats
                minAmountText = minTxt
                maxAmountText = maxTxt
                showFilterSheet = false
            },
            onResetAll = {
                clearAllFilters()
                showFilterSheet = false
            }
        )
    }

    selectedTxForDetail?.let { tx ->
        TransactionDetailSheet(
            tx = tx,
            currencySymbol = currencySymbol,
            showBalance = showBalance,
            onDismiss = { selectedTxForDetail = null },
            onEdit = { toEdit ->
                selectedTxForDetail = null
                onEditTransaction(toEdit)
            },
            onCopy = { toCopy ->
                selectedTxForDetail = null
                onCopyTransaction(toCopy)
            },
            onDelete = onDeleteTransaction
        )
    }
}

@Composable
private fun QuickFilterChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = if (selected) accentColor.copy(alpha = 0.18f) else FinSurface,
        border = BorderStroke(1.dp, if (selected) accentColor else FinBorderSubtle)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (selected) accentColor else FinTextSecondary,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) accentColor else FinTextSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun RemovableFilterPill(
    label: String,
    onRemove: () -> Unit
) {
    Surface(
        onClick = onRemove,
        shape = RoundedCornerShape(16.dp),
        color = FinSkyBlueDim,
        border = BorderStroke(1.dp, FinSkyBlue.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = FinSkyBlue,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Remove $label filter",
                tint = FinSkyBlue,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Composable
private fun SummaryMetric(
    label: String,
    value: String,
    color: Color,
    alignment: Alignment.Horizontal = Alignment.Start,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, horizontalAlignment = alignment) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = FinTextSecondary
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun TransactionFilterSheet(
    accounts: List<Account>,
    availableCategories: List<String>,
    currencySymbol: String,
    selectedType: TransactionType?,
    selectedDateFilter: TxDateFilter,
    customStartMs: Long?,
    customEndMs: Long?,
    selectedAccountIds: Set<String>,
    selectedCategories: Set<String>,
    minAmountText: String,
    maxAmountText: String,
    onDismiss: () -> Unit,
    onApply: (
        type: TransactionType?,
        dateFilter: TxDateFilter,
        customStart: Long?,
        customEnd: Long?,
        accountIds: Set<String>,
        categories: Set<String>,
        minText: String,
        maxText: String
    ) -> Unit,
    onResetAll: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var type by remember { mutableStateOf(selectedType) }
    var dateFilter by remember { mutableStateOf(selectedDateFilter) }
    var cStart by remember { mutableStateOf(customStartMs) }
    var cEnd by remember { mutableStateOf(customEndMs) }
    var accountIds by remember { mutableStateOf(selectedAccountIds) }
    var categories by remember { mutableStateOf(selectedCategories) }
    var minTxt by remember { mutableStateOf(minAmountText) }
    var maxTxt by remember { mutableStateOf(maxAmountText) }

    var pickingStartDate by remember { mutableStateOf(false) }
    var pickingEndDate by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = FinSurface,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Filter transactions",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = FinTextPrimary
                )
                FinCircleIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Close filters",
                    onClick = onDismiss
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Date Range
                FilterSection(title = "Date range") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TxDateFilter.entries.forEach { option ->
                            val isSelected = dateFilter == option
                            Surface(
                                onClick = {
                                    dateFilter = option
                                    if (option == TxDateFilter.CUSTOM && cStart == null) {
                                        val cal = Calendar.getInstance()
                                        cEnd = endOfDay(cal.timeInMillis)
                                        cal.add(Calendar.DAY_OF_YEAR, -7)
                                        cStart = startOfDay(cal.timeInMillis)
                                    }
                                },
                                shape = RoundedCornerShape(18.dp),
                                color = if (isSelected) FinVioletBg else FinSurfaceElevated,
                                border = BorderStroke(1.dp, if (isSelected) FinVioletBorder else FinBorderSubtle)
                            ) {
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) FinViolet else FinTextSecondary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                )
                            }
                        }
                    }
                    AnimatedVisibility(visible = dateFilter == TxDateFilter.CUSTOM) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            DatePickerChip(
                                label = "From",
                                value = cStart?.let { formatDateFull(it) } ?: "Start date",
                                onClick = { pickingStartDate = true },
                                modifier = Modifier.weight(1f)
                            )
                            DatePickerChip(
                                label = "To",
                                value = cEnd?.let { formatDateFull(it) } ?: "End date",
                                onClick = { pickingEndDate = true },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Transaction Type
                FilterSection(title = "Type") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SelectableChip(
                            label = "All",
                            selected = type == null,
                            accent = FinWhite,
                            onClick = { type = null }
                        )
                        TransactionType.entries.filter { it != TransactionType.ADJUSTMENT }.forEach { t ->
                            val accent = when (t) {
                                TransactionType.EXPENSE -> FinCoralRed
                                TransactionType.INCOME -> FinMintGreen
                                TransactionType.TRANSFER -> FinSkyBlue
                                TransactionType.ADJUSTMENT -> FinViolet
                            }
                            SelectableChip(
                                label = t.label,
                                selected = type == t,
                                accent = accent,
                                onClick = { type = if (type == t) null else t }
                            )
                        }
                    }
                }

                // Accounts
                if (accounts.isNotEmpty()) {
                    FilterSection(title = "Accounts") {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            accounts.forEach { acc ->
                                val selected = acc.id in accountIds
                                SelectableChip(
                                    label = acc.name,
                                    selected = selected,
                                    accent = FinSkyBlue,
                                    onClick = {
                                        accountIds = if (selected) accountIds - acc.id else accountIds + acc.id
                                    }
                                )
                            }
                        }
                    }
                }

                // Categories
                if (availableCategories.isNotEmpty()) {
                    FilterSection(title = "Categories") {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            availableCategories.forEach { cat ->
                                val selected = cat in categories
                                SelectableChip(
                                    label = cat,
                                    selected = selected,
                                    accent = FinViolet,
                                    onClick = {
                                        categories = if (selected) categories - cat else categories + cat
                                    }
                                )
                            }
                        }
                    }
                }

                // Amount range
                FilterSection(title = "Amount range ($currencySymbol)") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = minTxt,
                            onValueChange = { if (it.matches(Regex("^\\d*\\.?\\d{0,2}$"))) minTxt = it },
                            label = { Text("Min") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = FinSkyBlue,
                                unfocusedBorderColor = FinBorder,
                                focusedTextColor = FinTextPrimary,
                                unfocusedTextColor = FinTextPrimary
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = maxTxt,
                            onValueChange = { if (it.matches(Regex("^\\d*\\.?\\d{0,2}$"))) maxTxt = it },
                            label = { Text("Max") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = FinSkyBlue,
                                unfocusedBorderColor = FinBorder,
                                focusedTextColor = FinTextPrimary,
                                unfocusedTextColor = FinTextPrimary
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onResetAll,
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, FinBorder),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text("Reset all", color = FinTextPrimary, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = {
                        onApply(type, dateFilter, cStart, cEnd, accountIds, categories, minTxt, maxTxt)
                    },
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FinWhite,
                        contentColor = FinOnWhite
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("apply_filters_btn")
                ) {
                    Text("Apply filters", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (pickingStartDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = cStart?.let { toUtcDayMillis(it) })
        DatePickerDialog(
            onDismissRequest = { pickingStartDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { picked ->
                            cStart = startOfDay(fromUtcDayMillis(picked))
                            if (cEnd != null && cEnd!! < cStart!!) cEnd = endOfDay(cStart!!)
                        }
                        pickingStartDate = false
                    }
                ) { Text("OK", color = FinWhite) }
            },
            dismissButton = {
                TextButton(onClick = { pickingStartDate = false }) { Text("Cancel", color = FinTextSecondary) }
            }
        ) { DatePicker(state = state) }
    }

    if (pickingEndDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = cEnd?.let { toUtcDayMillis(it) })
        DatePickerDialog(
            onDismissRequest = { pickingEndDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { picked ->
                            cEnd = endOfDay(fromUtcDayMillis(picked))
                            if (cStart != null && cStart!! > cEnd!!) cStart = startOfDay(cEnd!!)
                        }
                        pickingEndDate = false
                    }
                ) { Text("OK", color = FinWhite) }
            },
            dismissButton = {
                TextButton(onClick = { pickingEndDate = false }) { Text("Cancel", color = FinTextSecondary) }
            }
        ) { DatePicker(state = state) }
    }
}

@Composable
private fun FilterSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = FinTextSecondary
        )
        content()
    }
}

@Composable
private fun SelectableChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = if (selected) accent.copy(alpha = 0.16f) else FinSurfaceElevated,
        border = BorderStroke(1.dp, if (selected) accent else FinBorderSubtle)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) accent else FinTextSecondary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
        )
    }
}

@Composable
private fun DatePickerChip(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = FinSurfaceElevated,
        border = BorderStroke(1.dp, FinBorder),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = FinTextSecondary)
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = FinTextPrimary,
                maxLines = 1
            )
        }
    }
}

private fun dayKey(cal: Calendar): String =
    "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}"

private fun startOfDay(epochMs: Long): Long = Calendar.getInstance().apply {
    timeInMillis = epochMs
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

private fun endOfDay(epochMs: Long): Long = Calendar.getInstance().apply {
    timeInMillis = epochMs
    set(Calendar.HOUR_OF_DAY, 23)
    set(Calendar.MINUTE, 59)
    set(Calendar.SECOND, 59)
    set(Calendar.MILLISECOND, 999)
}.timeInMillis

private fun toUtcDayMillis(localMs: Long): Long {
    val local = Calendar.getInstance().apply { timeInMillis = localMs }
    return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
    }.timeInMillis
}

private fun fromUtcDayMillis(utcMs: Long): Long {
    val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMs }
    return Calendar.getInstance().apply {
        set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH), 12, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

private fun resolveDateRange(
    filter: TxDateFilter,
    customStartMs: Long?,
    customEndMs: Long?
): Pair<Long, Long>? {
    val now = Calendar.getInstance()
    return when (filter) {
        TxDateFilter.ALL_TIME -> null
        TxDateFilter.TODAY -> startOfDay(now.timeInMillis) to endOfDay(now.timeInMillis)
        TxDateFilter.YESTERDAY -> {
            now.add(Calendar.DAY_OF_YEAR, -1)
            startOfDay(now.timeInMillis) to endOfDay(now.timeInMillis)
        }
        TxDateFilter.LAST_7_DAYS -> {
            val end = endOfDay(now.timeInMillis)
            now.add(Calendar.DAY_OF_YEAR, -6)
            startOfDay(now.timeInMillis) to end
        }
        TxDateFilter.THIS_MONTH -> {
            val end = endOfDay(now.timeInMillis)
            now.set(Calendar.DAY_OF_MONTH, 1)
            startOfDay(now.timeInMillis) to end
        }
        TxDateFilter.LAST_MONTH -> {
            now.add(Calendar.MONTH, -1)
            now.set(Calendar.DAY_OF_MONTH, 1)
            val start = startOfDay(now.timeInMillis)
            now.set(Calendar.DAY_OF_MONTH, now.getActualMaximum(Calendar.DAY_OF_MONTH))
            start to endOfDay(now.timeInMillis)
        }
        TxDateFilter.LAST_3_MONTHS -> {
            val end = endOfDay(now.timeInMillis)
            now.add(Calendar.MONTH, -3)
            startOfDay(now.timeInMillis) to end
        }
        TxDateFilter.CUSTOM -> {
            val start = customStartMs?.let { startOfDay(it) } ?: Long.MIN_VALUE
            val end = customEndMs?.let { endOfDay(it) } ?: Long.MAX_VALUE
            start to end
        }
    }
}
