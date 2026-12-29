package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Account
import com.example.data.RECURRING_TEMPLATES
import com.example.data.RecurringFrequency
import com.example.data.RecurringTemplate
import com.example.data.RecurringTransaction
import com.example.data.TransactionRecord
import com.example.data.TransactionType
import com.example.data.formatMoney
import com.example.data.formatRelativeDue
import com.example.data.isRecurringDue
import com.example.data.monthlyEquivalentAmount
import com.example.ui.components.EmptyLedgerCard
import com.example.ui.components.FinCircleIconButton
import com.example.ui.components.categoryColor
import com.example.ui.components.categoryIcon
import com.example.ui.components.finEntrance
import com.example.ui.components.rememberAnimatedAmount
import com.example.ui.theme.FinAmber
import com.example.ui.theme.FinBg
import com.example.ui.theme.FinBorder
import com.example.ui.theme.FinBorderSubtle
import com.example.ui.theme.FinCoralRed
import com.example.ui.theme.FinMintGreen
import com.example.ui.theme.FinOnWhite
import com.example.ui.theme.FinSkyBlue
import com.example.ui.theme.FinSurface
import com.example.ui.theme.FinSurfaceElevated
import com.example.ui.theme.FinSurfaceMuted
import com.example.ui.theme.FinTextPrimary
import com.example.ui.theme.FinTextSecondary
import com.example.ui.theme.FinWhite

private enum class RecurringFilter(val label: String) {
    ALL("All"),
    DUE("Due"),
    EXPENSES("Bills & Subs"),
    INCOME("Income"),
    TRANSFERS("Transfers"),
    PAUSED("Paused")
}

