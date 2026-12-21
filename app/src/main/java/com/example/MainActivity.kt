package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.Account
import com.example.data.FinLedgerRepository
import com.example.data.LocalStore
import com.example.data.TransactionRecord
import com.example.data.TransactionType
import com.example.data.attemptAutoSignIn
import com.example.data.configureAppCheck
import com.example.data.signOutUser
import com.example.ui.components.AppTab
import com.example.ui.components.FinBottomNavBar
import com.example.ui.screens.AccountDetailScreen
import com.example.ui.screens.AccountsScreen
import com.example.ui.screens.AddAccountSheet
import com.example.ui.screens.AddTransactionScreen
import com.example.ui.screens.AiChatScreen
import com.example.ui.screens.AnalysisScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MoreScreen
import com.example.ui.screens.PaytmImportScreen
import com.example.ui.theme.FinBg
import com.example.ui.theme.FinLedgerTheme
import com.example.ui.theme.FinSurfaceElevated
import com.example.ui.theme.FinTextPrimary
import com.example.viewmodel.FinLedgerViewModel
import com.example.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

private sealed interface OverlayRoute {
    data object None : OverlayRoute
    data class AddTransaction(
        val initialType: TransactionType = TransactionType.EXPENSE,
        val initialAccountId: String? = null,
        val openAi: Boolean = false,
        val editingTransaction: TransactionRecord? = null,
        val returnToAccountId: String? = null
    ) : OverlayRoute
    data class AccountDetail(val accountId: String) : OverlayRoute
    data object AiChat : OverlayRoute
    data object PaytmImport : OverlayRoute
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // MUST run before setContent, ViewModels, or any Firebase call.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            FinLedgerTheme {
                FinLedgerRoot()
            }
        }
    }
}

@Composable
private fun FinLedgerRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth -> currentUser = auth.currentUser }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    // Silent auto sign-in for previously authorized accounts, without blocking guest usage
    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = { currentUser = Firebase.auth.currentUser },
            onUnauthenticated = {},
            scope = scope
        )
    }

    var currentTab by remember { mutableStateOf(AppTab.HOME) }
    val sessionKey = currentUser?.uid ?: "guest_local"

    key(sessionKey) {
        FinLedgerAppShell(
            sessionKey = sessionKey,
            isSignedIn = currentUser != null,
            displayName = currentUser?.displayName,
            email = currentUser?.email,
            photoUrl = currentUser?.photoUrl?.toString(),
            currentTab = currentTab,
            onTabChange = { currentTab = it },
            onAuthChanged = { currentUser = Firebase.auth.currentUser }
        )
    }
}

