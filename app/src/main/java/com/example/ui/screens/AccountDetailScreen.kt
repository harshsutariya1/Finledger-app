package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Account
import com.example.data.AccountType
import com.example.data.TransactionRecord
import com.example.data.TransactionType
import com.example.data.formatDateShort
import com.example.data.formatMoney
import com.example.ui.components.EmptyLedgerCard
import com.example.ui.components.FinCircleIconButton
import com.example.ui.components.accountTypeColor
import com.example.ui.theme.FinBg
import com.example.ui.theme.FinBorder
import com.example.ui.theme.FinBorderSubtle
import com.example.ui.theme.FinCoralRed
import com.example.ui.theme.FinSkyBlue
import com.example.ui.theme.FinSurface
import com.example.ui.theme.FinSurfaceElevated
import com.example.ui.theme.FinSurfaceMuted
import com.example.ui.theme.FinTextPrimary
import com.example.ui.theme.FinTextSecondary
import com.example.ui.theme.FinWhite
import kotlin.math.abs

private enum class LedgerFilter(val label: String) {
    ALL("All"),
    CREDIT("Credit"),
    DEBIT("Debit"),
    ADJUSTMENT("Adjustment")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountDetailScreen(
    account: Account,
    transactions: List<TransactionRecord>,
    currencySymbol: String,
    showBalance: Boolean,
    onBack: () -> Unit,
    onAddTransactionClick: () -> Unit,
    onEditAccountClick: () -> Unit,
    onDeleteAccountClick: () -> Unit,
    onAdjustBalance: (Double, String) -> Unit,
    onEditTransaction: (TransactionRecord) -> Unit,
    onDeleteTransaction: (TransactionRecord) -> Unit
) {
    BackHandler(onBack = onBack)

    var selectedTab by remember { mutableStateOf(LedgerFilter.ALL) }
    var showAdjustDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var selectedTx by remember { mutableStateOf<TransactionRecord?>(null) }

    val accountTxs = remember(transactions, account.id) {
        transactions.filter { it.accountId == account.id || it.toAccountId == account.id }
    }

    val filtered = remember(accountTxs, selectedTab, account.id) {
        accountTxs.filter { tx ->
            val isIncomingTransfer = tx.transactionType == TransactionType.TRANSFER && tx.toAccountId == account.id
            val isCredit = tx.isCreditEntry || isIncomingTransfer
            when (selectedTab) {
                LedgerFilter.ALL -> true
                LedgerFilter.CREDIT -> isCredit
                LedgerFilter.DEBIT -> !isCredit
                LedgerFilter.ADJUSTMENT -> tx.transactionType == TransactionType.ADJUSTMENT
            }
        }
    }

    val typeColor = accountTypeColor(account.accountType)
    val balanceLabel = when (account.accountType) {
        AccountType.CREDIT_CARD -> "Card Balance (negative = owed)"
        AccountType.LOAN -> "Loan Principal Remaining"
        AccountType.BORROWED -> "Amount You Owe"
        AccountType.LENT -> "Amount Owed to You"
        else -> "Available Balance"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FinBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top bar with Edit Account, Delete Account & Add Transaction
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                FinCircleIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    onClick = onBack,
                    modifier = Modifier.testTag("account_detail_back")
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = account.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = FinTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = account.accountType.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = typeColor
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                FinCircleIconButton(
                    icon = Icons.Rounded.Edit,
                    contentDescription = "Edit account",
                    onClick = onEditAccountClick,
                    modifier = Modifier.testTag("account_detail_edit")
                )
                FinCircleIconButton(
                    icon = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete account",
                    onClick = { showDeleteAccountDialog = true },
                    contentColor = FinCoralRed,
                    modifier = Modifier.testTag("account_detail_delete")
                )
                FinCircleIconButton(
                    icon = Icons.Rounded.Add,
                    contentDescription = "Add transaction for ${account.name}",
                    onClick = onAddTransactionClick,
                    modifier = Modifier.testTag("account_detail_add")
                )
            }
        }

