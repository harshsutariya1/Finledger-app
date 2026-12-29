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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.example.data.BillStatus
import com.example.data.CreditCardBill
import com.example.data.CreditCardEmi
import com.example.data.EmiStatus
import com.example.data.TransactionRecord
import com.example.data.TransactionType
import com.example.data.computeCreditCardSummary
import com.example.data.formatDateFull
import com.example.data.formatDateShort
import com.example.data.formatMoney
import com.example.data.formatMoneyCompact
import com.example.data.isOverdue
import com.example.ui.components.EmptyLedgerCard
import com.example.ui.components.FinCircleIconButton
import com.example.ui.components.accountTypeColor
import com.example.ui.theme.FinBg
import com.example.ui.theme.FinBorder
import com.example.ui.theme.FinBorderSubtle
import com.example.ui.theme.FinCoralRed
import com.example.ui.theme.FinCoralRedDim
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
import com.example.ui.theme.FinTextTertiary
import com.example.ui.theme.FinWhite
import kotlin.math.abs

private enum class LedgerFilter(val label: String) {
    ALL("All"),
    CREDIT("Credit"),
    DEBIT("Debit"),
    ADJUSTMENT("Adjustment")
}

private enum class CardSection(val label: String) {
    LEDGER("Transactions"),
    BILLS("Bills"),
    EMIS("EMIs")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountDetailScreen(
    account: Account,
    allAccounts: List<Account>,
    transactions: List<TransactionRecord>,
    emis: List<CreditCardEmi>,
    bills: List<CreditCardBill>,
    currencySymbol: String,
    showBalance: Boolean,
    isSaving: Boolean,
    onBack: () -> Unit,
    onAddTransactionClick: () -> Unit,
    onEditAccountClick: () -> Unit,
    onDeleteAccountClick: () -> Unit,
    onAdjustBalance: (Double, String) -> Unit,
    onEditTransaction: (TransactionRecord) -> Unit,
    onCopyTransaction: (TransactionRecord) -> Unit = {},
    onDeleteTransaction: (TransactionRecord) -> Unit,
    onQuickTransfer: (source: Account, dest: Account, amount: Double, category: String, note: String, onDone: () -> Unit) -> Unit,
    onAddEmi: (title: String, totalAmount: Double, monthlyInstallment: Double, tenureMonths: Int, paidMonths: Int, billingDay: Int, limitBlocked: Boolean, rate: Double?, fee: Double?, note: String?, onDone: () -> Unit) -> Unit,
    onPostEmi: (emi: CreditCardEmi, chargeAccount: Account, amount: Double, note: String, onDone: () -> Unit) -> Unit,
    onCloseEmi: (emi: CreditCardEmi, foreclosureAmount: Double?, payFromAccount: Account?) -> Unit,
    onDeleteEmi: (String) -> Unit,
    onAddBill: (periodLabel: String, stmtMs: Long, dueMs: Long, totalDue: Double, minDue: Double?, paidAmount: Double, note: String?, onDone: () -> Unit) -> Unit,
    onPayBill: (bill: CreditCardBill, fundingAccount: Account, amount: Double, note: String, onDone: () -> Unit) -> Unit,
    onDeleteBill: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    val isCreditAccount = account.accountType == AccountType.CREDIT_CARD || account.accountType == AccountType.CREDIT_LINE
    val isLoan = account.accountType == AccountType.LOAN
    val supportsEmis = isCreditAccount || isLoan
    val supportsBills = isCreditAccount
    var selectedSection by remember(account.id) { mutableStateOf(CardSection.LEDGER) }
    var selectedTab by remember { mutableStateOf(LedgerFilter.ALL) }

    var showAdjustDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var selectedTx by remember { mutableStateOf<TransactionRecord?>(null) }

    var showAddEmiSheet by remember { mutableStateOf(false) }
    var emiToPost by remember { mutableStateOf<CreditCardEmi?>(null) }
    var emiToClose by remember { mutableStateOf<CreditCardEmi?>(null) }
    var showAddBillSheet by remember { mutableStateOf(false) }
    var showPaySheetForBill by remember { mutableStateOf<CreditCardBill?>(null) }
    var showPayAccountSheet by remember { mutableStateOf(false) }
    var showMoreBorrowLentSheet by remember { mutableStateOf(false) }

    val cardEmis = remember(emis, account.id) { emis.filter { it.accountId == account.id } }
    val cardBills = remember(bills, account.id) { bills.filter { it.accountId == account.id } }
    val cardSummary = remember(account, emis, bills, transactions) {
        computeCreditCardSummary(account, emis, bills, transactions)
    }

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
        AccountType.CREDIT_LINE -> "Line Balance (negative = drawn)"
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
        // Top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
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

        // Main scrollable area so overview, quick actions, and sections never overflow on smaller phones
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 28.dp)
        ) {
            // Balance + Real-World Overview Card
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = FinSurface,
                    border = BorderStroke(1.dp, FinBorderSubtle),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(balanceLabel, style = MaterialTheme.typography.bodySmall, color = FinTextSecondary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (showBalance) formatMoney(account.balance, currencySymbol) else "$currencySymbol••••••",
                            style = MaterialTheme.typography.displaySmall,
                            fontSize = 32.sp,
                            color = if (account.balance < 0 && showBalance) FinCoralRed else FinTextPrimary
                        )

                        // Credit Card / Credit Line / Loan Breakdown
                        val limit = account.creditLimit
                        if (limit != null && limit > 0.0 && showBalance) {
                            val used = if (isCreditAccount) cardSummary.totalUsedForLimit else if (account.balance < 0) abs(account.balance) else 0.0
                            val ratio = if (isLoan) {
                                ((limit - used) / limit).toFloat().coerceIn(0f, 1f)
                            } else {
                                (used / limit).toFloat().coerceIn(0f, 1f)
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = when {
                                        isCreditAccount -> "Credit utilized (incl. EMIs)"
                                        isLoan -> "Loan repaid"
                                        else -> "Balance ratio"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FinTextSecondary
                                )
                                Text(
                                    text = "${(ratio * 100).toInt()}% of ${formatMoneyCompact(limit, currencySymbol)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when {
                                        isLoan -> FinMintGreen
                                        ratio > 0.8f -> FinCoralRed
                                        else -> FinSkyBlue
                                    }
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { ratio },
                                color = when {
                                    isLoan -> FinMintGreen
                                    ratio > 0.8f -> FinCoralRed
                                    else -> typeColor
                                },
                                trackColor = FinSurfaceMuted,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                            if (isCreditAccount) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    MetricMini("Available", formatMoneyCompact(cardSummary.availableCredit ?: 0.0, currencySymbol), FinMintGreen)
                                    MetricMini("Blocked EMI", formatMoneyCompact(cardSummary.blockedEmiPrincipal, currencySymbol), FinSkyBlue)
                                    MetricMini("Unbilled", formatMoneyCompact(cardSummary.unbilledSpends, currencySymbol), FinTextPrimary)
                                }
                            } else if (isLoan) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    MetricMini("Repaid", formatMoneyCompact((limit - used).coerceAtLeast(0.0), currencySymbol), FinMintGreen)
                                    MetricMini("Remaining", formatMoneyCompact(used, currencySymbol), FinCoralRed)
                                    MetricMini("Original", formatMoneyCompact(limit, currencySymbol), FinTextSecondary)
                                }
                            }
                        } else if (isCreditAccount && showBalance) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                MetricMini("Blocked EMI", formatMoneyCompact(cardSummary.blockedEmiPrincipal, currencySymbol), FinSkyBlue)
                                MetricMini("Unbilled", formatMoneyCompact(cardSummary.unbilledSpends, currencySymbol), FinTextPrimary)
                                if (cardSummary.unpaidBillsTotal > 0.0) {
                                    MetricMini("Bills Due", formatMoneyCompact(cardSummary.unpaidBillsTotal, currencySymbol), FinCoralRed)
                                }
                            }
                        }

                        // Metadata chips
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
                            account.emiAmount?.takeIf { it > 0.0 && showBalance }?.let {
                                add("EMI: ${formatMoneyCompact(it, currencySymbol)}/mo")
                            }
                            account.statementDay?.let { add("Statement day: $it") }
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
                            Text("Incorrect balance?", style = MaterialTheme.typography.bodySmall, color = FinTextSecondary)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Adjust",
                                style = MaterialTheme.typography.labelLarge,
                                color = FinWhite,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { showAdjustDialog = true }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                                    .testTag("adjust_balance_btn")
                            )
                        }
                    }
                }
            }

            // Contextual real-world Quick Actions row
            if (isCreditAccount || isLoan || account.accountType == AccountType.BORROWED || account.accountType == AccountType.LENT) {
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isCreditAccount) {
                            item {
                                ActionPillButton(
                                    label = if (account.accountType == AccountType.CREDIT_LINE) "Repay Line" else "Pay Bill",
                                    icon = Icons.Rounded.Payments,
                                    containerColor = FinWhite,
                                    contentColor = FinOnWhite,
                                    onClick = { showPayAccountSheet = true },
                                    testTag = "cc_pay_bill_btn"
                                )
                            }
                            item {
                                ActionPillButton(
                                    label = "Log Bill",
                                    icon = Icons.Rounded.Receipt,
                                    containerColor = FinSurfaceElevated,
                                    contentColor = FinTextPrimary,
                                    onClick = { showAddBillSheet = true },
                                    testTag = "cc_log_bill_btn"
                                )
                            }
                            item {
                                ActionPillButton(
                                    label = "Add EMI",
                                    icon = Icons.Rounded.CreditCard,
                                    containerColor = FinSkyBlueDim,
                                    contentColor = FinSkyBlue,
                                    onClick = { showAddEmiSheet = true },
                                    testTag = "cc_add_emi_btn"
                                )
                            }
                        } else if (isLoan) {
                            item {
                                ActionPillButton(
                                    label = "Pay Loan EMI",
                                    icon = Icons.Rounded.Payments,
                                    containerColor = FinWhite,
                                    contentColor = FinOnWhite,
                                    onClick = { showPayAccountSheet = true },
                                    testTag = "account_quick_pay_btn"
                                )
                            }
                            item {
                                ActionPillButton(
                                    label = "Add EMI Plan",
                                    icon = Icons.Rounded.CreditCard,
                                    containerColor = FinSkyBlueDim,
                                    contentColor = FinSkyBlue,
                                    onClick = { showAddEmiSheet = true },
                                    testTag = "loan_add_emi_btn"
                                )
                            }
                        } else if (account.accountType == AccountType.BORROWED) {
                            item {
                                ActionPillButton(
                                    label = "Repay Borrowed",
                                    icon = Icons.Rounded.Payments,
                                    containerColor = FinWhite,
                                    contentColor = FinOnWhite,
                                    onClick = { showPayAccountSheet = true },
                                    testTag = "account_quick_pay_btn"
                                )
                            }
                            item {
                                ActionPillButton(
                                    label = "Borrow More",
                                    icon = Icons.Rounded.Add,
                                    containerColor = FinSurfaceElevated,
                                    contentColor = FinTextPrimary,
                                    onClick = { showMoreBorrowLentSheet = true },
                                    testTag = "borrowed_more_btn"
                                )
                            }
                        } else {
                            item {
                                ActionPillButton(
                                    label = "Record Repayment",
                                    icon = Icons.Rounded.Payments,
                                    containerColor = FinWhite,
                                    contentColor = FinOnWhite,
                                    onClick = { showPayAccountSheet = true },
                                    testTag = "account_quick_pay_btn"
                                )
                            }
                            item {
                                ActionPillButton(
                                    label = "Lend More",
                                    icon = Icons.Rounded.Add,
                                    containerColor = FinSurfaceElevated,
                                    contentColor = FinTextPrimary,
                                    onClick = { showMoreBorrowLentSheet = true },
                                    testTag = "lent_more_btn"
                                )
                            }
                        }
                    }
                }
            }

            // Section switcher for Credit Cards / Credit Lines (Transactions | Bills | EMIs) and Loans (Transactions | EMIs)
            if (supportsEmis) {
                item {
                    val visibleSections = if (supportsBills) {
                        listOf(CardSection.LEDGER, CardSection.BILLS, CardSection.EMIS)
                    } else {
                        listOf(CardSection.LEDGER, CardSection.EMIS)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        visibleSections.forEach { sec ->
                            val active = sec == selectedSection
                            val count = when (sec) {
                                CardSection.LEDGER -> accountTxs.size
                                CardSection.BILLS -> cardBills.count { it.billStatus != BillStatus.PAID }
                                CardSection.EMIS -> cardEmis.count { it.emiStatus == EmiStatus.ACTIVE }
                            }
                            Surface(
                                onClick = { selectedSection = sec },
                                shape = RoundedCornerShape(18.dp),
                                color = if (active) FinSurfaceElevated else FinSurface,
                                border = BorderStroke(1.dp, if (active) FinWhite else FinBorderSubtle),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("cc_section_${sec.name.lowercase()}")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = if (count > 0 && sec != CardSection.LEDGER) "${sec.label} ($count)" else sec.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        color = if (active) FinTextPrimary else FinTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Active Section Content
            if (!supportsEmis || selectedSection == CardSection.LEDGER) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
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
                }

                if (filtered.isEmpty()) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                            EmptyLedgerCard(
                                icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                                title = "No entries",
                                subtitle = "No ${selectedTab.label.lowercase()} transactions recorded for ${account.name} yet."
                            )
                        }
                    }
                } else {
                    items(filtered, key = { it.id }) { tx ->
                        val isIncomingTransfer = tx.transactionType == TransactionType.TRANSFER && tx.toAccountId == account.id
                        val isCredit = tx.isCreditEntry || isIncomingTransfer
                        val amountColor = if (isCredit) FinTextPrimary else FinCoralRed

                        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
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
                                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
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
            } else if (selectedSection == CardSection.BILLS) {
                if (cardBills.isEmpty()) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                            EmptyLedgerCard(
                                icon = Icons.Rounded.Receipt,
                                title = "No statement bills yet",
                                subtitle = "Log your monthly credit card statement to track due dates, minimum due, and partial or full payments.",
                                actionLabel = "Log Bill",
                                onAction = { showAddBillSheet = true }
                            )
                        }
                    }
                } else {
                    items(cardBills, key = { it.id }) { bill ->
                        val statusColor = when {
                            bill.billStatus == BillStatus.PAID -> FinMintGreen
                            isOverdue(bill.dueDateMs) -> FinCoralRed
                            bill.billStatus == BillStatus.PARTIAL -> FinSkyBlue
                            else -> FinCoralRed
                        }
                        val statusBg = when {
                            bill.billStatus == BillStatus.PAID -> FinMintGreenDim
                            isOverdue(bill.dueDateMs) -> FinCoralRedDim
                            bill.billStatus == BillStatus.PARTIAL -> FinSkyBlueDim
                            else -> FinCoralRedDim
                        }
                        val ratio = if (bill.totalDue > 0.0) (bill.paidAmount / bill.totalDue).toFloat().coerceIn(0f, 1f) else 0f

                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = FinSurface,
                            border = BorderStroke(1.dp, FinBorderSubtle),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(bill.periodLabel, style = MaterialTheme.typography.titleMedium, color = FinTextPrimary)
                                        Text(
                                            "Stmt ${formatDateFull(bill.statementDateMs)} • Due ${formatDateFull(bill.dueDateMs)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = FinTextSecondary
                                        )
                                    }
                                    Surface(shape = RoundedCornerShape(12.dp), color = statusBg) {
                                        Text(
                                            text = if (bill.billStatus != BillStatus.PAID && isOverdue(bill.dueDateMs)) "Overdue" else bill.billStatus.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = statusColor,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                LinearProgressIndicator(
                                    progress = { ratio },
                                    color = FinMintGreen,
                                    trackColor = FinSurfaceMuted,
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    MetricMini("Total", if (showBalance) formatMoneyCompact(bill.totalDue, currencySymbol) else "$currencySymbol•••", FinTextPrimary)
                                    MetricMini("Paid", if (showBalance) formatMoneyCompact(bill.paidAmount, currencySymbol) else "$currencySymbol•••", FinMintGreen)
                                    MetricMini("Remaining", if (showBalance) formatMoneyCompact(bill.remainingDue, currencySymbol) else "$currencySymbol•••", if (bill.remainingDue > 0.0) FinCoralRed else FinMintGreen)
                                }
                                bill.minimumDue?.takeIf { it > 0.0 && bill.billStatus != BillStatus.PAID }?.let { min ->
                                    Text("Min due: ${if (showBalance) formatMoneyCompact(min, currencySymbol) else "$currencySymbol•••"}", style = MaterialTheme.typography.labelSmall, color = FinTextTertiary)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(onClick = { onDeleteBill(bill.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete bill", tint = FinCoralRed)
                                    }
                                    if (bill.billStatus != BillStatus.PAID) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Surface(
                                            onClick = { showPaySheetForBill = bill },
                                            shape = RoundedCornerShape(18.dp),
                                            color = FinWhite,
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 16.dp)) {
                                                Text("Pay Bill", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = FinOnWhite)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // EMIs Section
                if (cardEmis.isEmpty()) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                            EmptyLedgerCard(
                                icon = Icons.Rounded.CreditCard,
                                title = "No EMI plans yet",
                                subtitle = "Track No-Cost or interest EMIs on ${account.name}, blocked credit limit, and post monthly installments.",
                                actionLabel = "Add EMI",
                                onAction = { showAddEmiSheet = true }
                            )
                        }
                    }
                } else {
                    items(cardEmis, key = { it.id }) { emi ->
                        val isClosed = emi.emiStatus == EmiStatus.CLOSED
                        val progress = if (emi.tenureMonths > 0) (emi.paidMonths.toFloat() / emi.tenureMonths).coerceIn(0f, 1f) else 0f

                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = FinSurface,
                            border = BorderStroke(1.dp, FinBorderSubtle),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(emi.title, style = MaterialTheme.typography.titleMedium, color = FinTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${formatMoneyCompact(emi.monthlyInstallment, currencySymbol)}/mo • Day ${emi.billingDay}" +
                                                if (emi.limitBlocked && !isClosed) " • Blocks limit" else "",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = FinTextSecondary
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isClosed) FinMintGreenDim else FinSkyBlueDim
                                    ) {
                                        Text(
                                            text = if (isClosed) "Closed" else "${emi.paidMonths}/${emi.tenureMonths}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isClosed) FinMintGreen else FinSkyBlue,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                LinearProgressIndicator(
                                    progress = { progress },
                                    color = if (isClosed) FinMintGreen else FinSkyBlue,
                                    trackColor = FinSurfaceMuted,
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    MetricMini("Principal", if (showBalance) formatMoneyCompact(emi.totalAmount, currencySymbol) else "$currencySymbol•••", FinTextPrimary)
                                    MetricMini("Remaining", if (showBalance) formatMoneyCompact(emi.remainingAmount, currencySymbol) else "$currencySymbol•••", if (isClosed) FinMintGreen else FinCoralRed)
                                    MetricMini("Left", "${emi.remainingMonths} mo", FinTextSecondary)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(onClick = { onDeleteEmi(emi.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete EMI", tint = FinCoralRed)
                                    }
                                    if (!isClosed) {
                                        TextButton(onClick = { emiToClose = emi }) {
                                            Text("Close", color = FinTextSecondary)
                                        }
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Surface(
                                            onClick = { emiToPost = emi },
                                            shape = RoundedCornerShape(18.dp),
                                            color = FinWhite,
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 16.dp)) {
                                                Text("Post EMI", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = FinOnWhite)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdjustDialog) {
        val isLiabilityAccount = account.accountType.isLiability
        var newBalanceText by remember(account.id) {
            val mag = abs(account.balance)
            mutableStateOf(
                if (mag == 0.0) ""
                else if (mag % 1.0 == 0.0) mag.toLong().toString()
                else mag.toString()
            )
        }
        var noteText by remember(account.id) { mutableStateOf("") }
        var adjustError by remember { mutableStateOf<String?>(null) }

        val parsedMag = newBalanceText.trim().toDoubleOrNull()
        val targetSigned = parsedMag?.let { mag ->
            if (isLiabilityAccount && mag > 0.0) -mag else mag
        }
        val diff = targetSigned?.let { it - account.balance }

        AlertDialog(
            onDismissRequest = { showAdjustDialog = false },
            containerColor = FinSurfaceElevated,
            title = {
                Text(
                    if (isLiabilityAccount) "Update amount owed" else "Update balance",
                    color = FinTextPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = if (isLiabilityAccount) {
                            "Current owed: ${formatMoney(abs(account.balance), currencySymbol)}. Enter the exact amount you owe now."
                        } else {
                            "Current balance: ${formatMoney(account.balance, currencySymbol)}. Enter the exact balance you have now."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = FinTextSecondary
                    )
                    OutlinedTextField(
                        value = newBalanceText,
                        onValueChange = { input ->
                            val clean = input.removePrefix("-")
                            if (clean.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                                newBalanceText = clean
                                adjustError = null
                            }
                        },
                        label = {
                            Text(
                                if (isLiabilityAccount) "New amount owed ($currencySymbol)"
                                else "New actual balance ($currencySymbol)"
                            )
                        },
                        placeholder = { Text("0") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = FinSkyBlue,
                            unfocusedBorderColor = FinBorder,
                            focusedTextColor = FinTextPrimary,
                            unfocusedTextColor = FinTextPrimary,
                            focusedContainerColor = FinBg,
                            unfocusedContainerColor = FinBg
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("adjust_balance_input")
                    )
                    if (diff != null && abs(diff) >= 0.01) {
                        val isPositive = diff > 0.0
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isPositive) FinMintGreenDim else FinCoralRedDim,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Adjustment",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = FinTextSecondary
                                )
                                Text(
                                    text = formatMoney(diff, currencySymbol, showSign = true),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isPositive) FinMintGreen else FinCoralRed
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { if (it.length <= 120) noteText = it },
                        label = { Text("Reason (optional)") },
                        placeholder = { Text("e.g., Interest, cash count") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = FinSkyBlue,
                            unfocusedBorderColor = FinBorder,
                            focusedTextColor = FinTextPrimary,
                            unfocusedTextColor = FinTextPrimary,
                            focusedContainerColor = FinBg,
                            unfocusedContainerColor = FinBg
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!adjustError.isNullOrBlank()) {
                        Text(adjustError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = FinCoralRed)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val mag = newBalanceText.trim().ifEmpty { "0" }.toDoubleOrNull()
                        if (mag == null || !mag.isFinite() || mag < 0.0 || mag > 1_000_000_000.0) {
                            adjustError = "Enter a valid amount between 0 and 1,000,000,000."
                            return@TextButton
                        }
                        val target = if (isLiabilityAccount && mag > 0.0) -mag else mag
                        if (abs(target - account.balance) < 0.009) {
                            showAdjustDialog = false
                            return@TextButton
                        }
                        onAdjustBalance(target, noteText.trim().ifEmpty { "Balance Adjustment" })
                        showAdjustDialog = false
                    },
                    modifier = Modifier.testTag("adjust_balance_save_btn")
                ) { Text("Update", color = FinWhite, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showAdjustDialog = false }) { Text("Cancel", color = FinTextSecondary) }
            }
        )
    }

    if (showDeleteAccountDialog) {
        val linkedTxCount = transactions.count { it.accountId == account.id || it.toAccountId == account.id }
        val linkedEmiCount = emis.count { it.accountId == account.id }
        val linkedBillCount = bills.count { it.accountId == account.id }
        AlertDialog(
            onDismissRequest = { showDeleteAccountDialog = false },
            containerColor = FinSurfaceElevated,
            title = { Text("Delete ${account.name}?", color = FinTextPrimary) },
            text = {
                Text(
                    buildString {
                        append("This will remove ${account.name}")
                        val parts = buildList {
                            if (linkedTxCount > 0) add("$linkedTxCount ${if (linkedTxCount == 1) "transaction" else "transactions"}")
                            if (linkedEmiCount > 0) add("$linkedEmiCount ${if (linkedEmiCount == 1) "EMI" else "EMIs"}")
                            if (linkedBillCount > 0) add("$linkedBillCount ${if (linkedBillCount == 1) "bill" else "bills"}")
                        }
                        if (parts.isNotEmpty()) {
                            append(" along with ${parts.joinToString(", ")}.")
                        } else {
                            append(" from your accounts list.")
                        }
                        append(" Any transfers involving your other accounts will automatically adjust their balances.")
                    },
                    color = FinTextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteAccountDialog = false
                        onDeleteAccountClick()
                    }
                ) { Text("Delete", color = FinCoralRed, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAccountDialog = false }) { Text("Cancel", color = FinTextSecondary) }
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
            onCopy = { toCopy ->
                selectedTx = null
                onCopyTransaction(toCopy)
            },
            onDelete = onDeleteTransaction
        )
    }

    if (showAddEmiSheet) {
        AddEmiSheet(
            cardAccount = account,
            currencySymbol = currencySymbol,
            isSaving = isSaving,
            onDismiss = { showAddEmiSheet = false },
            onSave = { title, total, monthly, tenure, paid, billDay, limitBlocked, rate, fee, note ->
                onAddEmi(title, total, monthly, tenure, paid, billDay, limitBlocked, rate, fee, note) {
                    showAddEmiSheet = false
                    selectedSection = CardSection.EMIS
                }
            }
        )
    }

    emiToPost?.let { emi ->
        PostEmiSheet(
            emi = emi,
            cardAccount = account,
            allAccounts = allAccounts,
            currencySymbol = currencySymbol,
            isSaving = isSaving,
            onDismiss = { emiToPost = null },
            onConfirmPost = { chargeAcc, amt, note ->
                onPostEmi(emi, chargeAcc, amt, note) { emiToPost = null }
            }
        )
    }

    emiToClose?.let { emi ->
        CloseEmiDialog(
            emi = emi,
            allAccounts = allAccounts,
            currencySymbol = currencySymbol,
            onDismiss = { emiToClose = null },
            onConfirmClose = { amt, acc ->
                onCloseEmi(emi, amt, acc)
                emiToClose = null
            }
        )
    }

    if (showAddBillSheet) {
        AddOrGenerateBillSheet(
            cardAccount = account,
            summary = cardSummary,
            currencySymbol = currencySymbol,
            isSaving = isSaving,
            onDismiss = { showAddBillSheet = false },
            onSave = { period, stmtMs, dueMs, totalDue, minDue, paid, note ->
                onAddBill(period, stmtMs, dueMs, totalDue, minDue, paid, note) {
                    showAddBillSheet = false
                    selectedSection = CardSection.BILLS
                }
            }
        )
    }

    showPaySheetForBill?.let { bill ->
        PayAccountSheet(
            targetAccount = account,
            allAccounts = allAccounts,
            currencySymbol = currencySymbol,
            isSaving = isSaving,
            bill = bill,
            onDismiss = { showPaySheetForBill = null },
            onConfirmTransfer = { src, _, amt, _, note ->
                onPayBill(bill, src, amt, note) { showPaySheetForBill = null }
            }
        )
    }

    if (showPayAccountSheet) {
        PayAccountSheet(
            targetAccount = account,
            allAccounts = allAccounts,
            currencySymbol = currencySymbol,
            isSaving = isSaving,
            onDismiss = { showPayAccountSheet = false },
            onConfirmTransfer = { src, dst, amt, cat, note ->
                onQuickTransfer(src, dst, amt, cat, note) { showPayAccountSheet = false }
            }
        )
    }

    if (showMoreBorrowLentSheet) {
        val isBorrowed = account.accountType == AccountType.BORROWED
        val counterpartAccounts = remember(allAccounts, account.id) {
            allAccounts.filter { it.id != account.id && !it.accountType.isLiability }
                .ifEmpty { allAccounts.filter { it.id != account.id } }
        }
        var selectedOtherId by remember { mutableStateOf(counterpartAccounts.firstOrNull()?.id) }
        var amtText by remember { mutableStateOf("") }
        var noteText by remember {
            mutableStateOf(
                if (isBorrowed) "Borrowed from ${account.counterparty ?: account.name}"
                else "Lent to ${account.counterparty ?: account.name}"
            )
        }
        var err by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showMoreBorrowLentSheet = false },
            containerColor = FinSurfaceElevated,
            title = {
                Text(
                    if (isBorrowed) "Borrow more" else "Lend more",
                    color = FinTextPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isBorrowed) {
                            "Record money received into your bank/cash account from ${account.counterparty ?: account.name}."
                        } else {
                            "Record money sent from your bank/cash account to ${account.counterparty ?: account.name}."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = FinTextSecondary
                    )
                    OutlinedTextField(
                        value = amtText,
                        onValueChange = { if (it.matches(Regex("^\\d*\\.?\\d{0,2}$"))) { amtText = it; err = null } },
                        label = { Text("Amount ($currencySymbol)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = FinSkyBlue, unfocusedBorderColor = FinBorder,
                            focusedTextColor = FinTextPrimary, unfocusedTextColor = FinTextPrimary,
                            focusedContainerColor = FinBg, unfocusedContainerColor = FinBg
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (counterpartAccounts.isNotEmpty()) {
                        Text(
                            text = if (isBorrowed) "Deposit into" else "Send from",
                            style = MaterialTheme.typography.labelSmall,
                            color = FinTextSecondary
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            counterpartAccounts.forEach { acc ->
                                val selected = acc.id == selectedOtherId
                                Surface(
                                    onClick = { selectedOtherId = acc.id; err = null },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selected) FinSkyBlueDim else FinBg,
                                    border = BorderStroke(1.dp, if (selected) FinSkyBlue else FinBorder)
                                ) {
                                    Text(
                                        text = acc.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) FinSkyBlue else FinTextPrimary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            "Add a Bank, Wallet, or Cash account first.",
                            style = MaterialTheme.typography.bodySmall,
                            color = FinCoralRed
                        )
                    }
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { if (it.length <= 120) noteText = it },
                        label = { Text("Note") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = FinSkyBlue, unfocusedBorderColor = FinBorder,
                            focusedTextColor = FinTextPrimary, unfocusedTextColor = FinTextPrimary,
                            focusedContainerColor = FinBg, unfocusedContainerColor = FinBg
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    err?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = FinCoralRed) }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val amt = amtText.toDoubleOrNull()
                        if (amt == null || !amt.isFinite() || amt <= 0.0 || amt > 100_000_000.0) {
                            err = "Enter a valid amount greater than 0."
                            return@TextButton
                        }
                        val other = counterpartAccounts.firstOrNull { it.id == selectedOtherId }
                        if (other == null) {
                            err = "Please select an account."
                            return@TextButton
                        }
                        // Borrowed more: transfer FROM Borrowed (-amt) TO Bank (+amt)
                        // Lent more: transfer FROM Bank (-amt) TO Lent (+amt)
                        val src = if (isBorrowed) account else other
                        val dst = if (isBorrowed) other else account
                        val cat = if (isBorrowed) "Loan Received" else "Lending"
                        onQuickTransfer(src, dst, amt, cat, noteText.trim()) {
                            showMoreBorrowLentSheet = false
                        }
                    }
                ) { Text("Save", color = FinWhite, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showMoreBorrowLentSheet = false }) { Text("Cancel", color = FinTextSecondary) }
            }
        )
    }
}

@Composable
private fun MetricMini(label: String, value: String, valueColor: androidx.compose.ui.graphics.Color) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = FinTextTertiary)
        Text(value, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = valueColor)
    }
}

@Composable
private fun ActionPillButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = containerColor,
        border = BorderStroke(1.dp, FinBorderSubtle),
        modifier = Modifier.height(48.dp).testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = contentColor)
        }
    }
}
