package com.example

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
import com.example.data.isRecurringDue
import com.example.data.signOutUser
import com.example.notifications.AutoDetectNotificationHelper
import com.example.notifications.DetectedTransactionAlert
import com.example.notifications.PaymentAlertParser
import com.example.security.AppLockManager
import com.example.security.DeviceLockCapability
import com.example.ui.components.AppTab
import com.example.ui.components.FinBottomNavBar
import com.example.ui.screens.AccountDetailScreen
import com.example.ui.screens.AccountsScreen
import com.example.ui.screens.AddAccountSheet
import com.example.ui.screens.AddTransactionScreen
import com.example.ui.screens.AiChatScreen
import com.example.ui.screens.AiQuickLogSheet
import com.example.ui.screens.AllTransactionsScreen
import com.example.ui.screens.AnalysisScreen
import com.example.ui.screens.AppLockScreen
import com.example.ui.screens.AutoDetectScreen
import com.example.data.AiModelRuntime
import com.example.data.findAiModelOption
import com.example.data.todayDateKey
import com.example.ui.screens.AiModelsScreen
import com.example.ui.screens.AppUpdatesScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MoreScreen
import com.example.ui.screens.PaytmImportScreen
import com.example.ui.screens.RecurringTransactionsScreen
import com.example.update.AppUpdateInfo
import com.example.update.AppUpdateManager
import com.example.update.AppUpdateUiState
import com.example.update.UpdateSettings
import com.example.widget.WidgetActions
import com.example.widget.WidgetDataStore
import com.example.widget.computeWidgetSnapshot
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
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
        val copyFromTransaction: TransactionRecord? = null,
        val prefillAlert: DetectedTransactionAlert? = null,
        val returnToAccountId: String? = null,
        val returnToAllTransactions: OverlayRoute.AllTransactions? = null,
        val returnToAutoDetect: Boolean = false
    ) : OverlayRoute
    data class AccountDetail(val accountId: String) : OverlayRoute
    data class AllTransactions(
        val initialCategory: String? = null,
        val initialType: TransactionType? = null
    ) : OverlayRoute
    data object AiChat : OverlayRoute
    data object AiModels : OverlayRoute
    data object PaytmImport : OverlayRoute
    data object Recurring : OverlayRoute
    data object AutoDetect : OverlayRoute
    data object AppUpdates : OverlayRoute
}

class MainActivity : FragmentActivity() {
    private val pendingDetectedAlertId = mutableStateOf<String?>(null)
    private val pendingWidgetAction = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // MUST run before setContent, ViewModels, or any Firebase call.
        configureAppCheck(this, intent)
        AutoDetectNotificationHelper.ensureChannel(this)
        extractDetectedAlertId(intent)
        extractWidgetAction(intent)

