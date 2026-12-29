package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.Account
import com.example.data.EXPENSE_CATEGORIES
import com.example.data.INCOME_CATEGORIES
import com.example.data.PlannedAiOperation
import com.example.data.RecordedVoiceClip
import com.example.data.RecurringFrequency
import com.example.data.SavedVoiceRecording
import com.example.data.TransactionRecord
import com.example.data.TransactionType
import com.example.data.advanceDueTimestampMs
import com.example.data.extractDayOfMonth
import com.example.data.formatDateFull
import com.example.data.formatTime12h
import com.example.data.isSafeLocalAttachmentUri
import com.example.data.normalizeRecurringDateMs
import com.example.data.suggestedCategories
import com.example.notifications.DetectedTransactionAlert
import com.example.notifications.PaymentAlertParser
import com.example.ui.components.FinCircleIconButton
import com.example.ui.components.FinRevealSection
import com.example.ui.components.SegmentedPillBar
import com.example.ui.components.categoryColor
import com.example.ui.components.categoryIcon
import com.example.ui.components.finEntrance
import com.example.ui.components.finPressScale
import com.example.ui.theme.FinAmber
import com.example.ui.theme.FinBg
import com.example.ui.theme.FinBorder
import com.example.ui.theme.FinCoralRed
import com.example.ui.theme.FinOnWhite
import com.example.ui.theme.FinSkyBlue
import com.example.ui.theme.FinSkyBlueDim
import com.example.ui.theme.FinSurfaceElevated
import com.example.ui.theme.FinSurfaceMuted
import com.example.ui.theme.FinTextPrimary
import com.example.ui.theme.FinTextSecondary
import com.example.ui.theme.FinTextTertiary
import com.example.ui.theme.FinViolet
import com.example.ui.theme.FinVioletBg
import com.example.ui.theme.FinVioletBorder
import com.example.ui.theme.FinWhite
import com.example.viewmodel.AiParseState
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTransactionScreen(
    accounts: List<Account>,
    recentTransactions: List<TransactionRecord> = emptyList(),
    currencySymbol: String,
    showBalance: Boolean,
    initialType: TransactionType = TransactionType.EXPENSE,
    initialAccountId: String? = null,
    editingTransaction: TransactionRecord? = null,
    copyFromTransaction: TransactionRecord? = null,
    prefillAlert: DetectedTransactionAlert? = null,
    openAiOnStart: Boolean = false,
    isSaving: Boolean,
    aiParseState: AiParseState,
    savedVoiceRecordings: List<SavedVoiceRecording> = emptyList(),
    onAnalyzeAi: (RecordedVoiceClip?, String) -> Unit,
    onSaveNewVoiceClip: (RecordedVoiceClip) -> Unit = {},
    onDeleteSavedVoiceRecording: (SavedVoiceRecording) -> Unit = {},
    onRetryAi: () -> Unit,
    onTogglePlanOp: (String) -> Unit,
    onUpdatePlanOp: (PlannedAiOperation) -> Unit,
    onSetAllPlanOpsSelected: (Boolean) -> Unit,
    onExecuteAiPlan: (List<PlannedAiOperation>) -> Unit,
    onUsePlanOpInForm: (PlannedAiOperation) -> Unit,
    onOpenAiChat: () -> Unit,
    onClearAiState: () -> Unit,
    onToggleShowBalance: (Boolean) -> Unit,
    onManageAccounts: () -> Unit,
    onBack: () -> Unit,
    onSave: (
        type: TransactionType,
        amount: Double,
        category: String,
        sourceAccount: Account,
        destinationAccount: Account?,
        note: String?,
        attachmentUri: String?,
        timestampEpochMs: Long,
        repeatFrequency: RecurringFrequency?
    ) -> Unit
) {
    BackHandler(onBack = onBack)

    val isEditing = editingTransaction != null
    val isEditingAdjustment = editingTransaction?.transactionType == TransactionType.ADJUSTMENT

    val typeOptions = remember {
        listOf(TransactionType.EXPENSE, TransactionType.INCOME, TransactionType.TRANSFER)
    }

    val formKey = editingTransaction?.id ?: copyFromTransaction?.id?.let { "copy_$it" } ?: prefillAlert?.id

    var selectedType by remember(formKey) {
        mutableStateOf(
            when {
                editingTransaction != null -> {
                    if (editingTransaction.transactionType in typeOptions) editingTransaction.transactionType
                    else TransactionType.ADJUSTMENT
                }
                copyFromTransaction != null -> {
                    if (copyFromTransaction.transactionType in typeOptions) copyFromTransaction.transactionType
                    else TransactionType.EXPENSE
                }
                prefillAlert != null -> prefillAlert.transactionType
                else -> if (initialType in typeOptions) initialType else TransactionType.EXPENSE
            }
        )
    }
    var timestampMs by remember(formKey) {
        mutableLongStateOf(
            editingTransaction?.timestampEpochMs
                ?: prefillAlert?.timestampEpochMs
                ?: System.currentTimeMillis()
        )
    }
    var amountText by remember(formKey) {
        mutableStateOf(
            (editingTransaction?.amount ?: copyFromTransaction?.amount ?: prefillAlert?.amount)?.let { amt ->
                if (amt % 1.0 == 0.0) amt.toLong().toString()
                else String.format(Locale.US, "%.2f", amt)
            }.orEmpty()
        )
    }
    var selectedCategory by remember(formKey) {
        mutableStateOf(
            editingTransaction?.category?.ifBlank { "Shopping" }
                ?: copyFromTransaction?.category?.ifBlank { null }
                ?: prefillAlert?.suggestedCategory?.ifBlank { null }
                ?: if (selectedType == TransactionType.INCOME) "Salary" else "Shopping"
        )
    }
    var sourceAccount by remember(accounts, formKey) {
        mutableStateOf(
            editingTransaction?.let { tx -> accounts.firstOrNull { it.id == tx.accountId } }
                ?: copyFromTransaction?.let { tx -> accounts.firstOrNull { it.id == tx.accountId } }
                ?: prefillAlert?.let { PaymentAlertParser.matchAccount(it, accounts) }
                ?: accounts.firstOrNull { it.id == initialAccountId }
                ?: accounts.firstOrNull()
        )
    }
    var destinationAccount by remember(accounts, formKey) {
        mutableStateOf(
            editingTransaction?.toAccountId?.let { dstId -> accounts.firstOrNull { it.id == dstId } }
                ?: copyFromTransaction?.toAccountId?.let { dstId -> accounts.firstOrNull { it.id == dstId } }
                ?: accounts.firstOrNull { it.id != sourceAccount?.id }
                ?: accounts.firstOrNull()
        )
    }
    var noteText by remember(formKey) {
        mutableStateOf(
            editingTransaction?.note
                ?: copyFromTransaction?.note
                ?: prefillAlert?.merchant.orEmpty()
        )
    }
    var attachmentUri by remember(formKey) {
        mutableStateOf(
            editingTransaction?.attachmentUri
                ?.takeIf { isSafeLocalAttachmentUri(it) }
                ?.let { runCatching { Uri.parse(it) }.getOrNull() }
        )
    }

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showCalculator by remember { mutableStateOf(false) }
    var showCategorySheet by remember { mutableStateOf(false) }
    var showSourceAccountSheet by remember { mutableStateOf(false) }
    var showDestAccountSheet by remember { mutableStateOf(false) }
    var showAiSheet by remember { mutableStateOf(openAiOnStart) }
    var makeRecurring by remember(formKey) { mutableStateOf(false) }
    var repeatFrequency by remember(formKey) { mutableStateOf(RecurringFrequency.MONTHLY) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val quickCategoryChips = remember(selectedType, recentTransactions) {
        suggestedCategories(selectedType, recentTransactions, limit = 6)
    }

    LaunchedEffect(aiParseState) {
        if (aiParseState is AiParseState.Success) {
            val draft = aiParseState.draft
            selectedType = draft.type
            amountText = if (draft.amount % 1.0 == 0.0) {
                draft.amount.toLong().toString()
            } else {
                String.format(Locale.US, "%.2f", draft.amount)
            }
            selectedCategory = draft.category
            noteText = draft.note
            draft.accountNameHint?.let { hint ->
                accounts.firstOrNull { it.name.contains(hint, ignoreCase = true) }?.let { sourceAccount = it }
            }
            draft.toAccountNameHint?.let { hint ->
                accounts.firstOrNull { it.name.contains(hint, ignoreCase = true) }?.let { destinationAccount = it }
            }
            draft.timestampEpochMs?.let { timestampMs = it }
            showAiSheet = false
            onClearAiState()
            validationError = null
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) attachmentUri = uri }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(FinBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .padding(bottom = 88.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FinCircleIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    onClick = onBack,
                    modifier = Modifier.testTag("add_tx_back_btn")
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = when {
                        isEditing -> "Edit transaction"
                        copyFromTransaction != null -> "Copy transaction"
                        else -> "Add transaction"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    color = FinTextPrimary
                )
            }

            if (!isEditing && copyFromTransaction != null) {
                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = FinSkyBlueDim,
                    border = BorderStroke(1.dp, FinSkyBlue.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .finEntrance(index = 0)
                        .testTag("copy_prefill_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            tint = FinSkyBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Copied from ${copyFromTransaction.note?.ifBlank { copyFromTransaction.category } ?: copyFromTransaction.category}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = FinSkyBlue
                            )
                            Text(
                                text = "Date & time set to now. Review details and tap Save.",
                                style = MaterialTheme.typography.bodySmall,
                                color = FinTextSecondary
                            )
                        }
                    }
                }
            }

            if (!isEditing && prefillAlert != null) {
                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = FinAmber.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, FinAmber.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .finEntrance(index = 0)
                        .testTag("autodetect_prefill_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = FinAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto-detected from ${prefillAlert.sourceApp}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = FinAmber
                            )
                            Text(
                                text = "Review the pre-filled details below and tap Save.",
                                style = MaterialTheme.typography.bodySmall,
                                color = FinTextSecondary
                            )
                        }
                    }
                }
            }

            if (!isEditing) {
                Spacer(modifier = Modifier.height(18.dp))

                Surface(
                    onClick = { showAiSheet = true },
                    shape = RoundedCornerShape(18.dp),
                    color = FinVioletBg,
                    border = BorderStroke(1.dp, FinVioletBorder),
                    modifier = Modifier.fillMaxWidth().testTag("say_it_banner")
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
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Say it or type it",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = FinTextPrimary
                            )
                            Text(
                                text = "Voice up to 3 min • Multiple actions at once.",
                                style = MaterialTheme.typography.bodySmall,
                                color = FinTextSecondary
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = FinTextSecondary
                        )
                    }
                }
            }

            if (!isEditingAdjustment) {
                Spacer(modifier = Modifier.height(18.dp))

                SegmentedPillBar(
                    items = typeOptions,
                    selectedItem = if (selectedType in typeOptions) selectedType else TransactionType.EXPENSE,
                    labelProvider = { it.label },
                    onItemSelected = { newType ->
                        selectedType = newType
                        selectedCategory = when (newType) {
                            TransactionType.EXPENSE -> if (selectedCategory in EXPENSE_CATEGORIES) selectedCategory else "Shopping"
                            TransactionType.INCOME -> if (selectedCategory in INCOME_CATEGORIES) selectedCategory else "Salary"
                            else -> "Transfer"
                        }
                        validationError = null
                    },
                    testTagPrefix = "tx_type"
                )
            } else {
                Spacer(modifier = Modifier.height(18.dp))
            }

            Spacer(modifier = Modifier.height(22.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showDatePicker = true }
                        .padding(vertical = 8.dp, horizontal = 4.dp)
                        .testTag("tx_date_picker_btn"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarMonth,
                        contentDescription = "Date",
                        tint = FinSkyBlue,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = formatDateFull(timestampMs),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        color = FinTextPrimary
                    )
                }
                Row(
                    modifier = Modifier
                        .weight(0.9f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showTimePicker = true }
                        .padding(vertical = 8.dp, horizontal = 4.dp)
                        .testTag("tx_time_picker_btn"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccessTime,
                        contentDescription = "Time",
                        tint = FinSkyBlue,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = formatTime12h(timestampMs),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        color = FinTextPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = currencySymbol,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = FinSkyBlue
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Amount", style = MaterialTheme.typography.bodySmall, color = FinTextSecondary)
                    Spacer(modifier = Modifier.height(2.dp))
                    Box(modifier = Modifier.fillMaxWidth()) {
                        if (amountText.isEmpty()) {
                            Text(text = "0", style = MaterialTheme.typography.headlineMedium, color = FinTextTertiary)
                        }
                        BasicTextField(
                            value = amountText,
                            onValueChange = { input ->
                                if (input.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                                    amountText = input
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
                            modifier = Modifier.fillMaxWidth().testTag("tx_amount_input")
                        )
                    }
                }
                FinCircleIconButton(
                    icon = Icons.Rounded.Calculate,
                    contentDescription = "Open calculator",
                    onClick = { showCalculator = true },
                    modifier = Modifier.testTag("tx_calculator_btn")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (selectedType == TransactionType.TRANSFER) {
                FormPickerRow(
                    icon = Icons.Rounded.Payments,
                    label = "From",
                    value = sourceAccount?.name ?: "Select account",
                    onClick = { showSourceAccountSheet = true },
                    testTag = "tx_from_account_row"
                )
                Spacer(modifier = Modifier.height(8.dp))
                FormPickerRow(
                    icon = Icons.Rounded.Payments,
                    label = "To",
                    value = destinationAccount?.name ?: "Select account",
                    onClick = { showDestAccountSheet = true },
                    testTag = "tx_to_account_row"
                )
            } else {
                FormPickerRow(
                    icon = categoryIcon(selectedCategory),
                    label = "Category (tap to search & browse all)",
                    value = selectedCategory,
                    enabled = !isEditingAdjustment,
                    onClick = { showCategorySheet = true },
                    testTag = "tx_category_row"
                )
                if (!isEditingAdjustment && quickCategoryChips.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    androidx.compose.foundation.lazy.LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(quickCategoryChips.size, key = { "chip_${quickCategoryChips[it]}" }) { idx ->
                            val cat = quickCategoryChips[idx]
                            val isSelected = cat == selectedCategory
                            val tint = categoryColor(cat)
                            Surface(
                                onClick = { selectedCategory = cat },
                                shape = RoundedCornerShape(20.dp),
                                color = if (isSelected) tint.copy(alpha = 0.2f) else FinSurfaceElevated,
                                border = BorderStroke(1.dp, if (isSelected) tint else FinBorder),
                                modifier = Modifier.testTag("tx_quick_cat_${cat.lowercase().replace(" ", "_")}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = categoryIcon(cat),
                                        contentDescription = null,
                                        tint = tint,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = cat,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) FinTextPrimary else FinTextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                FormPickerRow(
                    icon = Icons.Rounded.Payments,
                    label = "Payment mode",
                    value = sourceAccount?.name ?: "Select account",
                    onClick = { showSourceAccountSheet = true },
                    testTag = "tx_payment_mode_row"
                )
            }

            Spacer(modifier = Modifier.height(26.dp))

            Text(
                text = "Other details",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = FinTextSecondary
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Notes,
                        contentDescription = null,
                        tint = FinSkyBlue,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (noteText.isEmpty()) {
                        Text(text = "Write a note", style = MaterialTheme.typography.bodyLarge, color = FinTextTertiary)
                    }
                    BasicTextField(
                        value = noteText,
                        onValueChange = { if (it.length <= 300) noteText = it },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = FinTextPrimary),
                        cursorBrush = SolidColor(FinWhite),
                        modifier = Modifier.fillMaxWidth().testTag("tx_note_input")
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                    .padding(vertical = 8.dp)
                    .testTag("tx_add_attachment_btn"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.AttachFile,
                        contentDescription = null,
                        tint = FinSkyBlue,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = if (attachmentUri == null) "Add attachment" else "Attachment added",
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (attachmentUri == null) FinTextTertiary else FinTextPrimary,
                    modifier = Modifier.weight(1f)
                )
                if (attachmentUri != null) {
                    IconButton(onClick = { attachmentUri = null }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Remove attachment",
                            tint = FinTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            attachmentUri?.takeIf { isSafeLocalAttachmentUri(it.toString()) }?.let { uri ->
                Spacer(modifier = Modifier.height(8.dp))
                AsyncImage(
                    model = uri,
                    contentDescription = "Receipt attachment",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .padding(start = 44.dp)
                        .size(96.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.dp, FinBorder, RoundedCornerShape(14.dp))
                )
            }

            if (!isEditing && !isEditingAdjustment) {
                Spacer(modifier = Modifier.height(18.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = FinSurfaceElevated,
                    border = BorderStroke(1.dp, if (makeRecurring) FinSkyBlue.copy(alpha = 0.5f) else FinBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Repeat,
                                contentDescription = null,
                                tint = FinSkyBlue,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Repeat automatically",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = FinTextPrimary
                                )
                                Text(
                                    text = if (makeRecurring) {
                                        val nextMs = advanceDueTimestampMs(
                                            normalizeRecurringDateMs(timestampMs),
                                            repeatFrequency,
                                            extractDayOfMonth(timestampMs)
                                        )
                                        "Next auto-post: ${formatDateFull(nextMs)}"
                                    } else {
                                        "Great for subscriptions, bills & salary"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FinTextSecondary
                                )
                            }
                            Switch(
                                checked = makeRecurring,
                                onCheckedChange = { makeRecurring = it },
                                modifier = Modifier.testTag("tx_repeat_switch"),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = FinOnWhite,
                                    checkedTrackColor = FinWhite,
                                    uncheckedThumbColor = FinTextSecondary,
                                    uncheckedTrackColor = FinSurfaceMuted,
                                    uncheckedBorderColor = FinBorder
                                )
                            )
                        }
                        FinRevealSection(visible = makeRecurring) {
                            Column {
                                Spacer(modifier = Modifier.height(10.dp))
                                androidx.compose.foundation.lazy.LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(RecurringFrequency.entries.size, key = { RecurringFrequency.entries[it].name }) { idx ->
                                        val freq = RecurringFrequency.entries[idx]
                                        val selected = freq == repeatFrequency
                                        Surface(
                                            onClick = { repeatFrequency = freq },
                                            shape = RoundedCornerShape(18.dp),
                                            color = if (selected) FinWhite else FinSurfaceMuted,
                                            border = BorderStroke(1.dp, if (selected) FinWhite else FinBorder)
                                        ) {
                                            Text(
                                                text = freq.label,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (selected) FinOnWhite else FinTextPrimary,
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            FinRevealSection(visible = !validationError.isNullOrBlank()) {
                Column {
                    Spacer(modifier = Modifier.height(14.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = FinCoralRed.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, FinCoralRed.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = validationError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = FinCoralRed,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }

        val saveFabInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        FloatingActionButton(
            onClick = {
                if (isSaving) return@FloatingActionButton
                val amount = amountText.toDoubleOrNull() ?: 0.0
                val src = sourceAccount
                if (!amount.isFinite() || amount <= 0.0) {
                    validationError = "Please enter an amount greater than 0."
                    return@FloatingActionButton
                }
                if (amount > 100_000_000.0) {
                    validationError = "Amount cannot exceed 100,000,000."
                    return@FloatingActionButton
                }
                if (src == null) {
                    validationError = "Please add or select an account first."
                    return@FloatingActionButton
                }
                if (selectedType == TransactionType.TRANSFER) {
                    val dst = destinationAccount
                    if (dst == null || dst.id == src.id) {
                        validationError = "Please pick two different accounts for a transfer."
                        return@FloatingActionButton
                    }
                }
                onSave(
                    selectedType,
                    amount,
                    if (selectedType == TransactionType.TRANSFER) "Transfer" else selectedCategory,
                    src,
                    if (selectedType == TransactionType.TRANSFER) destinationAccount else null,
                    noteText.takeIf { it.isNotBlank() },
                    attachmentUri?.toString(),
                    timestampMs,
                    if (!isEditing && !isEditingAdjustment && makeRecurring) repeatFrequency else null
                )
            },
            interactionSource = saveFabInteraction,
            shape = CircleShape,
            containerColor = FinWhite,
            contentColor = FinOnWhite,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .size(60.dp)
                .finPressScale(saveFabInteraction, pressedScale = 0.90f)
                .testTag("tx_save_fab")
        ) {
            if (isSaving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    color = FinOnWhite,
                    strokeWidth = 2.5.dp
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Save,
                    contentDescription = "Save transaction",
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }

    if (showDatePicker) {
        val initialUtcMillis = remember(timestampMs) {
            val localCal = Calendar.getInstance().apply { timeInMillis = timestampMs }
            Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                clear()
                set(
                    localCal.get(Calendar.YEAR),
                    localCal.get(Calendar.MONTH),
                    localCal.get(Calendar.DAY_OF_MONTH)
                )
            }.timeInMillis
        }
        val state = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { pickedUtc ->
                            val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                                timeInMillis = pickedUtc
                            }
                            val oldCal = Calendar.getInstance().apply { timeInMillis = timestampMs }
                            val newCal = Calendar.getInstance().apply {
                                set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
                                set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
                                set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
                                set(Calendar.HOUR_OF_DAY, oldCal.get(Calendar.HOUR_OF_DAY))
                                set(Calendar.MINUTE, oldCal.get(Calendar.MINUTE))
                                set(Calendar.SECOND, oldCal.get(Calendar.SECOND))
                                set(Calendar.MILLISECOND, 0)
                            }
                            timestampMs = newCal.timeInMillis
                        }
                        showDatePicker = false
                    }
                ) { Text("OK", color = FinWhite) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel", color = FinTextSecondary) }
            }
        ) { DatePicker(state = state) }
    }

    if (showTimePicker) {
        val cal = Calendar.getInstance().apply { timeInMillis = timestampMs }
        val state = rememberTimePickerState(
            initialHour = cal.get(Calendar.HOUR_OF_DAY),
            initialMinute = cal.get(Calendar.MINUTE),
            is24Hour = false
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            containerColor = FinSurfaceElevated,
            title = { Text("Select time", color = FinTextPrimary) },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val updated = Calendar.getInstance().apply {
                            timeInMillis = timestampMs
                            set(Calendar.HOUR_OF_DAY, state.hour)
                            set(Calendar.MINUTE, state.minute)
                        }
                        timestampMs = updated.timeInMillis
                        showTimePicker = false
                    }
                ) { Text("OK", color = FinWhite) }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text("Cancel", color = FinTextSecondary) }
            }
        )
    }

    if (showCategorySheet) {
        CategoryPickerSheet(
            categories = if (selectedType == TransactionType.INCOME) INCOME_CATEGORIES else EXPENSE_CATEGORIES,
            selectedCategory = selectedCategory,
            transactionType = selectedType,
            recentCategories = quickCategoryChips,
            onDismiss = { showCategorySheet = false },
            onSelect = {
                selectedCategory = it
                showCategorySheet = false
            }
        )
    }

    if (showSourceAccountSheet) {
        SelectPaymentModeSheet(
            title = if (selectedType == TransactionType.TRANSFER) "From Account" else "Select Payment Mode",
            accounts = accounts,
            selectedAccountId = sourceAccount?.id,
            currencySymbol = currencySymbol,
            showBalance = showBalance,
            onToggleShowBalance = onToggleShowBalance,
            onEditAccounts = {
                showSourceAccountSheet = false
                onManageAccounts()
            },
            onDismiss = { showSourceAccountSheet = false },
            onSelect = {
                sourceAccount = it
                showSourceAccountSheet = false
            }
        )
    }

    if (showDestAccountSheet) {
        SelectPaymentModeSheet(
            title = "To Account",
            accounts = accounts,
            selectedAccountId = destinationAccount?.id,
            currencySymbol = currencySymbol,
            showBalance = showBalance,
            onToggleShowBalance = onToggleShowBalance,
            onEditAccounts = {
                showDestAccountSheet = false
                onManageAccounts()
            },
            onDismiss = { showDestAccountSheet = false },
            onSelect = {
                destinationAccount = it
                showDestAccountSheet = false
            }
        )
    }

    if (showCalculator) {
        CalculatorSheet(
            initialValue = amountText,
            currencySymbol = currencySymbol,
            onDismiss = { showCalculator = false },
            onApply = { result ->
                amountText = if (result % 1.0 == 0.0) result.toLong().toString()
                else String.format(Locale.US, "%.2f", result)
                showCalculator = false
            }
        )
    }

    if (showAiSheet) {
        AiQuickLogSheet(
            aiParseState = aiParseState,
            accounts = accounts,
            currencySymbol = currencySymbol,
            allowFormFill = true,
            savedRecordings = savedVoiceRecordings,
            onAnalyze = onAnalyzeAi,
            onRetry = onRetryAi,
            onSaveNewVoiceClip = onSaveNewVoiceClip,
            onDeleteSavedRecording = onDeleteSavedVoiceRecording,
            onToggleOperation = onTogglePlanOp,
            onUpdateOperation = onUpdatePlanOp,
            onSetAllSelected = onSetAllPlanOpsSelected,
            onExecutePlan = { ops ->
                onExecuteAiPlan(ops)
            },
            onUseInForm = onUsePlanOpInForm,
            onOpenAiChat = {
                showAiSheet = false
                onClearAiState()
                onOpenAiChat()
            },
            onResetState = onClearAiState,
            onDismiss = {
                showAiSheet = false
                onClearAiState()
            }
        )
    }
}

@Composable
private fun FormPickerRow(
    icon: ImageVector,
    label: String,
    value: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(32.dp), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = FinSkyBlue,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodySmall, color = FinTextSecondary)
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                color = if (enabled) FinTextPrimary else FinTextSecondary
            )
        }
        if (enabled) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = FinTextSecondary
            )
        }
    }
}
