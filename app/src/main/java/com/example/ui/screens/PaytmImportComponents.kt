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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Account
import com.example.data.AccountType
import com.example.data.EXPENSE_CATEGORIES
import com.example.data.INCOME_CATEGORIES
import com.example.data.PendingImportTransaction
import com.example.data.SuggestedNewAccount
import com.example.data.TransactionType
import com.example.data.formatDateFull
import com.example.data.formatMoney
import com.example.ui.components.accountTypeColor
import com.example.ui.components.accountTypeIcon
import com.example.ui.components.categoryColor
import com.example.ui.components.categoryIcon
import com.example.ui.theme.FinAmber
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
import com.example.ui.theme.FinWhite
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SuggestedAccountCard(
    suggestion: SuggestedNewAccount,
    existingAccounts: List<Account>,
    onToggleCreate: (Boolean) -> Unit,
    onNameChange: (String) -> Unit,
    onTypeChange: (AccountType) -> Unit,
    onMapToExisting: (Account?) -> Unit
) {
    val typeChoices = listOf(
        AccountType.BANK_ACCOUNT,
        AccountType.WALLET,
        AccountType.CREDIT_CARD,
        AccountType.CREDIT_LINE,
        AccountType.LOAN,
        AccountType.CASH,
        AccountType.BORROWED,
        AccountType.LENT
    )
    val tint = accountTypeColor(suggestion.type)
    var mapMenuOpen by remember { mutableStateOf(false) }
    val mappedAcc = existingAccounts.firstOrNull { it.id == suggestion.mapToExistingAccountId }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = FinSurfaceElevated,
        border = BorderStroke(
            1.dp,
            if (suggestion.shouldCreate) FinAmber.copy(alpha = 0.5f) else FinBorderSubtle
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = suggestion.shouldCreate,
                    onCheckedChange = onToggleCreate,
                    colors = CheckboxDefaults.colors(
                        checkedColor = FinAmber,
                        checkmarkColor = FinOnWhite,
                        uncheckedColor = FinTextSecondary
                    )
                )
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(tint.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = accountTypeIcon(suggestion.type),
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            suggestion.shouldCreate -> "Create new account"
                            mappedAcc != null -> "Linked to ${mappedAcc.name}"
                            else -> "Skipped (map individually below)"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = when {
                            suggestion.shouldCreate -> FinTextPrimary
                            mappedAcc != null -> FinSkyBlue
                            else -> FinTextTertiary
                        }
                    )
                    Text(
                        text = "${suggestion.transactionCount} entries reference \"${suggestion.originalLabel}\"",
                        style = MaterialTheme.typography.labelSmall,
                        color = FinTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (suggestion.shouldCreate) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = suggestion.name,
                    onValueChange = { if (it.length <= 50) onNameChange(it) },
                    label = { Text("Account name") },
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
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    typeChoices.forEach { t ->
                        val active = suggestion.type == t
                        Surface(
                            onClick = { onTypeChange(t) },
                            shape = RoundedCornerShape(16.dp),
                            color = if (active) FinSkyBlueDim else FinSurfaceMuted,
                            border = BorderStroke(1.dp, if (active) FinSkyBlue else FinBorder),
                            modifier = Modifier.heightIn(min = 40.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = t.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (active) FinSkyBlue else FinTextSecondary
                                )
                            }
                        }
                    }
                }
            }

            if (existingAccounts.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Box {
                    OutlinedButton(
                        onClick = { mapMenuOpen = true },
                        border = BorderStroke(1.dp, FinBorder),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = if (mappedAcc != null) "Mapped to: ${mappedAcc.name} ▾"
                            else "Or map to an existing account ▾",
                            style = MaterialTheme.typography.labelMedium,
                            color = FinSkyBlue
                        )
                    }
                    DropdownMenu(
                        expanded = mapMenuOpen,
                        onDismissRequest = { mapMenuOpen = false },
                        containerColor = FinSurfaceElevated
                    ) {
                        DropdownMenuItem(
                            text = { Text("Create new account instead", color = FinAmber) },
                            onClick = {
                                onMapToExisting(null)
                                mapMenuOpen = false
                            }
                        )
                        existingAccounts.forEach { acc ->
                            DropdownMenuItem(
                                text = { Text("${acc.name} (${acc.accountType.label})", color = FinTextPrimary) },
                                onClick = {
                                    onMapToExisting(acc)
                                    mapMenuOpen = false
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ImportTransactionRowCard(
    tx: PendingImportTransaction,
    currencySymbol: String,
    accountChoices: List<String>,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onChangeAccount: (String) -> Unit,
    onChangeToAccount: (String) -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var toMenuExpanded by remember { mutableStateOf(false) }
    val sameTransferAccount = tx.type == TransactionType.TRANSFER &&
        !tx.resolvedToAccountName.isNullOrBlank() &&
        tx.resolvedToAccountName.equals(tx.resolvedAccountName, ignoreCase = true)

    val amountColor = when (tx.type) {
        TransactionType.EXPENSE -> FinCoralRed
        TransactionType.INCOME -> FinMintGreen
        else -> FinSkyBlue
    }
    val prefix = when (tx.type) {
        TransactionType.EXPENSE -> "-"
        TransactionType.INCOME -> "+"
        else -> ""
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = FinSurface,
        border = BorderStroke(
            1.dp,
            when {
                sameTransferAccount && tx.selected -> FinAmber.copy(alpha = 0.6f)
                tx.selected -> FinBorder
                else -> FinBorderSubtle
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = tx.selected,
                onCheckedChange = onToggle,
                colors = CheckboxDefaults.colors(
                    checkedColor = FinWhite,
                    checkmarkColor = FinOnWhite,
                    uncheckedColor = FinTextSecondary
                )
            )
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(categoryColor(tx.category).copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = categoryIcon(tx.category),
                    contentDescription = null,
                    tint = categoryColor(tx.category),
                    modifier = Modifier.size(17.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tx.note,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (tx.selected) FinTextPrimary else FinTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${formatDateFull(tx.timestampEpochMs)} • ${tx.category}",
                    style = MaterialTheme.typography.labelSmall,
                    color = FinTextSecondary
                )
                Spacer(modifier = Modifier.height(4.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = FinSurfaceMuted,
                            border = BorderStroke(0.5.dp, FinBorder),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = accountChoices.isNotEmpty()) { menuExpanded = true }
                        ) {
                            Text(
                                text = if (accountChoices.isNotEmpty()) "${tx.resolvedAccountName} ▾" else tx.resolvedAccountName,
                                style = MaterialTheme.typography.labelSmall,
                                color = FinSkyBlue,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded && accountChoices.isNotEmpty(),
                            onDismissRequest = { menuExpanded = false },
                            containerColor = FinSurfaceElevated
                        ) {
                            accountChoices.forEach { accName ->
                                DropdownMenuItem(
                                    text = { Text(accName, color = FinTextPrimary) },
                                    onClick = {
                                        onChangeAccount(accName)
                                        menuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                    if (tx.type == TransactionType.TRANSFER) {
                        Text(
                            text = "→",
                            style = MaterialTheme.typography.labelSmall,
                            color = FinTextSecondary,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        )
                        Box {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = FinSurfaceMuted,
                                border = BorderStroke(0.5.dp, if (sameTransferAccount) FinAmber else FinBorder),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(enabled = accountChoices.isNotEmpty()) { toMenuExpanded = true }
                            ) {
                                val toLabel = tx.resolvedToAccountName?.ifBlank { "Select" } ?: "Select"
                                Text(
                                    text = if (accountChoices.isNotEmpty()) "$toLabel ▾" else toLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (sameTransferAccount) FinAmber else FinSkyBlue,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = toMenuExpanded && accountChoices.isNotEmpty(),
                                onDismissRequest = { toMenuExpanded = false },
                                containerColor = FinSurfaceElevated
                            ) {
                                accountChoices.forEach { accName ->
                                    DropdownMenuItem(
                                        text = { Text(accName, color = FinTextPrimary) },
                                        onClick = {
                                            onChangeToAccount(accName)
                                            toMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                    if (tx.isDuplicate) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = "Possible duplicate",
                                tint = FinAmber,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = tx.duplicateReason ?: "Duplicate?",
                                style = MaterialTheme.typography.labelSmall,
                                color = FinAmber
                            )
                        }
                    } else if (sameTransferAccount) {
                        Text(
                            text = "Same account → saved as Expense",
                            style = MaterialTheme.typography.labelSmall,
                            color = FinAmber,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        )
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "$prefix${formatMoney(tx.amount, currencySymbol)}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = amountColor,
                    modifier = Modifier.padding(end = 4.dp)
                )
                IconButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Edit imported entry",
                        tint = FinTextSecondary,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EditImportTransactionDialog(
    tx: PendingImportTransaction,
    currencySymbol: String,
    accountChoices: List<String>,
    existingAccounts: List<Account>,
    onDismiss: () -> Unit,
    onSave: (PendingImportTransaction) -> Unit
) {
    val isoFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false } }
    var type by remember { mutableStateOf(tx.type) }
    var amountText by remember { mutableStateOf(if (tx.amount % 1.0 == 0.0) tx.amount.toLong().toString() else "%.2f".format(Locale.US, tx.amount)) }
    var note by remember { mutableStateOf(tx.note) }
    var category by remember { mutableStateOf(tx.category) }
    var dateText by remember { mutableStateOf(isoFmt.format(Date(tx.timestampEpochMs))) }
    var srcName by remember { mutableStateOf(tx.resolvedAccountName) }
    var dstName by remember { mutableStateOf(tx.resolvedToAccountName.orEmpty()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var catMenu by remember { mutableStateOf(false) }
    var srcMenu by remember { mutableStateOf(false) }
    var dstMenu by remember { mutableStateOf(false) }

    val categories = when (type) {
        TransactionType.INCOME -> INCOME_CATEGORIES
        TransactionType.TRANSFER -> listOf("Transfer", "Credit Card Bill", "Wallet Top-up", "Self Transfer")
        else -> EXPENSE_CATEGORIES
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FinSurfaceElevated,
        title = { Text("Edit imported entry", color = FinTextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(TransactionType.EXPENSE, TransactionType.INCOME, TransactionType.TRANSFER).forEach { t ->
                        val active = type == t
                        Surface(
                            onClick = {
                                type = t
                                val newList = when (t) {
                                    TransactionType.INCOME -> INCOME_CATEGORIES
                                    TransactionType.TRANSFER -> listOf("Transfer", "Credit Card Bill", "Wallet Top-up", "Self Transfer")
                                    else -> EXPENSE_CATEGORIES
                                }
                                if (category !in newList) category = newList.first()
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (active) FinSkyBlueDim else FinSurfaceMuted,
                            border = BorderStroke(1.dp, if (active) FinSkyBlue else FinBorder),
                            modifier = Modifier.heightIn(min = 40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                                Text(t.label, style = MaterialTheme.typography.labelMedium, color = if (active) FinSkyBlue else FinTextSecondary)
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount ($currencySymbol)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = FinSkyBlue, unfocusedBorderColor = FinBorder,
                        focusedTextColor = FinTextPrimary, unfocusedTextColor = FinTextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= 120) note = it },
                    label = { Text("Merchant / Note") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = FinSkyBlue, unfocusedBorderColor = FinBorder,
                        focusedTextColor = FinTextPrimary, unfocusedTextColor = FinTextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = dateText,
                    onValueChange = { if (it.length <= 10) dateText = it },
                    label = { Text("Date (YYYY-MM-DD)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = FinSkyBlue, unfocusedBorderColor = FinBorder,
                        focusedTextColor = FinTextPrimary, unfocusedTextColor = FinTextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Box {
                    OutlinedButton(
                        onClick = { catMenu = true },
                        border = BorderStroke(1.dp, FinBorder),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text("Category: $category ▾", color = FinTextPrimary)
                    }
                    DropdownMenu(expanded = catMenu, onDismissRequest = { catMenu = false }, containerColor = FinSurface) {
                        categories.forEach { cat ->
                            DropdownMenuItem(text = { Text(cat, color = FinTextPrimary) }, onClick = { category = cat; catMenu = false })
                        }
                    }
                }

                if (accountChoices.isNotEmpty()) {
                    Box {
                        OutlinedButton(
                            onClick = { srcMenu = true },
                            border = BorderStroke(1.dp, FinBorder),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text("Account: $srcName ▾", color = FinSkyBlue)
                        }
                        DropdownMenu(expanded = srcMenu, onDismissRequest = { srcMenu = false }, containerColor = FinSurface) {
                            accountChoices.forEach { acc ->
                                DropdownMenuItem(text = { Text(acc, color = FinTextPrimary) }, onClick = { srcName = acc; srcMenu = false })
                            }
                        }
                    }

                    if (type == TransactionType.TRANSFER) {
                        Box {
                            OutlinedButton(
                                onClick = { dstMenu = true },
                                border = BorderStroke(1.dp, FinBorder),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text("To Account: ${dstName.ifBlank { "Select" }} ▾", color = FinSkyBlue)
                            }
                            DropdownMenu(expanded = dstMenu, onDismissRequest = { dstMenu = false }, containerColor = FinSurface) {
                                accountChoices.forEach { acc ->
                                    DropdownMenuItem(text = { Text(acc, color = FinTextPrimary) }, onClick = { dstName = acc; dstMenu = false })
                                }
                            }
                        }
                    }
                }

                errorMsg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = FinCoralRed) }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = FinTextSecondary) }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.trim().replace(",", "").toDoubleOrNull()
                    if (amt == null || !amt.isFinite() || amt <= 0.0 || amt > 100_000_000.0) {
                        errorMsg = "Enter a valid positive amount."
                        return@Button
                    }
                    val parsedDate = runCatching { isoFmt.parse(dateText.trim())?.time }.getOrNull()
                    if (parsedDate == null) {
                        errorMsg = "Use date format YYYY-MM-DD (e.g. 2026-12-01)."
                        return@Button
                    }
                    if (type == TransactionType.TRANSFER && (dstName.isBlank() || dstName.equals(srcName, ignoreCase = true))) {
                        errorMsg = "Pick a different destination account for transfers."
                        return@Button
                    }
                    val srcMatch = existingAccounts.firstOrNull { it.name.equals(srcName, ignoreCase = true) }
                    val dstMatch = existingAccounts.firstOrNull { it.name.equals(dstName, ignoreCase = true) }
                    onSave(
                        tx.copy(
                            type = type,
                            amount = amt,
                            note = note.trim().ifBlank { category },
                            category = category,
                            timestampEpochMs = parsedDate,
                            resolvedAccountId = srcMatch?.id,
                            resolvedAccountName = srcName,
                            resolvedToAccountId = if (type == TransactionType.TRANSFER) dstMatch?.id else null,
                            resolvedToAccountName = if (type == TransactionType.TRANSFER) dstName else null
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = FinWhite, contentColor = FinOnWhite)
            ) {
                Text("Save", fontWeight = FontWeight.Bold)
            }
        }
    )
}
