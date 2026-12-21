package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Account
import com.example.data.TransactionRecord
import com.example.data.TransactionType
import com.example.data.UserProfile
import com.example.data.formatDateShort
import com.example.data.formatMoney
import com.example.data.formatMonthYear
import com.example.ui.components.EmptyLedgerCard
import com.example.ui.components.accountTypeColor
import com.example.ui.components.accountTypeIcon
import com.example.ui.components.categoryColor
import com.example.ui.components.categoryIcon
import com.example.ui.theme.FinBg
import com.example.ui.theme.FinBorder
import com.example.ui.theme.FinBorderSubtle
import com.example.ui.theme.FinCoralRed
import com.example.ui.theme.FinMintGreen
import com.example.ui.theme.FinSkyBlue
import com.example.ui.theme.FinSurface
import com.example.ui.theme.FinSurfaceElevated
import com.example.ui.theme.FinSurfaceMuted
import com.example.ui.theme.FinTextPrimary
import com.example.ui.theme.FinTextSecondary
import com.example.ui.theme.FinViolet
import com.example.ui.theme.FinVioletBg
import com.example.ui.theme.FinVioletBorder
import java.util.Calendar

@Composable
fun HomeScreen(
    userName: String?,
    profile: UserProfile?,
    accounts: List<Account>,
    transactions: List<TransactionRecord>,
    onQuickAdd: (TransactionType, Boolean) -> Unit,
    onOpenAccount: (Account) -> Unit,
    onOpenAiChat: () -> Unit,
    onOpenPaytmImport: () -> Unit,
    onToggleShowBalance: (Boolean) -> Unit,
    onEditTransaction: (TransactionRecord) -> Unit,
    onDeleteTransaction: (TransactionRecord) -> Unit,
    onSeeAllAccounts: () -> Unit,
    contentPadding: PaddingValues
) {
    val currency = profile?.currencySymbol ?: "₹"
    val showBalance = profile?.showBalance ?: true
    val totalBalance = remember(accounts) { accounts.sumOf { it.balance } }

    val nowCal = remember { Calendar.getInstance() }
    val curYear = nowCal.get(Calendar.YEAR)
    val curMonth = nowCal.get(Calendar.MONTH)

    val monthTx = remember(transactions, curYear, curMonth) {
        transactions.filter { tx ->
            val c = Calendar.getInstance().apply { timeInMillis = tx.timestampEpochMs }
            c.get(Calendar.YEAR) == curYear && c.get(Calendar.MONTH) == curMonth
        }
    }
    val monthSpending = remember(monthTx) {
        monthTx.filter { it.transactionType == TransactionType.EXPENSE }.sumOf { it.amount }
    }
    val monthIncome = remember(monthTx) {
        monthTx.filter { it.transactionType == TransactionType.INCOME }.sumOf { it.amount }
    }
    val budget = profile?.monthlyBudget ?: 0.0

    var selectedTxForDetail by remember { mutableStateOf<TransactionRecord?>(null) }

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
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (userName.isNullOrBlank()) "FinLedger" else "Hi, ${userName.substringBefore(" ")}",
                        style = MaterialTheme.typography.headlineLarge,
                        color = FinTextPrimary
                    )
                    Text(
                        text = formatMonthYear(System.currentTimeMillis()),
                        style = MaterialTheme.typography.bodySmall,
                        color = FinTextSecondary
                    )
                }
                IconButton(
                    onClick = { onToggleShowBalance(!showBalance) },
                    modifier = Modifier.testTag("home_toggle_balance")
                ) {
                    Icon(
                        imageVector = if (showBalance) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                        contentDescription = "Toggle balance visibility",
                        tint = FinTextSecondary
                    )
                }
            }
        }

        // Net Worth & Monthly Summary Hero Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                FinCoralRed.copy(alpha = 0.14f),
                                FinSurfaceElevated,
                                FinMintGreen.copy(alpha = 0.14f)
                            )
                        )
                    )
                    .background(Color.Transparent)
                    .padding(1.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, FinBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = "TOTAL BALANCE",
                            style = MaterialTheme.typography.labelSmall,
                            color = FinTextSecondary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (showBalance) formatMoney(totalBalance, currency) else "$currency••••••",
                            style = MaterialTheme.typography.displaySmall,
                            color = FinTextPrimary
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = FinBg.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = "SPENDING",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = FinCoralRed
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (showBalance) formatMoney(monthSpending, currency) else "$currency•••",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = FinTextPrimary
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "INCOME",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = FinMintGreen
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (showBalance) formatMoney(monthIncome, currency) else "$currency•••",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = FinTextPrimary
                                    )
                                }
                            }
                        }

                        if (budget > 0.0) {
                            Spacer(modifier = Modifier.height(14.dp))
                            val ratio = (monthSpending / budget).toFloat().coerceIn(0f, 1f)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Monthly budget",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FinTextSecondary
                                )
                                Text(
                                    text = "${(ratio * 100).toInt()}% of ${formatMoney(budget, currency)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (ratio > 0.9f) FinCoralRed else FinSkyBlue
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { ratio },
                                color = if (ratio > 0.9f) FinCoralRed else FinSkyBlue,
                                trackColor = FinSurfaceMuted,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                            )
                        }
                    }
                }
            }
        }

        // Quick Action Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickActionPill(
                    icon = Icons.Rounded.ArrowUpward,
                    label = "Expense",
                    tint = FinCoralRed,
                    onClick = { onQuickAdd(TransactionType.EXPENSE, false) },
                    modifier = Modifier.weight(1f).testTag("quick_expense")
                )
                QuickActionPill(
                    icon = Icons.Rounded.ArrowDownward,
                    label = "Income",
                    tint = FinMintGreen,
                    onClick = { onQuickAdd(TransactionType.INCOME, false) },
                    modifier = Modifier.weight(1f).testTag("quick_income")
                )
                QuickActionPill(
                    icon = Icons.Rounded.SwapHoriz,
                    label = "Transfer",
                    tint = FinSkyBlue,
                    onClick = { onQuickAdd(TransactionType.TRANSFER, false) },
                    modifier = Modifier.weight(1f).testTag("quick_transfer")
                )
            }
        }

        // AI Quick-Log + Ask AI Chat + Import Paytm PDF
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    onClick = { onQuickAdd(TransactionType.EXPENSE, true) },
                    shape = RoundedCornerShape(18.dp),
                    color = FinVioletBg,
                    border = BorderStroke(1.dp, FinVioletBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_ai_quick_log")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = FinViolet,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Say it or type it",
                                style = MaterialTheme.typography.titleMedium,
                                color = FinTextPrimary
                            )
                            Text(
                                text = "One sentence and it's logged with AI.",
                                style = MaterialTheme.typography.bodySmall,
                                color = FinTextSecondary
                            )
                        }
                        Text(
                            text = "Try ›",
                            style = MaterialTheme.typography.labelLarge,
                            color = FinViolet
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        onClick = onOpenAiChat,
                        shape = RoundedCornerShape(16.dp),
                        color = FinSurface,
                        border = BorderStroke(1.dp, FinVioletBorder),
                        modifier = Modifier.weight(1f).testTag("home_ai_chat_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = FinViolet,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    "Ask AI Chat",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = FinTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "Analyze spending",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FinTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Surface(
                        onClick = onOpenPaytmImport,
                        shape = RoundedCornerShape(16.dp),
                        color = FinSurface,
                        border = BorderStroke(1.dp, FinSkyBlue.copy(alpha = 0.4f)),
                        modifier = Modifier.weight(1f).testTag("home_import_paytm_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.UploadFile,
                                contentDescription = null,
                                tint = FinSkyBlue,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    "Import PDF",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = FinTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "Paytm statement",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FinTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Accounts Horizontal Carousel
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Accounts",
                    style = MaterialTheme.typography.titleMedium,
                    color = FinTextPrimary
                )
                TextButton(onClick = onSeeAllAccounts) {
                    Text(
                        text = "See all",
                        style = MaterialTheme.typography.labelLarge,
                        color = FinSkyBlue
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(accounts, key = { it.id }) { account ->
                    val tint = accountTypeColor(account.accountType)
                    Surface(
                        onClick = { onOpenAccount(account) },
                        shape = RoundedCornerShape(18.dp),
                        color = FinSurface,
                        border = BorderStroke(1.dp, FinBorderSubtle),
                        modifier = Modifier.width(156.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(tint.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = accountTypeIcon(account.accountType),
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = account.name,
                                style = MaterialTheme.typography.bodySmall,
                                color = FinTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (showBalance) formatMoney(account.balance, currency) else "$currency••••",
                                style = MaterialTheme.typography.titleMedium,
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

        // Recent Transactions
        item {
            Text(
                text = "Recent transactions",
                style = MaterialTheme.typography.titleMedium,
                color = FinTextPrimary
            )
        }

        if (transactions.isEmpty()) {
            item {
                EmptyLedgerCard(
                    icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                    title = "No transactions yet",
                    subtitle = "Tap + below or try \"Say it or type it\" to log your first entry.",
                    actionLabel = "Add transaction",
                    onAction = { onQuickAdd(TransactionType.EXPENSE, false) }
                )
            }
        } else {
            items(transactions.take(15), key = { it.id }) { tx ->
                TransactionRowCard(
                    tx = tx,
                    currency = currency,
                    showBalance = showBalance,
                    onClick = { selectedTxForDetail = tx }
                )
            }
        }
    }

    selectedTxForDetail?.let { tx ->
        TransactionDetailSheet(
            tx = tx,
            currencySymbol = currency,
            showBalance = showBalance,
            onDismiss = { selectedTxForDetail = null },
            onEdit = { toEdit ->
                selectedTxForDetail = null
                onEditTransaction(toEdit)
            },
            onDelete = onDeleteTransaction
        )
    }
}

@Composable
private fun QuickActionPill(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = FinSurface,
        border = BorderStroke(1.dp, FinBorderSubtle),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = FinTextPrimary,
                maxLines = 1
            )
        }
    }
}

@Composable
fun TransactionRowCard(
    tx: TransactionRecord,
    currency: String,
    showBalance: Boolean,
    onClick: () -> Unit
) {
    val iconColor = categoryColor(tx.category)
    val amountColor = when (tx.transactionType) {
        TransactionType.EXPENSE -> FinCoralRed
        TransactionType.INCOME -> FinMintGreen
        TransactionType.TRANSFER -> FinSkyBlue
        TransactionType.ADJUSTMENT -> if (tx.isCreditEntry) FinTextPrimary else FinCoralRed
    }
    val prefix = when (tx.transactionType) {
        TransactionType.EXPENSE -> "-"
        TransactionType.INCOME -> "+"
        else -> ""
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = FinSurface,
        border = BorderStroke(1.dp, FinBorderSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(FinSurfaceMuted),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = categoryIcon(tx.category),
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tx.note?.ifBlank { tx.category } ?: tx.category,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = FinTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                val subtitle = if (tx.transactionType == TransactionType.TRANSFER) {
                    "${formatDateShort(tx.timestampEpochMs)} • ${tx.accountName} → ${tx.toAccountName.orEmpty()}"
                } else {
                    "${formatDateShort(tx.timestampEpochMs)} • ${tx.accountName}"
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = FinTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = if (showBalance) "$prefix${formatMoney(tx.amount, currency)}" else "$currency•••",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = amountColor
            )
        }
    }
}
