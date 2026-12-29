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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Account
import com.example.data.AccountType
import com.example.data.CreditCardBill
import com.example.data.CreditCardEmi
import com.example.data.CreditCardSummary
import com.example.data.calculateReducingEmi
import com.example.data.computeBillingCycleInfo
import com.example.data.formatDateFull
import com.example.data.formatMoney
import com.example.data.formatMoneyCompact
import com.example.ui.components.FinCircleIconButton
import com.example.ui.components.accountTypeColor
import com.example.ui.components.accountTypeIcon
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
import com.example.ui.theme.FinTextTertiary
import com.example.ui.theme.FinWhite
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

@Composable
private fun ccFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = FinSkyBlue,
    unfocusedBorderColor = FinBorder,
    focusedTextColor = FinTextPrimary,
    unfocusedTextColor = FinTextPrimary,
    focusedContainerColor = FinBg,
    unfocusedContainerColor = FinBg
)

private fun formatEditableNumber(value: Double): String {
    if (!value.isFinite() || value <= 0.0) return ""
    val rounded = (value * 100.0).roundToLong() / 100.0
    return if (rounded % 1.0 == 0.0) rounded.toLong().toString()
    else String.format(Locale.US, "%.2f", rounded).trimEnd('0').trimEnd('.')
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEmiSheet(
    cardAccount: Account,
    currencySymbol: String,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        totalAmount: Double,
        monthlyInstallment: Double,
        tenureMonths: Int,
        paidMonths: Int,
        billingDay: Int,
        limitBlocked: Boolean,
        interestRateAnnual: Double?,
        processingFee: Double?,
        note: String?
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember { mutableStateOf("") }
    var principalText by remember { mutableStateOf("") }
    var tenureText by remember { mutableStateOf("6") }
    var rateText by remember { mutableStateOf("0") }
    var processingFeeText by remember { mutableStateOf("") }
    var paidMonthsText by remember { mutableStateOf("0") }
    var billingDayText by remember { mutableStateOf((cardAccount.statementDay ?: cardAccount.dueDay ?: 1).toString()) }
    var manualMonthlyText by remember { mutableStateOf("") }
    var userEditedMonthly by remember { mutableStateOf(false) }
    var limitBlocked by remember {
        mutableStateOf(cardAccount.accountType == AccountType.CREDIT_CARD || cardAccount.accountType == AccountType.CREDIT_LINE)
    }
    var noteText by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val parsedPrincipal = principalText.toDoubleOrNull() ?: 0.0
    val parsedTenure = tenureText.toIntOrNull() ?: 0
    val parsedRate = rateText.toDoubleOrNull() ?: 0.0
    val computedEmi = remember(parsedPrincipal, parsedTenure, parsedRate) {
        calculateReducingEmi(parsedPrincipal, parsedRate, parsedTenure)
    }
    val displayedMonthlyText = if (userEditedMonthly) manualMonthlyText else formatEditableNumber(computedEmi)
    val effectiveMonthly = displayedMonthlyText.toDoubleOrNull() ?: computedEmi
    val totalPayable = if (parsedTenure > 0 && effectiveMonthly > 0.0) effectiveMonthly * parsedTenure else 0.0
    val totalInterest = (totalPayable - parsedPrincipal).coerceAtLeast(0.0)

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
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    val heading = when (cardAccount.accountType) {
                        AccountType.CREDIT_LINE -> "Add Credit Line EMI"
                        AccountType.LOAN -> "Add Loan EMI"
                        else -> "Add Credit Card EMI"
                    }
                    Text(heading, style = MaterialTheme.typography.headlineSmall, color = FinTextPrimary)
                    Text(cardAccount.name, style = MaterialTheme.typography.bodySmall, color = FinTextSecondary)
                }
                FinCircleIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Close",
                    onClick = onDismiss
                )
            }

            OutlinedTextField(
                value = title,
                onValueChange = { if (it.length <= 60) { title = it; error = null } },
                label = { Text("Purchase / EMI Title") },
                placeholder = { Text("e.g., iPhone 16 Pro / MacBook") },
                singleLine = true,
                colors = ccFieldColors(),
                modifier = Modifier.fillMaxWidth().testTag("emi_title_input")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = principalText,
                    onValueChange = { if (it.matches(Regex("^\\d*\\.?\\d{0,2}$"))) { principalText = it; error = null } },
                    label = { Text("Principal ($currencySymbol)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = ccFieldColors(),
                    modifier = Modifier.weight(1.2f).testTag("emi_principal_input")
                )
                OutlinedTextField(
                    value = tenureText,
                    onValueChange = { if (it.isEmpty() || (it.all { c -> c.isDigit() } && it.length <= 3)) { tenureText = it; error = null } },
                    label = { Text("Months") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = ccFieldColors(),
                    modifier = Modifier.weight(0.8f).testTag("emi_tenure_input")
                )
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(3, 6, 9, 12, 18, 24).forEach { m ->
                    val selected = parsedTenure == m
                    Surface(
                        onClick = { tenureText = m.toString(); error = null },
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) FinSkyBlueDim else FinSurfaceMuted,
                        border = BorderStroke(1.dp, if (selected) FinSkyBlue else FinBorderSubtle)
                    ) {
                        Text(
                            text = "${m}m",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) FinSkyBlue else FinTextSecondary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = rateText,
                    onValueChange = { if (it.matches(Regex("^\\d*\\.?\\d{0,2}$"))) { rateText = it; error = null } },
                    label = { Text("Interest % p.a.") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = ccFieldColors(),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = processingFeeText,
                    onValueChange = { if (it.matches(Regex("^\\d*\\.?\\d{0,2}$"))) { processingFeeText = it; error = null } },
                    label = { Text("Fee ($currencySymbol, opt)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = ccFieldColors(),
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = displayedMonthlyText,
                onValueChange = {
                    if (it.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                        userEditedMonthly = true
                        manualMonthlyText = it
                        error = null
                    }
                },
                label = { Text("Monthly EMI ($currencySymbol)") },
                supportingText = {
                    if (parsedPrincipal > 0.0 && parsedTenure > 0 && effectiveMonthly > 0.0) {
                        Text(
                            "Total payable ${formatMoneyCompact(totalPayable, currencySymbol)}" +
                                if (totalInterest > 1.0) " (est. interest ${formatMoneyCompact(totalInterest, currencySymbol)})" else " (No-cost)",
                            color = FinSkyBlue
                        )
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                colors = ccFieldColors(),
                modifier = Modifier.fillMaxWidth().testTag("emi_monthly_input")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = paidMonthsText,
                    onValueChange = { if (it.isEmpty() || (it.all { c -> c.isDigit() } && it.length <= 3)) { paidMonthsText = it; error = null } },
                    label = { Text("Already paid months") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = ccFieldColors(),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = billingDayText,
                    onValueChange = { if (it.isEmpty() || (it.all { c -> c.isDigit() } && it.length <= 2)) { billingDayText = it; error = null } },
                    label = { Text("Billing day (1–31)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = ccFieldColors(),
                    modifier = Modifier.weight(1f)
                )
            }

            if (cardAccount.accountType != AccountType.LOAN) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = FinSurfaceMuted,
                    border = BorderStroke(1.dp, FinBorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Block credit limit",
                                style = MaterialTheme.typography.titleSmall,
                                color = FinTextPrimary
                            )
                            Text(
                                "Subtracts remaining principal from available limit until installments are paid.",
                                style = MaterialTheme.typography.bodySmall,
                                color = FinTextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Switch(
                            checked = limitBlocked,
                            onCheckedChange = { limitBlocked = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = FinOnWhite,
                                checkedTrackColor = FinWhite,
                                uncheckedThumbColor = FinTextSecondary,
                                uncheckedTrackColor = FinBg
                            )
                        )
                    }
                }
            }

            OutlinedTextField(
                value = noteText,
                onValueChange = { if (it.length <= 200) noteText = it },
                label = { Text("Note (optional)") },
                singleLine = true,
                colors = ccFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )

            if (!error.isNullOrBlank()) {
                Text(error.orEmpty(), style = MaterialTheme.typography.bodySmall, color = FinCoralRed)
            }

            Button(
                onClick = {
                    if (isSaving) return@Button
                    val cleanTitle = title.trim()
                    if (cleanTitle.isEmpty()) {
                        error = "Please enter an EMI title."
                        return@Button
                    }
                    if (!parsedPrincipal.isFinite() || parsedPrincipal <= 0.0 || parsedPrincipal > 100_000_000.0) {
                        error = "Enter a valid principal amount."
                        return@Button
                    }
                    if (parsedTenure !in 1..360) {
                        error = "Tenure must be between 1 and 360 months."
                        return@Button
                    }
                    val monthly = displayedMonthlyText.toDoubleOrNull()
                    if (monthly == null || !monthly.isFinite() || monthly <= 0.0 || monthly > 100_000_000.0) {
                        error = "Enter a valid monthly EMI amount."
                        return@Button
                    }
                    val paid = paidMonthsText.toIntOrNull() ?: 0
                    if (paid !in 0..parsedTenure) {
                        error = "Already paid months must be between 0 and $parsedTenure."
                        return@Button
                    }
                    val billDay = billingDayText.toIntOrNull()
                    if (billDay == null || billDay !in 1..31) {
                        error = "Billing day must be between 1 and 31."
                        return@Button
                    }
                    val rate = rateText.toDoubleOrNull()?.takeIf { it.isFinite() && it in 0.0..100.0 }
                    val fee = processingFeeText.toDoubleOrNull()?.takeIf { it.isFinite() && it in 0.0..1_000_000.0 }
                    onSave(
                        cleanTitle,
                        parsedPrincipal,
                        monthly,
                        parsedTenure,
                        paid,
                        billDay,
                        limitBlocked,
                        rate,
                        fee,
                        noteText.trim().takeIf { it.isNotEmpty() }
                    )
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(26.dp),
                colors = ButtonDefaults.buttonColors(containerColor = FinWhite, contentColor = FinOnWhite),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("emi_save_btn")
            ) {
                Text(if (isSaving) "Saving..." else "Save EMI Plan", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostEmiSheet(
    emi: CreditCardEmi,
    cardAccount: Account,
    allAccounts: List<Account>,
    currencySymbol: String,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onConfirmPost: (chargeAccount: Account, amount: Double, note: String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val bankAndCash = remember(allAccounts) {
        allAccounts.filter {
            it.accountType == AccountType.BANK_ACCOUNT ||
                it.accountType == AccountType.CASH ||
                it.accountType == AccountType.WALLET
        }
    }
    var chargeToCard by remember { mutableStateOf(true) }
    var selectedBankId by remember { mutableStateOf(bankAndCash.firstOrNull()?.id) }
    var amountText by remember { mutableStateOf(formatEditableNumber(emi.monthlyInstallment)) }
    var noteText by remember {
        mutableStateOf("${emi.title} (EMI ${(emi.paidMonths + 1).coerceAtMost(emi.tenureMonths)}/${emi.tenureMonths})")
    }
    var error by remember { mutableStateOf<String?>(null) }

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
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Post EMI Installment", style = MaterialTheme.typography.headlineSmall, color = FinTextPrimary)
                    Text(
                        "${emi.title} • Installment ${(emi.paidMonths + 1).coerceAtMost(emi.tenureMonths)} of ${emi.tenureMonths}",
                        style = MaterialTheme.typography.bodySmall,
                        color = FinTextSecondary
                    )
                }
                FinCircleIconButton(icon = Icons.Rounded.Close, contentDescription = "Close", onClick = onDismiss)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Surface(
                    onClick = { chargeToCard = true; error = null },
                    shape = RoundedCornerShape(16.dp),
                    color = if (chargeToCard) FinSkyBlueDim else FinSurfaceMuted,
                    border = BorderStroke(1.dp, if (chargeToCard) FinSkyBlue else FinBorderSubtle),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Icon(Icons.Rounded.CreditCard, contentDescription = null, tint = if (chargeToCard) FinSkyBlue else FinTextSecondary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Charge to ${cardAccount.accountType.label}", style = MaterialTheme.typography.labelLarge, color = FinTextPrimary)
                        Text("Adds to ${cardAccount.name}", style = MaterialTheme.typography.labelSmall, color = FinTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Surface(
                    onClick = {
                        if (bankAndCash.isNotEmpty()) chargeToCard = false
                        error = if (bankAndCash.isEmpty()) "Add a Bank, Cash, or Wallet account first." else null
                    },
                    shape = RoundedCornerShape(16.dp),
                    color = if (!chargeToCard) FinMintGreenDim else FinSurfaceMuted,
                    border = BorderStroke(1.dp, if (!chargeToCard) FinMintGreen else FinBorderSubtle),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Icon(Icons.Rounded.AccountBalance, contentDescription = null, tint = if (!chargeToCard) FinMintGreen else FinTextSecondary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Pay Directly", style = MaterialTheme.typography.labelLarge, color = FinTextPrimary)
                        Text("From Bank/Cash", style = MaterialTheme.typography.labelSmall, color = FinTextSecondary)
                    }
                }
            }

            if (!chargeToCard && bankAndCash.isNotEmpty()) {
                Text("Select account", style = MaterialTheme.typography.labelMedium, color = FinTextSecondary)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    bankAndCash.forEach { acc ->
                        val selected = acc.id == selectedBankId
                        Surface(
                            onClick = { selectedBankId = acc.id; error = null },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) FinMintGreenDim else FinSurfaceMuted,
                            border = BorderStroke(1.dp, if (selected) FinMintGreen else FinBorderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(accountTypeIcon(acc.accountType), contentDescription = null, tint = accountTypeColor(acc.accountType), modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(acc.name, style = MaterialTheme.typography.titleSmall, color = FinTextPrimary, modifier = Modifier.weight(1f))
                                Text(formatMoneyCompact(acc.balance, currencySymbol), style = MaterialTheme.typography.labelMedium, color = FinTextSecondary)
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = { if (it.matches(Regex("^\\d*\\.?\\d{0,2}$"))) { amountText = it; error = null } },
                label = { Text("Installment amount ($currencySymbol)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                colors = ccFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = noteText,
                onValueChange = { if (it.length <= 200) noteText = it },
                label = { Text("Note") },
                singleLine = true,
                colors = ccFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )

            if (!error.isNullOrBlank()) {
                Text(error.orEmpty(), style = MaterialTheme.typography.bodySmall, color = FinCoralRed)
            }

            Button(
                onClick = {
                    if (isSaving) return@Button
                    val amt = amountText.toDoubleOrNull()
                    if (amt == null || !amt.isFinite() || amt <= 0.0 || amt > 100_000_000.0) {
                        error = "Enter a valid installment amount."
                        return@Button
                    }
                    val target = if (chargeToCard) cardAccount else bankAndCash.firstOrNull { it.id == selectedBankId }
                    if (target == null) {
                        error = "Please select an account."
                        return@Button
                    }
                    onConfirmPost(target, amt, noteText.trim())
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(26.dp),
                colors = ButtonDefaults.buttonColors(containerColor = FinWhite, contentColor = FinOnWhite),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("post_emi_confirm_btn")
            ) {
                Text(if (isSaving) "Posting..." else "Post Installment", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun CloseEmiDialog(
    emi: CreditCardEmi,
    allAccounts: List<Account>,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onConfirmClose: (foreclosureAmount: Double?, payFromAccount: Account?) -> Unit
) {
    val payableAccounts = remember(allAccounts) {
        allAccounts.filter {
            it.accountType == AccountType.BANK_ACCOUNT ||
                it.accountType == AccountType.CASH ||
                it.accountType == AccountType.WALLET ||
                it.id == emi.accountId
        }
    }
    var logPayment by remember { mutableStateOf(false) }
    var amountText by remember { mutableStateOf(formatEditableNumber(emi.remainingAmount)) }
    var selectedAccId by remember { mutableStateOf(payableAccounts.firstOrNull { it.id != emi.accountId }?.id ?: payableAccounts.firstOrNull()?.id) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FinSurfaceElevated,
        title = { Text("Close \"${emi.title}\"?", color = FinTextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Marks this EMI plan as closed and frees ${formatMoney(emi.remainingAmount, currencySymbol)} of blocked credit limit.",
                    style = MaterialTheme.typography.bodySmall,
                    color = FinTextSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Log foreclosure payment", style = MaterialTheme.typography.labelLarge, color = FinTextPrimary)
                    Switch(checked = logPayment, onCheckedChange = { logPayment = it })
                }
                if (logPayment && payableAccounts.isNotEmpty()) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { if (it.matches(Regex("^\\d*\\.?\\d{0,2}$"))) amountText = it },
                        label = { Text("Foreclosure amount ($currencySymbol)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = ccFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Pay from", style = MaterialTheme.typography.labelSmall, color = FinTextSecondary)
                    payableAccounts.take(4).forEach { acc ->
                        val active = acc.id == selectedAccId
                        Surface(
                            onClick = { selectedAccId = acc.id },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) FinSkyBlueDim else FinBg,
                            border = BorderStroke(1.dp, if (active) FinSkyBlue else FinBorderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = acc.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) FinSkyBlue else FinTextPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val amt = if (logPayment) amountText.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 } else null
                    val acc = if (logPayment) payableAccounts.firstOrNull { it.id == selectedAccId } else null
                    onConfirmClose(amt, acc)
                }
            ) {
                Text("Close EMI", color = FinWhite, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = FinTextSecondary) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddOrGenerateBillSheet(
    cardAccount: Account,
    summary: CreditCardSummary,
    currencySymbol: String,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        periodLabel: String,
        statementDateMs: Long,
        dueDateMs: Long,
        totalDue: Double,
        minimumDue: Double?,
        paidAmount: Double,
        note: String?
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val cycle = remember(cardAccount.statementDay, cardAccount.dueDay) {
        computeBillingCycleInfo(cardAccount.statementDay, cardAccount.dueDay)
    }

    var periodLabel by remember { mutableStateOf(cycle.periodLabel) }
    var statementDateMs by remember { mutableStateOf(cycle.lastStatementDateMs) }
    var dueDateMs by remember { mutableStateOf(cycle.nextDueDateMs) }
    val suggestedTotal = remember(summary) {
        when {
            summary.owedBalance > 0.0 -> summary.owedBalance
            summary.unbilledSpends + summary.activeEmiMonthlyTotal > 0.0 -> summary.unbilledSpends + summary.activeEmiMonthlyTotal
            else -> 0.0
        }
    }
    var totalDueText by remember { mutableStateOf(formatEditableNumber(suggestedTotal)) }
    var minDueText by remember {
        mutableStateOf(if (suggestedTotal > 0.0) formatEditableNumber((suggestedTotal * 0.05).coerceAtLeast(100.0).coerceAtMost(suggestedTotal)) else "")
    }
    var paidAmountText by remember { mutableStateOf("0") }
    var noteText by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    var showStmtDatePicker by remember { mutableStateOf(false) }
    var showDueDatePicker by remember { mutableStateOf(false) }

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
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Log Statement Bill", style = MaterialTheme.typography.headlineSmall, color = FinTextPrimary)
                    Text(cardAccount.name, style = MaterialTheme.typography.bodySmall, color = FinTextSecondary)
                }
                FinCircleIconButton(icon = Icons.Rounded.Close, contentDescription = "Close", onClick = onDismiss)
            }

            // Smart pre-fill chips from real ledger & EMIs
            if (summary.owedBalance > 0.0 || summary.unbilledSpends > 0.0 || summary.activeEmiMonthlyTotal > 0.0) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (summary.owedBalance > 0.0) {
                        Surface(
                            onClick = {
                                totalDueText = formatEditableNumber(summary.owedBalance)
                                minDueText = formatEditableNumber((summary.owedBalance * 0.05).coerceAtMost(summary.owedBalance))
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = FinSkyBlueDim,
                            border = BorderStroke(1.dp, FinSkyBlue.copy(alpha = 0.4f))
                        ) {
                            Text(
                                "Card owed: ${formatMoneyCompact(summary.owedBalance, currencySymbol)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = FinSkyBlue,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    if (summary.unbilledSpends > 0.0) {
                        Surface(
                            onClick = { totalDueText = formatEditableNumber(summary.unbilledSpends) },
                            shape = RoundedCornerShape(14.dp),
                            color = FinSurfaceMuted,
                            border = BorderStroke(1.dp, FinBorder)
                        ) {
                            Text(
                                "Unbilled: ${formatMoneyCompact(summary.unbilledSpends, currencySymbol)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = FinTextSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    if (summary.activeEmiMonthlyTotal > 0.0 && summary.unbilledSpends > 0.0) {
                        val combo = summary.unbilledSpends + summary.activeEmiMonthlyTotal
                        Surface(
                            onClick = { totalDueText = formatEditableNumber(combo) },
                            shape = RoundedCornerShape(14.dp),
                            color = FinSurfaceMuted,
                            border = BorderStroke(1.dp, FinBorder)
                        ) {
                            Text(
                                "Unbilled+EMI: ${formatMoneyCompact(combo, currencySymbol)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = FinTextSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = periodLabel,
                onValueChange = { if (it.length <= 40) { periodLabel = it; error = null } },
                label = { Text("Statement Period") },
                placeholder = { Text("e.g., Dec 2026") },
                singleLine = true,
                colors = ccFieldColors(),
                modifier = Modifier.fillMaxWidth().testTag("bill_period_input")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Surface(
                    onClick = { showStmtDatePicker = true },
                    shape = RoundedCornerShape(12.dp),
                    color = FinBg,
                    border = BorderStroke(1.dp, FinBorder),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = FinTextSecondary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("Statement", style = MaterialTheme.typography.labelSmall, color = FinTextTertiary)
                            Text(formatDateFull(statementDateMs), style = MaterialTheme.typography.bodySmall, color = FinTextPrimary)
                        }
                    }
                }
                Surface(
                    onClick = { showDueDatePicker = true },
                    shape = RoundedCornerShape(12.dp),
                    color = FinBg,
                    border = BorderStroke(1.dp, FinBorder),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = FinCoralRed, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("Due Date", style = MaterialTheme.typography.labelSmall, color = FinTextTertiary)
                            Text(formatDateFull(dueDateMs), style = MaterialTheme.typography.bodySmall, color = FinTextPrimary)
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = totalDueText,
                    onValueChange = { if (it.matches(Regex("^\\d*\\.?\\d{0,2}$"))) { totalDueText = it; error = null } },
                    label = { Text("Total due ($currencySymbol)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = ccFieldColors(),
                    modifier = Modifier.weight(1f).testTag("bill_total_input")
                )
                OutlinedTextField(
                    value = minDueText,
                    onValueChange = { if (it.matches(Regex("^\\d*\\.?\\d{0,2}$"))) { minDueText = it; error = null } },
                    label = { Text("Min due (opt)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = ccFieldColors(),
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = paidAmountText,
                onValueChange = { if (it.matches(Regex("^\\d*\\.?\\d{0,2}$"))) { paidAmountText = it; error = null } },
                label = { Text("Already paid ($currencySymbol)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                colors = ccFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = noteText,
                onValueChange = { if (it.length <= 200) noteText = it },
                label = { Text("Note (optional)") },
                singleLine = true,
                colors = ccFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )

            if (!error.isNullOrBlank()) {
                Text(error.orEmpty(), style = MaterialTheme.typography.bodySmall, color = FinCoralRed)
            }

            Button(
                onClick = {
                    if (isSaving) return@Button
                    val label = periodLabel.trim()
                    if (label.isEmpty()) {
                        error = "Enter a statement period label."
                        return@Button
                    }
                    val total = totalDueText.toDoubleOrNull()
                    if (total == null || !total.isFinite() || total <= 0.0 || total > 100_000_000.0) {
                        error = "Enter a valid total bill due."
                        return@Button
                    }
                    val minDue = minDueText.toDoubleOrNull()?.takeIf { it.isFinite() && it in 0.0..100_000_000.0 }
                    val paid = paidAmountText.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
                    onSave(
                        label,
                        statementDateMs,
                        dueDateMs,
                        total,
                        minDue,
                        paid,
                        noteText.trim().takeIf { it.isNotEmpty() }
                    )
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(26.dp),
                colors = ButtonDefaults.buttonColors(containerColor = FinWhite, contentColor = FinOnWhite),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("bill_save_btn")
            ) {
                Text(if (isSaving) "Saving..." else "Save Statement Bill", fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showStmtDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = statementDateMs)
        DatePickerDialog(
            onDismissRequest = { showStmtDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { statementDateMs = it }
                    showStmtDatePicker = false
                }) { Text("OK", color = FinWhite) }
            },
            dismissButton = {
                TextButton(onClick = { showStmtDatePicker = false }) { Text("Cancel", color = FinTextSecondary) }
            }
        ) { DatePicker(state = state) }
    }

    if (showDueDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = dueDateMs)
        DatePickerDialog(
            onDismissRequest = { showDueDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { dueDateMs = it }
                    showDueDatePicker = false
                }) { Text("OK", color = FinWhite) }
            },
            dismissButton = {
                TextButton(onClick = { showDueDatePicker = false }) { Text("Cancel", color = FinTextSecondary) }
            }
        ) { DatePicker(state = state) }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PayAccountSheet(
    targetAccount: Account,
    allAccounts: List<Account>,
    currencySymbol: String,
    isSaving: Boolean,
    bill: CreditCardBill? = null,
    onDismiss: () -> Unit,
    onConfirmTransfer: (sourceAccount: Account, destinationAccount: Account, amount: Double, category: String, note: String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isLent = targetAccount.accountType == AccountType.LENT
    val counterpartAccounts = remember(allAccounts, targetAccount.id) {
        allAccounts.filter { it.id != targetAccount.id }.sortedBy {
            when (it.accountType) {
                AccountType.BANK_ACCOUNT -> 0
                AccountType.WALLET -> 1
                AccountType.CASH -> 2
                else -> 3
            }
        }
    }

    val title = when {
        bill != null -> "Pay Bill (${bill.periodLabel})"
        targetAccount.accountType == AccountType.CREDIT_CARD -> "Pay Credit Card Bill"
        targetAccount.accountType == AccountType.CREDIT_LINE -> "Repay Credit Line"
        targetAccount.accountType == AccountType.LOAN -> "Pay Loan EMI"
        targetAccount.accountType == AccountType.BORROWED -> "Repay Borrowed"
        targetAccount.accountType == AccountType.LENT -> "Record Repayment"
        else -> "Transfer"
    }
    val category = when (targetAccount.accountType) {
        AccountType.CREDIT_CARD, AccountType.CREDIT_LINE -> "Credit Card Bill"
        AccountType.LOAN -> "Loan EMI"
        AccountType.BORROWED -> "Transfer"
        AccountType.LENT -> "Repayment Received"
        else -> "Transfer"
    }
    val owed = abs(targetAccount.balance)
    val defaultAmount = when {
        bill != null -> bill.remainingDue
        (targetAccount.accountType == AccountType.LOAN || targetAccount.accountType == AccountType.CREDIT_LINE) &&
            (targetAccount.emiAmount ?: 0.0) > 0.0 -> targetAccount.emiAmount!!
        owed > 0.0 -> owed
        else -> 0.0
    }

    var selectedAccountId by remember { mutableStateOf(counterpartAccounts.firstOrNull()?.id) }
    var amountText by remember { mutableStateOf(formatEditableNumber(defaultAmount)) }
    var noteText by remember {
        mutableStateOf(
            when {
                bill != null -> "${targetAccount.name} bill (${bill.periodLabel})"
                targetAccount.accountType == AccountType.CREDIT_CARD -> "${targetAccount.name} bill payment"
                targetAccount.accountType == AccountType.CREDIT_LINE -> "${targetAccount.name} repayment"
                targetAccount.accountType == AccountType.LOAN -> "${targetAccount.name} EMI payment"
                targetAccount.accountType == AccountType.BORROWED -> "Repayment to ${targetAccount.counterparty ?: targetAccount.name}"
                targetAccount.accountType == AccountType.LENT -> "Repayment from ${targetAccount.counterparty ?: targetAccount.name}"
                else -> ""
            }
        )
    }
    var error by remember { mutableStateOf<String?>(null) }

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
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.headlineSmall, color = FinTextPrimary)
                    Text(
                        "Recorded as a transfer so your spending totals aren't double-counted.",
                        style = MaterialTheme.typography.bodySmall,
                        color = FinTextSecondary
                    )
                }
                FinCircleIconButton(icon = Icons.Rounded.Close, contentDescription = "Close", onClick = onDismiss)
            }

            // Quick amount chips
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (bill != null && bill.remainingDue > 0.0) {
                    Surface(
                        onClick = { amountText = formatEditableNumber(bill.remainingDue); error = null },
                        shape = RoundedCornerShape(14.dp),
                        color = FinSkyBlueDim,
                        border = BorderStroke(1.dp, FinSkyBlue.copy(alpha = 0.4f))
                    ) {
                        Text(
                            "Full due ${formatMoneyCompact(bill.remainingDue, currencySymbol)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = FinSkyBlue,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    bill.minimumDue?.takeIf { it > 0.0 && it < bill.remainingDue }?.let { min ->
                        Surface(
                            onClick = { amountText = formatEditableNumber(min); error = null },
                            shape = RoundedCornerShape(14.dp),
                            color = FinSurfaceMuted,
                            border = BorderStroke(1.dp, FinBorder)
                        ) {
                            Text(
                                "Min due ${formatMoneyCompact(min, currencySymbol)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = FinTextSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
                if (targetAccount.accountType == AccountType.LOAN && (targetAccount.emiAmount ?: 0.0) > 0.0) {
                    val emiAmt = targetAccount.emiAmount!!
                    Surface(
                        onClick = { amountText = formatEditableNumber(emiAmt); error = null },
                        shape = RoundedCornerShape(14.dp),
                        color = FinSkyBlueDim,
                        border = BorderStroke(1.dp, FinSkyBlue.copy(alpha = 0.4f))
                    ) {
                        Text(
                            "Monthly EMI ${formatMoneyCompact(emiAmt, currencySymbol)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = FinSkyBlue,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
                if (owed > 0.0 && (bill == null || abs(owed - bill.remainingDue) > 1.0)) {
                    Surface(
                        onClick = { amountText = formatEditableNumber(owed); error = null },
                        shape = RoundedCornerShape(14.dp),
                        color = FinSurfaceMuted,
                        border = BorderStroke(1.dp, FinBorder)
                    ) {
                        Text(
                            (if (isLent) "Full amount " else "Total owed ") + formatMoneyCompact(owed, currencySymbol),
                            style = MaterialTheme.typography.labelSmall,
                            color = FinTextSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = { if (it.matches(Regex("^\\d*\\.?\\d{0,2}$"))) { amountText = it; error = null } },
                label = { Text("Amount ($currencySymbol)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                colors = ccFieldColors(),
                modifier = Modifier.fillMaxWidth().testTag("pay_account_amount_input")
            )

            Text(
                text = if (isLent) "Deposit into account" else "Pay from account",
                style = MaterialTheme.typography.labelMedium,
                color = FinTextSecondary
            )
            if (counterpartAccounts.isEmpty()) {
                Text(
                    "Please create a bank, wallet, or cash account first to record this transfer.",
                    style = MaterialTheme.typography.bodySmall,
                    color = FinCoralRed
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    counterpartAccounts.forEach { acc ->
                        val selected = acc.id == selectedAccountId
                        val tint = accountTypeColor(acc.accountType)
                        Surface(
                            onClick = { selectedAccountId = acc.id; error = null },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) FinMintGreenDim else FinSurfaceMuted,
                            border = BorderStroke(1.dp, if (selected) FinMintGreen else FinBorderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(accountTypeIcon(acc.accountType), contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(acc.name, style = MaterialTheme.typography.titleSmall, color = FinTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(acc.accountType.label, style = MaterialTheme.typography.labelSmall, color = FinTextTertiary)
                                }
                                Text(formatMoneyCompact(acc.balance, currencySymbol), style = MaterialTheme.typography.labelMedium, color = FinTextSecondary)
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = noteText,
                onValueChange = { if (it.length <= 200) noteText = it },
                label = { Text("Note") },
                singleLine = true,
                colors = ccFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )

            if (!error.isNullOrBlank()) {
                Text(error.orEmpty(), style = MaterialTheme.typography.bodySmall, color = FinCoralRed)
            }

            Button(
                onClick = {
                    if (isSaving) return@Button
                    val amt = amountText.toDoubleOrNull()
                    if (amt == null || !amt.isFinite() || amt <= 0.0 || amt > 100_000_000.0) {
                        error = "Enter a valid amount greater than 0."
                        return@Button
                    }
                    val other = counterpartAccounts.firstOrNull { it.id == selectedAccountId }
                    if (other == null) {
                        error = "Select an account."
                        return@Button
                    }
                    val src = if (isLent) targetAccount else other
                    val dst = if (isLent) other else targetAccount
                    onConfirmTransfer(src, dst, amt, category, noteText.trim())
                },
                enabled = !isSaving && counterpartAccounts.isNotEmpty(),
                shape = RoundedCornerShape(26.dp),
                colors = ButtonDefaults.buttonColors(containerColor = FinWhite, contentColor = FinOnWhite),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pay_account_confirm_btn")
            ) {
                Text(if (isSaving) "Saving..." else "Confirm Payment", fontWeight = FontWeight.Bold)
            }
        }
    }
}
