package com.example.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.Account
import com.example.data.AccountType
import com.example.data.AiFinanceAssistant
import com.example.data.AiTransactionParser
import com.example.data.ChatMessage
import com.example.data.CreditCardBill
import com.example.data.CreditCardEmi
import com.example.data.FinLedgerRepository
import com.example.data.LocalStore
import com.example.data.ParsedTransactionDraft
import com.example.data.PaytmImportPreview
import com.example.data.PaytmPdfParser
import com.example.data.PendingImportTransaction
import com.example.data.TransactionRecord
import com.example.data.TransactionType
import com.example.data.UserProfile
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
    data object Loading : AiParseState
    data class Success(val draft: ParsedTransactionDraft) : AiParseState
    data class Error(val message: String) : AiParseState
}

sealed interface PaytmImportUiState {
    data object Idle : PaytmImportUiState
    data object Analyzing : PaytmImportUiState
    data class Review(val preview: PaytmImportPreview) : PaytmImportUiState
    data object Importing : PaytmImportUiState
    data class Error(val message: String) : PaytmImportUiState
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
        }
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun clearAiState() {
        aiParseJob?.cancel()
        aiParseJob = null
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
        _paytmImportState.value = PaytmImportUiState.Idle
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
                    _feedbackMessage.value = "Account removed"
                    onSuccess()
                }
                .onFailure {
                    _feedbackMessage.value = it.localizedMessage ?: "Failed to delete account"
                }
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
        tags: List<String> = emptyList(),
        attachmentUri: String? = null,
        timestampEpochMs: Long = System.currentTimeMillis(),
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
                    tags = tags,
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
                    tags = tags,
                    attachmentUri = attachmentUri,
                    timestampEpochMs = timestampEpochMs
                )
            }
            result.onSuccess {
                _feedbackMessage.value = "${type.label} saved"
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
        tags: List<String> = emptyList(),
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
                    tags = tags,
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
                    tags = tags,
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
        aiParseJob?.cancel()
        aiParseJob = viewModelScope.launch {
            _aiParseState.value = AiParseState.Loading
            val accountNames = accounts.map { it.name }
            aiParser.parseSentence(sentence, accountNames, currencySymbol)
                .onSuccess { draft ->
                    _aiParseState.value = AiParseState.Success(draft)
                }
                .onFailure { err ->
                    _aiParseState.value = AiParseState.Error(
                        err.localizedMessage ?: "Could not understand that sentence."
                    )
                }
        }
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

        chatJob?.cancel()
        chatJob = viewModelScope.launch {
            try {
                aiAssistant.sendMessageStream(
                    userMessage = trimmed,
                    historyMessages = priorHistory,
                    accounts = accounts,
                    transactions = transactions,
                    profile = profile,
                    currencySymbol = currencySymbol,
                    emis = emis,
                    bills = bills,
                    onChunk = { accumulated ->
                        _chatMessages.value = _chatMessages.value.map { msg ->
                            if (msg.id == assistantMsg.id) msg.copy(text = accumulated, isStreaming = true)
                            else msg
                        }
                    }
                ).onSuccess { finalText ->
                    _chatMessages.value = _chatMessages.value.map { msg ->
                        if (msg.id == assistantMsg.id) msg.copy(text = finalText, isStreaming = false)
                        else msg
                    }
                }.onFailure { err ->
                    _chatMessages.value = _chatMessages.value.map { msg ->
                        if (msg.id == assistantMsg.id) {
                            msg.copy(
                                text = err.localizedMessage ?: "Failed to get a response. Please try again.",
                                isStreaming = false,
                                isError = true
                            )
                        } else msg
                    }
                }
            } finally {
                _isChatStreaming.value = false
            }
        }
    }

    fun parsePaytmStatement(
        context: Context,
        pdfUri: Uri,
        accounts: List<Account>,
        transactions: List<TransactionRecord>
    ) {
        paytmParseJob?.cancel()
        paytmParseJob = viewModelScope.launch {
            _paytmImportState.value = PaytmImportUiState.Analyzing
            paytmParser.parsePaytmPdf(
                context = context.applicationContext,
                pdfUri = pdfUri,
                existingAccounts = accounts,
                existingTransactions = transactions
            ).onSuccess { preview ->
                _paytmImportState.value = PaytmImportUiState.Review(preview)
            }.onFailure { err ->
                _paytmImportState.value = PaytmImportUiState.Error(
                    err.localizedMessage ?: "Could not parse the Paytm PDF statement."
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
                _paytmImportState.value = PaytmImportUiState.Idle
                onSuccess()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Import failed. Please try again."
                _paytmImportState.value = PaytmImportUiState.Error(
                    err.localizedMessage ?: "Import failed. Please try again."
                )
            }
            _isSaving.value = false
        }
    }
}
