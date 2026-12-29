package com.example.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.Account
import com.example.data.AccountType
import com.example.data.AiFinanceAssistant
import com.example.data.AiOperationType
import com.example.data.AiTransactionParser
import com.example.data.AiVoicePlan
import com.example.data.BillStatus
import com.example.data.ChatMessage
import com.example.data.CreditCardBill
import com.example.data.CreditCardEmi
import com.example.data.FinLedgerRepository
import com.example.data.LocalStore
import com.example.data.ParsedTransactionDraft
import com.example.data.PaytmImportPreview
import com.example.data.PaytmPdfParser
import com.example.data.PendingImportTransaction
import com.example.data.PlannedAiOperation
import com.example.data.RecordedVoiceClip
import com.example.data.RecurringFrequency
import com.example.data.RecurringTransaction
import com.example.data.SavedVoiceRecording
import com.example.data.TransactionRecord
import com.example.data.TransactionType
import com.example.data.UserProfile
import com.example.data.VoiceRecordingStorage
import com.example.data.advanceDueTimestampMs
import com.example.data.extractDayOfMonth
import com.example.data.normalizeRecurringDateMs
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface AiParseState {
    data object Idle : AiParseState
    data class Loading(val statusText: String = "Analyzing...") : AiParseState
    data class PlanReady(val plan: AiVoicePlan) : AiParseState
    data class Executing(val completed: Int, val total: Int, val currentLabel: String) : AiParseState
    data class Success(val draft: ParsedTransactionDraft) : AiParseState
    data class Error(val message: String, val canRetry: Boolean = false) : AiParseState
}

sealed interface PaytmImportUiState {
    data object Idle : PaytmImportUiState
    data class Analyzing(val statusText: String = "Reading your Paytm statement...") : PaytmImportUiState
    data class Review(val preview: PaytmImportPreview) : PaytmImportUiState
    data object Importing : PaytmImportUiState
    data class Error(val message: String, val canReturnToReview: Boolean = false) : PaytmImportUiState
}

