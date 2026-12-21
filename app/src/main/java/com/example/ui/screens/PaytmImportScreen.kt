package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import com.example.data.AccountType
import com.example.data.PendingImportTransaction
import com.example.data.SuggestedNewAccount
import com.example.data.TransactionType
import com.example.data.formatDateFull
import com.example.data.formatMoney
import com.example.ui.components.FinCircleIconButton
import com.example.ui.components.accountTypeColor
import com.example.ui.components.accountTypeIcon
import com.example.ui.components.categoryColor
import com.example.ui.components.categoryIcon
import com.example.ui.theme.FinAmber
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
import com.example.viewmodel.PaytmImportUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PaytmImportScreen(
    importState: PaytmImportUiState,
    existingAccounts: List<Account>,
    currencySymbol: String,
    onPickPdf: (Uri) -> Unit,
    onConfirmImport: (
        newAccounts: List<Pair<String, AccountType>>,
        selectedTransactions: List<PendingImportTransaction>
    ) -> Unit,
    onReset: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onPickPdf(uri)
    }

    val editableSuggested = remember { mutableStateListOf<SuggestedNewAccount>() }
    val editableTxs = remember { mutableStateListOf<PendingImportTransaction>() }

    LaunchedEffect(importState) {
        if (importState is PaytmImportUiState.Review) {
            editableSuggested.clear()
            editableSuggested.addAll(importState.preview.suggestedAccounts)
            editableTxs.clear()
            editableTxs.addAll(importState.preview.transactions)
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
                onClick = {
                    onReset()
                    onBack()
                },
                modifier = Modifier.testTag("paytm_import_back")
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Import Paytm PDF",
                    style = MaterialTheme.typography.titleLarge,
                    color = FinTextPrimary
                )
                Text(
                    text = "Extract all linked bank accounts & transactions",
                    style = MaterialTheme.typography.bodySmall,
                    color = FinTextSecondary
                )
            }
        }

        when (importState) {
            PaytmImportUiState.Idle -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(FinSkyBlueDim),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.UploadFile,
                            contentDescription = null,
                            tint = FinSkyBlue,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(20.dp))
                    Text(
                        text = "Upload Paytm Statement PDF",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = FinTextPrimary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Select your downloaded Paytm Passbook / Statement PDF. We'll read transactions from every linked bank account, wallet & UPI ID, suggest missing accounts to create, and let you review everything before adding.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = FinTextSecondary
                    )
                    Spacer(modifier = Modifier.height(28.dp))
                    Button(
                        onClick = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                        shape = RoundedCornerShape(26.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FinWhite,
                            contentColor = FinOnWhite
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("paytm_pick_pdf_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Description,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Choose Paytm PDF", fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Tip: In Paytm app → Balance & History → Download Statement (PDF).",
                        style = MaterialTheme.typography.labelSmall,
                        color = FinTextTertiary
                    )
                }
            }

            PaytmImportUiState.Analyzing -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(
                        color = FinSkyBlue,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Text(
                        text = "Reading your Paytm statement...",
                        style = MaterialTheme.typography.titleMedium,
                        color = FinTextPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Extracting transactions & matching bank accounts",
                        style = MaterialTheme.typography.bodySmall,
                        color = FinTextSecondary
                    )
                }
            }

            PaytmImportUiState.Importing -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(
                        color = FinMintGreen,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Text(
                        text = "Adding accounts & transactions...",
                        style = MaterialTheme.typography.titleMedium,
                        color = FinTextPrimary
                    )
                }
            }

            is PaytmImportUiState.Error -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = FinCoralRed,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Could not import statement",
                        style = MaterialTheme.typography.titleLarge,
                        color = FinTextPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = importState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = FinTextSecondary
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(
                        onClick = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FinWhite,
                            contentColor = FinOnWhite
                        ),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Try another PDF", fontWeight = FontWeight.Bold)
                    }
                }
            }

            is PaytmImportUiState.Review -> {
                val selectedCount = editableTxs.count { it.selected }
                val totalDebit = editableTxs.filter { it.selected && it.type == TransactionType.EXPENSE }.sumOf { it.amount }
                val totalCredit = editableTxs.filter { it.selected && it.type == TransactionType.INCOME }.sumOf { it.amount }
                val dupCount = editableTxs.count { it.isDuplicate }
                val createAccCount = editableSuggested.count { it.shouldCreate && it.name.isNotBlank() }

                val availableAccountChoices = remember(existingAccounts, editableSuggested.toList()) {
                    val existing = existingAccounts.map { it.name }
                    val newOnes = editableSuggested.filter { it.shouldCreate && it.name.isNotBlank() }.map { it.name.trim() }
                    (existing + newOnes).distinct()
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Summary Hero
                    item {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = FinSurface,
                            border = BorderStroke(1.dp, FinBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = importState.preview.statementTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = FinTextPrimary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "${editableTxs.size} transactions detected" +
                                        if (dupCount > 0) " • $dupCount possible duplicate${if (dupCount == 1) "" else "s"} unchecked" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FinTextSecondary
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = FinCoralRedDim,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text("DEBITS", style = MaterialTheme.typography.labelSmall, color = FinCoralRed)
                                            Text(
                                                formatMoney(totalDebit, currencySymbol),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = FinTextPrimary
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = FinMintGreenDim,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text("CREDITS", style = MaterialTheme.typography.labelSmall, color = FinMintGreen)
                                            Text(
                                                formatMoney(totalCredit, currencySymbol),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = FinTextPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Suggested accounts not yet created
                    if (editableSuggested.isNotEmpty()) {
                        item {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(top = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AccountBalance,
                                    contentDescription = null,
                                    tint = FinAmber,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Suggested Accounts Not Created Yet (${editableSuggested.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = FinAmber
                                )
                            }
                        }

                        items(editableSuggested.size, key = { editableSuggested[it].id }) { idx ->
                            val sug = editableSuggested[idx]
                            SuggestedAccountCard(
                                suggestion = sug,
                                onToggleCreate = { checked ->
                                    editableSuggested[idx] = sug.copy(shouldCreate = checked)
                                },
                                onNameChange = { newName ->
                                    val oldName = sug.name
                                    editableSuggested[idx] = sug.copy(name = newName)
                                    // Keep mapped transactions in sync
                                    for (i in editableTxs.indices) {
                                        val tx = editableTxs[i]
                                        if (tx.detectedAccountLabel == sug.originalLabel || tx.resolvedAccountName == oldName) {
                                            editableTxs[i] = tx.copy(resolvedAccountName = newName)
                                        }
                                        if (tx.detectedToAccountLabel == sug.originalLabel || tx.resolvedToAccountName == oldName) {
                                            editableTxs[i] = tx.copy(resolvedToAccountName = newName)
                                        }
                                    }
                                },
                                onTypeChange = { newType ->
                                    editableSuggested[idx] = sug.copy(type = newType)
                                }
                            )
                        }
                    }

                    // Transactions Header + Select All toggle
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Transactions to Import ($selectedCount/${editableTxs.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = FinTextPrimary
                            )
                            TextButton(
                                onClick = {
                                    val selectAll = selectedCount < editableTxs.size
                                    for (i in editableTxs.indices) {
                                        editableTxs[i] = editableTxs[i].copy(selected = selectAll)
                                    }
                                }
                            ) {
                                Text(
                                    text = if (selectedCount < editableTxs.size) "Select all" else "Deselect all",
                                    color = FinSkyBlue
                                )
                            }
                        }
                    }

                    items(editableTxs.size, key = { editableTxs[it].id }) { idx ->
                        val tx = editableTxs[idx]
                        ImportTransactionRowCard(
                            tx = tx,
                            currencySymbol = currencySymbol,
                            accountChoices = availableAccountChoices,
                            onToggle = { checked ->
                                editableTxs[idx] = tx.copy(selected = checked)
                            },
                            onChangeAccount = { chosenName ->
                                val matched = existingAccounts.firstOrNull { it.name == chosenName }
                                editableTxs[idx] = tx.copy(
                                    resolvedAccountId = matched?.id,
                                    resolvedAccountName = chosenName
                                )
                            },
                            onChangeToAccount = { chosenName ->
                                val matched = existingAccounts.firstOrNull { it.name == chosenName }
                                editableTxs[idx] = tx.copy(
                                    resolvedToAccountId = matched?.id,
                                    resolvedToAccountName = chosenName
                                )
                            }
                        )
                    }

                    item { Spacer(modifier = Modifier.height(12.dp)) }
                }

                val knownNames = remember(availableAccountChoices) {
                    availableAccountChoices.map { it.trim().lowercase() }.toSet()
                }
                val unmappedCount = editableTxs.count { tx ->
                    tx.selected && (
                        tx.resolvedAccountName.trim().lowercase() !in knownNames ||
                            (tx.type == TransactionType.TRANSFER &&
                                (tx.resolvedToAccountName.isNullOrBlank() ||
                                    tx.resolvedToAccountName.trim().lowercase() !in knownNames))
                        )
                }

                // Sticky Confirm Footer
                Surface(
                    color = FinSurface,
                    border = BorderStroke(0.5.dp, FinBorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        if (unmappedCount > 0) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(bottom = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = FinAmber,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "$unmappedCount selected ${if (unmappedCount == 1) "entry maps" else "entries map"} to an uncreated account — it will use your default account.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FinAmber
                                )
                            }
                        }
                        Button(
                            onClick = {
                                val toCreate = editableSuggested
                                    .filter { it.shouldCreate && it.name.isNotBlank() }
                                    .map { it.name.trim() to it.type }
                                val toImport = editableTxs.filter { it.selected }
                                onConfirmImport(toCreate, toImport)
                            },
                            enabled = selectedCount > 0,
                            shape = RoundedCornerShape(26.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FinWhite,
                                contentColor = FinOnWhite
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("paytm_confirm_import_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = buildString {
                                    append("Import $selectedCount ")
                                    append(if (selectedCount == 1) "entry" else "entries")
                                    if (createAccCount > 0) append(" & create $createAccCount ${if (createAccCount == 1) "account" else "accounts"}")
                                },
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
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
private fun SuggestedAccountCard(
    suggestion: SuggestedNewAccount,
    onToggleCreate: (Boolean) -> Unit,
    onNameChange: (String) -> Unit,
    onTypeChange: (AccountType) -> Unit
) {
    val typeChoices = listOf(AccountType.BANK_ACCOUNT, AccountType.WALLET, AccountType.CREDIT_CARD)
    val tint = accountTypeColor(suggestion.type)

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
                        text = if (suggestion.shouldCreate) "Create new account" else "Skipped (map below)",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (suggestion.shouldCreate) FinTextPrimary else FinTextTertiary
                    )
                    Text(
                        text = "${suggestion.transactionCount} transactions reference \"${suggestion.originalLabel}\"",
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
                            border = BorderStroke(1.dp, if (active) FinSkyBlue else FinBorder)
                        ) {
                            Text(
                                text = t.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) FinSkyBlue else FinTextSecondary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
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
private fun ImportTransactionRowCard(
    tx: PendingImportTransaction,
    currencySymbol: String,
    accountChoices: List<String>,
    onToggle: (Boolean) -> Unit,
    onChangeAccount: (String) -> Unit,
    onChangeToAccount: (String) -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var toMenuExpanded by remember { mutableStateOf(false) }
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
            if (tx.selected) FinBorder else FinBorderSubtle
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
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
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(categoryColor(tx.category).copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = categoryIcon(tx.category),
                    contentDescription = null,
                    tint = categoryColor(tx.category),
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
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
                                .clickable(enabled = accountChoices.isNotEmpty()) {
                                    menuExpanded = true
                                }
                        ) {
                            Text(
                                text = if (accountChoices.isNotEmpty()) "${tx.resolvedAccountName} ▾" else tx.resolvedAccountName,
                                style = MaterialTheme.typography.labelSmall,
                                color = FinSkyBlue,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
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
                                border = BorderStroke(0.5.dp, FinBorder),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(enabled = accountChoices.isNotEmpty()) {
                                        toMenuExpanded = true
                                    }
                            ) {
                                val toLabel = tx.resolvedToAccountName?.ifBlank { "Select" } ?: "Select"
                                Text(
                                    text = if (accountChoices.isNotEmpty()) "$toLabel ▾" else toLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FinSkyBlue,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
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
                                text = "Duplicate?",
                                style = MaterialTheme.typography.labelSmall,
                                color = FinAmber
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "$prefix${formatMoney(tx.amount, currencySymbol)}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = amountColor,
                modifier = Modifier.padding(end = 6.dp)
            )
        }
    }
}