@Composable
private fun FinLedgerAppShell(
    sessionKey: String,
    isSignedIn: Boolean,
    displayName: String?,
    email: String?,
    photoUrl: String?,
    currentTab: AppTab,
    onTabChange: (AppTab) -> Unit,
    onAuthChanged: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val vm: FinLedgerViewModel = viewModel(
        key = sessionKey,
        factory = viewModelFactory {
            initializer {
                val appContext = context.applicationContext
                val localStore = LocalStore(appContext)
                val repo = if (isSignedIn) FinLedgerRepository(appContext) else null
                FinLedgerViewModel(
                    isSignedIn = isSignedIn,
                    localStore = localStore,
                    repository = repo
                )
            }
        }
    )

    val profileState by vm.profileState.collectAsStateWithLifecycle()
    val accountsState by vm.accountsState.collectAsStateWithLifecycle()
    val transactionsState by vm.transactionsState.collectAsStateWithLifecycle()
    val emisState by vm.emisState.collectAsStateWithLifecycle()
    val billsState by vm.billsState.collectAsStateWithLifecycle()
    val aiParseState by vm.aiParseState.collectAsStateWithLifecycle()
    val chatMessages by vm.chatMessages.collectAsStateWithLifecycle()
    val isChatStreaming by vm.isChatStreaming.collectAsStateWithLifecycle()
    val paytmImportState by vm.paytmImportState.collectAsStateWithLifecycle()
    val feedbackMessage by vm.feedbackMessage.collectAsStateWithLifecycle()
    val isSaving by vm.isSaving.collectAsStateWithLifecycle()
    val isSyncingLocal by vm.isSyncingLocal.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data
    val accounts = (accountsState as? UiState.Success)?.data.orEmpty()
    val transactions = (transactionsState as? UiState.Success)?.data.orEmpty()
    val emis = (emisState as? UiState.Success)?.data.orEmpty()
    val bills = (billsState as? UiState.Success)?.data.orEmpty()
    val currencySymbol = profile?.currencySymbol ?: "₹"
    val showBalance = profile?.showBalance ?: true

    var overlay by remember { mutableStateOf<OverlayRoute>(OverlayRoute.None) }
    var showAddAccountSheet by remember { mutableStateOf(false) }
    var editingAccount by remember { mutableStateOf<Account?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(feedbackMessage) {
        feedbackMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            vm.clearFeedback()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(FinBg)
    ) {
        when (val currentOverlay = overlay) {
            is OverlayRoute.AddTransaction -> {
                val returnOverlay = currentOverlay.returnToAccountId?.let { OverlayRoute.AccountDetail(it) } ?: OverlayRoute.None
                val editingTx = currentOverlay.editingTransaction
                AddTransactionScreen(
                    accounts = accounts,
                    currencySymbol = currencySymbol,
                    showBalance = showBalance,
                    initialType = currentOverlay.initialType,
                    initialAccountId = currentOverlay.initialAccountId,
                    editingTransaction = editingTx,
                    openAiOnStart = currentOverlay.openAi,
                    isSaving = isSaving,
                    aiParseState = aiParseState,
                    onParseWithAi = { sentence -> vm.parseWithAi(sentence, accounts, currencySymbol) },
                    onClearAiState = { vm.clearAiState() },
                    onToggleShowBalance = { vm.updatePreferences(showBalance = it) },
                    onManageAccounts = {
                        overlay = OverlayRoute.None
                        onTabChange(AppTab.ACCOUNTS)
                        showAddAccountSheet = true
                    },
                    onBack = { overlay = returnOverlay },
                    onSave = { type, amount, category, src, dst, note, tags, uri, ts ->
                        if (editingTx != null) {
                            vm.updateTransaction(
                                oldTx = editingTx,
                                type = type,
                                amount = amount,
                                category = category,
                                sourceAccount = src,
                                destinationAccount = dst,
                                note = note,
                                tags = tags,
                                attachmentUri = uri,
                                timestampEpochMs = ts,
                                onSuccess = { overlay = returnOverlay }
                            )
                        } else {
                            vm.addTransaction(
                                type = type,
                                amount = amount,
                                category = category,
                                sourceAccount = src,
                                destinationAccount = dst,
                                note = note,
                                tags = tags,
                                attachmentUri = uri,
                                timestampEpochMs = ts,
                                onSuccess = { overlay = returnOverlay }
                            )
                        }
                    }
                )
            }

            is OverlayRoute.AccountDetail -> {
                val account = accounts.firstOrNull { it.id == currentOverlay.accountId }
                if (account == null) {
                    LaunchedEffect(Unit) { overlay = OverlayRoute.None }
                } else {
                    AccountDetailScreen(
                        account = account,
                        allAccounts = accounts,
                        transactions = transactions,
                        emis = emis,
                        bills = bills,
                        currencySymbol = currencySymbol,
                        showBalance = showBalance,
                        isSaving = isSaving,
                        onBack = { overlay = OverlayRoute.None },
                        onAddTransactionClick = {
                            overlay = OverlayRoute.AddTransaction(
                                initialAccountId = account.id,
                                returnToAccountId = account.id
                            )
                        },
                        onEditAccountClick = {
                            editingAccount = account
                        },
                        onDeleteAccountClick = {
                            vm.deleteAccount(account.id) { overlay = OverlayRoute.None }
                        },
                        onAdjustBalance = { newBal, note ->
                            vm.adjustAccountBalance(account, newBal, note)
                        },
                        onEditTransaction = { tx ->
                            overlay = OverlayRoute.AddTransaction(
                                initialType = tx.transactionType,
                                initialAccountId = tx.accountId,
                                editingTransaction = tx,
                                returnToAccountId = account.id
                            )
                        },
                        onDeleteTransaction = { vm.deleteTransaction(it) },
                        onQuickTransfer = { src, dst, amt, cat, note, onDone ->
                            vm.addTransaction(
                                type = TransactionType.TRANSFER,
                                amount = amt,
                                category = cat,
                                sourceAccount = src,
                                destinationAccount = dst,
                                note = note,
                                onSuccess = onDone
                            )
                        },
                        onAddEmi = { title, total, monthly, tenure, paid, billDay, limitBlocked, rate, fee, note, onDone ->
                            vm.addEmi(
                                account = account,
                                title = title,
                                totalAmount = total,
                                monthlyInstallment = monthly,
                                tenureMonths = tenure,
                                paidMonths = paid,
                                billingDay = billDay,
                                limitBlocked = limitBlocked,
                                interestRateAnnual = rate,
                                processingFee = fee,
                                note = note,
                                onSuccess = onDone
                            )
                        },
                        onPostEmi = { emi, chargeAcc, amt, note, onDone ->
                            vm.postEmiInstallment(emi, chargeAcc, amt, note, onSuccess = onDone)
                        },
                        onCloseEmi = { emi, foreclosureAmt, payFrom ->
                            vm.closeEmi(emi, foreclosureAmt, payFrom)
                        },
                        onDeleteEmi = { vm.deleteEmi(it) },
                        onAddBill = { period, stmtMs, dueMs, totalDue, minDue, paid, note, onDone ->
                            vm.addBill(account, period, stmtMs, dueMs, totalDue, minDue, paid, note, onSuccess = onDone)
                        },
                        onPayBill = { bill, fundingAcc, amt, note, onDone ->
                            vm.payBill(bill, account, fundingAcc, amt, note, onSuccess = onDone)
                        },
                        onDeleteBill = { vm.deleteBill(it) }
                    )
                }
            }

            OverlayRoute.AiChat -> {
                AiChatScreen(
                    messages = chatMessages,
                    isStreaming = isChatStreaming,
                    transactionCount = transactions.size,
                    accountCount = accounts.size,
                    onSendMessage = { question ->
                        vm.sendChatMessage(question, accounts, transactions, profile, currencySymbol, emis, bills)
                    },
                    onClearChat = { vm.clearChat() },
                    onBack = { overlay = OverlayRoute.None }
                )
            }

            OverlayRoute.PaytmImport -> {
                PaytmImportScreen(
                    importState = paytmImportState,
                    existingAccounts = accounts,
                    currencySymbol = currencySymbol,
                    onPickPdf = { uri ->
                        vm.parsePaytmStatement(context, uri, accounts, transactions)
                    },
                    onConfirmImport = { newAccounts, selectedTxs ->
                        vm.confirmPaytmImport(newAccounts, selectedTxs) {
                            overlay = OverlayRoute.None
                        }
                    },
                    onReset = { vm.clearPaytmImportState() },
                    onBack = { overlay = OverlayRoute.None }
                )
            }

            OverlayRoute.None -> {
                Scaffold(
                    containerColor = FinBg,
                    snackbarHost = {
                        SnackbarHost(hostState = snackbarHostState) { data ->
                            Snackbar(
                                snackbarData = data,
                                containerColor = FinSurfaceElevated,
                                contentColor = FinTextPrimary
                            )
                        }
                    },
                    bottomBar = {
                        FinBottomNavBar(
                            currentTab = currentTab,
                            onTabSelected = onTabChange,
                            onAddClick = { overlay = OverlayRoute.AddTransaction() }
                        )
                    }
                ) { innerPadding ->
                    when (currentTab) {
                        AppTab.HOME -> HomeScreen(
                            userName = displayName,
                            profile = profile,
                            accounts = accounts,
                            transactions = transactions,
                            onQuickAdd = { type, openAi ->
                                overlay = OverlayRoute.AddTransaction(initialType = type, openAi = openAi)
                            },
                            onOpenAccount = { acc ->
                                overlay = OverlayRoute.AccountDetail(acc.id)
                            },
                            onOpenAiChat = {
                                overlay = OverlayRoute.AiChat
                            },
                            onOpenPaytmImport = {
                                vm.clearPaytmImportState()
                                overlay = OverlayRoute.PaytmImport
                            },
                            onToggleShowBalance = { vm.updatePreferences(showBalance = it) },
                            onEditTransaction = { tx ->
                                overlay = OverlayRoute.AddTransaction(
                                    initialType = tx.transactionType,
                                    initialAccountId = tx.accountId,
                                    editingTransaction = tx
                                )
                            },
                            onDeleteTransaction = { vm.deleteTransaction(it) },
                            onSeeAllAccounts = { onTabChange(AppTab.ACCOUNTS) },
                            contentPadding = innerPadding
                        )

                        AppTab.ANALYSIS -> AnalysisScreen(
                            profile = profile,
                            transactions = transactions,
                            contentPadding = innerPadding
                        )

                        AppTab.ACCOUNTS -> AccountsScreen(
                            isSignedIn = isSignedIn,
                            userEmail = email,
                            isSyncingLocal = isSyncingLocal,
                            localTxCount = transactions.size,
                            profile = profile,
                            accounts = accounts,
                            emis = emis,
                            bills = bills,
                            transactions = transactions,
                            onSignInSuccess = onAuthChanged,
                            onAddAccountClick = { showAddAccountSheet = true },
                            onImportPaytmClick = {
                                vm.clearPaytmImportState()
                                overlay = OverlayRoute.PaytmImport
                            },
                            onAccountClick = { acc -> overlay = OverlayRoute.AccountDetail(acc.id) },
                            onToggleShowBalance = { vm.updatePreferences(showBalance = it) },
                            contentPadding = innerPadding
                        )

                        AppTab.MORE -> MoreScreen(
                            isSignedIn = isSignedIn,
                            displayName = displayName,
                            email = email,
                            photoUrl = photoUrl,
                            profile = profile,
                            transactions = transactions,
                            onSignInSuccess = onAuthChanged,
                            onUpdateCurrency = { vm.updatePreferences(currencySymbol = it) },
                            onToggleShowBalance = { vm.updatePreferences(showBalance = it) },
                            onUpdateBudget = { vm.updatePreferences(monthlyBudget = it) },
                            onOpenAiChat = { overlay = OverlayRoute.AiChat },
                            onOpenPaytmImport = {
                                vm.clearPaytmImportState()
                                overlay = OverlayRoute.PaytmImport
                            },
                            onSignOut = {
                                signOutUser(credentialManager, scope, onSignOutComplete = onAuthChanged)
                            },
                            contentPadding = innerPadding
                        )
                    }
                }
            }
        }

        if (showAddAccountSheet || editingAccount != null) {
            val activeEdit = editingAccount
            AddAccountSheet(
                currencySymbol = currencySymbol,
                isSaving = isSaving,
                editingAccount = activeEdit,
                onDismiss = {
                    showAddAccountSheet = false
                    editingAccount = null
                },
                onSave = { name, type, balance, modes, creditLimit, dueDay, statementDay, emiAmount, counterparty ->
                    if (activeEdit != null) {
                        vm.updateAccount(
                            accountId = activeEdit.id,
                            name = name,
                            type = type,
                            linkedPaymentModes = modes,
                            creditLimit = creditLimit,
                            dueDay = dueDay,
                            statementDay = statementDay,
                            emiAmount = emiAmount,
                            counterparty = counterparty,
                            onSuccess = {
                                showAddAccountSheet = false
                                editingAccount = null
                            }
                        )
                    } else {
                        vm.addAccount(
                            name = name,
                            type = type,
                            initialBalance = balance,
                            linkedPaymentModes = modes,
                            creditLimit = creditLimit,
                            dueDay = dueDay,
                            statementDay = statementDay,
                            emiAmount = emiAmount,
                            counterparty = counterparty,
                            onSuccess = {
                                showAddAccountSheet = false
                                editingAccount = null
                            }
                        )
                    }
                }
            )
        }

        if (overlay != OverlayRoute.None) {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = FinSurfaceElevated,
                    contentColor = FinTextPrimary
                )
            }
        }
    }
}
