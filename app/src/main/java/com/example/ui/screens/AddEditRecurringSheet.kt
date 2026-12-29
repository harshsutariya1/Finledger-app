package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.Account
import com.example.data.EXPENSE_CATEGORIES
import com.example.data.INCOME_CATEGORIES
import com.example.data.RECURRING_TEMPLATES
import com.example.data.RecurringFrequency
import com.example.data.RecurringTemplate
import com.example.data.RecurringTransaction
import com.example.data.TransactionRecord
import com.example.data.TransactionType
import com.example.data.endOfTodayMs
import com.example.data.formatDateFull
import com.example.data.normalizeRecurringDateMs
import com.example.data.suggestedCategories
import com.example.ui.components.FinCircleIconButton
import com.example.ui.components.SegmentedPillBar
import com.example.ui.components.categoryColor
import com.example.ui.components.categoryIcon
import com.example.ui.theme.FinBg
import com.example.ui.theme.FinBorder
import com.example.ui.theme.FinCoralRed
import com.example.ui.theme.FinOnWhite
import com.example.ui.theme.FinSkyBlue
import com.example.ui.theme.FinSurface
import com.example.ui.theme.FinSurfaceElevated
import com.example.ui.theme.FinSurfaceMuted
import com.example.ui.theme.FinTextPrimary
import com.example.ui.theme.FinTextSecondary
import com.example.ui.theme.FinTextTertiary
import com.example.ui.theme.FinWhite
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditRecurringSheet(
    accounts: List<Account>,
    transactions: List<TransactionRecord>,
    currencySymbol: String,
    showBalance: Boolean,
    isSaving: Boolean,
    editingRule: RecurringTransaction? = null,
    initialTemplate: RecurringTemplate? = null,
    onToggleShowBalance: (Boolean) -> Unit,
    onManageAccounts: () -> Unit,
    onDismiss: () -> Unit,
    onDelete: ((RecurringTransaction) -> Unit)? = null,
    onSave: (
        title: String,
        type: TransactionType,
        amount: Double,
        category: String,
        sourceAccount: Account,
        destinationAccount: Account?,
        frequency: RecurringFrequency,
        dateMs: Long,
        active: Boolean,
        autoPost: Boolean,
        note: String?,
        postFirstNow: Boolean
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEditing = editingRule != null
    val typeOptions = remember {
        listOf(TransactionType.EXPENSE, TransactionType.INCOME, TransactionType.TRANSFER)
    }

    var selectedType by remember(editingRule?.id, initialTemplate?.title) {
        mutableStateOf(
            editingRule?.transactionType?.takeIf { it in typeOptions }
                ?: initialTemplate?.type
                ?: TransactionType.EXPENSE
        )
    }
    var title by remember(editingRule?.id, initialTemplate?.title) {
        mutableStateOf(editingRule?.title ?: initialTemplate?.title.orEmpty())
    }
    var amountText by remember(editingRule?.id, initialTemplate?.title) {
        mutableStateOf(
            editingRule?.amount?.let { amt ->
                if (amt % 1.0 == 0.0) amt.toLong().toString()
                else String.format(Locale.US, "%.2f", amt)
            } ?: initialTemplate?.suggestedAmount?.let { amt ->
                if (amt % 1.0 == 0.0) amt.toLong().toString()
                else String.format(Locale.US, "%.2f", amt)
            }.orEmpty()
        )
    }
    var category by remember(editingRule?.id, initialTemplate?.title) {
        mutableStateOf(
            editingRule?.category
                ?: initialTemplate?.category
                ?: if (selectedType == TransactionType.INCOME) "Salary" else "Subscriptions"
        )
    }
    var sourceAccount by remember(accounts, editingRule?.id) {
        mutableStateOf(
            editingRule?.let { r -> accounts.firstOrNull { it.id == r.accountId } }
                ?: accounts.firstOrNull()
        )
    }
    var destAccount by remember(accounts, editingRule?.id) {
        mutableStateOf(
            editingRule?.toAccountId?.let { id -> accounts.firstOrNull { it.id == id } }
                ?: accounts.firstOrNull { it.id != sourceAccount?.id }
                ?: accounts.firstOrNull()
        )
    }
    var frequency by remember(editingRule?.id, initialTemplate?.title) {
        mutableStateOf(
            editingRule?.recurringFrequency
                ?: initialTemplate?.frequency
                ?: RecurringFrequency.MONTHLY
        )
    }
    var dateMs by remember(editingRule?.id) {
        mutableLongStateOf(
            editingRule?.nextDueTimestampMs?.takeIf { it > 0L }
                ?: normalizeRecurringDateMs(System.currentTimeMillis())
        )
    }
    var active by remember(editingRule?.id) { mutableStateOf(editingRule?.active ?: true) }
    var autoPost by remember(editingRule?.id) { mutableStateOf(editingRule?.autoPost ?: true) }
    var postFirstNow by remember(editingRule?.id) { mutableStateOf(false) }
    var note by remember(editingRule?.id) { mutableStateOf(editingRule?.note.orEmpty()) }
    var validationError by remember { mutableStateOf<String?>(null) }

    var showCategorySheet by remember { mutableStateOf(false) }
    var showSourceSheet by remember { mutableStateOf(false) }
    var showDestSheet by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val isDateTodayOrPast = remember(dateMs) { dateMs <= endOfTodayMs() }
    val recentCategories = remember(selectedType, transactions) {
        suggestedCategories(selectedType, transactions, limit = 6)
    }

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
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isEditing) "Edit recurring" else "New recurring",
                    style = MaterialTheme.typography.headlineMedium,
                    color = FinTextPrimary
                )
                FinCircleIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Close",
                    onClick = onDismiss
                )
            }

            if (!isEditing) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "QUICK TEMPLATES",
                    style = MaterialTheme.typography.labelSmall,
                    color = FinTextSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(RECURRING_TEMPLATES, key = { it.title }) { tpl ->
                        val tint = categoryColor(tpl.category)
                        Surface(
                            onClick = {
                                title = tpl.title
                                selectedType = tpl.type
                                category = tpl.category
                                frequency = tpl.frequency
                                validationError = null
                            },
                            shape = RoundedCornerShape(20.dp),
                            color = FinSurfaceElevated,
                            border = BorderStroke(1.dp, FinBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = categoryIcon(tpl.category),
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = tpl.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = FinTextPrimary
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            SegmentedPillBar(
                items = typeOptions,
                selectedItem = selectedType,
                labelProvider = { it.label },
                onItemSelected = { newType ->
                    selectedType = newType
                    category = when (newType) {
                        TransactionType.EXPENSE -> if (category in EXPENSE_CATEGORIES) category else "Subscriptions"
                        TransactionType.INCOME -> if (category in INCOME_CATEGORIES) category else "Salary"
                        else -> "Transfer"
                    }
                    validationError = null
                },
                testTagPrefix = "recurring_type"
            )

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = title,
                onValueChange = {
                    if (it.length <= 60) {
                        title = it
                        validationError = null
                    }
                },
                label = { Text("Name (e.g. Netflix, Rent, Salary)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = FinSkyBlue,
                    unfocusedBorderColor = FinBorder,
                    focusedTextColor = FinTextPrimary,
                    unfocusedTextColor = FinTextPrimary,
                    focusedContainerColor = FinBg,
                    unfocusedContainerColor = FinBg
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("recurring_title_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = amountText,
                onValueChange = { input ->
                    if (input.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                        amountText = input
                        validationError = null
                    }
                },
                label = { Text("Amount ($currencySymbol)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = FinSkyBlue,
                    unfocusedBorderColor = FinBorder,
                    focusedTextColor = FinTextPrimary,
                    unfocusedTextColor = FinTextPrimary,
                    focusedContainerColor = FinBg,
                    unfocusedContainerColor = FinBg
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("recurring_amount_input")
            )

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "FREQUENCY",
                style = MaterialTheme.typography.labelSmall,
                color = FinTextSecondary
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(RecurringFrequency.entries, key = { it.name }) { freq ->
                    val selected = freq == frequency
                    Surface(
                        onClick = { frequency = freq },
                        shape = RoundedCornerShape(20.dp),
                        color = if (selected) FinWhite else FinSurfaceElevated,
                        border = BorderStroke(1.dp, if (selected) FinWhite else FinBorder),
                        modifier = Modifier.testTag("recurring_freq_${freq.name.lowercase()}")
                    ) {
                        Text(
                            text = freq.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) FinOnWhite else FinTextPrimary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (selectedType != TransactionType.TRANSFER) {
                RecurringPickerRow(
                    icon = categoryIcon(category),
                    label = "Category",
                    value = category,
                    onClick = { showCategorySheet = true },
                    testTag = "recurring_category_row"
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            RecurringPickerRow(
                icon = Icons.Rounded.Payments,
                label = if (selectedType == TransactionType.TRANSFER) "From account" else "Account",
                value = sourceAccount?.name ?: "Select account",
                onClick = { showSourceSheet = true },
                testTag = "recurring_source_row"
            )

            if (selectedType == TransactionType.TRANSFER) {
                Spacer(modifier = Modifier.height(8.dp))
                RecurringPickerRow(
                    icon = Icons.Rounded.Payments,
                    label = "To account",
                    value = destAccount?.name ?: "Select account",
                    onClick = { showDestSheet = true },
                    testTag = "recurring_dest_row"
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            RecurringPickerRow(
                icon = Icons.Rounded.CalendarMonth,
                label = if (isEditing) "Next due date" else "First due date",
                value = formatDateFull(dateMs),
                onClick = { showDatePicker = true },
                testTag = "recurring_date_row"
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Toggles card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = FinSurfaceElevated,
                border = BorderStroke(1.dp, FinBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto-post automatically",
                                style = MaterialTheme.typography.titleSmall,
                                color = FinTextPrimary
                            )
                            Text(
                                text = if (autoPost) {
                                    "Logs & updates balance automatically on due date"
                                } else {
                                    "Shows as due so you can confirm with 1 tap"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = FinTextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = autoPost,
                            onCheckedChange = { autoPost = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = FinOnWhite,
                                checkedTrackColor = FinWhite,
                                uncheckedThumbColor = FinTextSecondary,
                                uncheckedTrackColor = FinSurfaceMuted,
                                uncheckedBorderColor = FinBorder
                            )
                        )
                    }

                    if (!isEditing && isDateTodayOrPast) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Post first entry now",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = FinTextPrimary
                                )
                                Text(
                                    text = if (postFirstNow) {
                                        "Logs today and schedules next cycle automatically"
                                    } else {
                                        "Keep waiting until next due check"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FinTextSecondary
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = postFirstNow,
                                onCheckedChange = { postFirstNow = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = FinOnWhite,
                                    checkedTrackColor = FinWhite,
                                    uncheckedThumbColor = FinTextSecondary,
                                    uncheckedTrackColor = FinSurfaceMuted,
                                    uncheckedBorderColor = FinBorder
                                )
                            )
                        }
                    }

                    if (isEditing) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Active schedule",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = FinTextPrimary
                                )
                                Text(
                                    text = if (active) "Running on schedule" else "Paused — won't post until resumed",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FinTextSecondary
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = active,
                                onCheckedChange = { active = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = FinOnWhite,
                                    checkedTrackColor = FinWhite,
                                    uncheckedThumbColor = FinTextSecondary,
                                    uncheckedTrackColor = FinSurfaceMuted,
                                    uncheckedBorderColor = FinBorder
                                )
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = note,
                onValueChange = { if (it.length <= 300) note = it },
                label = { Text("Note (optional)") },
                placeholder = { Text("Copied to each generated transaction", color = FinTextTertiary) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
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

            if (!validationError.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = validationError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = FinCoralRed
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isEditing && onDelete != null && editingRule != null) {
                    OutlinedButton(
                        onClick = { showDeleteConfirm = true },
                        enabled = !isSaving,
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, FinCoralRed.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("recurring_delete_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete recurring",
                            tint = FinCoralRed,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Button(
                    onClick = {
                        val cleanTitle = title.trim()
                        val amount = amountText.toDoubleOrNull() ?: 0.0
                        val src = sourceAccount
                        if (cleanTitle.isEmpty()) {
                            validationError = "Please enter a name (e.g. Netflix or Salary)."
                            return@Button
                        }
                        if (!amount.isFinite() || amount <= 0.0 || amount > 100_000_000.0) {
                            validationError = "Please enter a valid amount greater than 0."
                            return@Button
                        }
                        if (src == null) {
                            validationError = "Please select an account first."
                            return@Button
                        }
                        if (selectedType == TransactionType.TRANSFER) {
                            val dst = destAccount
                            if (dst == null || dst.id == src.id) {
                                validationError = "Choose two different accounts for a transfer."
                                return@Button
                            }
                        }
                        onSave(
                            cleanTitle,
                            selectedType,
                            amount,
                            if (selectedType == TransactionType.TRANSFER) "Transfer" else category,
                            src,
                            if (selectedType == TransactionType.TRANSFER) destAccount else null,
                            frequency,
                            dateMs,
                            active,
                            autoPost,
                            note.trim().takeIf { it.isNotEmpty() },
                            !isEditing && isDateTodayOrPast && postFirstNow
                        )
                    },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FinWhite,
                        contentColor = FinOnWhite
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("recurring_save_btn")
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = FinOnWhite,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(
                            text = if (isEditing) "Save changes" else "Save recurring",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    if (showCategorySheet) {
        CategoryPickerSheet(
            categories = if (selectedType == TransactionType.INCOME) INCOME_CATEGORIES else EXPENSE_CATEGORIES,
            selectedCategory = category,
            transactionType = selectedType,
            recentCategories = recentCategories,
            onDismiss = { showCategorySheet = false },
            onSelect = {
                category = it
                showCategorySheet = false
            }
        )
    }

    if (showSourceSheet) {
        SelectPaymentModeSheet(
            title = if (selectedType == TransactionType.TRANSFER) "From Account" else "Select Account",
            accounts = accounts,
            selectedAccountId = sourceAccount?.id,
            currencySymbol = currencySymbol,
            showBalance = showBalance,
            onToggleShowBalance = onToggleShowBalance,
            onEditAccounts = {
                showSourceSheet = false
                onManageAccounts()
            },
            onDismiss = { showSourceSheet = false },
            onSelect = {
                sourceAccount = it
                showSourceSheet = false
            }
        )
    }

    if (showDestSheet) {
        SelectPaymentModeSheet(
            title = "To Account",
            accounts = accounts,
            selectedAccountId = destAccount?.id,
            currencySymbol = currencySymbol,
            showBalance = showBalance,
            onToggleShowBalance = onToggleShowBalance,
            onEditAccounts = {
                showDestSheet = false
                onManageAccounts()
            },
            onDismiss = { showDestSheet = false },
            onSelect = {
                destAccount = it
                showDestSheet = false
            }
        )
    }

    if (showDatePicker) {
        val initialUtcMillis = remember(dateMs) {
            val localCal = Calendar.getInstance().apply { timeInMillis = dateMs }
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
                            val newCal = Calendar.getInstance().apply {
                                set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
                                set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
                                set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
                                set(Calendar.HOUR_OF_DAY, 9)
                                set(Calendar.MINUTE, 0)
                                set(Calendar.SECOND, 0)
                                set(Calendar.MILLISECOND, 0)
                            }
                            dateMs = newCal.timeInMillis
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

    if (showDeleteConfirm && editingRule != null && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = FinSurfaceElevated,
            title = { Text("Delete recurring rule?", color = FinTextPrimary) },
            text = {
                Text(
                    "Remove \"${editingRule.title}\"? Previously posted transactions will stay in your history.",
                    color = FinTextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(editingRule)
                    }
                ) {
                    Text("Delete", color = FinCoralRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel", color = FinTextSecondary)
                }
            }
        )
    }
}

@Composable
private fun RecurringPickerRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = FinBg,
        border = BorderStroke(1.dp, FinBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(FinSurfaceMuted),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = FinSkyBlue,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = label, style = MaterialTheme.typography.labelSmall, color = FinTextSecondary)
                Text(text = value, style = MaterialTheme.typography.titleSmall, color = FinTextPrimary)
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = FinTextSecondary
            )
        }
    }
}