        enableEdgeToEdge()
        setContent {
            FinLedgerTheme {
                FinLedgerRoot(
                    activity = this,
                    pendingDetectedAlertId = pendingDetectedAlertId.value,
                    onConsumeDetectedAlertId = { pendingDetectedAlertId.value = null },
                    pendingWidgetAction = pendingWidgetAction.value,
                    onConsumeWidgetAction = { pendingWidgetAction.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractDetectedAlertId(intent)
        extractWidgetAction(intent)
    }

    private fun extractDetectedAlertId(intent: Intent?) {
        val alertId = intent?.getStringExtra(AutoDetectNotificationHelper.EXTRA_DETECTED_ALERT_ID)
        if (!alertId.isNullOrBlank()) {
            pendingDetectedAlertId.value = alertId
            intent.removeExtra(AutoDetectNotificationHelper.EXTRA_DETECTED_ALERT_ID)
        }
    }

    private fun extractWidgetAction(intent: Intent?) {
        val action = intent?.getStringExtra(WidgetActions.EXTRA_WIDGET_ACTION)
        if (!action.isNullOrBlank()) {
            pendingWidgetAction.value = action
            intent.removeExtra(WidgetActions.EXTRA_WIDGET_ACTION)
        }
    }
}

@Composable
private fun FinLedgerRoot(
    activity: FragmentActivity,
    pendingDetectedAlertId: String?,
    onConsumeDetectedAlertId: () -> Unit,
    pendingWidgetAction: String?,
    onConsumeWidgetAction: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val credentialManager = remember { CredentialManager.create(context) }
    val appLockStore = remember { LocalStore(context.applicationContext) }

    val appLockEnabled by appLockStore.appLockEnabledFlow.collectAsStateWithLifecycle(initialValue = null)
    var isAppUnlocked by remember { mutableStateOf(false) }
    var hasInitializedLock by remember { mutableStateOf(false) }
    var appLockError by remember { mutableStateOf<String?>(null) }
    var appLockStatusMessage by remember { mutableStateOf<String?>(null) }
    var lastBackgroundedAtMs by remember { mutableStateOf(0L) }
    var pendingEnableLock by remember { mutableStateOf(false) }

    val legacyCredentialLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            if (pendingEnableLock) {
                pendingEnableLock = false
                appLockStatusMessage = null
                isAppUnlocked = true
                scope.launch { appLockStore.setAppLockEnabled(true) }
            } else {
                appLockError = null
                isAppUnlocked = true
            }
        } else {
            if (pendingEnableLock) {
                pendingEnableLock = false
                appLockStatusMessage = "Authentication cancelled. App Lock was not enabled."
            } else {
                appLockError = "Authentication cancelled."
            }
        }
    }

    val triggerUnlockPrompt: () -> Unit = {
        appLockError = null
        AppLockManager.authenticate(
            activity = activity,
            title = "Unlock FinLedger",
            subtitle = "Use your fingerprint, face, or device PIN",
            onSuccess = {
                appLockError = null
                isAppUnlocked = true
            },
            onError = { msg ->
                appLockError = msg
            },
            onCancelled = {
                appLockError = null
            },
            onLaunchLegacyCredentialIntent = { intent ->
                legacyCredentialLauncher.launch(intent)
            }
        )
    }

    LaunchedEffect(appLockEnabled) {
        when (appLockEnabled) {
            true -> {
                if (!hasInitializedLock) {
                    hasInitializedLock = true
                    isAppUnlocked = false
                    triggerUnlockPrompt()
                }
            }
            false -> {
                hasInitializedLock = true
                isAppUnlocked = true
                appLockError = null
            }
            null -> Unit
        }
    }

    DisposableEffect(lifecycleOwner, appLockEnabled) {
        val observer = LifecycleEventObserver { _, event ->
            if (appLockEnabled == true) {
                when (event) {
                    Lifecycle.Event.ON_STOP -> {
                        if (!pendingEnableLock) {
                            lastBackgroundedAtMs = System.currentTimeMillis()
                        }
                    }
                    Lifecycle.Event.ON_START -> {
                        val elapsed = System.currentTimeMillis() - lastBackgroundedAtMs
                        if (lastBackgroundedAtMs > 0L && elapsed > 5_000L && isAppUnlocked) {
                            isAppUnlocked = false
                            triggerUnlockPrompt()
                        }
                    }
                    else -> Unit
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val onToggleAppLock: (Boolean) -> Unit = { enable ->
        appLockStatusMessage = null
        if (!enable) {
            scope.launch { appLockStore.setAppLockEnabled(false) }
        } else {
            when (val capability = AppLockManager.checkCapability(context)) {
                is DeviceLockCapability.Unavailable -> {
                    appLockStatusMessage = capability.reason
                }
                DeviceLockCapability.Available -> {
                    pendingEnableLock = true
                    AppLockManager.authenticate(
                        activity = activity,
                        title = "Enable App Lock",
                        subtitle = "Confirm your fingerprint or device PIN",
                        onSuccess = {
                            pendingEnableLock = false
                            appLockStatusMessage = null
                            isAppUnlocked = true
                            scope.launch { appLockStore.setAppLockEnabled(true) }
                        },
                        onError = { msg ->
                            pendingEnableLock = false
                            appLockStatusMessage = msg
                        },
                        onCancelled = {
                            pendingEnableLock = false
                        },
                        onLaunchLegacyCredentialIntent = { intent ->
                            legacyCredentialLauncher.launch(intent)
                        }
                    )
                }
            }
        }
    }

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

    Box(modifier = Modifier.fillMaxSize().background(FinBg)) {
        if (appLockEnabled != null) {
            key(sessionKey) {
                FinLedgerAppShell(
                    sessionKey = sessionKey,
                    isSignedIn = currentUser != null,
                    displayName = currentUser?.displayName,
                    email = currentUser?.email,
                    photoUrl = currentUser?.photoUrl?.toString(),
                    currentTab = currentTab,
                    appLockEnabled = appLockEnabled == true,
                    appLockStatusMessage = appLockStatusMessage,
                    onToggleAppLock = onToggleAppLock,
                    pendingDetectedAlertId = pendingDetectedAlertId,
                    onConsumeDetectedAlertId = onConsumeDetectedAlertId,
                    pendingWidgetAction = if (isAppUnlocked) pendingWidgetAction else null,
                    onConsumeWidgetAction = onConsumeWidgetAction,
                    onTabChange = { currentTab = it },
                    onAuthChanged = { currentUser = Firebase.auth.currentUser }
                )
            }
        }

        if (appLockEnabled == true && !isAppUnlocked) {
            AppLockScreen(
                errorMessage = appLockError,
                onUnlockClick = triggerUnlockPrompt
            )
        }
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
    appLockEnabled: Boolean,
    appLockStatusMessage: String?,
    onToggleAppLock: (Boolean) -> Unit,
    pendingDetectedAlertId: String?,
    onConsumeDetectedAlertId: () -> Unit,
    pendingWidgetAction: String?,
    onConsumeWidgetAction: () -> Unit,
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
    val recurringState by vm.recurringState.collectAsStateWithLifecycle()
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
    val recurringRules = (recurringState as? UiState.Success)?.data.orEmpty()
    val currencySymbol = profile?.currencySymbol ?: "₹"
    val showBalance = profile?.showBalance ?: true

    val lifecycleOwner = LocalLifecycleOwner.current
    val autoDetectStore = remember { LocalStore(context.applicationContext) }
    LaunchedEffect(autoDetectStore) {
        AiModelRuntime.attachStore(autoDetectStore)
    }
    val aiModelPrefs by AiModelRuntime.preferences.collectAsStateWithLifecycle()
    val aiModelUsageMap by AiModelRuntime.usageMap.collectAsStateWithLifecycle()
    val aiLastFallback by AiModelRuntime.lastFallbackMessage.collectAsStateWithLifecycle()
    val savedVoiceRecordings by vm.savedVoiceRecordings.collectAsStateWithLifecycle()
    val autoDetectEnabled by autoDetectStore.autoDetectEnabledFlow.collectAsStateWithLifecycle(initialValue = false)
    val pendingDetectedAlerts by autoDetectStore.pendingDetectedFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val updateSettings by autoDetectStore.updateSettingsFlow.collectAsStateWithLifecycle(initialValue = UpdateSettings())
    var appUpdateState by remember { mutableStateOf<AppUpdateUiState>(AppUpdateUiState.Idle) }
    var activeDownloadJob by remember { mutableStateOf<Job?>(null) }
    var didRunAutoUpdateCheck by remember { mutableStateOf(false) }
    var listenerEnabled by remember {
        mutableStateOf(AutoDetectNotificationHelper.isNotificationListenerEnabled(context))
    }

    DisposableEffect(lifecycleOwner, vm, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) {
                vm.processDueRecurringTransactions()
            }
            if (event == Lifecycle.Event.ON_RESUME) {
                listenerEnabled = AutoDetectNotificationHelper.isNotificationListenerEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var overlay by remember { mutableStateOf<OverlayRoute>(OverlayRoute.None) }
    var showAddAccountSheet by remember { mutableStateOf(false) }
    var showHomeAiSheet by remember { mutableStateOf(false) }
    var editingAccount by remember { mutableStateOf<Account?>(null) }

    LaunchedEffect(
        accountsState,
        transactionsState,
        billsState,
        recurringState,
        profileState,
        pendingDetectedAlerts.size
    ) {
        if (accountsState is UiState.Success && transactionsState is UiState.Success) {
            val snap = computeWidgetSnapshot(
                profile = (profileState as? UiState.Success)?.data,
                accounts = (accountsState as UiState.Success).data,
                transactions = (transactionsState as UiState.Success).data,
                bills = (billsState as? UiState.Success)?.data.orEmpty(),
                recurringRules = (recurringState as? UiState.Success)?.data.orEmpty(),
                pendingAlertCount = pendingDetectedAlerts.size
            )
            WidgetDataStore.syncFromApp(context.applicationContext, snap)
        }
    }

    LaunchedEffect(pendingWidgetAction) {
        val action = pendingWidgetAction ?: return@LaunchedEffect
        when (action) {
            WidgetActions.NAV_EXPENSE -> {
                showHomeAiSheet = false
                overlay = OverlayRoute.AddTransaction(initialType = TransactionType.EXPENSE)
            }
            WidgetActions.NAV_INCOME -> {
                showHomeAiSheet = false
                overlay = OverlayRoute.AddTransaction(initialType = TransactionType.INCOME)
            }
            WidgetActions.NAV_TRANSFER -> {
                showHomeAiSheet = false
                overlay = OverlayRoute.AddTransaction(initialType = TransactionType.TRANSFER)
            }
            WidgetActions.NAV_AI_VOICE -> {
                overlay = OverlayRoute.None
                onTabChange(AppTab.HOME)
                vm.clearAiState()
                showHomeAiSheet = true
            }
            WidgetActions.NAV_RECURRING -> {
                showHomeAiSheet = false
                overlay = OverlayRoute.Recurring
            }
            WidgetActions.NAV_AUTO_DETECT -> {
                showHomeAiSheet = false
                overlay = OverlayRoute.AutoDetect
            }
            WidgetActions.NAV_ACCOUNTS -> {
                showHomeAiSheet = false
                overlay = OverlayRoute.None
                onTabChange(AppTab.ACCOUNTS)
            }
            WidgetActions.NAV_HOME -> {
                showHomeAiSheet = false
                overlay = OverlayRoute.None
                onTabChange(AppTab.HOME)
            }
        }
        onConsumeWidgetAction()
    }

    LaunchedEffect(pendingDetectedAlertId, pendingDetectedAlerts) {
        val targetId = pendingDetectedAlertId ?: return@LaunchedEffect
        val matched = pendingDetectedAlerts.firstOrNull { it.id == targetId }
        if (matched != null) {
            overlay = OverlayRoute.AddTransaction(
                initialType = matched.transactionType,
                prefillAlert = matched
            )
            onConsumeDetectedAlertId()
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(feedbackMessage) {
        feedbackMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            vm.clearFeedback()
        }
    }

    val runUpdateCheck: (UpdateSettings, Boolean) -> Unit = { settingsToUse, silent ->
        if (settingsToUse.sourceValue.isBlank()) {
            if (!silent) {
                appUpdateState = AppUpdateUiState.Error("Enter your GitHub repo or Update JSON URL first.")
            }
        } else {
            if (!silent) appUpdateState = AppUpdateUiState.Checking
            scope.launch {
                val res = AppUpdateManager.checkForUpdate(settingsToUse)
                res.onSuccess { info ->
                    autoDetectStore.markUpdateCheckedNow(System.currentTimeMillis())
                    if (info == null) {
                        if (!silent) {
                            appUpdateState = AppUpdateUiState.UpToDate("v${AppUpdateManager.currentVersionName()}")
                        }
                    } else if (AppUpdateManager.isUpdateNewer(info)) {
                        appUpdateState = AppUpdateUiState.UpdateAvailable(info)
                    } else if (!silent) {
                        appUpdateState = AppUpdateUiState.UpToDate(info.versionName)
                    }
                }.onFailure { err ->
                    if (!silent) {
                        appUpdateState = AppUpdateUiState.Error(err.localizedMessage ?: "Could not check for updates.")
                    }
                }
            }
        }
    }

    val startApkDownload: (AppUpdateInfo) -> Unit = { info ->
        activeDownloadJob?.cancel()
        appUpdateState = AppUpdateUiState.Downloading(
            info = info,
            bytesDownloaded = 0L,
            totalBytes = info.expectedSizeBytes
        )
        activeDownloadJob = scope.launch {
            val res = AppUpdateManager.downloadAndVerifyApk(
                context = context.applicationContext,
                info = info,
                onProgress = { downloaded, total ->
                    appUpdateState = AppUpdateUiState.Downloading(
                        info = info,
                        bytesDownloaded = downloaded,
                        totalBytes = total
                    )
                }
            )
            res.onSuccess { readyState ->
                appUpdateState = readyState
            }.onFailure { err ->
                appUpdateState = AppUpdateUiState.Error(err.localizedMessage ?: "Failed to download update APK.")
            }
            activeDownloadJob = null
        }
    }

    LaunchedEffect(updateSettings.sourceValue, updateSettings.autoCheckOnLaunch) {
        if (!didRunAutoUpdateCheck &&
            updateSettings.autoCheckOnLaunch &&
            updateSettings.sourceValue.isNotBlank()
        ) {
            didRunAutoUpdateCheck = true
            val ageMs = System.currentTimeMillis() - updateSettings.lastCheckedAtMs
            if (ageMs >= 24L * 60L * 60L * 1000L) {
                runUpdateCheck(updateSettings, true)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(FinBg)
    ) {
        AnimatedContent(
            targetState = overlay,
            transitionSpec = {
                val targetIsAdd = targetState is OverlayRoute.AddTransaction
                val initialIsAdd = initialState is OverlayRoute.AddTransaction
                val enteringOverlay = initialState == OverlayRoute.None && targetState != OverlayRoute.None
                val exitingOverlay = initialState != OverlayRoute.None && targetState == OverlayRoute.None
                when {
                    enteringOverlay && targetIsAdd -> {
                        (slideInVertically(tween(300, easing = FastOutSlowInEasing)) { it / 6 } +
                            fadeIn(tween(240))) togetherWith
                            (fadeOut(tween(180)) + scaleOut(tween(260), targetScale = 0.97f))
                    }
                    exitingOverlay && initialIsAdd -> {
                        (fadeIn(tween(220)) + scaleIn(tween(260), initialScale = 0.97f)) togetherWith
                            (slideOutVertically(tween(260, easing = FastOutSlowInEasing)) { it / 6 } +
                                fadeOut(tween(200)))
                    }
                    enteringOverlay -> {
                        (slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { it / 5 } +
                            fadeIn(tween(240))) togetherWith
                            (slideOutHorizontally(tween(280, easing = FastOutSlowInEasing)) { -it / 10 } +
                                fadeOut(tween(180)))
                    }
                    exitingOverlay -> {
                        (slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { -it / 10 } +
                            fadeIn(tween(220))) togetherWith
                            (slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { it / 5 } +
                                fadeOut(tween(180)))
                    }
                    else -> {
                        fadeIn(tween(220)) togetherWith fadeOut(tween(180))
                    }
                }
            },
            label = "overlay_route_transition"
        ) { currentOverlay ->
        when (currentOverlay) {
            is OverlayRoute.AddTransaction -> {
                val returnOverlay = when {
                    currentOverlay.returnToAccountId != null -> OverlayRoute.AccountDetail(currentOverlay.returnToAccountId)
                    currentOverlay.returnToAllTransactions != null -> currentOverlay.returnToAllTransactions
                    currentOverlay.returnToAutoDetect -> OverlayRoute.AutoDetect
                    else -> OverlayRoute.None
                }
                val editingTx = currentOverlay.editingTransaction
                val copyFromTx = currentOverlay.copyFromTransaction
                val prefillAlert = currentOverlay.prefillAlert
                AddTransactionScreen(
                    accounts = accounts,
                    recentTransactions = transactions,
                    currencySymbol = currencySymbol,
                    showBalance = showBalance,
                    initialType = currentOverlay.initialType,
                    initialAccountId = currentOverlay.initialAccountId,
                    editingTransaction = editingTx,
                    copyFromTransaction = copyFromTx,
                    prefillAlert = prefillAlert,
                    openAiOnStart = currentOverlay.openAi,
                    isSaving = isSaving,
                    aiParseState = aiParseState,
                    savedVoiceRecordings = savedVoiceRecordings,
                    onAnalyzeAi = { clip, text ->
                        vm.analyzeVoiceOrText(clip, text, accounts, transactions, bills, currencySymbol)
                    },
                    onSaveNewVoiceClip = { clip ->
                        vm.saveVoiceClipToHistory(context.applicationContext, clip)
                    },
                    onDeleteSavedVoiceRecording = { rec ->
                        vm.deleteSavedVoiceRecording(rec)
                    },
                    onRetryAi = {
                        vm.retryLastVoiceAnalysis(accounts, transactions, bills, currencySymbol)
                    },
                    onTogglePlanOp = { vm.togglePlanOperation(it) },
                    onUpdatePlanOp = { vm.updatePlanOperation(it) },
                    onSetAllPlanOpsSelected = { vm.setAllPlanOperationsSelected(it) },
                    onExecuteAiPlan = { ops ->
                        vm.executeAiPlan(ops, accounts, transactions, bills) {
                            overlay = returnOverlay
                        }
                    },
                    onUsePlanOpInForm = { vm.useSingleOperationInForm(it) },
                    onOpenAiChat = { overlay = OverlayRoute.AiChat },
                    onClearAiState = { vm.clearAiState() },
                    onToggleShowBalance = { vm.updatePreferences(showBalance = it) },
                    onManageAccounts = {
                        overlay = OverlayRoute.None
                        onTabChange(AppTab.ACCOUNTS)
                        showAddAccountSheet = true
                    },
                    onBack = { overlay = returnOverlay },
                    onSave = { type, amount, category, src, dst, note, uri, ts, repeatFrequency ->
                        if (editingTx != null) {
                            vm.updateTransaction(
                                oldTx = editingTx,
                                type = type,
                                amount = amount,
                                category = category,
                                sourceAccount = src,
                                destinationAccount = dst,
                                note = note,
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
                                attachmentUri = uri,
                                timestampEpochMs = ts,
                                repeatFrequency = repeatFrequency,
                                onSuccess = {
                                    if (prefillAlert != null) {
                                        AutoDetectNotificationHelper.cancelNotification(context, prefillAlert.id)
                                        scope.launch {
                                            autoDetectStore.dismissPendingDetectedAlert(prefillAlert.id)
                                        }
                                    }
                                    overlay = returnOverlay
                                }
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
                        onCopyTransaction = { tx ->
                            overlay = OverlayRoute.AddTransaction(
                                initialType = tx.transactionType,
                                initialAccountId = tx.accountId,
                                copyFromTransaction = tx,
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
                    currencySymbol = currencySymbol,
                    onSendMessage = { question ->
                        vm.sendChatMessage(question, accounts, transactions, profile, currencySymbol, emis, bills)
                    },
                    onRetryMessage = { failed ->
                        vm.retryChatMessage(failed, accounts, transactions, profile, currencySymbol, emis, bills)
                    },
                    onToggleAction = { msgId, actionId ->
                        vm.toggleChatAction(msgId, actionId)
                    },
                    onApplyActions = { msgId ->
                        vm.applyChatActions(msgId, accounts, transactions, bills)
                    },
                    onDismissActions = { msgId ->
                        vm.dismissChatActions(msgId)
                    },
                    onStopStreaming = { vm.stopChatStreaming() },
                    onClearChat = { vm.clearChat() },
                    onBack = { overlay = OverlayRoute.None }
                )
            }

            OverlayRoute.AiModels -> {
                AiModelsScreen(
                    preferences = aiModelPrefs,
                    usageMap = aiModelUsageMap,
                    lastFallbackMessage = aiLastFallback,
                    onSelectModel = { AiModelRuntime.updatePreferences(selectedModelId = it) },
                    onSelectThinkingPreset = { AiModelRuntime.updatePreferences(thinkingPreset = it) },
                    onToggleAutoFallback = { AiModelRuntime.updatePreferences(autoFallbackEnabled = it) },
                    onDismissFallbackNotice = { AiModelRuntime.clearFallbackNotice() },
                    onResetUsageCounters = { AiModelRuntime.resetAllUsageCounters() },
                    onBack = { overlay = OverlayRoute.None }
                )
            }

            is OverlayRoute.AllTransactions -> {
                AllTransactionsScreen(
                    transactions = transactions,
                    accounts = accounts,
                    currencySymbol = currencySymbol,
                    showBalance = showBalance,
                    initialCategory = currentOverlay.initialCategory,
                    initialType = currentOverlay.initialType,
                    onEditTransaction = { tx ->
                        overlay = OverlayRoute.AddTransaction(
                            initialType = tx.transactionType,
                            initialAccountId = tx.accountId,
                            editingTransaction = tx,
                            returnToAllTransactions = currentOverlay
                        )
                    },
                    onCopyTransaction = { tx ->
                        overlay = OverlayRoute.AddTransaction(
                            initialType = tx.transactionType,
                            initialAccountId = tx.accountId,
                            copyFromTransaction = tx,
                            returnToAllTransactions = currentOverlay
                        )
                    },
                    onDeleteTransaction = { vm.deleteTransaction(it) },
                    onAddTransactionClick = {
                        overlay = OverlayRoute.AddTransaction(returnToAllTransactions = currentOverlay)
                    },
                    onBack = { overlay = OverlayRoute.None }
                )
            }

            OverlayRoute.PaytmImport -> {
                PaytmImportScreen(
                    importState = paytmImportState,
                    existingAccounts = accounts,
                    currencySymbol = currencySymbol,
                    onPickSources = { uris ->
                        vm.parseImportSources(context, uris, accounts, transactions)
                    },
                    onConfirmImport = { newAccounts, selectedTxs ->
                        vm.confirmPaytmImport(newAccounts, selectedTxs) {
                            overlay = OverlayRoute.None
                        }
                    },
                    onReturnToReview = { vm.returnToPaytmReview() },
                    onReset = { vm.clearPaytmImportState() },
                    onBack = { overlay = OverlayRoute.None }
                )
            }

            OverlayRoute.Recurring -> {
                RecurringTransactionsScreen(
                    rules = recurringRules,
                    accounts = accounts,
                    transactions = transactions,
                    currencySymbol = currencySymbol,
                    showBalance = showBalance,
                    isSaving = isSaving,
                    onToggleShowBalance = { vm.updatePreferences(showBalance = it) },
                    onManageAccounts = {
                        overlay = OverlayRoute.None
                        onTabChange(AppTab.ACCOUNTS)
                        showAddAccountSheet = true
                    },
                    onAddRule = { title, type, amount, category, src, dst, freq, startMs, active, autoPost, note, postFirstNow, onDone ->
                        vm.addRecurringTransaction(
                            title = title,
                            type = type,
                            amount = amount,
                            category = category,
                            sourceAccount = src,
                            destinationAccount = dst,
                            frequency = freq,
                            startTimestampMs = startMs,
                            active = active,
                            autoPost = autoPost,
                            note = note,
                            postFirstNow = postFirstNow,
                            onSuccess = onDone
                        )
                    },
                    onUpdateRule = { rule, title, type, amount, category, src, dst, freq, nextDueMs, active, autoPost, note, onDone ->
                        vm.updateRecurringTransaction(
                            rule = rule,
                            title = title,
                            type = type,
                            amount = amount,
                            category = category,
                            sourceAccount = src,
                            destinationAccount = dst,
                            frequency = freq,
                            nextDueTimestampMs = nextDueMs,
                            active = active,
                            autoPost = autoPost,
                            note = note,
                            onSuccess = onDone
                        )
                    },
                    onToggleActive = { rule, active -> vm.toggleRecurringActive(rule, active) },
                    onPostNow = { rule -> vm.postRecurringNow(rule) },
                    onSkip = { rule -> vm.skipRecurringOccurrence(rule) },
                    onDelete = { rule, onDone -> vm.deleteRecurringTransaction(rule, onDone) },
                    onBack = { overlay = OverlayRoute.None }
                )
            }

            OverlayRoute.AutoDetect -> {
                AutoDetectScreen(
                    autoDetectEnabled = autoDetectEnabled,
                    pendingAlerts = pendingDetectedAlerts,
                    accounts = accounts,
                    currencySymbol = currencySymbol,
                    onToggleEnabled = { enabled ->
                        scope.launch { autoDetectStore.setAutoDetectEnabled(enabled) }
                    },
                    onReviewAlert = { alert ->
                        overlay = OverlayRoute.AddTransaction(
                            initialType = alert.transactionType,
                            prefillAlert = alert,
                            returnToAutoDetect = true
                        )
                    },
                    onDismissAlert = { alert ->
                        AutoDetectNotificationHelper.cancelNotification(context, alert.id)
                        scope.launch { autoDetectStore.dismissPendingDetectedAlert(alert.id) }
                    },
                    onClearAllAlerts = {
                        pendingDetectedAlerts.forEach {
                            AutoDetectNotificationHelper.cancelNotification(context, it.id)
                        }
                        scope.launch { autoDetectStore.clearAllPendingDetectedAlerts() }
                    },
                    onSimulateAlert = { sourceApp, text, onResult ->
                        val parsed = PaymentAlertParser.parse(
                            title = sourceApp,
                            body = text,
                            packageName = "",
                            sourceAppLabel = sourceApp,
                            timestampEpochMs = System.currentTimeMillis()
                        )
                        if (parsed == null) {
                            onResult("No payment transaction detected in that text (check for amount + debit/credit words).")
                        } else {
                            scope.launch {
                                val added = autoDetectStore.addPendingDetectedAlert(parsed)
                                if (added) {
                                    val notified = AutoDetectNotificationHelper.showDetectedTransactionNotification(
                                        context = context,
                                        alert = parsed,
                                        currencySymbol = currencySymbol
                                    )
                                    onResult(
                                        if (notified) "Detected & notification sent! Check your status bar or Waiting to review."
                                        else "Detected & added to Waiting to review (allow notifications for banner alerts)."
                                    )
                                } else {
                                    onResult("Duplicate alert skipped (same type & amount within 3 minutes).")
                                }
                            }
                        }
                    },
                    onBack = { overlay = OverlayRoute.None }
                )
            }

            OverlayRoute.AppUpdates -> {
                AppUpdatesScreen(
                    settings = updateSettings,
                    updateState = appUpdateState,
                    onSaveSettings = { newSettings ->
                        scope.launch { autoDetectStore.saveUpdateSettings(newSettings) }
                    },
                    onCheckNow = { targetSettings ->
                        runUpdateCheck(targetSettings, false)
                    },
                    onDownloadUpdate = { info ->
                        startApkDownload(info)
                    },
                    onCancelDownload = {
                        activeDownloadJob?.cancel()
                        activeDownloadJob = null
                        val current = appUpdateState
                        appUpdateState = if (current is AppUpdateUiState.Downloading) {
                            AppUpdateUiState.UpdateAvailable(current.info)
                        } else {
                            AppUpdateUiState.Idle
                        }
                    },
                    onInstallApk = { apkPath ->
                        AppUpdateManager.launchApkInstaller(context, apkPath).onFailure { err ->
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    err.localizedMessage ?: "Could not open Android package installer."
                                )
                            }
                        }
                    },
                    onClearCachedApk = {
                        AppUpdateManager.clearCachedUpdateFiles(context.applicationContext)
                        if (appUpdateState is AppUpdateUiState.ReadyToInstall) {
                            appUpdateState = AppUpdateUiState.Idle
                        }
                        scope.launch { snackbarHostState.showSnackbar("Cached update APK cleared") }
                    },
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
                    AnimatedContent(
                        targetState = currentTab,
                        transitionSpec = {
                            val forward = targetState.ordinal >= initialState.ordinal
                            val enterOffset = if (forward) { it: Int -> it / 10 } else { it: Int -> -it / 10 }
                            val exitOffset = if (forward) { it: Int -> -it / 12 } else { it: Int -> it / 12 }
                            (slideInHorizontally(tween(240, easing = FastOutSlowInEasing), enterOffset) +
                                fadeIn(tween(200))) togetherWith
                                (slideOutHorizontally(tween(200, easing = FastOutSlowInEasing), exitOffset) +
                                    fadeOut(tween(160)))
                        },
                        label = "tab_content_transition"
                    ) { activeTab ->
                    when (activeTab) {
                        AppTab.HOME -> HomeScreen(
                            userName = displayName,
                            profile = profile,
                            accounts = accounts,
                            transactions = transactions,
                            recurringRules = recurringRules,
                            pendingDetectedAlerts = pendingDetectedAlerts,
                            onQuickAdd = { type, openAi ->
                                if (openAi) {
                                    vm.clearAiState()
                                    showHomeAiSheet = true
                                } else {
                                    overlay = OverlayRoute.AddTransaction(initialType = type, openAi = false)
                                }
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
                            onOpenRecurring = { overlay = OverlayRoute.Recurring },
                            onOpenAutoDetect = { overlay = OverlayRoute.AutoDetect },
                            onReviewDetectedAlert = { alert ->
                                overlay = OverlayRoute.AddTransaction(
                                    initialType = alert.transactionType,
                                    prefillAlert = alert
                                )
                            },
                            onToggleShowBalance = { vm.updatePreferences(showBalance = it) },
                            onEditTransaction = { tx ->
                                overlay = OverlayRoute.AddTransaction(
                                    initialType = tx.transactionType,
                                    initialAccountId = tx.accountId,
                                    editingTransaction = tx
                                )
                            },
                            onCopyTransaction = { tx ->
                                overlay = OverlayRoute.AddTransaction(
                                    initialType = tx.transactionType,
                                    initialAccountId = tx.accountId,
                                    copyFromTransaction = tx
                                )
                            },
                            onDeleteTransaction = { vm.deleteTransaction(it) },
                            onSeeAllAccounts = { onTabChange(AppTab.ACCOUNTS) },
                            onViewAllTransactions = { overlay = OverlayRoute.AllTransactions() },
                            contentPadding = innerPadding
                        )

                        AppTab.ANALYSIS -> AnalysisScreen(
                            profile = profile,
                            transactions = transactions,
                            onCategoryClick = { category, type ->
                                overlay = OverlayRoute.AllTransactions(
                                    initialCategory = category,
                                    initialType = type
                                )
                            },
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
                            accounts = accounts,
                            accountCount = accounts.size,
                            emiCount = emis.size,
                            billCount = bills.size,
                            recurringCount = recurringRules.size,
                            recurringDueCount = recurringRules.count { isRecurringDue(it) },
                            autoDetectEnabled = autoDetectEnabled,
                            autoDetectNeedsPermission = !listenerEnabled,
                            pendingDetectedCount = pendingDetectedAlerts.size,
                            isResetting = isSaving,
                            appLockEnabled = appLockEnabled,
                            appLockStatusMessage = appLockStatusMessage,
                            onSignInSuccess = onAuthChanged,
                            onToggleShowBalance = { vm.updatePreferences(showBalance = it) },
                            onToggleAppLock = onToggleAppLock,
                            onUpdateBudget = { vm.updatePreferences(monthlyBudget = it) },
                            onOpenAiChat = { overlay = OverlayRoute.AiChat },
                            aiModelLabel = findAiModelOption(aiModelPrefs.selectedModelId).displayName,
                            aiModelSubtitle = run {
                                val today = todayDateKey()
                                val reqs = aiModelUsageMap.values.sumOf { it.normalizedForToday(today).requestsToday }
                                val fallbackTag = if (aiModelPrefs.autoFallbackEnabled) "Auto-fallback" else "Single model"
                                "$reqs req today • $fallbackTag"
                            },
                            onOpenAiModels = { overlay = OverlayRoute.AiModels },
                            onOpenRecurring = { overlay = OverlayRoute.Recurring },
                            onOpenAutoDetect = { overlay = OverlayRoute.AutoDetect },
                            onOpenPaytmImport = {
                                vm.clearPaytmImportState()
                                overlay = OverlayRoute.PaytmImport
                            },
                            updateSubtitle = when (val st = appUpdateState) {
                                is AppUpdateUiState.UpdateAvailable -> "${st.info.versionName} available • Tap to download"
                                is AppUpdateUiState.Downloading -> "Downloading ${st.info.versionName}..."
                                is AppUpdateUiState.ReadyToInstall -> "Ready to install ${st.info.versionName}"
                                else -> "v${AppUpdateManager.currentVersionName()} • Check for APK updates"
                            },
                            hasAvailableUpdate = appUpdateState is AppUpdateUiState.UpdateAvailable ||
                                appUpdateState is AppUpdateUiState.ReadyToInstall,
                            onOpenAppUpdates = { overlay = OverlayRoute.AppUpdates },
                            onResetAllData = {
                                vm.resetAllData {
                                    overlay = OverlayRoute.None
                                    onTabChange(AppTab.HOME)
                                }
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

        if (showHomeAiSheet) {
            AiQuickLogSheet(
                aiParseState = aiParseState,
                accounts = accounts,
                currencySymbol = currencySymbol,
                allowFormFill = false,
                savedRecordings = savedVoiceRecordings,
                onAnalyze = { clip, text ->
                    vm.analyzeVoiceOrText(clip, text, accounts, transactions, bills, currencySymbol)
                },
                onRetry = {
                    vm.retryLastVoiceAnalysis(accounts, transactions, bills, currencySymbol)
                },
                onSaveNewVoiceClip = { clip ->
                    vm.saveVoiceClipToHistory(context.applicationContext, clip)
                },
                onDeleteSavedRecording = { rec ->
                    vm.deleteSavedVoiceRecording(rec)
                },
                onToggleOperation = { vm.togglePlanOperation(it) },
                onUpdateOperation = { vm.updatePlanOperation(it) },
                onSetAllSelected = { vm.setAllPlanOperationsSelected(it) },
                onExecutePlan = { ops ->
                    vm.executeAiPlan(ops, accounts, transactions, bills) {
                        showHomeAiSheet = false
                    }
                },
                onOpenAiChat = {
                    showHomeAiSheet = false
                    vm.clearAiState()
                    overlay = OverlayRoute.AiChat
                },
                onResetState = { vm.clearAiState() },
                onDismiss = {
                    showHomeAiSheet = false
                    vm.clearAiState()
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
