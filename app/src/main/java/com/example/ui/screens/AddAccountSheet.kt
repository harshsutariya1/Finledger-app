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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Account
import com.example.data.AccountType
import com.example.data.PAYMENT_MODE_SUGGESTIONS
import com.example.ui.components.FinCircleIconButton
import com.example.ui.components.accountTypeColor
import com.example.ui.components.accountTypeIcon
import com.example.ui.theme.FinBg
import com.example.ui.theme.FinBorder
import com.example.ui.theme.FinBorderSubtle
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddAccountSheet(
    currencySymbol: String,
    isSaving: Boolean,
    editingAccount: Account? = null,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        type: AccountType,
        initialBalance: Double,
        linkedModes: List<String>,
        creditLimit: Double?,
        dueDay: Int?,
        statementDay: Int?,
        emiAmount: Double?,
        counterparty: String?
    ) -> Unit
) {
    val isEditing = editingAccount != null
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val typeChoices = remember {
        listOf(
            AccountType.BANK_ACCOUNT,
            AccountType.WALLET,
            AccountType.CREDIT_CARD,
            AccountType.CREDIT_LINE,
            AccountType.LOAN,
            AccountType.BORROWED,
            AccountType.LENT,
            AccountType.CASH
        )
    }

    var selectedType by remember(editingAccount?.id) {
        mutableStateOf(editingAccount?.accountType ?: AccountType.BANK_ACCOUNT)
    }
    var name by remember(editingAccount?.id) {
        mutableStateOf(editingAccount?.name.orEmpty())
    }
    var balanceText by remember(editingAccount?.id) {
        mutableStateOf(
            editingAccount?.balance?.let { bal ->
                val display = if (editingAccount.accountType.isLiability) abs(bal) else bal
                if (display == 0.0) "" else if (display % 1.0 == 0.0) display.toLong().toString() else display.toString()
            }.orEmpty()
        )
    }
    var creditLimitText by remember(editingAccount?.id) {
        mutableStateOf(
            editingAccount?.creditLimit?.let { lim ->
                if (lim % 1.0 == 0.0) lim.toLong().toString() else lim.toString()
            }.orEmpty()
        )
    }
    var dueDayText by remember(editingAccount?.id) {
        mutableStateOf(editingAccount?.dueDay?.toString().orEmpty())
    }
    var statementDayText by remember(editingAccount?.id) {
        mutableStateOf(editingAccount?.statementDay?.toString().orEmpty())
    }
    var emiAmountText by remember(editingAccount?.id) {
        mutableStateOf(
            editingAccount?.emiAmount?.let { amt ->
                if (amt % 1.0 == 0.0) amt.toLong().toString() else amt.toString()
            }.orEmpty()
        )
    }
    var counterpartyText by remember(editingAccount?.id) {
        mutableStateOf(editingAccount?.counterparty.orEmpty())
    }
    val linkedModes = remember(editingAccount?.id) {
        mutableStateListOf<String>().apply {
            editingAccount?.linkedPaymentModes?.let { addAll(it) }
        }
    }
    var showAddModeDialog by remember { mutableStateOf(false) }
    var customModeText by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val balanceLabel = when (selectedType) {
        AccountType.CREDIT_CARD -> "Amount currently due (stored as liability)"
        AccountType.CREDIT_LINE -> "Amount currently drawn / owed"
        AccountType.LOAN -> "Remaining loan balance owed"
        AccountType.BORROWED -> "Amount you owe"
        AccountType.LENT -> "Amount owed to you"
        else -> "Current Balance"
    }

    val namePlaceholder = when (selectedType) {
        AccountType.BANK_ACCOUNT -> "e.g., HDFC Savings"
        AccountType.WALLET -> "e.g., Paytm Wallet"
        AccountType.CREDIT_CARD -> "e.g., Axis Ace Card"
        AccountType.CREDIT_LINE -> "e.g., Slice / Lazypay / OD Line"
        AccountType.LOAN -> "e.g., Home Loan / Car Loan"
        AccountType.BORROWED -> "e.g., Borrowed from Amit"
        AccountType.LENT -> "e.g., Lent to Rahul"
        AccountType.CASH -> "e.g., Cash"
    }

    val showLimitField = selectedType == AccountType.CREDIT_CARD || selectedType == AccountType.CREDIT_LINE || selectedType == AccountType.LOAN
    val showStatementDayField = selectedType == AccountType.CREDIT_CARD || selectedType == AccountType.CREDIT_LINE
    val showEmiAmountField = selectedType == AccountType.LOAN || selectedType == AccountType.CREDIT_LINE
    val showDueDayField = selectedType == AccountType.CREDIT_CARD || selectedType == AccountType.CREDIT_LINE || selectedType == AccountType.LOAN || selectedType == AccountType.BORROWED
    val showCounterpartyField = selectedType == AccountType.CREDIT_LINE || selectedType == AccountType.LOAN || selectedType == AccountType.BORROWED || selectedType == AccountType.LENT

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
                .padding(horizontal = 20.dp, vertical = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isEditing) "Edit account" else "Add account",
                    style = MaterialTheme.typography.headlineMedium,
                    color = FinTextPrimary
                )
                FinCircleIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Close",
                    onClick = onDismiss,
                    modifier = Modifier.testTag("add_account_close_btn")
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Horizontally scrollable type selector for all real-world account types
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(typeChoices, key = { it.name }) { type ->
                    val selected = type == selectedType
                    val tint = accountTypeColor(type)
                    Surface(
                        onClick = { selectedType = type },
                        shape = RoundedCornerShape(22.dp),
                        color = if (selected) tint.copy(alpha = 0.18f) else FinSurfaceMuted,
                        border = BorderStroke(
                            1.dp,
                            if (selected) tint else FinBorderSubtle
                        ),
                        modifier = Modifier.testTag("acc_type_${type.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = accountTypeIcon(type),
                                contentDescription = null,
                                tint = if (selected) tint else FinTextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = type.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) FinTextPrimary else FinTextSecondary
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Name row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.TextFields,
                        contentDescription = null,
                        tint = FinTextPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (name.isEmpty()) {
                        Text(
                            text = namePlaceholder,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Normal,
                            color = FinTextTertiary
                        )
                    }
                    BasicTextField(
                        value = name,
                        onValueChange = {
                            if (it.length <= 50) {
                                name = it
                                validationError = null
                            }
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.titleLarge.copy(
                            color = FinTextPrimary,
                            fontWeight = FontWeight.SemiBold
                        ),
                        cursorBrush = SolidColor(FinWhite),
                        modifier = Modifier.fillMaxWidth().testTag("add_account_name_input")
                    )
                }
            }

            if (!isEditing) {
                Spacer(modifier = Modifier.height(20.dp))

                // Current Balance / Amount Owed row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = currencySymbol,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selectedType.isLiability) accountTypeColor(selectedType) else FinTextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = balanceLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = FinTextSecondary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Box(modifier = Modifier.fillMaxWidth()) {
                            if (balanceText.isEmpty()) {
                                Text(
                                    text = "0",
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Normal,
                                    color = FinTextTertiary
                                )
                            }
                            BasicTextField(
                                value = balanceText,
                                onValueChange = { input ->
                                    if (input.matches(Regex("^-?\\d*\\.?\\d{0,2}$"))) {
                                        balanceText = input
                                        validationError = null
                                    }
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                textStyle = MaterialTheme.typography.headlineMedium.copy(
                                    color = FinTextPrimary,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                cursorBrush = SolidColor(FinWhite),
                                modifier = Modifier.fillMaxWidth().testTag("add_account_balance_input")
                            )
                        }
                    }
                }
            }

            // Real-world optional fields: Counterparty / Credit Limit / Due Day
            if (showCounterpartyField || showLimitField || showDueDayField) {
                Spacer(modifier = Modifier.height(18.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (showCounterpartyField) {
                        OutlinedTextField(
                            value = counterpartyText,
                            onValueChange = { if (it.length <= 60) counterpartyText = it },
                            label = {
                                Text(
                                    when (selectedType) {
                                        AccountType.LOAN -> "Lender / Bank name (optional)"
                                        AccountType.BORROWED -> "Borrowed from (person/entity)"
                                        else -> "Lent to (person/entity)"
                                    }
                                )
                            },
                            singleLine = true,
                            colors = sheetFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (showLimitField) {
                            OutlinedTextField(
                                value = creditLimitText,
                                onValueChange = {
                                    if (it.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                                        creditLimitText = it
                                        validationError = null
                                    }
                                },
                                label = {
                                    Text(
                                        when (selectedType) {
                                            AccountType.CREDIT_CARD -> "Credit limit ($currencySymbol)"
                                            AccountType.CREDIT_LINE -> "Line limit ($currencySymbol)"
                                            else -> "Total loan ($currencySymbol)"
                                        }
                                    )
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                colors = sheetFieldColors(),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (showDueDayField) {
                            OutlinedTextField(
                                value = dueDayText,
                                onValueChange = { input ->
                                    if (input.isEmpty() || (input.all { it.isDigit() } && input.length <= 2)) {
                                        dueDayText = input
                                        validationError = null
                                    }
                                },
                                label = { Text("Due day (1–31)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                colors = sheetFieldColors(),
                                modifier = Modifier.weight(if (showLimitField) 0.7f else 1f)
                            )
                        }
                    }
                    if (showStatementDayField || showEmiAmountField) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (showStatementDayField) {
                                OutlinedTextField(
                                    value = statementDayText,
                                    onValueChange = { input ->
                                        if (input.isEmpty() || (input.all { it.isDigit() } && input.length <= 2)) {
                                            statementDayText = input
                                            validationError = null
                                        }
                                    },
                                    label = { Text("Statement day (1–31)") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    colors = sheetFieldColors(),
                                    modifier = Modifier.weight(1f).testTag("add_account_statement_day")
                                )
                            }
                            if (showEmiAmountField) {
                                OutlinedTextField(
                                    value = emiAmountText,
                                    onValueChange = { input ->
                                        if (input.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                                            emiAmountText = input
                                            validationError = null
                                        }
                                    },
                                    label = { Text("Monthly EMI ($currencySymbol)") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    colors = sheetFieldColors(),
                                    modifier = Modifier.weight(1f).testTag("add_account_emi_amount")
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))
            HorizontalDivider(color = FinBorderSubtle, thickness = 1.dp)
            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Linked payment modes",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = FinTextPrimary
                )
                Surface(
                    onClick = { showAddModeDialog = true },
                    shape = RoundedCornerShape(20.dp),
                    color = FinSurfaceElevated,
                    border = BorderStroke(1.dp, FinBorder),
                    modifier = Modifier.testTag("add_payment_mode_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = FinTextPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add", style = MaterialTheme.typography.labelLarge, color = FinTextPrimary)
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (linkedModes.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Link,
                        contentDescription = null,
                        tint = FinTextSecondary,
                        modifier = Modifier.size(30.dp)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Optionally link UPI, Debit Card, EMI or Autopay with this ${selectedType.label.lowercase()}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = FinTextTertiary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                ) {
                    linkedModes.forEach { mode ->
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = FinSkyBlueDim,
                            border = BorderStroke(1.dp, FinSkyBlue.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { linkedModes.remove(mode) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(mode, style = MaterialTheme.typography.labelMedium, color = FinSkyBlue)
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remove $mode",
                                    tint = FinSkyBlue,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (!validationError.isNullOrBlank()) {
                Text(
                    text = validationError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Button(
                    onClick = {
                        if (isSaving) return@Button
                        val trimmed = name.trim()
                        if (trimmed.isEmpty()) {
                            validationError = "Please enter an account name."
                            return@Button
                        }
                        val rawDue = dueDayText.toIntOrNull()
                        if (dueDayText.isNotBlank() && (rawDue == null || rawDue !in 1..31)) {
                            validationError = "Due day must be between 1 and 31."
                            return@Button
                        }
                        val trimmedBal = balanceText.trim()
                        if (trimmedBal == "-" || trimmedBal == "." || trimmedBal == "-.") {
                            validationError = "Please enter a valid balance."
                            return@Button
                        }
                        val rawBal = if (trimmedBal.isEmpty()) 0.0 else trimmedBal.toDoubleOrNull()
                        if (rawBal == null || !rawBal.isFinite()) {
                            validationError = "Please enter a valid balance."
                            return@Button
                        }
                        // Liabilities entered as positive "amount owed" are stored negative for accurate net worth
                        val finalBal = if (selectedType.isLiability && rawBal > 0.0) -rawBal else rawBal
                        if (abs(finalBal) > 1_000_000_000.0) {
                            validationError = "Balance must be within ±1,000,000,000."
                            return@Button
                        }
                        val limit = if (showLimitField && creditLimitText.isNotBlank()) {
                            val parsedLimit = creditLimitText.toDoubleOrNull()
                            if (parsedLimit == null || !parsedLimit.isFinite() || parsedLimit < 0.0 || parsedLimit > 1_000_000_000.0) {
                                validationError = "Limit must be between 0 and 1,000,000,000."
                                return@Button
                            }
                            parsedLimit.takeIf { it > 0.0 }
                        } else null
                        val rawStmt = statementDayText.toIntOrNull()
                        if (showStatementDayField && statementDayText.isNotBlank() && (rawStmt == null || rawStmt !in 1..31)) {
                            validationError = "Statement day must be between 1 and 31."
                            return@Button
                        }
                        val parsedEmi = if (showEmiAmountField && emiAmountText.isNotBlank()) {
                            val v = emiAmountText.toDoubleOrNull()
                            if (v == null || !v.isFinite() || v < 0.0 || v > 100_000_000.0) {
                                validationError = "Monthly EMI must be between 0 and 100,000,000."
                                return@Button
                            }
                            v.takeIf { it > 0.0 }
                        } else null
                        val due = if (showDueDayField) rawDue else null
                        val stmt = if (showStatementDayField) rawStmt else null
                        val cp = if (showCounterpartyField) counterpartyText.trim().takeIf { it.isNotEmpty() } else null

                        onSave(
                            trimmed,
                            selectedType,
                            finalBal,
                            linkedModes.toList(),
                            limit,
                            due,
                            stmt,
                            parsedEmi,
                            cp
                        )
                    },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(26.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = FinWhite, contentColor = FinOnWhite),
                    modifier = Modifier.height(48.dp).testTag("add_account_save_btn")
                ) {
                    Text(
                        text = if (isSaving) "Saving..." else if (isEditing) "Update" else "Save",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
            }
        }
    }

    if (showAddModeDialog) {
        AlertDialog(
            onDismissRequest = { showAddModeDialog = false },
            containerColor = FinSurfaceElevated,
            title = { Text("Link payment mode", color = FinTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PAYMENT_MODE_SUGGESTIONS.forEach { mode ->
                            val selected = mode in linkedModes
                            Surface(
                                onClick = {
                                    if (selected) linkedModes.remove(mode)
                                    else if (linkedModes.size < 10) linkedModes.add(mode)
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = if (selected) FinSkyBlueDim else FinSurfaceMuted,
                                border = BorderStroke(1.dp, if (selected) FinSkyBlue else FinBorder)
                            ) {
                                Text(
                                    text = mode,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) FinSkyBlue else FinTextPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = customModeText,
                        onValueChange = { if (it.length <= 24) customModeText = it },
                        label = { Text("Custom mode") },
                        singleLine = true,
                        colors = sheetFieldColors()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val c = customModeText.trim()
                        if (c.isNotEmpty() && c !in linkedModes && linkedModes.size < 10) {
                            linkedModes.add(c)
                        }
                        customModeText = ""
                        showAddModeDialog = false
                    }
                ) { Text("Done", color = FinWhite) }
            },
            dismissButton = {
                TextButton(onClick = { showAddModeDialog = false }) { Text("Cancel", color = FinTextSecondary) }
            }
        )
    }
}

@Composable
private fun sheetFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = FinSkyBlue,
    unfocusedBorderColor = FinBorder,
    focusedTextColor = FinTextPrimary,
    unfocusedTextColor = FinTextPrimary,
    focusedContainerColor = FinBg,
    unfocusedContainerColor = FinBg
)