@Composable
fun RecurringTransactionsScreen(
    rules: List<RecurringTransaction>,
    accounts: List<Account>,
    transactions: List<TransactionRecord>,
    currencySymbol: String,
    showBalance: Boolean,
    isSaving: Boolean,
    onToggleShowBalance: (Boolean) -> Unit,
    onManageAccounts: () -> Unit,
    onAddRule: (
        title: String,
        type: TransactionType,
        amount: Double,
        category: String,
        sourceAccount: Account,
        destinationAccount: Account?,
        frequency: RecurringFrequency,
        startMs: Long,
        active: Boolean,
        autoPost: Boolean,
        note: String?,
        postFirstNow: Boolean,
        onDone: () -> Unit
    ) -> Unit,
    onUpdateRule: (
        rule: RecurringTransaction,
        title: String,
        type: TransactionType,
        amount: Double,
        category: String,
        sourceAccount: Account,
        destinationAccount: Account?,
        frequency: RecurringFrequency,
        nextDueMs: Long,
        active: Boolean,
        autoPost: Boolean,
        note: String?,
        onDone: () -> Unit
    ) -> Unit,
    onToggleActive: (RecurringTransaction, Boolean) -> Unit,
    onPostNow: (RecurringTransaction) -> Unit,
    onSkip: (RecurringTransaction) -> Unit,
    onDelete: (RecurringTransaction, () -> Unit) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var selectedFilter by remember { mutableStateOf(RecurringFilter.ALL) }
    var showAddSheet by remember { mutableStateOf(false) }
    var pendingTemplate by remember { mutableStateOf<RecurringTemplate?>(null) }
    var editingRule by remember { mutableStateOf<RecurringTransaction?>(null) }

    val nowMs = remember { System.currentTimeMillis() }
    val monthlyOut = remember(rules) {
        rules.filter { it.active && it.transactionType == TransactionType.EXPENSE }
            .sumOf { monthlyEquivalentAmount(it) }
    }
    val monthlyIn = remember(rules) {
        rules.filter { it.active && it.transactionType == TransactionType.INCOME }
            .sumOf { monthlyEquivalentAmount(it) }
    }
    val dueCount = remember(rules, nowMs) {
        rules.count { isRecurringDue(it, nowMs) }
    }
    val animatedMonthlyOut = rememberAnimatedAmount(monthlyOut)
    val animatedMonthlyIn = rememberAnimatedAmount(monthlyIn)

    val filteredRules = remember(rules, selectedFilter, nowMs) {
        when (selectedFilter) {
            RecurringFilter.ALL -> rules
            RecurringFilter.DUE -> rules.filter { isRecurringDue(it, nowMs) }
            RecurringFilter.EXPENSES -> rules.filter { it.transactionType == TransactionType.EXPENSE }
            RecurringFilter.INCOME -> rules.filter { it.transactionType == TransactionType.INCOME }
            RecurringFilter.TRANSFERS -> rules.filter { it.transactionType == TransactionType.TRANSFER }
            RecurringFilter.PAUSED -> rules.filter { !it.active }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FinBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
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
                modifier = Modifier.testTag("recurring_back_btn")
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Recurring",
                    style = MaterialTheme.typography.titleLarge,
                    color = FinTextPrimary
                )
                Text(
                    text = "Auto-post bills, subscriptions & salary",
                    style = MaterialTheme.typography.bodySmall,
                    color = FinTextSecondary
                )
            }
            FinCircleIconButton(
                icon = Icons.Rounded.Add,
                contentDescription = "Add recurring transaction",
                onClick = {
                    pendingTemplate = null
                    editingRule = null
                    showAddSheet = true
                },
                containerColor = FinWhite,
                contentColor = FinOnWhite,
                borderColor = FinWhite,
                modifier = Modifier.testTag("recurring_add_btn")
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Summary Hero Card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = FinSurface,
                    border = BorderStroke(1.dp, FinBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .finEntrance(index = 0)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "EST. MONTHLY RECURRING",
                                style = MaterialTheme.typography.labelSmall,
                                color = FinTextSecondary
                            )
                            if (dueCount > 0) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = FinAmber.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, FinAmber.copy(alpha = 0.4f))
                                ) {
                                    Text(
                                        text = "$dueCount due",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = FinAmber,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "BILLS & SUBS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FinCoralRed
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (showBalance) formatMoney(animatedMonthlyOut, currencySymbol) else "$currencySymbol•••",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = FinTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.End
                            ) {
                                Text(
                                    text = "SALARY & INCOME",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FinMintGreen
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (showBalance) formatMoney(animatedMonthlyIn, currencySymbol) else "$currencySymbol•••",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = FinTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Filter Chips
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(RecurringFilter.entries, key = { it.name }) { filter ->
                        val selected = filter == selectedFilter
                        Surface(
                            onClick = { selectedFilter = filter },
                            shape = RoundedCornerShape(20.dp),
                            color = if (selected) FinWhite else FinSurface,
                            border = BorderStroke(1.dp, if (selected) FinWhite else FinBorderSubtle),
                            modifier = Modifier.testTag("recurring_filter_${filter.name.lowercase()}")
                        ) {
                            Text(
                                text = if (filter == RecurringFilter.DUE && dueCount > 0) "Due ($dueCount)" else filter.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) FinOnWhite else FinTextSecondary,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
            }

            if (filteredRules.isEmpty()) {
                item {
                    EmptyLedgerCard(
                        icon = Icons.Rounded.Repeat,
                        title = if (rules.isEmpty()) "No recurring rules yet" else "No matching schedules",
                        subtitle = if (rules.isEmpty()) {
                            "Set up subscriptions, bills, rent, or salary once and FinLedger posts them automatically."
                        } else {
                            "Switch filter above or add a new recurring schedule."
                        },
                        actionLabel = "Add recurring",
                        onAction = {
                            pendingTemplate = null
                            editingRule = null
                            showAddSheet = true
                        }
                    )
                }

                if (rules.isEmpty()) {
                    item {
                        Text(
                            text = "QUICK START TEMPLATES",
                            style = MaterialTheme.typography.labelSmall,
                            color = FinTextSecondary,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(RECURRING_TEMPLATES, key = { "empty_${it.title}" }) { tpl ->
                                val tint = categoryColor(tpl.category)
                                Surface(
                                    onClick = {
                                        pendingTemplate = tpl
                                        editingRule = null
                                        showAddSheet = true
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                    color = FinSurface,
                                    border = BorderStroke(1.dp, FinBorder)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = categoryIcon(tpl.category),
                                            contentDescription = null,
                                            tint = tint,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = tpl.title,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = FinTextPrimary
                                            )
                                            Text(
                                                text = "${tpl.type.label} • ${tpl.frequency.label}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = FinTextSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                items(filteredRules, key = { it.id }) { rule ->
                    RecurringRuleCard(
                        rule = rule,
                        currency = currencySymbol,
                        showBalance = showBalance,
                        isDue = isRecurringDue(rule, nowMs),
                        nowMs = nowMs,
                        onClick = {
                            pendingTemplate = null
                            editingRule = rule
                            showAddSheet = true
                        },
                        onToggleActive = { onToggleActive(rule, !rule.active) },
                        onPostNow = { onPostNow(rule) },
                        onSkip = { onSkip(rule) },
                        modifier = Modifier.animateItem()
                    )
                }
            }
        }
    }

    if (showAddSheet || editingRule != null) {
        val activeEdit = editingRule
        AddEditRecurringSheet(
            accounts = accounts,
            transactions = transactions,
            currencySymbol = currencySymbol,
            showBalance = showBalance,
            isSaving = isSaving,
            editingRule = activeEdit,
            initialTemplate = pendingTemplate,
            onToggleShowBalance = onToggleShowBalance,
            onManageAccounts = {
                showAddSheet = false
                editingRule = null
                onManageAccounts()
            },
            onDismiss = {
                showAddSheet = false
                pendingTemplate = null
                editingRule = null
            },
            onDelete = activeEdit?.let { rule ->
                {
                    onDelete(rule) {
                        showAddSheet = false
                        editingRule = null
                    }
                }
            },
            onSave = { title, type, amount, category, src, dst, freq, dateMs, active, autoPost, note, postFirstNow ->
                if (activeEdit != null) {
                    onUpdateRule(
                        activeEdit, title, type, amount, category, src, dst, freq, dateMs, active, autoPost, note
                    ) {
                        showAddSheet = false
                        editingRule = null
                    }
                } else {
                    onAddRule(
                        title, type, amount, category, src, dst, freq, dateMs, active, autoPost, note, postFirstNow
                    ) {
                        showAddSheet = false
                        pendingTemplate = null
                    }
                }
            }
        )
    }
}

@Composable
private fun RecurringRuleCard(
    rule: RecurringTransaction,
    currency: String,
    showBalance: Boolean,
    isDue: Boolean,
    nowMs: Long,
    onClick: () -> Unit,
    onToggleActive: () -> Unit,
    onPostNow: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val iconColor = categoryColor(rule.category)
    val amountColor = when {
        !rule.active -> FinTextSecondary
        rule.transactionType == TransactionType.EXPENSE -> FinCoralRed
        rule.transactionType == TransactionType.INCOME -> FinMintGreen
        else -> FinSkyBlue
    }
    val prefix = when (rule.transactionType) {
        TransactionType.EXPENSE -> "-"
        TransactionType.INCOME -> "+"
        else -> ""
    }
    val dueLabel = remember(rule.nextDueTimestampMs, nowMs, rule.active) {
        if (!rule.active) "Paused" else formatRelativeDue(rule.nextDueTimestampMs, nowMs)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = FinSurface,
        border = BorderStroke(
            1.dp,
            when {
                isDue -> FinAmber.copy(alpha = 0.55f)
                else -> FinBorderSubtle
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("recurring_card_${rule.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(FinSurfaceMuted),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = categoryIcon(rule.category),
                        contentDescription = null,
                        tint = if (rule.active) iconColor else FinTextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = rule.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (rule.active) FinTextPrimary else FinTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (rule.autoPost && rule.active) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = "Auto-post enabled",
                                tint = FinSkyBlue,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    val accountLabel = if (rule.transactionType == TransactionType.TRANSFER) {
                        "${rule.accountName} → ${rule.toAccountName.orEmpty()}"
                    } else {
                        "${rule.category} • ${rule.accountName}"
                    }
                    Text(
                        text = accountLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = FinTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (showBalance) "$prefix${formatMoney(rule.amount, currency)}" else "$currency•••",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = amountColor
                    )
                    Text(
                        text = "/${rule.recurringFrequency.shortLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = FinTextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = when {
                            !rule.active -> FinSurfaceMuted
                            isDue -> FinAmber.copy(alpha = 0.16f)
                            else -> FinSkyBlue.copy(alpha = 0.14f)
                        }
                    ) {
                        Text(
                            text = dueLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = when {
                                !rule.active -> FinTextSecondary
                                isDue -> FinAmber
                                else -> FinSkyBlue
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Text(
                        text = buildString {
                            append(if (rule.autoPost) "Auto" else "Manual")
                            if (rule.occurrencesPosted > 0) append(" • ${rule.occurrencesPosted} posted")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = FinTextSecondary
                    )
                }

                IconButton(onClick = onToggleActive) {
                    Icon(
                        imageVector = if (rule.active) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (rule.active) "Pause schedule" else "Resume schedule",
                        tint = if (rule.active) FinTextSecondary else FinMintGreen,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (isDue) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onSkip,
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, FinBorder),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = null,
                            tint = FinTextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Skip cycle", color = FinTextPrimary)
                    }
                    Button(
                        onClick = onPostNow,
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FinWhite,
                            contentColor = FinOnWhite
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("Post now", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