class FinLedgerViewModel(
    private val isSignedIn: Boolean,
    private val localStore: LocalStore,
    private val repository: FinLedgerRepository? = null,
    private val aiParser: AiTransactionParser = AiTransactionParser(),
    private val aiAssistant: AiFinanceAssistant = AiFinanceAssistant(),
    private val paytmParser: PaytmPdfParser = PaytmPdfParser()
) : ViewModel() {

    val profileState: StateFlow<UiState<UserProfile?>> = (
        if (isSignedIn && repository != null) {
            repository.observeUserProfile()
        } else {
            localStore.profileFlow
        }
    )
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            emit(UiState.Error((fsErr ?: error).message ?: "Failed to load profile"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val accountsState: StateFlow<UiState<List<Account>>> = (
        if (isSignedIn && repository != null) {
            repository.observeAccounts()
        } else {
            localStore.accountsFlow
        }
    )
        .map<List<Account>, UiState<List<Account>>> { UiState.Success(it) }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            emit(UiState.Error((fsErr ?: error).message ?: "Failed to load accounts"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val transactionsState: StateFlow<UiState<List<TransactionRecord>>> = (
        if (isSignedIn && repository != null) {
            repository.observeTransactions()
        } else {
            localStore.transactionsFlow
        }
    )
        .map<List<TransactionRecord>, UiState<List<TransactionRecord>>> { UiState.Success(it) }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            emit(UiState.Error((fsErr ?: error).message ?: "Failed to load transactions"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val emisState: StateFlow<UiState<List<CreditCardEmi>>> = (
        if (isSignedIn && repository != null) {
            repository.observeEmis()
        } else {
            localStore.emisFlow
        }
    )
        .map<List<CreditCardEmi>, UiState<List<CreditCardEmi>>> { UiState.Success(it) }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            emit(UiState.Error((fsErr ?: error).message ?: "Failed to load EMIs"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val billsState: StateFlow<UiState<List<CreditCardBill>>> = (
        if (isSignedIn && repository != null) {
            repository.observeBills()
        } else {
            localStore.billsFlow
        }
    )
        .map<List<CreditCardBill>, UiState<List<CreditCardBill>>> { UiState.Success(it) }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            emit(UiState.Error((fsErr ?: error).message ?: "Failed to load bills"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val recurringState: StateFlow<UiState<List<RecurringTransaction>>> = (
        if (isSignedIn && repository != null) {
            repository.observeRecurringTransactions()
        } else {
            localStore.recurringTransactionsFlow
        }
    )
        .map<List<RecurringTransaction>, UiState<List<RecurringTransaction>>> { UiState.Success(it) }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            emit(UiState.Error((fsErr ?: error).message ?: "Failed to load recurring transactions"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    private val _aiParseState = MutableStateFlow<AiParseState>(AiParseState.Idle)
    val aiParseState: StateFlow<AiParseState> = _aiParseState.asStateFlow()

    private val _chatMessages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<ChatMessage>> = _chatMessages.asStateFlow()

    private val _isChatStreaming = MutableStateFlow(false)
    val isChatStreaming: StateFlow<Boolean> = _isChatStreaming.asStateFlow()

    private val _paytmImportState = MutableStateFlow<PaytmImportUiState>(PaytmImportUiState.Idle)
    val paytmImportState: StateFlow<PaytmImportUiState> = _paytmImportState.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _isSyncingLocal = MutableStateFlow(false)
    val isSyncingLocal: StateFlow<Boolean> = _isSyncingLocal.asStateFlow()

    private var aiParseJob: Job? = null
    private var chatJob: Job? = null
    private var paytmParseJob: Job? = null
    private var lastPaytmPreview: PaytmImportPreview? = null
    val savedVoiceRecordings: StateFlow<List<SavedVoiceRecording>> = localStore.savedVoiceRecordingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    private var lastVoiceClip: RecordedVoiceClip? = null
    private var lastVoiceText: String = ""
    private var activeSavedRecordingId: String? = null
    private var isProcessingRecurring = false

    init {
        viewModelScope.launch {
            if (isSignedIn && repository != null) {
                val localSnapshot = localStore.getSnapshot()
                if (localSnapshot.hasDataToMigrate) {
                    _isSyncingLocal.value = true
                    repository.migrateLocalData(localSnapshot)
                        .onSuccess { (accCount, txCount) ->
                            localStore.clearAllAfterMigration()
                            val summary = buildString {
                                append("Synced to Google")
                                if (accCount > 0 || txCount > 0) {
                                    append(": ")
                                    val parts = mutableListOf<String>()
                                    if (accCount > 0) parts.add("$accCount ${if (accCount == 1) "account" else "accounts"}")
                                    if (txCount > 0) parts.add("$txCount ${if (txCount == 1) "transaction" else "transactions"}")
                                    append(parts.joinToString(", "))
                                }
                            }
                            _feedbackMessage.value = summary
                        }
                        .onFailure {
                            _feedbackMessage.value = it.localizedMessage
                                ?: "Signed in, but local sync failed. Your device data is kept safe."
                        }
                    _isSyncingLocal.value = false
                } else {
                    repository.ensureStarterData()
                        .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Could not initialize starter account" }
                }
            } else {
                localStore.ensureInitialized()
            }
            processDueRecurringTransactions()
        }
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun clearAiState() {
        aiParseJob?.cancel()
        aiParseJob = null
        lastVoiceClip = null
        lastVoiceText = ""
        _aiParseState.value = AiParseState.Idle
    }

    fun clearChat() {
        chatJob?.cancel()
        chatJob = null
        _isChatStreaming.value = false
        _chatMessages.value = emptyList()
    }

    fun clearPaytmImportState() {
        paytmParseJob?.cancel()
        paytmParseJob = null
        lastPaytmPreview = null
        _paytmImportState.value = PaytmImportUiState.Idle
    }

    fun returnToPaytmReview() {
        lastPaytmPreview?.let { preview ->
            _paytmImportState.value = PaytmImportUiState.Review(preview)
        } ?: run {
            _paytmImportState.value = PaytmImportUiState.Idle
        }
    }

    fun stopChatStreaming() {
        chatJob?.cancel()
        chatJob = null
        _isChatStreaming.value = false
        _chatMessages.value = _chatMessages.value.map { msg ->
            if (msg.isStreaming) {
                if (msg.text.isBlank()) {
                    msg.copy(
                        text = "Response stopped.",
                        isStreaming = false,
                        isStopped = true
                    )
                } else {
                    msg.copy(isStreaming = false, isStopped = true)
                }
            } else msg
        }
    }

    fun updatePreferences(
        currencySymbol: String? = null,
        showBalance: Boolean? = null,
        monthlyBudget: Double? = null
    ) {
        viewModelScope.launch {
            val result = if (isSignedIn && repository != null) {
                repository.updatePreferences(currencySymbol, showBalance, monthlyBudget)
            } else {
                localStore.updatePreferences(currencySymbol, showBalance, monthlyBudget)
            }
            result.onFailure { _feedbackMessage.value = it.localizedMessage ?: "Failed to update settings" }
        }
    }

    fun addAccount(
        name: String,
        type: AccountType,
        initialBalance: Double,
        linkedPaymentModes: List<String>,
        creditLimit: Double? = null,
        dueDay: Int? = null,
        statementDay: Int? = null,
        emiAmount: Double? = null,
        counterparty: String? = null,
        onSuccess: () -> Unit = {}
    ) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            val result = if (isSignedIn && repository != null) {
                repository.addAccount(name, type, initialBalance, linkedPaymentModes, creditLimit, dueDay, statementDay, emiAmount, counterparty)
            } else {
                localStore.addAccount(name, type, initialBalance, linkedPaymentModes, creditLimit, dueDay, statementDay, emiAmount, counterparty)
            }
            result
                .onSuccess {
                    _feedbackMessage.value = "Account \"$name\" added"
                    onSuccess()
                }
                .onFailure {
                    _feedbackMessage.value = it.localizedMessage ?: "Failed to add account"
                }
            _isSaving.value = false
        }
    }

    fun updateAccount(
        accountId: String,
        name: String,
        type: AccountType,
        linkedPaymentModes: List<String>,
        creditLimit: Double? = null,
        dueDay: Int? = null,
        statementDay: Int? = null,
        emiAmount: Double? = null,
        counterparty: String? = null,
        onSuccess: () -> Unit = {}
    ) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            val result = if (isSignedIn && repository != null) {
                repository.updateAccount(accountId, name, type, linkedPaymentModes, creditLimit, dueDay, statementDay, emiAmount, counterparty)
            } else {
                localStore.updateAccount(accountId, name, type, linkedPaymentModes, creditLimit, dueDay, statementDay, emiAmount, counterparty)
            }
            result
                .onSuccess {
                    _feedbackMessage.value = "Account updated"
                    onSuccess()
                }
                .onFailure {
                    _feedbackMessage.value = it.localizedMessage ?: "Failed to update account"
                }
            _isSaving.value = false
        }
    }

    fun adjustAccountBalance(
        account: Account,
        newBalance: Double,
        note: String = "Balance Adjustment",
        onSuccess: () -> Unit = {}
    ) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            val result = if (isSignedIn && repository != null) {
                repository.adjustAccountBalance(account, newBalance, note)
            } else {
                localStore.adjustAccountBalance(account, newBalance, note)
            }
            result
                .onSuccess {
                    _feedbackMessage.value = "Balance updated"
                    onSuccess()
                }
                .onFailure {
                    _feedbackMessage.value = it.localizedMessage ?: "Failed to adjust balance"
                }
            _isSaving.value = false
        }
    }

    fun deleteAccount(accountId: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            val result = if (isSignedIn && repository != null) {
                repository.deleteAccount(accountId)
            } else {
                localStore.deleteAccount(accountId)
            }
            result
                .onSuccess {
                    _feedbackMessage.value = "Account and linked entries removed"
                    onSuccess()
                }
                .onFailure {
                    _feedbackMessage.value = it.localizedMessage ?: "Failed to delete account"
                }
        }
    }

    fun resetAllData(onSuccess: () -> Unit = {}) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            clearChat()
            clearPaytmImportState()
            clearAiState()
            val removedVoice = localStore.clearAllSavedVoiceRecordings()
            removedVoice.forEach { VoiceRecordingStorage.deleteFile(it.filePath) }
            val result = if (isSignedIn && repository != null) {
                repository.resetAllAndStartFresh()
            } else {
                localStore.resetAllAndStartFresh()
            }
            result
                .onSuccess {
                    _feedbackMessage.value = "Everything deleted. Started fresh!"
                    onSuccess()
                }
                .onFailure {
                    _feedbackMessage.value = it.localizedMessage ?: "Failed to reset data"
                }
            _isSaving.value = false
        }
    }

    fun addTransaction(
        type: TransactionType,
        amount: Double,
        category: String,
        sourceAccount: Account,
        destinationAccount: Account? = null,
        paymentModeLabel: String? = null,
        note: String? = null,
        attachmentUri: String? = null,
        timestampEpochMs: Long = System.currentTimeMillis(),
        repeatFrequency: RecurringFrequency? = null,
        onSuccess: () -> Unit = {}
    ) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            val result = if (isSignedIn && repository != null) {
                repository.addTransaction(
                    type = type,
                    amount = amount,
                    category = category,
                    sourceAccount = sourceAccount,
                    destinationAccount = destinationAccount,
                    paymentModeLabel = paymentModeLabel,
                    note = note,
                    attachmentUri = attachmentUri,
                    timestampEpochMs = timestampEpochMs
                )
            } else {
                localStore.addTransaction(
                    type = type,
                    amount = amount,
                    category = category,
                    sourceAccount = sourceAccount,
                    destinationAccount = destinationAccount,
                    paymentModeLabel = paymentModeLabel,
                    note = note,
                    attachmentUri = attachmentUri,
                    timestampEpochMs = timestampEpochMs
                )
            }
            result.onSuccess {
                var feedback = "${type.label} saved"
                if (repeatFrequency != null && type != TransactionType.ADJUSTMENT) {
                    val baseNormalized = normalizeRecurringDateMs(timestampEpochMs)
                    val anchorDay = extractDayOfMonth(baseNormalized)
                    val nextDue = advanceDueTimestampMs(baseNormalized, repeatFrequency, anchorDay)
                    val ruleTitle = note?.trim()?.takeIf { it.isNotEmpty() }?.take(60)
                        ?: if (type == TransactionType.TRANSFER) "Transfer to ${destinationAccount?.name.orEmpty()}".take(60) else category.take(60)
                    val recRes = if (isSignedIn && repository != null) {
                        repository.addRecurringTransaction(
                            title = ruleTitle,
                            type = type,
                            amount = amount,
                            category = category,
                            sourceAccount = sourceAccount,
                            destinationAccount = destinationAccount,
                            frequency = repeatFrequency,
                            startTimestampMs = nextDue,
                            active = true,
                            autoPost = true,
                            note = note,
                            postFirstNow = false
                        )
                    } else {
                        localStore.addRecurringTransaction(
                            title = ruleTitle,
                            type = type,
                            amount = amount,
                            category = category,
                            sourceAccount = sourceAccount,
                            destinationAccount = destinationAccount,
                            frequency = repeatFrequency,
                            startTimestampMs = nextDue,
                            active = true,
                            autoPost = true,
                            note = note,
                            postFirstNow = false
                        )
                    }
                    if (recRes.isSuccess) {
                        feedback = "${type.label} saved • repeats ${repeatFrequency.label.lowercase()}"
                    } else {
                        feedback = "${type.label} saved (could not create recurring rule)"
                    }
                }
                _feedbackMessage.value = feedback
                onSuccess()
            }.onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Failed to save transaction"
            }
            _isSaving.value = false
        }
    }

    fun updateTransaction(
        oldTx: TransactionRecord,
        type: TransactionType,
        amount: Double,
        category: String,
        sourceAccount: Account,
        destinationAccount: Account? = null,
        paymentModeLabel: String? = null,
        note: String? = null,
        attachmentUri: String? = null,
        timestampEpochMs: Long = oldTx.timestampEpochMs,
        onSuccess: () -> Unit = {}
    ) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            val result = if (isSignedIn && repository != null) {
                repository.updateTransaction(
                    oldTx = oldTx,
                    type = type,
                    amount = amount,
                    category = category,
                    sourceAccount = sourceAccount,
                    destinationAccount = destinationAccount,
                    paymentModeLabel = paymentModeLabel,
                    note = note,
                    attachmentUri = attachmentUri,
                    timestampEpochMs = timestampEpochMs
                )
            } else {
                localStore.updateTransaction(
                    oldTx = oldTx,
                    type = type,
                    amount = amount,
                    category = category,
                    sourceAccount = sourceAccount,
                    destinationAccount = destinationAccount,
                    paymentModeLabel = paymentModeLabel,
                    note = note,
                    attachmentUri = attachmentUri,
                    timestampEpochMs = timestampEpochMs
                )
            }
            result.onSuccess {
                _feedbackMessage.value = "Transaction updated"
                onSuccess()
            }.onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Failed to update transaction"
            }
            _isSaving.value = false
        }
    }

    fun deleteTransaction(tx: TransactionRecord) {
        viewModelScope.launch {
            val result = if (isSignedIn && repository != null) {
                repository.deleteTransaction(tx)
            } else {
                localStore.deleteTransaction(tx)
            }
            result
                .onSuccess { _feedbackMessage.value = "Transaction deleted" }
                .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Failed to delete transaction" }
        }
    }

    fun addEmi(
        account: Account,
        title: String,
        totalAmount: Double,
        monthlyInstallment: Double,
        tenureMonths: Int,
        paidMonths: Int,
        billingDay: Int,
        limitBlocked: Boolean,
        interestRateAnnual: Double? = null,
        processingFee: Double? = null,
        startTimestampMs: Long = System.currentTimeMillis(),
        note: String? = null,
        onSuccess: () -> Unit = {}
    ) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            val result = if (isSignedIn && repository != null) {
                repository.addEmi(account, title, totalAmount, monthlyInstallment, tenureMonths, paidMonths, billingDay, limitBlocked, interestRateAnnual, processingFee, startTimestampMs, note)
            } else {
                localStore.addEmi(account, title, totalAmount, monthlyInstallment, tenureMonths, paidMonths, billingDay, limitBlocked, interestRateAnnual, processingFee, startTimestampMs, note)
            }
            result
                .onSuccess {
                    _feedbackMessage.value = "EMI \"$title\" added"
                    onSuccess()
                }
                .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Failed to add EMI" }
            _isSaving.value = false
        }
    }

    fun postEmiInstallment(
        emi: CreditCardEmi,
        chargeAccount: Account,
        amount: Double = emi.monthlyInstallment,
        note: String? = null,
        timestampEpochMs: Long = System.currentTimeMillis(),
        onSuccess: () -> Unit = {}
    ) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            val result = if (isSignedIn && repository != null) {
                repository.postEmiInstallment(emi, chargeAccount, amount, note, timestampEpochMs)
            } else {
                localStore.postEmiInstallment(emi, chargeAccount, amount, note, timestampEpochMs)
            }
            result
                .onSuccess {
                    _feedbackMessage.value = "Installment posted (${(emi.paidMonths + 1).coerceAtMost(emi.tenureMonths)}/${emi.tenureMonths})"
                    onSuccess()
                }
                .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Failed to post EMI" }
            _isSaving.value = false
        }
    }

    fun closeEmi(
        emi: CreditCardEmi,
        foreclosureAmount: Double? = null,
        payFromAccount: Account? = null,
        onSuccess: () -> Unit = {}
    ) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            val result = if (isSignedIn && repository != null) {
                repository.closeEmi(emi, foreclosureAmount, payFromAccount)
            } else {
                localStore.closeEmi(emi, foreclosureAmount, payFromAccount)
            }
            result
                .onSuccess {
                    _feedbackMessage.value = "EMI closed"
                    onSuccess()
                }
                .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Failed to close EMI" }
            _isSaving.value = false
        }
    }

    fun deleteEmi(emiId: String) {
        viewModelScope.launch {
            val result = if (isSignedIn && repository != null) {
                repository.deleteEmi(emiId)
            } else {
                localStore.deleteEmi(emiId)
            }
            result
                .onSuccess { _feedbackMessage.value = "EMI removed" }
                .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Failed to delete EMI" }
        }
    }

    fun addBill(
        account: Account,
        periodLabel: String,
        statementDateMs: Long,
        dueDateMs: Long,
        totalDue: Double,
        minimumDue: Double? = null,
        paidAmount: Double = 0.0,
        note: String? = null,
        onSuccess: () -> Unit = {}
    ) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            val result = if (isSignedIn && repository != null) {
                repository.addBill(account, periodLabel, statementDateMs, dueDateMs, totalDue, minimumDue, paidAmount, note)
            } else {
                localStore.addBill(account, periodLabel, statementDateMs, dueDateMs, totalDue, minimumDue, paidAmount, note)
            }
            result
                .onSuccess {
                    _feedbackMessage.value = "Bill \"$periodLabel\" saved"
                    onSuccess()
                }
                .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Failed to save bill" }
            _isSaving.value = false
        }
    }

    fun payBill(
        bill: CreditCardBill,
        creditCardAccount: Account,
        fundingAccount: Account,
        amount: Double,
        note: String? = null,
        timestampEpochMs: Long = System.currentTimeMillis(),
        onSuccess: () -> Unit = {}
    ) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            val result = if (isSignedIn && repository != null) {
                repository.payBill(bill, creditCardAccount, fundingAccount, amount, note, timestampEpochMs)
            } else {
                localStore.payBill(bill, creditCardAccount, fundingAccount, amount, note, timestampEpochMs)
            }
            result
                .onSuccess {
                    _feedbackMessage.value = "Bill payment recorded"
                    onSuccess()
                }
                .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Failed to pay bill" }
            _isSaving.value = false
        }
    }

    fun deleteBill(billId: String) {
        viewModelScope.launch {
            val result = if (isSignedIn && repository != null) {
                repository.deleteBill(billId)
            } else {
                localStore.deleteBill(billId)
            }
            result
                .onSuccess { _feedbackMessage.value = "Bill deleted" }
                .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Failed to delete bill" }
        }
    }

    fun parseWithAi(sentence: String, accounts: List<Account>, currencySymbol: String) {
        analyzeVoiceOrText(
            voiceClip = null,
            textInput = sentence,
            accounts = accounts,
            recentTransactions = emptyList(),
            openBills = emptyList(),
            currencySymbol = currencySymbol
        )
    }

    fun saveVoiceClipToHistory(context: Context, clip: RecordedVoiceClip) {
        viewModelScope.launch {
            VoiceRecordingStorage.persistClip(context, clip).onSuccess { saved ->
                activeSavedRecordingId = saved.id
                val evicted = localStore.addSavedVoiceRecording(saved)
                evicted.forEach { VoiceRecordingStorage.deleteFile(it.filePath) }
            }
        }
    }

    fun deleteSavedVoiceRecording(recording: SavedVoiceRecording) {
        viewModelScope.launch {
            if (activeSavedRecordingId == recording.id) activeSavedRecordingId = null
            localStore.removeSavedVoiceRecording(recording.id)
            VoiceRecordingStorage.deleteFile(recording.filePath)
        }
    }

    fun analyzeVoiceOrText(
        voiceClip: RecordedVoiceClip?,
        textInput: String,
        accounts: List<Account>,
        recentTransactions: List<TransactionRecord>,
        openBills: List<CreditCardBill>,
        currencySymbol: String
    ) {
        aiParseJob?.cancel()
        lastVoiceClip = voiceClip
        lastVoiceText = textInput
        aiParseJob = viewModelScope.launch {
            _aiParseState.value = AiParseState.Loading(
                if (voiceClip != null) "Preparing audio for AI..." else "Understanding your instruction..."
            )
            aiParser.analyzeInput(
                voiceClip = voiceClip,
                textInput = textInput,
                accounts = accounts,
                recentTransactions = recentTransactions,
                openBills = openBills,
                currencySymbol = currencySymbol,
                onStatus = { status ->
                    if (_aiParseState.value is AiParseState.Loading) {
                        _aiParseState.value = AiParseState.Loading(status)
                    }
                }
            ).onSuccess { plan ->
                val savedId = activeSavedRecordingId
                if (voiceClip != null && !savedId.isNullOrBlank() && plan.transcript.isNotBlank()) {
                    localStore.updateSavedVoiceRecordingLabel(savedId, plan.transcript)
                }
                _aiParseState.value = AiParseState.PlanReady(plan)
            }.onFailure { err ->
                _aiParseState.value = AiParseState.Error(
                    message = err.localizedMessage ?: "Could not understand that input. Please try again.",
                    canRetry = voiceClip != null || textInput.isNotBlank()
                )
            }
        }
    }

    fun retryLastVoiceAnalysis(
        accounts: List<Account>,
        recentTransactions: List<TransactionRecord>,
        openBills: List<CreditCardBill>,
        currencySymbol: String
    ) {
        if (lastVoiceClip == null && lastVoiceText.isBlank()) {
            _aiParseState.value = AiParseState.Idle
            return
        }
        analyzeVoiceOrText(
            voiceClip = lastVoiceClip,
            textInput = lastVoiceText,
            accounts = accounts,
            recentTransactions = recentTransactions,
            openBills = openBills,
            currencySymbol = currencySymbol
        )
    }

    fun togglePlanOperation(opId: String) {
        val current = _aiParseState.value as? AiParseState.PlanReady ?: return
        val updated = current.plan.operations.map { op ->
            if (op.id == opId) op.copy(selected = !op.selected) else op
        }
        _aiParseState.value = AiParseState.PlanReady(current.plan.copy(operations = updated))
    }

    fun updatePlanOperation(updatedOp: PlannedAiOperation) {
        val current = _aiParseState.value as? AiParseState.PlanReady ?: return
        val updated = current.plan.operations.map { op ->
            if (op.id == updatedOp.id) updatedOp else op
        }
        _aiParseState.value = AiParseState.PlanReady(current.plan.copy(operations = updated))
    }

    fun setAllPlanOperationsSelected(selected: Boolean) {
        val current = _aiParseState.value as? AiParseState.PlanReady ?: return
        _aiParseState.value = AiParseState.PlanReady(
            current.plan.copy(operations = current.plan.operations.map { it.copy(selected = selected) })
        )
    }

    fun useSingleOperationInForm(op: PlannedAiOperation) {
        lastVoiceClip = null
        lastVoiceText = ""
        _aiParseState.value = AiParseState.Success(op.toTransactionDraft())
    }

    fun executeAiPlan(
        operations: List<PlannedAiOperation>,
        accounts: List<Account>,
        transactions: List<TransactionRecord>,
        bills: List<CreditCardBill>,
        onComplete: () -> Unit
    ) {
        val selected = operations.filter { it.selected }
        if (selected.isEmpty() || _isSaving.value) return

        // Execute dependencies first: new/edited accounts -> balance updates -> new/edited transactions -> EMIs -> bill payments -> deletes.
        val ordered = selected.sortedBy { op ->
            when (op.operationType) {
                AiOperationType.CREATE_ACCOUNT -> 0
                AiOperationType.UPDATE_ACCOUNT -> 1
                AiOperationType.ADJUST_BALANCE -> 2
                AiOperationType.ADD_EXPENSE, AiOperationType.ADD_INCOME, AiOperationType.ADD_TRANSFER -> 3
                AiOperationType.UPDATE_TRANSACTION -> 4
                AiOperationType.ADD_EMI -> 5
                AiOperationType.PAY_BILL -> 6
                AiOperationType.DELETE_TRANSACTION -> 7
                AiOperationType.DELETE_ACCOUNT -> 8
            }
        }

        aiParseJob?.cancel()
        aiParseJob = viewModelScope.launch {
            _isSaving.value = true
            val workingAccounts = accounts.toMutableList()
            var succeeded = 0
            var failed = 0
            var firstError: String? = null

            try {
                ordered.forEachIndexed { index, op ->
                    _aiParseState.value = AiParseState.Executing(
                        completed = index,
                        total = ordered.size,
                        currentLabel = "${op.operationType.label}: ${op.note.ifBlank { op.accountName ?: op.category }}"
                    )
                    val result = runSingleAiOperation(op, workingAccounts, transactions, bills)
                    if (result.isSuccess) {
                        succeeded++
                    } else {
                        failed++
                        if (firstError == null) {
                            firstError = result.exceptionOrNull()?.localizedMessage ?: "An action failed."
                        }
                    }
                }
            } finally {
                _isSaving.value = false
            }

            lastVoiceClip = null
            lastVoiceText = ""
            if (succeeded > 0) {
                _feedbackMessage.value = buildString {
                    append("Completed $succeeded ${if (succeeded == 1) "action" else "actions"}")
                    if (failed > 0) append(" ($failed skipped)")
                }
                _aiParseState.value = AiParseState.Idle
                onComplete()
            } else {
                _aiParseState.value = AiParseState.Error(
                    message = firstError ?: "Could not complete the requested actions.",
                    canRetry = false
                )
            }
        }
    }

    private suspend fun runSingleAiOperation(
        op: PlannedAiOperation,
        workingAccounts: MutableList<Account>,
        transactions: List<TransactionRecord>,
        bills: List<CreditCardBill>
    ): Result<Unit> {
        return when (op.operationType) {
            AiOperationType.CREATE_ACCOUNT -> {
                val name = (op.accountName ?: op.note).trim().take(50)
                if (name.isEmpty()) return Result.failure(IllegalArgumentException("Missing account name."))
                val type = op.accountType ?: AccountType.BANK_ACCOUNT
                val rawBal = op.amount
                val signedBalance = if (type.isLiability && rawBal > 0.0) -rawBal else rawBal
                val createRes = if (isSignedIn && repository != null) {
                    repository.addAccount(
                        name = name,
                        type = type,
                        initialBalance = signedBalance,
                        linkedPaymentModes = emptyList(),
                        creditLimit = op.creditLimit,
                        dueDay = op.billingDay,
                        statementDay = op.statementDay,
                        emiAmount = op.monthlyInstallment,
                        counterparty = op.counterparty
                    )
                } else {
                    localStore.addAccount(
                        name = name,
                        type = type,
                        initialBalance = signedBalance,
                        linkedPaymentModes = emptyList(),
                        creditLimit = op.creditLimit,
                        dueDay = op.billingDay,
                        statementDay = op.statementDay,
                        emiAmount = op.monthlyInstallment,
                        counterparty = op.counterparty
                    )
                }
                createRes.map { newId ->
                    workingAccounts.add(
                        Account(
                            id = newId,
                            name = name,
                            type = type.name,
                            balance = signedBalance,
                            initialBalance = signedBalance,
                            creditLimit = op.creditLimit,
                            dueDay = op.billingDay,
                            statementDay = op.statementDay,
                            emiAmount = op.monthlyInstallment,
                            counterparty = op.counterparty
                        )
                    )
                }
            }

            AiOperationType.UPDATE_ACCOUNT -> {
                val target = op.targetAccountId?.let { id -> workingAccounts.firstOrNull { it.id == id } }
                    ?: findAccountByHint(workingAccounts, op.accountName)
                    ?: return Result.failure(IllegalArgumentException("Account \"${op.accountName ?: "unknown"}\" not found."))
                val updatedName = op.newAccountName?.trim()?.takeIf { it.isNotEmpty() }?.take(50) ?: target.name
                val updatedType = op.accountType ?: target.accountType
                val updatedLimit = op.creditLimit ?: target.creditLimit
                val updatedDueDay = op.billingDay ?: target.dueDay
                val updatedStatementDay = op.statementDay ?: target.statementDay
                val updatedEmi = op.monthlyInstallment ?: target.emiAmount
                val updatedCounterparty = op.counterparty ?: target.counterparty
                val res = if (isSignedIn && repository != null) {
                    repository.updateAccount(
                        accountId = target.id,
                        name = updatedName,
                        type = updatedType,
                        linkedPaymentModes = target.linkedPaymentModes,
                        creditLimit = updatedLimit,
                        dueDay = updatedDueDay,
                        statementDay = updatedStatementDay,
                        emiAmount = updatedEmi,
                        counterparty = updatedCounterparty
                    )
                } else {
                    localStore.updateAccount(
                        accountId = target.id,
                        name = updatedName,
                        type = updatedType,
                        linkedPaymentModes = target.linkedPaymentModes,
                        creditLimit = updatedLimit,
                        dueDay = updatedDueDay,
                        statementDay = updatedStatementDay,
                        emiAmount = updatedEmi,
                        counterparty = updatedCounterparty
                    )
                }
                if (res.isSuccess) {
                    val idx = workingAccounts.indexOfFirst { it.id == target.id }
                    if (idx >= 0) {
                        workingAccounts[idx] = workingAccounts[idx].copy(
                            name = updatedName,
                            type = updatedType.name,
                            creditLimit = updatedLimit,
                            dueDay = updatedDueDay,
                            statementDay = updatedStatementDay,
                            emiAmount = updatedEmi,
                            counterparty = updatedCounterparty
                        )
                    }
                }
                res
            }

            AiOperationType.DELETE_ACCOUNT -> {
                val target = op.targetAccountId?.let { id -> workingAccounts.firstOrNull { it.id == id } }
                    ?: findAccountByHint(workingAccounts, op.accountName)
                    ?: return Result.failure(IllegalArgumentException("Account \"${op.accountName ?: "unknown"}\" not found."))
                val res = if (isSignedIn && repository != null) {
                    repository.deleteAccount(target.id)
                } else {
                    localStore.deleteAccount(target.id)
                }
                if (res.isSuccess) {
                    workingAccounts.removeAll { it.id == target.id }
                }
                res
            }

            AiOperationType.ADJUST_BALANCE -> {
                val target = op.targetAccountId?.let { id -> workingAccounts.firstOrNull { it.id == id } }
                    ?: findAccountByHint(workingAccounts, op.accountName)
                    ?: return Result.failure(IllegalArgumentException("Account \"${op.accountName ?: "unknown"}\" not found."))
                val signedNewBal = if (target.accountType.isLiability && op.amount > 0.0) -op.amount else op.amount
                val note = op.note.ifBlank { "Voice Balance Adjustment" }
                val res = if (isSignedIn && repository != null) {
                    repository.adjustAccountBalance(target, signedNewBal, note)
                } else {
                    localStore.adjustAccountBalance(target, signedNewBal, note)
                }
                if (res.isSuccess) {
                    val idx = workingAccounts.indexOfFirst { it.id == target.id }
                    if (idx >= 0) workingAccounts[idx] = workingAccounts[idx].copy(balance = signedNewBal)
                }
                res
            }

            AiOperationType.ADD_EXPENSE,
            AiOperationType.ADD_INCOME,
            AiOperationType.ADD_TRANSFER -> {
                val txType = op.operationType.toTransactionType()
                val src = findAccountByHint(workingAccounts, op.accountName)
                    ?: workingAccounts.firstOrNull { it.accountType == AccountType.CASH }
                    ?: workingAccounts.firstOrNull()
                    ?: return Result.failure(IllegalArgumentException("No account available. Create an account first."))
                val dst = if (txType == TransactionType.TRANSFER) {
                    val matched = findAccountByHint(workingAccounts, op.toAccountName)
                    if (matched == null || matched.id == src.id) {
                        return Result.failure(IllegalArgumentException("Please choose two different accounts for the transfer."))
                    }
                    matched
                } else null
                val noteClean = op.note.trim().takeIf { it.isNotEmpty() }
                val res = if (isSignedIn && repository != null) {
                    repository.addTransaction(
                        type = txType,
                        amount = op.amount,
                        category = if (txType == TransactionType.TRANSFER) "Transfer" else op.category,
                        sourceAccount = src,
                        destinationAccount = dst,
                        paymentModeLabel = null,
                        note = noteClean,
                        attachmentUri = null,
                        timestampEpochMs = op.timestampEpochMs
                    )
                } else {
                    localStore.addTransaction(
                        type = txType,
                        amount = op.amount,
                        category = if (txType == TransactionType.TRANSFER) "Transfer" else op.category,
                        sourceAccount = src,
                        destinationAccount = dst,
                        paymentModeLabel = null,
                        note = noteClean,
                        attachmentUri = null,
                        timestampEpochMs = op.timestampEpochMs
                    )
                }
                res.map { }
            }

            AiOperationType.UPDATE_TRANSACTION -> {
                val txId = op.targetTransactionId
                    ?: return Result.failure(IllegalArgumentException("Target transaction was not specified."))
                val oldTx = transactions.firstOrNull { it.id == txId }
                    ?: return Result.failure(IllegalArgumentException("Target transaction was not found."))
                if (oldTx.transactionType == TransactionType.ADJUSTMENT) {
                    return Result.failure(IllegalArgumentException("Balance adjustments cannot be edited by voice."))
                }
                val newType = op.targetTransactionType ?: oldTx.transactionType
                val newAmount = if (op.hasExplicitAmount && op.amount > 0.0) op.amount else oldTx.amount
                val newCategory = when {
                    newType == TransactionType.TRANSFER -> if (op.hasExplicitCategory && op.category.isNotBlank()) op.category else "Transfer"
                    op.hasExplicitCategory && op.category.isNotBlank() -> op.category
                    else -> oldTx.category
                }
                val newSrc = if (op.hasExplicitAccount) {
                    findAccountByHint(workingAccounts, op.accountName)
                        ?: return Result.failure(IllegalArgumentException("Account \"${op.accountName}\" not found."))
                } else {
                    workingAccounts.firstOrNull { it.id == oldTx.accountId }
                        ?: findAccountByHint(workingAccounts, oldTx.accountName)
                        ?: return Result.failure(IllegalArgumentException("Original account \"${oldTx.accountName}\" no longer exists."))
                }
                val newDst = if (newType == TransactionType.TRANSFER) {
                    val dst = if (op.hasExplicitToAccount) {
                        findAccountByHint(workingAccounts, op.toAccountName)
                    } else {
                        oldTx.toAccountId?.let { id -> workingAccounts.firstOrNull { it.id == id } }
                            ?: findAccountByHint(workingAccounts, oldTx.toAccountName)
                    }
                    if (dst == null || dst.id == newSrc.id) {
                        return Result.failure(IllegalArgumentException("Choose two different accounts for the transfer."))
                    }
                    dst
                } else null
                val newNote = if (op.hasExplicitNote) op.note.trim().takeIf { it.isNotEmpty() } else oldTx.note
                val newTs = if (op.hasExplicitDateTime) op.timestampEpochMs else oldTx.timestampEpochMs

                if (isSignedIn && repository != null) {
                    repository.updateTransaction(
                        oldTx = oldTx,
                        type = newType,
                        amount = newAmount,
                        category = newCategory,
                        sourceAccount = newSrc,
                        destinationAccount = newDst,
                        paymentModeLabel = oldTx.paymentModeLabel,
                        note = newNote,
                        attachmentUri = oldTx.attachmentUri,
                        timestampEpochMs = newTs
                    )
                } else {
                    localStore.updateTransaction(
                        oldTx = oldTx,
                        type = newType,
                        amount = newAmount,
                        category = newCategory,
                        sourceAccount = newSrc,
                        destinationAccount = newDst,
                        paymentModeLabel = oldTx.paymentModeLabel,
                        note = newNote,
                        attachmentUri = oldTx.attachmentUri,
                        timestampEpochMs = newTs
                    )
                }
            }

            AiOperationType.ADD_EMI -> {
                val target = findAccountByHint(workingAccounts, op.accountName)
                    ?: workingAccounts.firstOrNull {
                        it.accountType == AccountType.CREDIT_CARD ||
                            it.accountType == AccountType.CREDIT_LINE ||
                            it.accountType == AccountType.LOAN
                    }
                    ?: return Result.failure(IllegalArgumentException("Could not find the credit card, credit line, or loan account for this EMI."))
                val tenure = (op.tenureMonths ?: 6).coerceIn(1, 360)
                val monthly = op.monthlyInstallment ?: (op.amount / tenure.toDouble()).coerceAtLeast(1.0)
                val total = if (op.amount > 0.0) op.amount else monthly * tenure
                val paid = (op.paidMonths ?: 0).coerceIn(0, tenure)
                val billDay = (op.billingDay ?: target.dueDay ?: 5).coerceIn(1, 31)
                val title = op.note.ifBlank { "EMI" }
                val blocksLimit = target.accountType == AccountType.CREDIT_CARD || target.accountType == AccountType.CREDIT_LINE
                val res = if (isSignedIn && repository != null) {
                    repository.addEmi(
                        account = target,
                        title = title,
                        totalAmount = total,
                        monthlyInstallment = monthly,
                        tenureMonths = tenure,
                        paidMonths = paid,
                        billingDay = billDay,
                        limitBlocked = blocksLimit,
                        startTimestampMs = op.timestampEpochMs,
                        note = null
                    )
                } else {
                    localStore.addEmi(
                        account = target,
                        title = title,
                        totalAmount = total,
                        monthlyInstallment = monthly,
                        tenureMonths = tenure,
                        paidMonths = paid,
                        billingDay = billDay,
                        limitBlocked = blocksLimit,
                        startTimestampMs = op.timestampEpochMs,
                        note = null
                    )
                }
                res.map { }
            }

            AiOperationType.PAY_BILL -> {
                val card = findAccountByHint(workingAccounts, op.accountName)
                    ?: workingAccounts.firstOrNull {
                        it.accountType == AccountType.CREDIT_CARD || it.accountType == AccountType.CREDIT_LINE
                    }
                    ?: return Result.failure(IllegalArgumentException("Credit card or credit line account not found for bill payment."))
                val funding = findAccountByHint(workingAccounts, op.toAccountName)
                    ?: workingAccounts.firstOrNull { it.id != card.id && !it.accountType.isLiability }
                    ?: return Result.failure(IllegalArgumentException("Choose a bank/cash account to pay the bill from."))
                val bill = op.targetBillId?.let { id -> bills.firstOrNull { it.id == id } }
                    ?: bills.firstOrNull { it.accountId == card.id && it.billStatus != BillStatus.PAID }
                if (bill != null) {
                    if (isSignedIn && repository != null) {
                        repository.payBill(bill, card, funding, op.amount, op.note, op.timestampEpochMs)
                    } else {
                        localStore.payBill(bill, card, funding, op.amount, op.note, op.timestampEpochMs)
                    }
                } else {
                    // Fallback: record as a real transfer from funding account to the credit card.
                    val res = if (isSignedIn && repository != null) {
                        repository.addTransaction(
                            type = TransactionType.TRANSFER,
                            amount = op.amount,
                            category = "Transfer",
                            sourceAccount = funding,
                            destinationAccount = card,
                            paymentModeLabel = null,
                            note = op.note.ifBlank { "${card.name} bill payment" },
                            attachmentUri = null,
                            timestampEpochMs = op.timestampEpochMs
                        )
                    } else {
                        localStore.addTransaction(
                            type = TransactionType.TRANSFER,
                            amount = op.amount,
                            category = "Transfer",
                            sourceAccount = funding,
                            destinationAccount = card,
                            paymentModeLabel = null,
                            note = op.note.ifBlank { "${card.name} bill payment" },
                            attachmentUri = null,
                            timestampEpochMs = op.timestampEpochMs
                        )
                    }
                    res.map { }
                }
            }

            AiOperationType.DELETE_TRANSACTION -> {
                val txId = op.targetTransactionId ?: return Result.failure(IllegalArgumentException("Transaction not specified."))
                val tx = transactions.firstOrNull { it.id == txId }
                    ?: return Result.failure(IllegalArgumentException("Target transaction was already deleted or not found."))
                if (isSignedIn && repository != null) {
                    repository.deleteTransaction(tx)
                } else {
                    localStore.deleteTransaction(tx)
                }
            }
        }
    }

    private fun findAccountByHint(accounts: List<Account>, hint: String?): Account? {
        val cleaned = hint?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return accounts.firstOrNull { it.name.equals(cleaned, ignoreCase = true) }
            ?: accounts.firstOrNull { it.name.contains(cleaned, ignoreCase = true) }
            ?: accounts.firstOrNull { cleaned.contains(it.name, ignoreCase = true) }
    }

    fun sendChatMessage(
        question: String,
        accounts: List<Account>,
        transactions: List<TransactionRecord>,
        profile: UserProfile?,
        currencySymbol: String,
        emis: List<CreditCardEmi> = emptyList(),
        bills: List<CreditCardBill> = emptyList()
    ) {
        val trimmed = question.trim()
        if (trimmed.isEmpty() || _isChatStreaming.value) return

        val priorHistory = _chatMessages.value
        val userMsg = ChatMessage(isUser = true, text = trimmed)
        val assistantMsg = ChatMessage(isUser = false, text = "", isStreaming = true)
        _chatMessages.value = priorHistory + userMsg + assistantMsg
        _isChatStreaming.value = true

        launchChatStream(
            assistantMsgId = assistantMsg.id,
            prompt = trimmed,
            priorHistory = priorHistory,
            accounts = accounts,
            transactions = transactions,
            profile = profile,
            currencySymbol = currencySymbol,
            emis = emis,
            bills = bills
        )
    }

    fun retryChatMessage(
        failedMessage: ChatMessage,
        accounts: List<Account>,
        transactions: List<TransactionRecord>,
        profile: UserProfile?,
        currencySymbol: String,
        emis: List<CreditCardEmi> = emptyList(),
        bills: List<CreditCardBill> = emptyList()
    ) {
        val prompt = failedMessage.failedPrompt?.trim().orEmpty()
        if (prompt.isEmpty() || _isChatStreaming.value) return

        val current = _chatMessages.value
        val idx = current.indexOfFirst { it.id == failedMessage.id }
        val priorHistory = if (idx > 0) current.subList(0, idx - 1).toList() else emptyList()
        _chatMessages.value = current.map { msg ->
            if (msg.id == failedMessage.id) {
                msg.copy(text = "", isStreaming = true, isError = false, isStopped = false, failedPrompt = prompt)
            } else msg
        }
        _isChatStreaming.value = true

        launchChatStream(
            assistantMsgId = failedMessage.id,
            prompt = prompt,
            priorHistory = priorHistory,
            accounts = accounts,
            transactions = transactions,
            profile = profile,
            currencySymbol = currencySymbol,
            emis = emis,
            bills = bills
        )
    }

    private fun launchChatStream(
        assistantMsgId: String,
        prompt: String,
        priorHistory: List<ChatMessage>,
        accounts: List<Account>,
        transactions: List<TransactionRecord>,
        profile: UserProfile?,
        currencySymbol: String,
        emis: List<CreditCardEmi>,
        bills: List<CreditCardBill>
    ) {
        chatJob?.cancel()
        chatJob = viewModelScope.launch {
            try {
                aiAssistant.sendMessageStream(
                    userMessage = prompt,
                    historyMessages = priorHistory,
                    accounts = accounts,
                    transactions = transactions,
                    profile = profile,
                    currencySymbol = currencySymbol,
                    emis = emis,
                    bills = bills,
                    onChunk = { accumulated ->
                        _chatMessages.value = _chatMessages.value.map { msg ->
                            if (msg.id == assistantMsgId) msg.copy(text = accumulated, isStreaming = true)
                            else msg
                        }
                    }
                ).onSuccess { reply ->
                    _chatMessages.value = _chatMessages.value.map { msg ->
                        if (msg.id == assistantMsgId) {
                            msg.copy(
                                text = reply.visibleText,
                                proposedActions = reply.proposedActions,
                                isStreaming = false,
                                isError = false,
                                failedPrompt = null
                            )
                        } else msg
                    }
                }.onFailure { err ->
                    _chatMessages.value = _chatMessages.value.map { msg ->
                        if (msg.id == assistantMsgId) {
                            msg.copy(
                                text = err.localizedMessage ?: "Failed to get a response. Please try again.",
                                isStreaming = false,
                                isError = true,
                                failedPrompt = prompt
                            )
                        } else msg
                    }
                }
            } finally {
                _isChatStreaming.value = false
            }
        }
    }

    fun toggleChatAction(messageId: String, actionId: String) {
        _chatMessages.value = _chatMessages.value.map { msg ->
            if (msg.id == messageId && !msg.actionsApplied && !msg.isApplyingActions) {
                msg.copy(
                    proposedActions = msg.proposedActions.map { op ->
                        if (op.id == actionId) op.copy(selected = !op.selected) else op
                    }
                )
            } else msg
        }
    }

    fun dismissChatActions(messageId: String) {
        _chatMessages.value = _chatMessages.value.map { msg ->
            if (msg.id == messageId && !msg.actionsApplied && !msg.isApplyingActions) {
                msg.copy(actionsDismissed = true, actionsError = null)
            } else msg
        }
    }

    fun applyChatActions(
        messageId: String,
        accounts: List<Account>,
        transactions: List<TransactionRecord>,
        bills: List<CreditCardBill>
    ) {
        val targetMsg = _chatMessages.value.firstOrNull { it.id == messageId } ?: return
        val selected = targetMsg.proposedActions.filter { it.selected }
        if (selected.isEmpty() || targetMsg.isApplyingActions || targetMsg.actionsApplied) return

        val ordered = selected.sortedBy { op ->
            when (op.operationType) {
                AiOperationType.CREATE_ACCOUNT -> 0
                AiOperationType.UPDATE_ACCOUNT -> 1
                AiOperationType.ADJUST_BALANCE -> 2
                AiOperationType.ADD_EXPENSE, AiOperationType.ADD_INCOME, AiOperationType.ADD_TRANSFER -> 3
                AiOperationType.UPDATE_TRANSACTION -> 4
                AiOperationType.ADD_EMI -> 5
                AiOperationType.PAY_BILL -> 6
                AiOperationType.DELETE_TRANSACTION -> 7
                AiOperationType.DELETE_ACCOUNT -> 8
            }
        }

        _chatMessages.value = _chatMessages.value.map { msg ->
            if (msg.id == messageId) msg.copy(isApplyingActions = true, actionsError = null) else msg
        }

        viewModelScope.launch {
            val workingAccounts = accounts.toMutableList()
            var succeeded = 0
            var failed = 0
            var firstError: String? = null

            ordered.forEach { op ->
                val result = runSingleAiOperation(op, workingAccounts, transactions, bills)
                if (result.isSuccess) {
                    succeeded++
                } else {
                    failed++
                    if (firstError == null) {
                        firstError = result.exceptionOrNull()?.localizedMessage ?: "An action failed."
                    }
                }
            }

            if (succeeded > 0) {
                val summary = buildString {
                    append("Applied $succeeded ${if (succeeded == 1) "change" else "changes"}")
                    if (failed > 0) append(" ($failed skipped)")
                }
                _feedbackMessage.value = summary
                _chatMessages.value = _chatMessages.value.map { msg ->
                    if (msg.id == messageId) {
                        msg.copy(
                            isApplyingActions = false,
                            actionsApplied = true,
                            actionsResultSummary = summary,
                            actionsError = if (failed > 0) firstError else null
                        )
                    } else msg
                }
            } else {
                _chatMessages.value = _chatMessages.value.map { msg ->
                    if (msg.id == messageId) {
                        msg.copy(
                            isApplyingActions = false,
                            actionsError = firstError ?: "Could not apply the requested changes."
                        )
                    } else msg
                }
            }
        }
    }

    fun parsePaytmStatement(
        context: Context,
        pdfUri: Uri,
        accounts: List<Account>,
        transactions: List<TransactionRecord>
    ) {
        parseImportSources(context, listOf(pdfUri), accounts, transactions)
    }

    fun parseImportSources(
        context: Context,
        uris: List<Uri>,
        accounts: List<Account>,
        transactions: List<TransactionRecord>
    ) {
        paytmParseJob?.cancel()
        paytmParseJob = viewModelScope.launch {
            _paytmImportState.value = PaytmImportUiState.Analyzing(
                if (uris.size == 1) "Preparing file..." else "Preparing ${uris.size} files..."
            )
            paytmParser.parseSources(
                context = context.applicationContext,
                uris = uris,
                existingAccounts = accounts,
                existingTransactions = transactions,
                onStatus = { status ->
                    if (_paytmImportState.value is PaytmImportUiState.Analyzing) {
                        _paytmImportState.value = PaytmImportUiState.Analyzing(status)
                    }
                }
            ).onSuccess { preview ->
                lastPaytmPreview = preview
                _paytmImportState.value = PaytmImportUiState.Review(preview)
            }.onFailure { err ->
                lastPaytmPreview = null
                _paytmImportState.value = PaytmImportUiState.Error(
                    message = err.localizedMessage ?: "Could not extract transactions from the selected files.",
                    canReturnToReview = false
                )
            }
        }
    }

    fun confirmPaytmImport(
        newAccountsToCreate: List<Pair<String, AccountType>>,
        selectedTransactions: List<PendingImportTransaction>,
        onSuccess: () -> Unit
    ) {
        if (_isSaving.value) return
        if (selectedTransactions.isEmpty()) {
            _feedbackMessage.value = "Select at least one transaction to import."
            return
        }
        viewModelScope.launch {
            _isSaving.value = true
            _paytmImportState.value = PaytmImportUiState.Importing
            val result = if (isSignedIn && repository != null) {
                repository.importBatch(newAccountsToCreate, selectedTransactions)
            } else {
                localStore.importBatch(newAccountsToCreate, selectedTransactions)
            }
            result.onSuccess { (accCount, txCount) ->
                val msg = buildString {
                    append("Imported $txCount ${if (txCount == 1) "transaction" else "transactions"}")
                    if (accCount > 0) append(" & created $accCount ${if (accCount == 1) "account" else "accounts"}")
                }
                _feedbackMessage.value = msg
                lastPaytmPreview = null
                _paytmImportState.value = PaytmImportUiState.Idle
                onSuccess()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Import failed. Please try again."
                _paytmImportState.value = PaytmImportUiState.Error(
                    message = err.localizedMessage ?: "Import failed. Your reviewed statement is saved — tap below to retry.",
                    canReturnToReview = lastPaytmPreview != null
                )
            }
            _isSaving.value = false
        }
    }

    fun processDueRecurringTransactions() {
        if (isProcessingRecurring) return
        isProcessingRecurring = true
        viewModelScope.launch {
            try {
                val res = if (isSignedIn && repository != null) {
                    repository.processDueRecurringTransactions()
                } else {
                    localStore.processDueRecurringTransactions()
                }
                res.onSuccess { postedTitles ->
                    if (postedTitles.isNotEmpty()) {
                        val preview = postedTitles.take(2).joinToString(", ")
                        val extra = if (postedTitles.size > 2) " +${postedTitles.size - 2} more" else ""
                        _feedbackMessage.value = if (postedTitles.size == 1) {
                            "Auto-posted recurring: $preview"
                        } else {
                            "Auto-posted ${postedTitles.size} recurring entries ($preview$extra)"
                        }
                    }
                }
            } finally {
                isProcessingRecurring = false
            }
        }
    }

    fun addRecurringTransaction(
        title: String,
        type: TransactionType,
        amount: Double,
        category: String,
        sourceAccount: Account,
        destinationAccount: Account? = null,
        frequency: RecurringFrequency,
        startTimestampMs: Long,
        active: Boolean = true,
        autoPost: Boolean = true,
        note: String? = null,
        postFirstNow: Boolean = false,
        onSuccess: () -> Unit = {}
    ) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            val res = if (isSignedIn && repository != null) {
                repository.addRecurringTransaction(
                    title, type, amount, category, sourceAccount, destinationAccount,
                    frequency, startTimestampMs, active, autoPost, note, postFirstNow
                )
            } else {
                localStore.addRecurringTransaction(
                    title, type, amount, category, sourceAccount, destinationAccount,
                    frequency, startTimestampMs, active, autoPost, note, postFirstNow
                )
            }
            res.onSuccess {
                _feedbackMessage.value = if (postFirstNow) {
                    "Recurring \"$title\" created & first entry posted"
                } else {
                    "Recurring \"$title\" scheduled (${frequency.label.lowercase()})"
                }
                onSuccess()
            }.onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Could not save recurring rule"
            }
            _isSaving.value = false
        }
    }

    fun updateRecurringTransaction(
        rule: RecurringTransaction,
        title: String,
        type: TransactionType,
        amount: Double,
        category: String,
        sourceAccount: Account,
        destinationAccount: Account? = null,
        frequency: RecurringFrequency,
        nextDueTimestampMs: Long,
        active: Boolean,
        autoPost: Boolean,
        note: String?,
        onSuccess: () -> Unit = {}
    ) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            val res = if (isSignedIn && repository != null) {
                repository.updateRecurringTransaction(
                    rule, title, type, amount, category, sourceAccount, destinationAccount,
                    frequency, nextDueTimestampMs, active, autoPost, note
                )
            } else {
                localStore.updateRecurringTransaction(
                    rule, title, type, amount, category, sourceAccount, destinationAccount,
                    frequency, nextDueTimestampMs, active, autoPost, note
                )
            }
            res.onSuccess {
                _feedbackMessage.value = "Updated \"$title\""
                onSuccess()
            }.onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Could not update recurring rule"
            }
            _isSaving.value = false
        }
    }

    fun toggleRecurringActive(rule: RecurringTransaction, active: Boolean) {
        viewModelScope.launch {
            val res = if (isSignedIn && repository != null) {
                repository.toggleRecurringActive(rule.id, active)
            } else {
                localStore.toggleRecurringActive(rule.id, active)
            }
            res.onSuccess {
                _feedbackMessage.value = if (active) "Resumed \"${rule.title}\"" else "Paused \"${rule.title}\""
            }.onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Could not update status"
            }
        }
    }

    fun postRecurringNow(rule: RecurringTransaction) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            val res = if (isSignedIn && repository != null) {
                repository.postRecurringNow(rule)
            } else {
                localStore.postRecurringNow(rule)
            }
            res.onSuccess {
                _feedbackMessage.value = "Posted \"${rule.title}\" & scheduled next cycle"
            }.onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Could not post recurring entry"
            }
            _isSaving.value = false
        }
    }

    fun skipRecurringOccurrence(rule: RecurringTransaction) {
        viewModelScope.launch {
            val res = if (isSignedIn && repository != null) {
                repository.skipRecurringOccurrence(rule)
            } else {
                localStore.skipRecurringOccurrence(rule)
            }
            res.onSuccess {
                _feedbackMessage.value = "Skipped cycle for \"${rule.title}\""
            }.onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Could not skip cycle"
            }
        }
    }

    fun deleteRecurringTransaction(rule: RecurringTransaction, onSuccess: () -> Unit = {}) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            val res = if (isSignedIn && repository != null) {
                repository.deleteRecurringTransaction(rule.id)
            } else {
                localStore.deleteRecurringTransaction(rule.id)
            }
            res.onSuccess {
                _feedbackMessage.value = "Deleted \"${rule.title}\""
                onSuccess()
            }.onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Could not delete recurring rule"
            }
            _isSaving.value = false
        }
    }
}
