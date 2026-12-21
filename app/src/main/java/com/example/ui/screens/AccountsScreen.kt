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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.data.Account
import com.example.data.AccountType
import com.example.data.BillStatus
import com.example.data.CreditCardBill
import com.example.data.CreditCardEmi
import com.example.data.EmiStatus
import com.example.data.TransactionRecord
import com.example.data.UserProfile
import com.example.data.computeCreditCardSummary
import com.example.data.formatMoney
import com.example.data.formatMoneyCompact
import com.example.data.onGoogleSignInClicked
import com.example.ui.components.EmptyLedgerCard
import com.example.ui.components.accountTypeColor
import com.example.ui.components.accountTypeIcon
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

@Composable
fun AccountsScreen(
    isSignedIn: Boolean,
    userEmail: String?,
    isSyncingLocal: Boolean,
    localTxCount: Int,
    profile: UserProfile?,
    accounts: List<Account>,
    emis: List<CreditCardEmi> = emptyList(),
    bills: List<CreditCardBill> = emptyList(),
    transactions: List<TransactionRecord> = emptyList(),
    onSignInSuccess: () -> Unit,
    onAddAccountClick: () -> Unit,
    onImportPaytmClick: () -> Unit,
    onAccountClick: (Account) -> Unit,
    onToggleShowBalance: (Boolean) -> Unit,
    contentPadding: PaddingValues
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val currency = profile?.currencySymbol ?: "₹"
    val showBalance = profile?.showBalance ?: true
    var showInfoDialog by remember { mutableStateOf(false) }
    var isSigningIn by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    val totalAssets = remember(accounts) { accounts.filter { it.balance >= 0.0 }.sumOf { it.balance } }
    val totalLiabilities = remember(accounts) { accounts.filter { it.balance < 0.0 }.sumOf { -it.balance } }
    val netWorth = remember(accounts) { accounts.sumOf { it.balance } }
    val totalUnpaidBills = remember(bills) {
        bills.filter { it.billStatus != BillStatus.PAID }.sumOf { it.remainingDue }
    }
    val totalMonthlyEmis = remember(emis, accounts) {
        val ccEmis = emis.filter { it.emiStatus == EmiStatus.ACTIVE }.sumOf { it.monthlyInstallment }
        val loanEmis = accounts.filter { it.accountType == AccountType.LOAN }.sumOf { it.emiAmount ?: 0.0 }
        ccEmis + loanEmis
    }

    val grouped = remember(accounts) {
        AccountType.displayOrder.mapNotNull { type ->
            val items = accounts.filter { it.accountType == type }
            if (items.isEmpty()) null else type to items
        }
    }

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
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "All Accounts",
                        style = MaterialTheme.typography.headlineLarge,
                        color = FinTextPrimary
                    )
                    IconButton(onClick = { showInfoDialog = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = "About account balances",
                            tint = FinTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Surface(
                    onClick = onAddAccountClick,
                    shape = RoundedCornerShape(22.dp),
                    color = FinSurfaceElevated,
                    border = BorderStroke(1.dp, FinBorder),
                    modifier = Modifier.testTag("add_account_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = FinTextPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add account", style = MaterialTheme.typography.labelLarge, color = FinTextPrimary)
                    }
                }
            }
        }

        // Assets / Liabilities / Net Worth Summary Card
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = FinSurface,
                border = BorderStroke(1.dp, FinBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("NET WORTH", style = MaterialTheme.typography.labelSmall, color = FinTextSecondary)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (showBalance) formatMoney(netWorth, currency) else "$currency••••••",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (netWorth < 0 && showBalance) FinCoralRed else FinTextPrimary
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Show", style = MaterialTheme.typography.bodySmall, color = FinTextSecondary)
                            Spacer(modifier = Modifier.width(6.dp))
                            Switch(
                                checked = showBalance,
                                onCheckedChange = onToggleShowBalance,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = FinOnWhite,
                                    checkedTrackColor = FinWhite,
                                    uncheckedThumbColor = FinTextSecondary,
                                    uncheckedTrackColor = FinSurfaceMuted,
                                    uncheckedBorderColor = FinBorder
                                ),
                                modifier = Modifier.testTag("accounts_show_balance_switch")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = FinMintGreenDim,
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("ASSETS", style = MaterialTheme.typography.labelSmall, color = FinMintGreen)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (showBalance) formatMoney(totalAssets, currency) else "$currency•••",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = FinTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = FinCoralRedDim,
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("LIABILITIES", style = MaterialTheme.typography.labelSmall, color = FinCoralRed)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (showBalance) formatMoney(totalLiabilities, currency) else "$currency•••",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = FinTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    if (totalUnpaidBills > 0.0 || totalMonthlyEmis > 0.0) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (totalUnpaidBills > 0.0) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = FinSurfaceMuted,
                                    border = BorderStroke(0.5.dp, FinBorder),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                        Text("CC BILLS DUE", style = MaterialTheme.typography.labelSmall, color = FinTextSecondary)
                                        Text(
                                            text = if (showBalance) formatMoneyCompact(totalUnpaidBills, currency) else "$currency•••",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = FinCoralRed
                                        )
                                    }
                                }
                            }
                            if (totalMonthlyEmis > 0.0) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = FinSurfaceMuted,
                                    border = BorderStroke(0.5.dp, FinBorder),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                        Text("MONTHLY EMIs", style = MaterialTheme.typography.labelSmall, color = FinTextSecondary)
                                        Text(
                                            text = if (showBalance) "${formatMoneyCompact(totalMonthlyEmis, currency)}/mo" else "$currency•••",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = FinSkyBlue
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Import Paytm Statement PDF Banner
        item {
            Surface(
                onClick = onImportPaytmClick,
                shape = RoundedCornerShape(18.dp),
                color = FinSkyBlueDim,
                border = BorderStroke(1.dp, FinSkyBlue.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("accounts_import_paytm_btn")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.UploadFile,
                        contentDescription = null,
                        tint = FinSkyBlue,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Import Paytm Statement (PDF)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = FinTextPrimary
                        )
                        Text(
                            text = "Auto-detect linked banks & review before adding",
                            style = MaterialTheme.typography.bodySmall,
                            color = FinTextSecondary
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = FinSkyBlue
                    )
                }
            }
        }

        // Cloud Backup / Google Sign-In Section
        item {
            if (!isSignedIn) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = FinSurface,
                    border = BorderStroke(1.dp, FinBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("accounts_google_signin_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(FinSkyBlueDim),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CloudUpload,
                                    contentDescription = null,
                                    tint = FinSkyBlue,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Back up & sync your data",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = FinTextPrimary
                                )
                                Text(
                                    text = if (localTxCount > 0 || accounts.size > 1) {
                                        "${accounts.size} ${if (accounts.size == 1) "account" else "accounts"} & $localTxCount ${if (localTxCount == 1) "entry" else "entries"} on this device. Sign in to save to cloud."
                                    } else {
                                        "Using local storage. Sign in with Google anytime to save data to the cloud."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FinTextSecondary
                                )
                            }
                        }

                        if (!authError.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(authError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = FinCoralRed)
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = {
                                authError = null
                                isSigningIn = true
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    onAuthSuccess = {
                                        isSigningIn = false
                                        onSignInSuccess()
                                    },
                                    onAuthError = { msg ->
                                        isSigningIn = false
                                        authError = msg
                                    },
                                    scope = scope,
                                    onAuthCancelled = { isSigningIn = false }
                                )
                            },
                            enabled = !isSigningIn,
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = FinWhite, contentColor = FinOnWhite),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("accounts_google_signin_btn")
                        ) {
                            if (isSigningIn) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = FinOnWhite,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Signing in...", fontWeight = FontWeight.Bold)
                            } else {
                                Text("Sign in with Google", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = FinMintGreenDim,
                    border = BorderStroke(1.dp, FinMintGreen.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isSyncingLocal) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = FinMintGreen,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.CloudDone,
                                contentDescription = null,
                                tint = FinMintGreen,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isSyncingLocal) "Syncing local data to Google..." else "Cloud sync active",
                                style = MaterialTheme.typography.labelLarge,
                                color = FinMintGreen
                            )
                            if (!userEmail.isNullOrBlank()) {
                                Text(
                                    text = userEmail,
                                    style = MaterialTheme.typography.bodySmall,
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

        if (grouped.isEmpty()) {
            item {
                EmptyLedgerCard(
                    icon = Icons.Rounded.AccountBalance,
                    title = "No accounts yet",
                    subtitle = "Add your bank account, wallet, credit card, loan, or borrowing/lending ledger.",
                    actionLabel = "Add account",
                    onAction = onAddAccountClick
                )
            }
        } else {
            grouped.forEach { (type, list) ->
                val groupSum = list.sumOf { it.balance }
                item(key = "header_${type.name}") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = accountTypeIcon(type),
                                contentDescription = null,
                                tint = accountTypeColor(type),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = type.groupTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = FinTextSecondary
                            )
                        }
                        if (showBalance) {
                            Text(
                                text = formatMoney(groupSum, currency),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (groupSum < 0) FinCoralRed else FinTextTertiary
                            )
                        }
                    }
                }

                items(list, key = { it.id }) { account ->
                    val tint = accountTypeColor(account.accountType)
                    val cardSummary = if (account.accountType == AccountType.CREDIT_CARD) {
                        remember(account, emis, bills, transactions) {
                            computeCreditCardSummary(account, emis, bills, transactions)
                        }
                    } else null
                    val subtitleParts = buildList {
                        account.counterparty?.takeIf { it.isNotBlank() }?.let { add(it) }
                        if (cardSummary != null) {
                            cardSummary.utilizationRatio?.let { ratio ->
                                add("${(ratio * 100).toInt()}% used")
                            }
                            if (showBalance) {
                                cardSummary.availableCredit?.let { avail ->
                                    add("Avail ${formatMoneyCompact(avail, currency)}")
                                }
                            }
                            if (cardSummary.unpaidBillCount > 0) {
                                add("${cardSummary.unpaidBillCount} bill due")
                            }
                            if (cardSummary.activeEmiCount > 0) {
                                add("${cardSummary.activeEmiCount} EMI")
                            }
                        } else {
                            account.creditLimit?.takeIf { it > 0.0 }?.let { limit ->
                                val used = if (account.balance < 0) abs(account.balance) else 0.0
                                val pct = ((used / limit) * 100).toInt().coerceIn(0, 100)
                                add("$pct% left")
                            }
                            account.emiAmount?.takeIf { it > 0.0 && showBalance }?.let {
                                add("EMI ${formatMoneyCompact(it, currency)}")
                            }
                        }
                        account.dueDay?.let { add("Due $it") }
                        if (isEmpty() && account.linkedPaymentModes.isNotEmpty()) {
                            addAll(account.linkedPaymentModes)
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = FinSurface,
                        border = BorderStroke(1.dp, FinBorderSubtle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { onAccountClick(account) }
                            .testTag("account_card_${account.name.lowercase().replace(" ", "_")}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(tint.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = accountTypeIcon(account.accountType),
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = account.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = FinTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (subtitleParts.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = subtitleParts.joinToString(" • "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = FinTextTertiary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (showBalance) formatMoney(account.balance, currency) else "$currency••••",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (account.balance < 0 && showBalance) FinCoralRed else FinTextPrimary
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = FinTextTertiary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showInfoDialog) {
        AlertDialog(
            onDismissRequest = { showInfoDialog = false },
            containerColor = FinSurfaceElevated,
            title = { Text("Managing all accounts", color = FinTextPrimary) },
            text = {
                Text(
                    "Track Cash, Bank Accounts, Wallets, Credit Cards, Loans, Borrowed (I owe), and Lent (owed to me) in one place. Liabilities are stored as negative balances so your Net Worth is always exact. Use Transfers to pay credit card bills, loan EMIs, or record repayments.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = FinTextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = { showInfoDialog = false }) { Text("Got it", color = FinWhite) }
            }
        )
    }
}