        // Balance + Real-World Metadata Card
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = FinSurface,
            border = BorderStroke(1.dp, FinBorderSubtle),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = balanceLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = FinTextSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (showBalance) formatMoney(account.balance, currencySymbol) else "$currencySymbol••••••",
                    style = MaterialTheme.typography.displaySmall,
                    fontSize = 34.sp,
                    color = if (account.balance < 0 && showBalance) FinCoralRed else FinTextPrimary
                )

                // Credit limit / Loan progress bar
                val limit = account.creditLimit
                if (limit != null && limit > 0.0 && showBalance) {
                    val used = if (account.balance < 0) abs(account.balance) else 0.0
                    val ratio = (used / limit).toFloat().coerceIn(0f, 1f)
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (account.accountType == AccountType.CREDIT_CARD) "Credit utilized" else "Principal remaining",
                            style = MaterialTheme.typography.labelSmall,
                            color = FinTextSecondary
                        )
                        Text(
                            text = "${(ratio * 100).toInt()}% of ${formatMoney(limit, currencySymbol)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (ratio > 0.8f) FinCoralRed else FinSkyBlue
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { ratio },
                        color = if (ratio > 0.8f) FinCoralRed else typeColor,
                        trackColor = FinSurfaceMuted,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                }

                // Counterparty / Due day / Linked modes chips
                val metaChips = buildList {
                    account.counterparty?.takeIf { it.isNotBlank() }?.let { cp ->
                        add(
                            when (account.accountType) {
                                AccountType.LOAN -> "Lender: $cp"
                                AccountType.BORROWED -> "From: $cp"
                                else -> "To: $cp"
                            }
                        )
                    }
                    account.dueDay?.let { add("Due day: $it") }
                    if (account.linkedPaymentModes.isNotEmpty()) addAll(account.linkedPaymentModes)
                }
                if (metaChips.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        metaChips.forEach { label ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = FinSurfaceMuted,
                                border = BorderStroke(0.5.dp, FinBorder)
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FinTextSecondary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Incorrect balance?",
                        style = MaterialTheme.typography.bodySmall,
                        color = FinTextSecondary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Adjust",
                        style = MaterialTheme.typography.labelLarge,
                        color = FinWhite,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showAdjustDialog = true }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                            .testTag("adjust_balance_btn")
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Underline Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            LedgerFilter.entries.forEach { tab ->
                val active = tab == selectedTab
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { selectedTab = tab }
                        .padding(top = 8.dp)
                        .testTag("ledger_tab_${tab.label.lowercase()}")
                ) {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        color = if (active) FinWhite else FinTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(if (active) FinWhite else FinBorderSubtle)
                    )
                }
            }
        }

        // Ledger Rows
        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                EmptyLedgerCard(
                    icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                    title = "No entries",
                    subtitle = "No ${selectedTab.label.lowercase()} transactions recorded for ${account.name} yet."
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
            ) {
                items(filtered, key = { it.id }) { tx ->
                    val isIncomingTransfer =
                        tx.transactionType == TransactionType.TRANSFER && tx.toAccountId == account.id
                    val isCredit = tx.isCreditEntry || isIncomingTransfer
                    val amountColor = if (isCredit) FinTextPrimary else FinCoralRed

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { selectedTx = tx }
                            .padding(vertical = 14.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = formatDateShort(tx.timestampEpochMs),
                            style = MaterialTheme.typography.bodySmall,
                            color = FinTextSecondary,
                            modifier = Modifier.width(64.dp)
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp)
                        ) {
                            Text(
                                text = tx.note?.ifBlank { tx.category } ?: tx.category,
                                style = MaterialTheme.typography.bodyLarge,
                                color = FinTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = tx.category,
                                style = MaterialTheme.typography.labelSmall,
                                color = FinTextSecondary,
                                maxLines = 1
                            )
                        }
                        Text(
                            text = if (showBalance) formatMoney(tx.amount, currencySymbol) else "$currencySymbol•••",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = amountColor
                        )
                    }
                    HorizontalDivider(color = FinBorderSubtle, thickness = 0.5.dp)
                }
            }
        }
    }

    if (showAdjustDialog) {
        var isNegative by remember(account.id) { mutableStateOf(account.balance < 0.0) }
        var newBalanceText by remember(account.id) {
            val mag = abs(account.balance)
            mutableStateOf(
                if (mag == 0.0) "0"
                else if (mag % 1.0 == 0.0) mag.toLong().toString()
                else mag.toString()
            )
        }
        var noteText by remember(account.id) { mutableStateOf("Balance Adjustment") }
        var adjustError by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showAdjustDialog = false },
            containerColor = FinSurfaceElevated,
            title = { Text("Adjust ${account.name} balance", color = FinTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Enter the actual balance. A Balance Adjustment entry will be logged automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = FinTextSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            onClick = {
                                isNegative = false
                                adjustError = null
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = if (!isNegative) FinSkyBlue.copy(alpha = 0.2f) else FinSurfaceMuted,
                            border = BorderStroke(1.dp, if (!isNegative) FinSkyBlue else FinBorder),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = 8.dp)
                            ) {
                                Text(
                                    text = "Asset (+)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (!isNegative) FinSkyBlue else FinTextSecondary
                                )
                            }
                        }
                        Surface(
                            onClick = {
                                isNegative = true
                                adjustError = null
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = if (isNegative) FinCoralRed.copy(alpha = 0.2f) else FinSurfaceMuted,
                            border = BorderStroke(1.dp, if (isNegative) FinCoralRed else FinBorder),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = 8.dp)
                            ) {
                                Text(
                                    text = "Owed (-)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isNegative) FinCoralRed else FinTextSecondary
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = newBalanceText,
                        onValueChange = { input ->
                            if (input.matches(Regex("^-?\\d*\\.?\\d{0,2}$"))) {
                                if (input.startsWith("-")) {
                                    isNegative = true
                                    newBalanceText = input.removePrefix("-")
                                } else {
                                    newBalanceText = input
                                }
                                adjustError = null
                            }
                        },
                        label = { Text("Actual balance ($currencySymbol)") },
                        prefix = { if (isNegative) Text("-", color = FinCoralRed) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = FinSkyBlue,
                            unfocusedBorderColor = FinBorder,
                            focusedTextColor = FinTextPrimary,
                            unfocusedTextColor = FinTextPrimary,
                            focusedContainerColor = FinBg,
                            unfocusedContainerColor = FinBg
                        )
                    )
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { if (it.length <= 120) noteText = it },
                        label = { Text("Note") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = FinSkyBlue,
                            unfocusedBorderColor = FinBorder,
                            focusedTextColor = FinTextPrimary,
                            unfocusedTextColor = FinTextPrimary,
                            focusedContainerColor = FinBg,
                            unfocusedContainerColor = FinBg
                        )
                    )
                    if (!adjustError.isNullOrBlank()) {
                        Text(
                            text = adjustError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = FinCoralRed
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val mag = newBalanceText.trim().toDoubleOrNull()
                        if (mag == null || !mag.isFinite() || mag < 0.0 || mag > 1_000_000_000.0) {
                            adjustError = "Enter a valid amount between 0 and 1,000,000,000."
                            return@TextButton
                        }
                        val target = if (isNegative && mag > 0.0) -mag else mag
                        onAdjustBalance(target, noteText)
                        showAdjustDialog = false
                    }
                ) {
                    Text("Save", color = FinWhite, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAdjustDialog = false }) {
                    Text("Cancel", color = FinTextSecondary)
                }
            }
        )
    }

    if (showDeleteAccountDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAccountDialog = false },
            containerColor = FinSurfaceElevated,
            title = { Text("Delete ${account.name}?", color = FinTextPrimary) },
            text = {
                Text(
                    "This removes the account from your accounts list. Existing transaction history stays logged.",
                    color = FinTextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteAccountDialog = false
                        onDeleteAccountClick()
                    }
                ) {
                    Text("Delete", color = FinCoralRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAccountDialog = false }) {
                    Text("Cancel", color = FinTextSecondary)
                }
            }
        )
    }

    selectedTx?.let { tx ->
        TransactionDetailSheet(
            tx = tx,
            currencySymbol = currencySymbol,
            showBalance = showBalance,
            onDismiss = { selectedTx = null },
            onEdit = { toEdit ->
                selectedTx = null
                onEditTransaction(toEdit)
            },
            onDelete = onDeleteTransaction
        )
    }
}
