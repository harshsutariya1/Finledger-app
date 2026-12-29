package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Account
import com.example.data.AccountType
import com.example.data.PendingImportTransaction
import com.example.data.SuggestedNewAccount
import com.example.data.TransactionType
import com.example.data.formatMoney
import com.example.ui.components.FinCircleIconButton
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
import com.example.ui.theme.FinSurfaceMuted
import com.example.ui.theme.FinTextPrimary
import com.example.ui.theme.FinTextSecondary
import com.example.ui.theme.FinTextTertiary
import com.example.ui.theme.FinWhite
import com.example.viewmodel.PaytmImportUiState

private enum class ImportFilter(val label: String) {
    ALL("All"),
    SELECTED("Selected"),
    DUPLICATES("Duplicates"),
    EXPENSES("Expenses"),
    INCOME("Income"),
    TRANSFERS("Transfers")
}

@Composable
fun PaytmImportScreen(
    importState: PaytmImportUiState,
    existingAccounts: List<Account>,
    currencySymbol: String,
    onPickSources: (List<Uri>) -> Unit,
    onConfirmImport: (
        newAccounts: List<Pair<String, AccountType>>,
        selectedTransactions: List<PendingImportTransaction>
    ) -> Unit,
    onReturnToReview: () -> Unit,
    onReset: () -> Unit,
    onBack: () -> Unit
) {
    val isImporting = importState is PaytmImportUiState.Importing
    BackHandler {
        if (!isImporting) {
            onReset()
            onBack()
        }
    }

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) onPickSources(uris)
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10)
    ) { uris ->
        if (uris.isNotEmpty()) onPickSources(uris)
    }

    val editableSuggested = remember { mutableStateListOf<SuggestedNewAccount>() }
    val editableTxs = remember { mutableStateListOf<PendingImportTransaction>() }
    var editingTx by remember { mutableStateOf<PendingImportTransaction?>(null) }
    var activeFilter by remember { mutableStateOf(ImportFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }

    LaunchedEffect(importState) {
        if (importState is PaytmImportUiState.Review) {
            editableSuggested.clear()
            editableSuggested.addAll(importState.preview.suggestedAccounts)
            editableTxs.clear()
            editableTxs.addAll(importState.preview.transactions)
            activeFilter = ImportFilter.ALL
            searchQuery = ""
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
                    if (!isImporting) {
                        onReset()
                        onBack()
                    }
                },
                modifier = Modifier.testTag("paytm_import_back")
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Import Transactions",
                    style = MaterialTheme.typography.titleLarge,
                    color = FinTextPrimary
                )
                Text(
                    text = "PDF statements, screenshots & receipts",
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
                        text = "Import from PDF or Images",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = FinTextPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Upload any bank statement, credit card bill, Paytm / PhonePe / GPay history, SMS screenshot, or receipt. AI accurately detects every transaction, date & time, category, account, transfer, and already-added duplicates.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = FinTextSecondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(28.dp))
                    Button(
                        onClick = { pdfPickerLauncher.launch(arrayOf("application/pdf", "image/*")) },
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
                        Text("Choose PDF / Files", fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = {
                            imagePickerLauncher.launch(
                                androidx.activity.result.PickVisualMediaRequest(
                                    ActivityResultContracts.PickVisualMedia.ImageOnly
                                )
                            )
                        },
                        shape = RoundedCornerShape(26.dp),
                        border = BorderStroke(1.dp, FinBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = FinTextPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("import_pick_images_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Image,
                            contentDescription = null,
                            tint = FinSkyBlue,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Choose Images / Screenshots", fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Tip: Select up to 10 screenshots at once. For long bank PDFs, import 1 month at a time for 100% accuracy.",
                        style = MaterialTheme.typography.labelSmall,
                        color = FinTextTertiary,
                        textAlign = TextAlign.Center
                    )
                }
            }

            is PaytmImportUiState.Analyzing -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 28.dp),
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
                        text = importState.statusText,
                        style = MaterialTheme.typography.titleMedium,
                        color = FinTextPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Matching bank accounts, cards, wallets & duplicates",
                        style = MaterialTheme.typography.bodySmall,
                        color = FinTextSecondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    OutlinedButton(
                        onClick = onReset,
                        border = BorderStroke(1.dp, FinBorder),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Cancel", color = FinTextSecondary)
                    }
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
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Please keep this screen open for a moment",
                        style = MaterialTheme.typography.bodySmall,
                        color = FinTextSecondary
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
                        color = FinTextSecondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    if (importState.canReturnToReview) {
                        Button(
                            onClick = onReturnToReview,
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = FinWhite, contentColor = FinOnWhite),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text("Back to review & retry", fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    OutlinedButton(
                        onClick = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                        border = BorderStroke(1.dp, FinBorder),
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text("Try another PDF", color = FinTextPrimary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            is PaytmImportUiState.Review -> {
                val selectedCount = editableTxs.count { it.selected }
                val totalDebit = editableTxs.filter { it.selected && it.type == TransactionType.EXPENSE }.sumOf { it.amount }
                val totalCredit = editableTxs.filter { it.selected && it.type == TransactionType.INCOME }.sumOf { it.amount }
                val transferCount = editableTxs.count { it.selected && it.type == TransactionType.TRANSFER }
                val dupCount = editableTxs.count { it.isDuplicate }
                val createAccCount = editableSuggested.count { it.shouldCreate && it.name.isNotBlank() }

                val availableAccountChoices = remember(existingAccounts, editableSuggested.toList()) {
                    val existing = existingAccounts.map { it.name }
                    val newOnes = editableSuggested.filter { it.shouldCreate && it.name.isNotBlank() }.map { it.name.trim() }
                    (existing + newOnes).distinct()
                }

                val filteredTxs = remember(editableTxs.toList(), activeFilter, searchQuery) {
                    val q = searchQuery.trim().lowercase()
                    editableTxs.filter { tx ->
                        val filterMatch = when (activeFilter) {
                            ImportFilter.ALL -> true
                            ImportFilter.SELECTED -> tx.selected
                            ImportFilter.DUPLICATES -> tx.isDuplicate
                            ImportFilter.EXPENSES -> tx.type == TransactionType.EXPENSE
                            ImportFilter.INCOME -> tx.type == TransactionType.INCOME
                            ImportFilter.TRANSFERS -> tx.type == TransactionType.TRANSFER
                        }
                        val queryMatch = q.isEmpty() ||
                            tx.note.lowercase().contains(q) ||
                            tx.category.lowercase().contains(q) ||
                            tx.resolvedAccountName.lowercase().contains(q) ||
                            tx.resolvedToAccountName.orEmpty().lowercase().contains(q)
                        filterMatch && queryMatch
                    }
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Warning banner (truncation / unreadable dates / self-duplicates)
                    importState.preview.warningMessage?.let { warning ->
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = FinAmber.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, FinAmber.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.WarningAmber,
                                        contentDescription = null,
                                        tint = FinAmber,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = warning,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = FinAmber
                                    )
                                }
                            }
                        }
                    }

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
                                    text = "${editableTxs.size} entries detected" +
                                        if (dupCount > 0) " • $dupCount duplicate${if (dupCount == 1) "" else "s"} unchecked" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FinTextSecondary
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(shape = RoundedCornerShape(14.dp), color = FinCoralRedDim, modifier = Modifier.weight(1f)) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            Text("DEBITS", style = MaterialTheme.typography.labelSmall, color = FinCoralRed)
                                            Text(formatMoney(totalDebit, currencySymbol), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = FinTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                    Surface(shape = RoundedCornerShape(14.dp), color = FinMintGreenDim, modifier = Modifier.weight(1f)) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            Text("CREDITS", style = MaterialTheme.typography.labelSmall, color = FinMintGreen)
                                            Text(formatMoney(totalCredit, currencySymbol), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = FinTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                    Surface(shape = RoundedCornerShape(14.dp), color = FinSkyBlueDim, modifier = Modifier.weight(0.7f)) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            Text("TRFS", style = MaterialTheme.typography.labelSmall, color = FinSkyBlue)
                                            Text("$transferCount", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = FinTextPrimary)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Suggested accounts not yet created
                    if (editableSuggested.isNotEmpty()) {
                        item {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                                Icon(Icons.Rounded.AccountBalance, contentDescription = null, tint = FinAmber, modifier = Modifier.size(18.dp))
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
                                existingAccounts = existingAccounts,
                                onToggleCreate = { checked ->
                                    editableSuggested[idx] = sug.copy(shouldCreate = checked, mapToExistingAccountId = if (checked) null else sug.mapToExistingAccountId)
                                },
                                onNameChange = { newName ->
                                    val oldName = sug.name
                                    editableSuggested[idx] = sug.copy(name = newName)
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
                                onTypeChange = { newType -> editableSuggested[idx] = sug.copy(type = newType) },
                                onMapToExisting = { targetAcc ->
                                    if (targetAcc == null) {
                                        editableSuggested[idx] = sug.copy(shouldCreate = true, mapToExistingAccountId = null)
                                        for (i in editableTxs.indices) {
                                            val tx = editableTxs[i]
                                            if (tx.detectedAccountLabel == sug.originalLabel) {
                                                editableTxs[i] = tx.copy(resolvedAccountId = null, resolvedAccountName = sug.name)
                                            }
                                            if (tx.detectedToAccountLabel == sug.originalLabel) {
                                                editableTxs[i] = tx.copy(resolvedToAccountId = null, resolvedToAccountName = sug.name)
                                            }
                                        }
                                    } else {
                                        editableSuggested[idx] = sug.copy(shouldCreate = false, mapToExistingAccountId = targetAcc.id)
                                        for (i in editableTxs.indices) {
                                            val tx = editableTxs[i]
                                            if (tx.detectedAccountLabel == sug.originalLabel) {
                                                editableTxs[i] = tx.copy(resolvedAccountId = targetAcc.id, resolvedAccountName = targetAcc.name)
                                            }
                                            if (tx.detectedToAccountLabel == sug.originalLabel) {
                                                editableTxs[i] = tx.copy(resolvedToAccountId = targetAcc.id, resolvedToAccountName = targetAcc.name)
                                            }
                                        }
                                    }
                                }
                            )
                        }
                    }

                    // Search + Filter Chips
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Transactions ($selectedCount/${editableTxs.size})",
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
                                    Text(if (selectedCount < editableTxs.size) "Select all" else "Deselect all", color = FinSkyBlue)
                                }
                            }

                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Search merchant, category or account...", color = FinTextTertiary) },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = FinTextSecondary, modifier = Modifier.size(18.dp)) },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { searchQuery = "" }) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = FinTextSecondary, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = FinSkyBlue,
                                    unfocusedBorderColor = FinBorder,
                                    focusedTextColor = FinTextPrimary,
                                    unfocusedTextColor = FinTextPrimary,
                                    focusedContainerColor = FinSurface,
                                    unfocusedContainerColor = FinSurface
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ImportFilter.entries.forEach { f ->
                                    val active = activeFilter == f
                                    Surface(
                                        onClick = { activeFilter = f },
                                        shape = RoundedCornerShape(16.dp),
                                        color = if (active) FinSkyBlueDim else FinSurfaceMuted,
                                        border = BorderStroke(1.dp, if (active) FinSkyBlue else FinBorder),
                                        modifier = Modifier.heightIn(min = 40.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                                            Text(
                                                text = f.label,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (active) FinSkyBlue else FinTextSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (filteredTxs.isEmpty()) {
                        item {
                            Text(
                                text = "No transactions match this filter.",
                                style = MaterialTheme.typography.bodySmall,
                                color = FinTextSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp)
                            )
                        }
                    } else {
                        items(filteredTxs, key = { it.id }) { tx ->
                            ImportTransactionRowCard(
                                tx = tx,
                                currencySymbol = currencySymbol,
                                accountChoices = availableAccountChoices,
                                onToggle = { checked ->
                                    val i = editableTxs.indexOfFirst { it.id == tx.id }
                                    if (i >= 0) editableTxs[i] = tx.copy(selected = checked)
                                },
                                onEdit = { editingTx = tx },
                                onChangeAccount = { chosenName ->
                                    val i = editableTxs.indexOfFirst { it.id == tx.id }
                                    if (i >= 0) {
                                        val matched = existingAccounts.firstOrNull { it.name == chosenName }
                                        editableTxs[i] = tx.copy(resolvedAccountId = matched?.id, resolvedAccountName = chosenName)
                                    }
                                },
                                onChangeToAccount = { chosenName ->
                                    val i = editableTxs.indexOfFirst { it.id == tx.id }
                                    if (i >= 0) {
                                        val matched = existingAccounts.firstOrNull { it.name == chosenName }
                                        editableTxs[i] = tx.copy(resolvedToAccountId = matched?.id, resolvedToAccountName = chosenName)
                                    }
                                }
                            )
                        }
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
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = FinAmber, modifier = Modifier.size(16.dp))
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
                            colors = ButtonDefaults.buttonColors(containerColor = FinWhite, contentColor = FinOnWhite),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("paytm_confirm_import_btn")
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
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

                editingTx?.let { current ->
                    EditImportTransactionDialog(
                        tx = current,
                        currencySymbol = currencySymbol,
                        accountChoices = availableAccountChoices,
                        existingAccounts = existingAccounts,
                        onDismiss = { editingTx = null },
                        onSave = { updated ->
                            val i = editableTxs.indexOfFirst { it.id == updated.id }
                            if (i >= 0) editableTxs[i] = updated
                            editingTx = null
                        }
                    )
                }
            }
        }
    }
}
