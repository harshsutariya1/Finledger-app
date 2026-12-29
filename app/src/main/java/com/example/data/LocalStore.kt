package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import com.example.notifications.DetectedTransactionAlert
import com.example.update.UpdateSettings
import com.example.update.UpdateSourceType
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.abs

private val Context.finLedgerDataStore by preferencesDataStore(name = "finledger_local_store")

data class LocalSnapshot(
    val profile: UserProfile,
    val accounts: List<Account>,
    val transactions: List<TransactionRecord>,
    val emis: List<CreditCardEmi> = emptyList(),
    val bills: List<CreditCardBill> = emptyList(),
    val recurringTransactions: List<RecurringTransaction> = emptyList(),
    val hasCustomProfileChanges: Boolean
) {
    /**
     * True when the user has created meaningful local records (more than just the
     * untouched default 0-balance Cash account) that should be uploaded on Google Sign-In.
     */
    val hasDataToMigrate: Boolean
        get() = transactions.isNotEmpty() ||
            emis.isNotEmpty() ||
            bills.isNotEmpty() ||
            recurringTransactions.isNotEmpty() ||
            accounts.any { it.id != LocalStore.DEFAULT_CASH_ID || abs(it.balance) > 0.001 || it.linkedPaymentModes.isNotEmpty() } ||
            hasCustomProfileChanges
}

class LocalStore(private val context: Context) {

    companion object {
        const val DEFAULT_CASH_ID = "cash_default"
        private val KEY_PROFILE = stringPreferencesKey("local_profile_json")
        private val KEY_ACCOUNTS = stringPreferencesKey("local_accounts_json")
        private val KEY_TRANSACTIONS = stringPreferencesKey("local_transactions_json")
        private val KEY_EMIS = stringPreferencesKey("local_emis_json")
        private val KEY_BILLS = stringPreferencesKey("local_bills_json")
        private val KEY_RECURRING = stringPreferencesKey("local_recurring_json")
        private val KEY_PROFILE_MODIFIED = stringPreferencesKey("local_profile_modified")
        private val KEY_APP_LOCK_ENABLED = stringPreferencesKey("device_app_lock_enabled")
        private val KEY_AUTO_DETECT_ENABLED = stringPreferencesKey("auto_detect_enabled")
        private val KEY_PENDING_DETECTED = stringPreferencesKey("pending_detected_alerts_json")
        private val KEY_SEEN_DETECTED_FPS = stringPreferencesKey("seen_detected_fingerprints_json")
        private val KEY_AI_SELECTED_MODEL = stringPreferencesKey("ai_selected_model_id")
        private val KEY_AI_THINKING_LEVEL = stringPreferencesKey("ai_thinking_preset")
        private val KEY_AI_AUTO_FALLBACK = stringPreferencesKey("ai_auto_fallback_enabled")
        private val KEY_AI_USAGE_JSON = stringPreferencesKey("ai_model_usage_json")
        private val KEY_SAVED_VOICE_JSON = stringPreferencesKey("saved_voice_recordings_json")
        private val KEY_UPDATE_SOURCE_TYPE = stringPreferencesKey("app_update_source_type")
        private val KEY_UPDATE_SOURCE_VALUE = stringPreferencesKey("app_update_source_value")
        private val KEY_UPDATE_AUTO_CHECK = stringPreferencesKey("app_update_auto_check")
        private val KEY_UPDATE_LAST_CHECKED = stringPreferencesKey("app_update_last_checked_ms")
        private const val MAX_PENDING_ALERTS = 25
        private const val MAX_SEEN_FINGERPRINTS = 60
    }

    private fun newValidId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(16)}"

    private fun defaultProfile() = UserProfile(
        id = "local_profile",
        userId = "local",
        currencySymbol = "₹",
        showBalance = true,
        monthlyBudget = 0.0
    )

    private fun defaultCashAccount() = Account(
        id = DEFAULT_CASH_ID,
        userId = "local",
        name = "Cash",
        type = AccountType.CASH.name,
        balance = 0.0,
        initialBalance = 0.0,
        linkedPaymentModes = emptyList()
    )

    private fun sortAccounts(list: List<Account>): List<Account> =
        list.sortedWith(
            compareBy<Account> { if (it.accountType == AccountType.CASH) 0 else 1 }
                .thenBy { it.name.lowercase() }
        )

    val profileFlow: Flow<UserProfile> = context.finLedgerDataStore.data.map { prefs ->
        parseProfile(prefs[KEY_PROFILE])
    }

    val accountsFlow: Flow<List<Account>> = context.finLedgerDataStore.data.map { prefs ->
        val parsed = parseAccounts(prefs[KEY_ACCOUNTS])
        sortAccounts(parsed.ifEmpty { listOf(defaultCashAccount()) })
    }

    val transactionsFlow: Flow<List<TransactionRecord>> = context.finLedgerDataStore.data.map { prefs ->
        parseTransactions(prefs[KEY_TRANSACTIONS]).sortedByDescending { it.timestampEpochMs }
    }

    val emisFlow: Flow<List<CreditCardEmi>> = context.finLedgerDataStore.data.map { prefs ->
        parseEmis(prefs[KEY_EMIS]).sortedWith(
            compareBy<CreditCardEmi> { if (it.emiStatus == EmiStatus.ACTIVE) 0 else 1 }
                .thenBy { it.billingDay }
                .thenBy { it.title.lowercase() }
        )
    }

    val billsFlow: Flow<List<CreditCardBill>> = context.finLedgerDataStore.data.map { prefs ->
        parseBills(prefs[KEY_BILLS]).sortedByDescending { it.statementDateMs }
    }

    val recurringTransactionsFlow: Flow<List<RecurringTransaction>> = context.finLedgerDataStore.data.map { prefs ->
        parseRecurring(prefs[KEY_RECURRING]).sortedWith(
            compareBy<RecurringTransaction> { if (it.active) 0 else 1 }
                .thenBy { it.nextDueTimestampMs }
                .thenBy { it.title.lowercase() }
        )
    }

    val appLockEnabledFlow: Flow<Boolean> = context.finLedgerDataStore.data.map { prefs ->
        prefs[KEY_APP_LOCK_ENABLED] == "true"
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        context.finLedgerDataStore.edit { prefs ->
            prefs[KEY_APP_LOCK_ENABLED] = if (enabled) "true" else "false"
        }
    }

    val autoDetectEnabledFlow: Flow<Boolean> = context.finLedgerDataStore.data.map { prefs ->
        prefs[KEY_AUTO_DETECT_ENABLED] == "true"
    }

    val pendingDetectedFlow: Flow<List<DetectedTransactionAlert>> = context.finLedgerDataStore.data.map { prefs ->
        parseDetectedAlerts(prefs[KEY_PENDING_DETECTED]).sortedByDescending { it.timestampEpochMs }
    }

    suspend fun setAutoDetectEnabled(enabled: Boolean) {
        context.finLedgerDataStore.edit { prefs ->
            prefs[KEY_AUTO_DETECT_ENABLED] = if (enabled) "true" else "false"
        }
    }

    /**
     * Adds a newly detected alert if it hasn't been seen already (by fingerprint or matching
     * type+amount within 3 minutes). Returns true if the alert was newly stored.
     */
    suspend fun addPendingDetectedAlert(alert: DetectedTransactionAlert): Boolean {
        var added = false
        context.finLedgerDataStore.edit { prefs ->
            val current = parseDetectedAlerts(prefs[KEY_PENDING_DETECTED]).toMutableList()
            val seenFps = parseStringList(prefs[KEY_SEEN_DETECTED_FPS]).toMutableList()

            val isDuplicateFp = alert.fingerprint.isNotBlank() && alert.fingerprint in seenFps
            val isNearDuplicate = current.any { existing ->
                existing.type == alert.type &&
                    abs(existing.amount - alert.amount) < 0.01 &&
                    abs(existing.timestampEpochMs - alert.timestampEpochMs) < 3 * 60 * 1000L
            }
            if (!isDuplicateFp && !isNearDuplicate) {
                current.add(0, alert)
                val trimmed = current.sortedByDescending { it.timestampEpochMs }.take(MAX_PENDING_ALERTS)
                prefs[KEY_PENDING_DETECTED] = encodeDetectedAlerts(trimmed)
                if (alert.fingerprint.isNotBlank()) {
                    seenFps.add(0, alert.fingerprint)
                    prefs[KEY_SEEN_DETECTED_FPS] = encodeStringList(seenFps.distinct().take(MAX_SEEN_FINGERPRINTS))
                }
                added = true
            }
        }
        return added
    }

    suspend fun dismissPendingDetectedAlert(alertId: String) {
        context.finLedgerDataStore.edit { prefs ->
            val updated = parseDetectedAlerts(prefs[KEY_PENDING_DETECTED]).filterNot { it.id == alertId }
            prefs[KEY_PENDING_DETECTED] = encodeDetectedAlerts(updated)
        }
    }

    suspend fun clearAllPendingDetectedAlerts() {
        context.finLedgerDataStore.edit { prefs ->
            prefs[KEY_PENDING_DETECTED] = "[]"
        }
    }

    val aiModelPreferencesFlow: Flow<AiModelPreferences> = context.finLedgerDataStore.data.map { prefs ->
        AiModelPreferences(
            selectedModelId = prefs[KEY_AI_SELECTED_MODEL]?.let { findAiModelOption(it).id } ?: DEFAULT_AI_MODEL_ID,
            thinkingPreset = AiThinkingPreset.fromRaw(prefs[KEY_AI_THINKING_LEVEL]),
            autoFallbackEnabled = prefs[KEY_AI_AUTO_FALLBACK] != "false"
        )
    }

    suspend fun saveAiModelPreferences(modelPrefs: AiModelPreferences) {
        context.finLedgerDataStore.edit { prefs ->
            prefs[KEY_AI_SELECTED_MODEL] = modelPrefs.selectedModelId
            prefs[KEY_AI_THINKING_LEVEL] = modelPrefs.thinkingPreset.name
            prefs[KEY_AI_AUTO_FALLBACK] = if (modelPrefs.autoFallbackEnabled) "true" else "false"
        }
    }

    val aiModelUsageFlow: Flow<Map<String, AiModelUsage>> = context.finLedgerDataStore.data.map { prefs ->
        AiModelRuntime.decodeUsageMap(prefs[KEY_AI_USAGE_JSON])
    }

    suspend fun saveAiModelUsage(map: Map<String, AiModelUsage>) {
        context.finLedgerDataStore.edit { prefs ->
            prefs[KEY_AI_USAGE_JSON] = AiModelRuntime.encodeUsageMap(map)
        }
    }

    val savedVoiceRecordingsFlow: Flow<List<SavedVoiceRecording>> = context.finLedgerDataStore.data.map { prefs ->
        parseSavedVoiceRecordings(prefs[KEY_SAVED_VOICE_JSON]).sortedByDescending { it.createdAtMs }
    }

    /**
     * Prepends [recording], keeps only the newest [MAX_SAVED_VOICE_RECORDINGS],
     * and returns any evicted items so their files can be removed cleanly.
     */
    suspend fun addSavedVoiceRecording(recording: SavedVoiceRecording): List<SavedVoiceRecording> {
        var evicted: List<SavedVoiceRecording> = emptyList()
        context.finLedgerDataStore.edit { prefs ->
            val current = parseSavedVoiceRecordings(prefs[KEY_SAVED_VOICE_JSON])
                .filterNot { it.id == recording.id }
                .toMutableList()
            current.add(0, recording)
            val sorted = current.sortedByDescending { it.createdAtMs }
            val kept = sorted.take(MAX_SAVED_VOICE_RECORDINGS)
            evicted = sorted.drop(MAX_SAVED_VOICE_RECORDINGS)
            prefs[KEY_SAVED_VOICE_JSON] = encodeSavedVoiceRecordings(kept)
        }
        return evicted
    }

    suspend fun updateSavedVoiceRecordingLabel(recordingId: String, label: String) {
        val clean = label.trim().take(80)
        if (clean.isEmpty()) return
        context.finLedgerDataStore.edit { prefs ->
            val updated = parseSavedVoiceRecordings(prefs[KEY_SAVED_VOICE_JSON]).map { item ->
                if (item.id == recordingId) item.copy(label = clean) else item
            }
            prefs[KEY_SAVED_VOICE_JSON] = encodeSavedVoiceRecordings(updated)
        }
    }

    suspend fun removeSavedVoiceRecording(recordingId: String): SavedVoiceRecording? {
        var removed: SavedVoiceRecording? = null
        context.finLedgerDataStore.edit { prefs ->
            val current = parseSavedVoiceRecordings(prefs[KEY_SAVED_VOICE_JSON])
            removed = current.firstOrNull { it.id == recordingId }
            val updated = current.filterNot { it.id == recordingId }
            prefs[KEY_SAVED_VOICE_JSON] = encodeSavedVoiceRecordings(updated)
        }
        return removed
    }

    suspend fun clearAllSavedVoiceRecordings(): List<SavedVoiceRecording> {
        var all: List<SavedVoiceRecording> = emptyList()
        context.finLedgerDataStore.edit { prefs ->
            all = parseSavedVoiceRecordings(prefs[KEY_SAVED_VOICE_JSON])
            prefs[KEY_SAVED_VOICE_JSON] = "[]"
        }
        return all
    }

    val updateSettingsFlow: Flow<UpdateSettings> = context.finLedgerDataStore.data.map { prefs ->
        UpdateSettings(
            sourceType = UpdateSourceType.fromRaw(prefs[KEY_UPDATE_SOURCE_TYPE]),
            sourceValue = prefs[KEY_UPDATE_SOURCE_VALUE].orEmpty(),
            autoCheckOnLaunch = prefs[KEY_UPDATE_AUTO_CHECK] != "false",
            lastCheckedAtMs = prefs[KEY_UPDATE_LAST_CHECKED]?.toLongOrNull() ?: 0L
        )
    }

    suspend fun saveUpdateSettings(settings: UpdateSettings) {
        context.finLedgerDataStore.edit { prefs ->
            prefs[KEY_UPDATE_SOURCE_TYPE] = settings.sourceType.name
            prefs[KEY_UPDATE_SOURCE_VALUE] = settings.sourceValue.trim().take(500)
            prefs[KEY_UPDATE_AUTO_CHECK] = if (settings.autoCheckOnLaunch) "true" else "false"
            prefs[KEY_UPDATE_LAST_CHECKED] = settings.lastCheckedAtMs.coerceAtLeast(0L).toString()
        }
    }

    suspend fun markUpdateCheckedNow(timestampMs: Long = System.currentTimeMillis()) {
        context.finLedgerDataStore.edit { prefs ->
            prefs[KEY_UPDATE_LAST_CHECKED] = timestampMs.coerceAtLeast(0L).toString()
        }
    }

    suspend fun ensureInitialized() {
        context.finLedgerDataStore.edit { prefs ->
            if (prefs[KEY_PROFILE] == null) {
                prefs[KEY_PROFILE] = encodeProfile(defaultProfile())
            }
            if (prefs[KEY_ACCOUNTS] == null) {
                prefs[KEY_ACCOUNTS] = encodeAccounts(listOf(defaultCashAccount()))
            }
            if (prefs[KEY_TRANSACTIONS] == null) {
                prefs[KEY_TRANSACTIONS] = "[]"
            }
            if (prefs[KEY_EMIS] == null) {
                prefs[KEY_EMIS] = "[]"
            }
            if (prefs[KEY_BILLS] == null) {
                prefs[KEY_BILLS] = "[]"
            }
            if (prefs[KEY_RECURRING] == null) {
                prefs[KEY_RECURRING] = "[]"
            }
        }
    }

    suspend fun getSnapshot(): LocalSnapshot {
        val prefs = context.finLedgerDataStore.data.first()
        val accounts = parseAccounts(prefs[KEY_ACCOUNTS])
        return LocalSnapshot(
            profile = parseProfile(prefs[KEY_PROFILE]),
            accounts = sortAccounts(accounts.ifEmpty { listOf(defaultCashAccount()) }),
            transactions = parseTransactions(prefs[KEY_TRANSACTIONS]).sortedByDescending { it.timestampEpochMs },
            emis = parseEmis(prefs[KEY_EMIS]),
            bills = parseBills(prefs[KEY_BILLS]),
            recurringTransactions = parseRecurring(prefs[KEY_RECURRING]),
            hasCustomProfileChanges = prefs[KEY_PROFILE_MODIFIED] == "true"
        )
    }

    suspend fun clearAllAfterMigration() {
        context.finLedgerDataStore.edit { prefs ->
            prefs.remove(KEY_PROFILE)
            prefs.remove(KEY_ACCOUNTS)
            prefs.remove(KEY_TRANSACTIONS)
            prefs.remove(KEY_EMIS)
            prefs.remove(KEY_BILLS)
            prefs.remove(KEY_RECURRING)
            prefs.remove(KEY_PROFILE_MODIFIED)
        }
    }

    suspend fun resetAllAndStartFresh(): Result<Unit> = runCatching {
        context.finLedgerDataStore.edit { prefs ->
            val currentCurrency = parseProfile(prefs[KEY_PROFILE]).currencySymbol
            prefs[KEY_PROFILE] = encodeProfile(
                UserProfile(
                    userId = "local",
                    currencySymbol = currentCurrency,
                    showBalance = true,
                    monthlyBudget = 0.0
                )
            )
            prefs[KEY_ACCOUNTS] = encodeAccounts(listOf(defaultCashAccount()))
            prefs[KEY_TRANSACTIONS] = "[]"
            prefs[KEY_EMIS] = "[]"
            prefs[KEY_BILLS] = "[]"
            prefs[KEY_RECURRING] = "[]"
            prefs.remove(KEY_PROFILE_MODIFIED)
        }
    }

    suspend fun updatePreferences(
        currencySymbol: String? = null,
        showBalance: Boolean? = null,
        monthlyBudget: Double? = null
    ): Result<Unit> = runCatching {
        context.finLedgerDataStore.edit { prefs ->
            val current = parseProfile(prefs[KEY_PROFILE])
            val updated = current.copy(
                currencySymbol = currencySymbol?.takeIf { it in SUPPORTED_CURRENCIES } ?: current.currencySymbol,
                showBalance = showBalance ?: current.showBalance,
                monthlyBudget = monthlyBudget?.takeIf { it >= 0.0 } ?: current.monthlyBudget
            )
            prefs[KEY_PROFILE] = encodeProfile(updated)
            prefs[KEY_PROFILE_MODIFIED] = "true"
        }
    }

    suspend fun addAccount(
        name: String,
        type: AccountType,
        initialBalance: Double,
        linkedPaymentModes: List<String>,
        creditLimit: Double? = null,
        dueDay: Int? = null,
        statementDay: Int? = null,
        emiAmount: Double? = null,
        counterparty: String? = null
    ): Result<String> = runCatching {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty() && trimmed.length <= 50) { "Account name must be 1 to 50 characters." }
        val cleanedModes = linkedPaymentModes.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(10)
        val cleanCounterparty = counterparty?.trim()?.takeIf { it.isNotEmpty() }?.take(60)
        val cleanLimit = creditLimit?.takeIf { it.isFinite() && it >= 0.0 && it <= 1_000_000_000.0 }
        val cleanDueDay = dueDay?.takeIf { it in 1..31 }
        val cleanStatementDay = statementDay?.takeIf { it in 1..31 }
        val cleanEmiAmount = emiAmount?.takeIf { it.isFinite() && it >= 0.0 && it <= 100_000_000.0 }
        val cleanBalance = if (initialBalance.isFinite()) initialBalance.coerceIn(-1_000_000_000.0, 1_000_000_000.0) else 0.0
        val id = newValidId("acc")
        context.finLedgerDataStore.edit { prefs ->
            val accounts = parseAccounts(prefs[KEY_ACCOUNTS]).ifEmpty { listOf(defaultCashAccount()) }.toMutableList()
            accounts.add(
                Account(
                    id = id,
                    userId = "local",
                    name = trimmed,
                    type = type.name,
                    balance = cleanBalance,
                    initialBalance = cleanBalance,
                    linkedPaymentModes = cleanedModes,
                    creditLimit = cleanLimit,
                    dueDay = cleanDueDay,
                    statementDay = cleanStatementDay,
                    emiAmount = cleanEmiAmount,
                    counterparty = cleanCounterparty
                )
            )
            prefs[KEY_ACCOUNTS] = encodeAccounts(accounts)
        }
        id
    }

    suspend fun updateAccount(
        accountId: String,
        name: String,
        type: AccountType,
        linkedPaymentModes: List<String>,
        creditLimit: Double? = null,
        dueDay: Int? = null,
        statementDay: Int? = null,
        emiAmount: Double? = null,
        counterparty: String? = null
    ): Result<Unit> = runCatching {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty() && trimmed.length <= 50) { "Account name must be 1 to 50 characters." }
        val cleanedModes = linkedPaymentModes.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(10)
        val cleanCounterparty = counterparty?.trim()?.takeIf { it.isNotEmpty() }?.take(60)
        val cleanLimit = creditLimit?.takeIf { it.isFinite() && it >= 0.0 && it <= 1_000_000_000.0 }
        val cleanDueDay = dueDay?.takeIf { it in 1..31 }
        val cleanStatementDay = statementDay?.takeIf { it in 1..31 }
        val cleanEmiAmount = emiAmount?.takeIf { it.isFinite() && it >= 0.0 && it <= 100_000_000.0 }
        context.finLedgerDataStore.edit { prefs ->
            val accounts = parseAccounts(prefs[KEY_ACCOUNTS]).map { acc ->
                if (acc.id == accountId) acc.copy(
                    name = trimmed,
                    type = type.name,
                    linkedPaymentModes = cleanedModes,
                    creditLimit = cleanLimit,
                    dueDay = cleanDueDay,
                    statementDay = cleanStatementDay,
                    emiAmount = cleanEmiAmount,
                    counterparty = cleanCounterparty
                ) else acc
            }
            val txs = parseTransactions(prefs[KEY_TRANSACTIONS]).map { tx ->
                when {
                    tx.accountId == accountId && tx.toAccountId == accountId ->
                        tx.copy(accountName = trimmed, toAccountName = trimmed)
                    tx.accountId == accountId -> tx.copy(accountName = trimmed)
                    tx.toAccountId == accountId -> tx.copy(toAccountName = trimmed)
                    else -> tx
                }
            }
            val emis = parseEmis(prefs[KEY_EMIS]).map { emi ->
                if (emi.accountId == accountId) emi.copy(accountName = trimmed) else emi
            }
            val bills = parseBills(prefs[KEY_BILLS]).map { bill ->
                if (bill.accountId == accountId) bill.copy(accountName = trimmed) else bill
            }
            val recurring = parseRecurring(prefs[KEY_RECURRING]).map { rule ->
                when {
                    rule.accountId == accountId && rule.toAccountId == accountId ->
                        rule.copy(accountName = trimmed, toAccountName = trimmed)
                    rule.accountId == accountId -> rule.copy(accountName = trimmed)
                    rule.toAccountId == accountId -> rule.copy(toAccountName = trimmed)
                    else -> rule
                }
            }
            prefs[KEY_ACCOUNTS] = encodeAccounts(accounts)
            prefs[KEY_TRANSACTIONS] = encodeTransactions(txs)
            prefs[KEY_EMIS] = encodeEmis(emis)
            prefs[KEY_BILLS] = encodeBills(bills)
            prefs[KEY_RECURRING] = encodeRecurring(recurring)
        }
    }

    suspend fun adjustAccountBalance(
        account: Account,
        newBalance: Double,
        note: String = "Balance Adjustment"
    ): Result<Unit> = runCatching {
        require(newBalance.isFinite() && newBalance in -1_000_000_000.0..1_000_000_000.0) {
            "Balance must be a valid number."
        }
        val delta = newBalance - account.balance
        if (abs(delta) < 0.001) return@runCatching
        val direction = if (delta >= 0.0) AdjustmentDirection.CREDIT else AdjustmentDirection.DEBIT
        val cleanNote = note.trim().ifEmpty { "Balance Adjustment" }.take(300)
        context.finLedgerDataStore.edit { prefs ->
            val accounts = parseAccounts(prefs[KEY_ACCOUNTS]).ifEmpty { listOf(defaultCashAccount()) }.map { acc ->
                if (acc.id == account.id) acc.copy(balance = newBalance) else acc
            }
            val txs = parseTransactions(prefs[KEY_TRANSACTIONS]).toMutableList()
            txs.add(
                TransactionRecord(
                    id = newValidId("tx"),
                    userId = "local",
                    type = TransactionType.ADJUSTMENT.name,
                    amount = abs(delta),
                    category = "Balance Adjustment",
                    accountId = account.id,
                    accountName = account.name.take(50),
                    note = cleanNote,
                    adjustmentDirection = direction.name,
                    timestampEpochMs = System.currentTimeMillis()
                )
            )
            prefs[KEY_ACCOUNTS] = encodeAccounts(accounts)
            prefs[KEY_TRANSACTIONS] = encodeTransactions(txs)
        }
    }

    suspend fun deleteAccount(accountId: String): Result<Unit> = runCatching {
        context.finLedgerDataStore.edit { prefs ->
            val allTxs = parseTransactions(prefs[KEY_TRANSACTIONS])
            val removedTxs = allTxs.filter { it.accountId == accountId || it.toAccountId == accountId }
            val remainingTxs = allTxs.filterNot { it.accountId == accountId || it.toAccountId == accountId }

            // Reverse transfer impact on surviving counterparty accounts so their balances stay accurate
            val survivingDeltas = mutableMapOf<String, Double>()
            removedTxs.forEach { tx ->
                if (tx.transactionType == TransactionType.TRANSFER && tx.amount.isFinite()) {
                    if (tx.accountId == accountId && !tx.toAccountId.isNullOrBlank() && tx.toAccountId != accountId) {
                        survivingDeltas[tx.toAccountId] = (survivingDeltas[tx.toAccountId] ?: 0.0) - tx.amount
                    } else if (tx.toAccountId == accountId && tx.accountId != accountId) {
                        survivingDeltas[tx.accountId] = (survivingDeltas[tx.accountId] ?: 0.0) + tx.amount
                    }
                }
            }

            val remainingAccounts = parseAccounts(prefs[KEY_ACCOUNTS])
                .filterNot { it.id == accountId }
                .map { acc ->
                    val delta = survivingDeltas[acc.id] ?: 0.0
                    if (abs(delta) > 0.0001) acc.copy(balance = acc.balance + delta) else acc
                }
            val remainingEmis = parseEmis(prefs[KEY_EMIS]).filterNot { it.accountId == accountId }
            val remainingBills = parseBills(prefs[KEY_BILLS]).filterNot { it.accountId == accountId }
            val remainingRecurring = parseRecurring(prefs[KEY_RECURRING]).filterNot {
                it.accountId == accountId || it.toAccountId == accountId
            }

            prefs[KEY_ACCOUNTS] = encodeAccounts(remainingAccounts)
            prefs[KEY_TRANSACTIONS] = encodeTransactions(remainingTxs)
            prefs[KEY_EMIS] = encodeEmis(remainingEmis)
            prefs[KEY_BILLS] = encodeBills(remainingBills)
            prefs[KEY_RECURRING] = encodeRecurring(remainingRecurring)
        }
    }

    suspend fun addTransaction(
        type: TransactionType,
        amount: Double,
        category: String,
        sourceAccount: Account,
        destinationAccount: Account? = null,
        paymentModeLabel: String? = null,
        note: String? = null,
        attachmentUri: String? = null,
        timestampEpochMs: Long = System.currentTimeMillis()
    ): Result<String> = runCatching {
        require(amount.isFinite() && amount > 0.0 && amount <= 100_000_000.0) { "Amount must be greater than 0." }
        if (type == TransactionType.TRANSFER) {
            require(destinationAccount != null && destinationAccount.id != sourceAccount.id) {
                "Source and destination accounts must be different."
            }
        }
        val cleanCategory = category.trim().ifEmpty {
            when (type) {
                TransactionType.EXPENSE -> "Shopping"
                TransactionType.INCOME -> "Salary"
                TransactionType.TRANSFER -> "Transfer"
                TransactionType.ADJUSTMENT -> "Balance Adjustment"
            }
        }.take(40)
        val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }?.take(300)
        val cleanMode = paymentModeLabel?.trim()?.takeIf { it.isNotEmpty() }?.take(40)
        val cleanAttachment = attachmentUri?.trim()?.takeIf { isSafeLocalAttachmentUri(it) }
        val txId = newValidId("tx")

        context.finLedgerDataStore.edit { prefs ->
            val accounts = parseAccounts(prefs[KEY_ACCOUNTS]).ifEmpty { listOf(defaultCashAccount()) }.map { acc ->
                when (type) {
                    TransactionType.EXPENSE -> if (acc.id == sourceAccount.id) acc.copy(balance = acc.balance - amount) else acc
                    TransactionType.INCOME -> if (acc.id == sourceAccount.id) acc.copy(balance = acc.balance + amount) else acc
                    TransactionType.TRANSFER -> when (acc.id) {
                        sourceAccount.id -> acc.copy(balance = acc.balance - amount)
                        destinationAccount?.id -> acc.copy(balance = acc.balance + amount)
                        else -> acc
                    }
                    TransactionType.ADJUSTMENT -> acc
                }
            }
            val txs = parseTransactions(prefs[KEY_TRANSACTIONS]).toMutableList()
            txs.add(
                TransactionRecord(
                    id = txId,
                    userId = "local",
                    type = type.name,
                    amount = amount,
                    category = cleanCategory,
                    accountId = sourceAccount.id,
                    accountName = sourceAccount.name.take(50),
                    toAccountId = if (type == TransactionType.TRANSFER) destinationAccount?.id else null,
                    toAccountName = if (type == TransactionType.TRANSFER) destinationAccount?.name?.take(50) else null,
                    paymentModeLabel = cleanMode,
                    note = cleanNote,
                    attachmentUri = cleanAttachment,
                    timestampEpochMs = timestampEpochMs.coerceAtLeast(1L)
                )
            )
            prefs[KEY_ACCOUNTS] = encodeAccounts(accounts)
            prefs[KEY_TRANSACTIONS] = encodeTransactions(txs)
        }
        txId
    }

    suspend fun updateTransaction(
        oldTx: TransactionRecord,
        type: TransactionType,
        amount: Double,
        category: String,
        sourceAccount: Account,
        destinationAccount: Account? = null,
        paymentModeLabel: String? = null,
        note: String? = null,
        attachmentUri: String? = null,
        timestampEpochMs: Long = oldTx.timestampEpochMs
    ): Result<Unit> = runCatching {
        require(oldTx.id.isNotBlank()) { "Transaction ID must not be blank." }
        require(amount.isFinite() && amount > 0.0 && amount <= 100_000_000.0) { "Amount must be greater than 0." }
        if (type == TransactionType.TRANSFER) {
            require(destinationAccount != null && destinationAccount.id != sourceAccount.id) {
                "Source and destination accounts must be different."
            }
        }
        val cleanCategory = category.trim().ifEmpty {
            when (type) {
                TransactionType.EXPENSE -> "Shopping"
                TransactionType.INCOME -> "Salary"
                TransactionType.TRANSFER -> "Transfer"
                TransactionType.ADJUSTMENT -> "Balance Adjustment"
            }
        }.take(40)
        val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }?.take(300)
        val cleanMode = paymentModeLabel?.trim()?.takeIf { it.isNotEmpty() }?.take(40)
        val cleanAttachment = attachmentUri?.trim()?.takeIf { isSafeLocalAttachmentUri(it) }

        context.finLedgerDataStore.edit { prefs ->
            val currentTxs = parseTransactions(prefs[KEY_TRANSACTIONS])
            val storedOld = currentTxs.firstOrNull { it.id == oldTx.id } ?: return@edit

            val accounts = parseAccounts(prefs[KEY_ACCOUNTS]).ifEmpty { listOf(defaultCashAccount()) }.map { acc ->
                var bal = acc.balance
                // Reverse actual stored old effect (protects against stale/double edit)
                when (storedOld.transactionType) {
                    TransactionType.EXPENSE -> if (acc.id == storedOld.accountId) bal += storedOld.amount
                    TransactionType.INCOME -> if (acc.id == storedOld.accountId) bal -= storedOld.amount
                    TransactionType.TRANSFER -> {
                        if (acc.id == storedOld.accountId) bal += storedOld.amount
                        if (acc.id == storedOld.toAccountId) bal -= storedOld.amount
                    }
                    TransactionType.ADJUSTMENT -> {
                        if (acc.id == storedOld.accountId) {
                            bal += if (storedOld.isCreditEntry) -storedOld.amount else storedOld.amount
                        }
                    }
                }
                // Apply new effect
                when (type) {
                    TransactionType.EXPENSE -> if (acc.id == sourceAccount.id) bal -= amount
                    TransactionType.INCOME -> if (acc.id == sourceAccount.id) bal += amount
                    TransactionType.TRANSFER -> {
                        if (acc.id == sourceAccount.id) bal -= amount
                        if (acc.id == destinationAccount?.id) bal += amount
                    }
                    TransactionType.ADJUSTMENT -> {
                        if (acc.id == sourceAccount.id) {
                            val isCredit = AdjustmentDirection.fromRaw(storedOld.adjustmentDirection) == AdjustmentDirection.CREDIT
                            bal += if (isCredit) amount else -amount
                        }
                    }
                }
                acc.copy(balance = bal)
            }
            val txs = currentTxs.map { existing ->
                if (existing.id == oldTx.id) {
                    existing.copy(
                        type = type.name,
                        amount = amount,
                        category = cleanCategory,
                        accountId = sourceAccount.id,
                        accountName = sourceAccount.name.take(50),
                        toAccountId = if (type == TransactionType.TRANSFER) destinationAccount?.id else null,
                        toAccountName = if (type == TransactionType.TRANSFER) destinationAccount?.name?.take(50) else null,
                        paymentModeLabel = cleanMode,
                        note = cleanNote,
                        attachmentUri = cleanAttachment,
                        adjustmentDirection = if (type == TransactionType.ADJUSTMENT) storedOld.adjustmentDirection else null,
                        timestampEpochMs = timestampEpochMs.coerceAtLeast(1L)
                    )
                } else existing
            }
            prefs[KEY_ACCOUNTS] = encodeAccounts(accounts)
            prefs[KEY_TRANSACTIONS] = encodeTransactions(txs)
        }
    }

    suspend fun importBatch(
        newAccountsToCreate: List<Pair<String, AccountType>>,
        entries: List<PendingImportTransaction>
    ): Result<Pair<Int, Int>> = runCatching {
        var createdCount = 0
        var importedTxCount = 0
        context.finLedgerDataStore.edit { prefs ->
            val accounts = parseAccounts(prefs[KEY_ACCOUNTS]).ifEmpty { listOf(defaultCashAccount()) }.toMutableList()
            val byName = accounts.associateBy { it.name.lowercase().trim() }.toMutableMap()

            newAccountsToCreate.forEach { (rawName, accType) ->
                val cleanName = rawName.trim().take(50)
                if (cleanName.isNotEmpty() && cleanName.lowercase() !in byName) {
                    val acc = Account(
                        id = newValidId("acc"),
                        userId = "local",
                        name = cleanName,
                        type = accType.name,
                        balance = 0.0,
                        initialBalance = 0.0,
                        linkedPaymentModes = when (accType) {
                            AccountType.CREDIT_CARD -> listOf("Credit Card")
                            AccountType.CREDIT_LINE -> listOf("Credit Line", "EMI")
                            AccountType.LOAN -> listOf("EMI", "Autopay")
                            AccountType.WALLET -> listOf("Wallet Transfer", "UPI")
                            AccountType.CASH -> listOf("Cash")
                            else -> listOf("UPI")
                        }
                    )
                    accounts.add(acc)
                    byName[cleanName.lowercase()] = acc
                    createdCount++
                }
            }

            val balDelta = mutableMapOf<String, Double>()
            val txs = parseTransactions(prefs[KEY_TRANSACTIONS]).toMutableList()

            entries.forEach { entry ->
                val src = byName[entry.resolvedAccountName.lowercase().trim()]
                    ?: accounts.firstOrNull { it.id == entry.resolvedAccountId }
                    ?: accounts.firstOrNull()
                    ?: return@forEach

                val dst = if (entry.type == TransactionType.TRANSFER) {
                    val candidate = entry.resolvedToAccountName?.let { byName[it.lowercase().trim()] }
                        ?: accounts.firstOrNull { it.id == entry.resolvedToAccountId }
                    if (candidate != null && candidate.id != src.id) candidate else null
                } else null

                val effectiveType = if (entry.type == TransactionType.TRANSFER && dst == null) {
                    TransactionType.EXPENSE
                } else entry.type

                if (!entry.amount.isFinite() || entry.amount <= 0.0) return@forEach
                val amount = entry.amount.coerceIn(0.01, 100_000_000.0)
                when (effectiveType) {
                    TransactionType.EXPENSE -> balDelta[src.id] = (balDelta[src.id] ?: 0.0) - amount
                    TransactionType.INCOME -> balDelta[src.id] = (balDelta[src.id] ?: 0.0) + amount
                    TransactionType.TRANSFER -> {
                        balDelta[src.id] = (balDelta[src.id] ?: 0.0) - amount
                        if (dst != null) balDelta[dst.id] = (balDelta[dst.id] ?: 0.0) + amount
                    }
                    TransactionType.ADJUSTMENT -> Unit
                }

                txs.add(
                    TransactionRecord(
                        id = newValidId("tx"),
                        userId = "local",
                        type = effectiveType.name,
                        amount = amount,
                        category = entry.category.trim().ifEmpty { "Other" }.take(40),
                        accountId = src.id,
                        accountName = src.name.take(50),
                        toAccountId = dst?.id,
                        toAccountName = dst?.name?.take(50),
                        paymentModeLabel = entry.paymentMode?.trim()?.takeIf { it.isNotEmpty() }?.take(40),
                        note = entry.note.trim().takeIf { it.isNotEmpty() }?.take(300),
                        timestampEpochMs = entry.timestampEpochMs.coerceAtLeast(1L)
                    )
                )
                importedTxCount++
            }

            val updatedAccounts = accounts.map { acc ->
                val d = balDelta[acc.id] ?: 0.0
                if (abs(d) > 0.0001) acc.copy(balance = acc.balance + d) else acc
            }
            prefs[KEY_ACCOUNTS] = encodeAccounts(updatedAccounts)
            prefs[KEY_TRANSACTIONS] = encodeTransactions(txs)
        }
        createdCount to importedTxCount
    }

    suspend fun deleteTransaction(tx: TransactionRecord): Result<Unit> = runCatching {
        context.finLedgerDataStore.edit { prefs ->
            val currentTxs = parseTransactions(prefs[KEY_TRANSACTIONS])
            val storedTx = currentTxs.firstOrNull { it.id == tx.id } ?: return@edit
            val txs = currentTxs.filterNot { it.id == tx.id }
            val accounts = parseAccounts(prefs[KEY_ACCOUNTS]).map { acc ->
                when (storedTx.transactionType) {
                    TransactionType.EXPENSE -> if (acc.id == storedTx.accountId) acc.copy(balance = acc.balance + storedTx.amount) else acc
                    TransactionType.INCOME -> if (acc.id == storedTx.accountId) acc.copy(balance = acc.balance - storedTx.amount) else acc
                    TransactionType.TRANSFER -> when (acc.id) {
                        storedTx.accountId -> acc.copy(balance = acc.balance + storedTx.amount)
                        storedTx.toAccountId -> acc.copy(balance = acc.balance - storedTx.amount)
                        else -> acc
                    }
                    TransactionType.ADJUSTMENT -> {
                        if (acc.id == storedTx.accountId) {
                            val reverse = if (storedTx.isCreditEntry) -storedTx.amount else storedTx.amount
                            acc.copy(balance = acc.balance + reverse)
                        } else acc
                    }
                }
            }
            prefs[KEY_ACCOUNTS] = encodeAccounts(accounts)
            prefs[KEY_TRANSACTIONS] = encodeTransactions(txs)
        }
    }

    suspend fun addEmi(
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
        note: String? = null
    ): Result<String> = runCatching {
        val cleanTitle = title.trim().take(60)
        require(cleanTitle.isNotEmpty()) { "EMI title is required." }
        require(totalAmount.isFinite() && totalAmount > 0.0 && totalAmount <= 100_000_000.0) { "Enter a valid principal amount." }
        require(monthlyInstallment.isFinite() && monthlyInstallment > 0.0 && monthlyInstallment <= 100_000_000.0) { "Enter a valid monthly EMI." }
        val safeTenure = tenureMonths.coerceIn(1, 360)
        val safePaid = paidMonths.coerceIn(0, safeTenure)
        val remainingPrincipal = if (safePaid >= safeTenure) 0.0 else {
            ((totalAmount * (safeTenure - safePaid)) / safeTenure.toDouble()).coerceAtLeast(0.0)
        }
        val safeStatus = if (safePaid >= safeTenure) EmiStatus.CLOSED else EmiStatus.ACTIVE
        val id = newValidId("emi")
        context.finLedgerDataStore.edit { prefs ->
            val emis = parseEmis(prefs[KEY_EMIS]).toMutableList()
            emis.add(
                CreditCardEmi(
                    id = id,
                    userId = "local",
                    accountId = account.id,
                    accountName = account.name.take(50),
                    title = cleanTitle,
                    totalAmount = totalAmount,
                    monthlyInstallment = monthlyInstallment,
                    interestRateAnnual = interestRateAnnual?.takeIf { it.isFinite() && it in 0.0..100.0 },
                    processingFee = processingFee?.takeIf { it.isFinite() && it in 0.0..1_000_000.0 },
                    tenureMonths = safeTenure,
                    paidMonths = safePaid,
                    remainingAmount = remainingPrincipal,
                    billingDay = billingDay.coerceIn(1, 31),
                    limitBlocked = limitBlocked,
                    startTimestampMs = startTimestampMs.coerceAtLeast(1L),
                    status = safeStatus.name,
                    note = note?.trim()?.takeIf { it.isNotEmpty() }?.take(200)
                )
            )
            prefs[KEY_EMIS] = encodeEmis(emis)
        }
        id
    }

    suspend fun postEmiInstallment(
        emi: CreditCardEmi,
        chargeAccount: Account,
        amount: Double = emi.monthlyInstallment,
        note: String? = null,
        timestampEpochMs: Long = System.currentTimeMillis()
    ): Result<Unit> = runCatching {
        require(amount.isFinite() && amount > 0.0 && amount <= 100_000_000.0) { "Amount must be greater than 0." }
        val nextPaid = (emi.paidMonths + 1).coerceAtMost(emi.tenureMonths)
        val perMonthPrincipal = if (emi.tenureMonths > 0) emi.totalAmount / emi.tenureMonths else emi.remainingAmount
        val nextRemaining = if (nextPaid >= emi.tenureMonths) 0.0 else (emi.remainingAmount - perMonthPrincipal).coerceAtLeast(0.0)
        val nextStatus = if (nextPaid >= emi.tenureMonths) EmiStatus.CLOSED else EmiStatus.ACTIVE
        val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }?.take(300)
            ?: "${emi.title} (EMI $nextPaid/${emi.tenureMonths})".take(300)

        context.finLedgerDataStore.edit { prefs ->
            val accounts = parseAccounts(prefs[KEY_ACCOUNTS]).ifEmpty { listOf(defaultCashAccount()) }.map { acc ->
                if (acc.id == chargeAccount.id) acc.copy(balance = acc.balance - amount) else acc
            }
            val txs = parseTransactions(prefs[KEY_TRANSACTIONS]).toMutableList()
            txs.add(
                TransactionRecord(
                    id = newValidId("tx"),
                    userId = "local",
                    type = TransactionType.EXPENSE.name,
                    amount = amount,
                    category = "Credit Card EMI",
                    accountId = chargeAccount.id,
                    accountName = chargeAccount.name.take(50),
                    note = cleanNote,
                    timestampEpochMs = timestampEpochMs.coerceAtLeast(1L)
                )
            )
            val emis = parseEmis(prefs[KEY_EMIS]).map { item ->
                if (item.id == emi.id) item.copy(
                    paidMonths = nextPaid,
                    remainingAmount = nextRemaining,
                    status = nextStatus.name,
                    lastPaidTimestampMs = timestampEpochMs.coerceAtLeast(1L)
                ) else item
            }
            prefs[KEY_ACCOUNTS] = encodeAccounts(accounts)
            prefs[KEY_TRANSACTIONS] = encodeTransactions(txs)
            prefs[KEY_EMIS] = encodeEmis(emis)
        }
    }

    suspend fun closeEmi(
        emi: CreditCardEmi,
        foreclosureAmount: Double? = null,
        payFromAccount: Account? = null,
        timestampEpochMs: Long = System.currentTimeMillis()
    ): Result<Unit> = runCatching {
        context.finLedgerDataStore.edit { prefs ->
            if (foreclosureAmount != null && foreclosureAmount.isFinite() && foreclosureAmount > 0.0 && payFromAccount != null) {
                val safeAmt = foreclosureAmount.coerceAtMost(100_000_000.0)
                val accounts = parseAccounts(prefs[KEY_ACCOUNTS]).ifEmpty { listOf(defaultCashAccount()) }.map { acc ->
                    if (acc.id == payFromAccount.id) acc.copy(balance = acc.balance - safeAmt) else acc
                }
                val txs = parseTransactions(prefs[KEY_TRANSACTIONS]).toMutableList()
                txs.add(
                    TransactionRecord(
                        id = newValidId("tx"),
                        userId = "local",
                        type = TransactionType.EXPENSE.name,
                        amount = safeAmt,
                        category = "Credit Card EMI",
                        accountId = payFromAccount.id,
                        accountName = payFromAccount.name.take(50),
                        note = "${emi.title} (EMI Foreclosure)".take(300),
                        timestampEpochMs = timestampEpochMs.coerceAtLeast(1L)
                    )
                )
                prefs[KEY_ACCOUNTS] = encodeAccounts(accounts)
                prefs[KEY_TRANSACTIONS] = encodeTransactions(txs)
            }
            val emis = parseEmis(prefs[KEY_EMIS]).map { item ->
                if (item.id == emi.id) item.copy(
                    paidMonths = item.tenureMonths,
                    remainingAmount = 0.0,
                    status = EmiStatus.CLOSED.name,
                    lastPaidTimestampMs = timestampEpochMs.coerceAtLeast(1L)
                ) else item
            }
            prefs[KEY_EMIS] = encodeEmis(emis)
        }
    }

    suspend fun deleteEmi(emiId: String): Result<Unit> = runCatching {
        context.finLedgerDataStore.edit { prefs ->
            val emis = parseEmis(prefs[KEY_EMIS]).filterNot { it.id == emiId }
            prefs[KEY_EMIS] = encodeEmis(emis)
        }
    }

    suspend fun addBill(
        account: Account,
        periodLabel: String,
        statementDateMs: Long,
        dueDateMs: Long,
        totalDue: Double,
        minimumDue: Double? = null,
        paidAmount: Double = 0.0,
        note: String? = null
    ): Result<String> = runCatching {
        val cleanLabel = periodLabel.trim().take(40)
        require(cleanLabel.isNotEmpty()) { "Billing period label is required." }
        require(totalDue.isFinite() && totalDue > 0.0 && totalDue <= 100_000_000.0) { "Total due must be greater than 0." }
        val safePaid = paidAmount.takeIf { it.isFinite() && it >= 0.0 }?.coerceAtMost(100_000_000.0) ?: 0.0
        val status = when {
            safePaid >= totalDue - 0.01 -> BillStatus.PAID
            safePaid > 0.0 -> BillStatus.PARTIAL
            else -> BillStatus.UNPAID
        }
        val id = newValidId("bill")
        context.finLedgerDataStore.edit { prefs ->
            val bills = parseBills(prefs[KEY_BILLS]).toMutableList()
            bills.add(
                CreditCardBill(
                    id = id,
                    userId = "local",
                    accountId = account.id,
                    accountName = account.name.take(50),
                    periodLabel = cleanLabel,
                    statementDateMs = statementDateMs.coerceAtLeast(1L),
                    dueDateMs = dueDateMs.coerceAtLeast(1L),
                    totalDue = totalDue,
                    minimumDue = minimumDue?.takeIf { it.isFinite() && it in 0.0..100_000_000.0 },
                    paidAmount = safePaid,
                    status = status.name,
                    note = note?.trim()?.takeIf { it.isNotEmpty() }?.take(200)
                )
            )
            prefs[KEY_BILLS] = encodeBills(bills)
        }
        id
    }

    suspend fun payBill(
        bill: CreditCardBill,
        creditCardAccount: Account,
        fundingAccount: Account,
        amount: Double,
        note: String? = null,
        timestampEpochMs: Long = System.currentTimeMillis()
    ): Result<Unit> = runCatching {
        require(amount.isFinite() && amount > 0.0 && amount <= 100_000_000.0) { "Payment amount must be greater than 0." }
        require(fundingAccount.id != creditCardAccount.id) { "Choose a different account to pay from." }
        val newPaid = (bill.paidAmount + amount).coerceAtMost(100_000_000.0)
        val newStatus = when {
            newPaid >= bill.totalDue - 0.01 -> BillStatus.PAID
            newPaid > 0.0 -> BillStatus.PARTIAL
            else -> BillStatus.UNPAID
        }
        val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }?.take(300)
            ?: "${creditCardAccount.name} bill (${bill.periodLabel})".take(300)

        context.finLedgerDataStore.edit { prefs ->
            val accounts = parseAccounts(prefs[KEY_ACCOUNTS]).ifEmpty { listOf(defaultCashAccount()) }.map { acc ->
                when (acc.id) {
                    fundingAccount.id -> acc.copy(balance = acc.balance - amount)
                    creditCardAccount.id -> acc.copy(balance = acc.balance + amount)
                    else -> acc
                }
            }
            val txs = parseTransactions(prefs[KEY_TRANSACTIONS]).toMutableList()
            txs.add(
                TransactionRecord(
                    id = newValidId("tx"),
                    userId = "local",
                    type = TransactionType.TRANSFER.name,
                    amount = amount,
                    category = "Credit Card Bill",
                    accountId = fundingAccount.id,
                    accountName = fundingAccount.name.take(50),
                    toAccountId = creditCardAccount.id,
                    toAccountName = creditCardAccount.name.take(50),
                    note = cleanNote,
                    timestampEpochMs = timestampEpochMs.coerceAtLeast(1L)
                )
            )
            val bills = parseBills(prefs[KEY_BILLS]).map { b ->
                if (b.id == bill.id) b.copy(paidAmount = newPaid, status = newStatus.name) else b
            }
            prefs[KEY_ACCOUNTS] = encodeAccounts(accounts)
            prefs[KEY_TRANSACTIONS] = encodeTransactions(txs)
            prefs[KEY_BILLS] = encodeBills(bills)
        }
    }

    suspend fun deleteBill(billId: String): Result<Unit> = runCatching {
        context.finLedgerDataStore.edit { prefs ->
            val bills = parseBills(prefs[KEY_BILLS]).filterNot { it.id == billId }
            prefs[KEY_BILLS] = encodeBills(bills)
        }
    }

    suspend fun addRecurringTransaction(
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
        postFirstNow: Boolean = false
    ): Result<String> = runCatching {
        val cleanTitle = title.trim().take(60)
        require(cleanTitle.isNotEmpty()) { "Title is required." }
        require(type != TransactionType.ADJUSTMENT) { "Adjustments cannot be recurring." }
        require(amount.isFinite() && amount > 0.0 && amount <= 100_000_000.0) { "Amount must be greater than 0." }
        if (type == TransactionType.TRANSFER) {
            require(destinationAccount != null && destinationAccount.id != sourceAccount.id) {
                "Choose two different accounts for a recurring transfer."
            }
        }
        val cleanCategory = category.trim().ifEmpty {
            when (type) {
                TransactionType.INCOME -> "Salary"
                TransactionType.TRANSFER -> "Transfer"
                else -> "Subscriptions"
            }
        }.take(40)
        val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }?.take(300)
        val normalizedStart = normalizeRecurringDateMs(startTimestampMs).coerceAtLeast(1L)
        val anchorDay = extractDayOfMonth(normalizedStart)
        val ruleId = newValidId("rule")

        context.finLedgerDataStore.edit { prefs ->
            val rules = parseRecurring(prefs[KEY_RECURRING]).toMutableList()
            var nextDue = normalizedStart
            var lastPosted: Long? = null
            var postedCount = 0

            if (postFirstNow) {
                val txId = deterministicRecurringTxId(ruleId, normalizedStart)
                val txs = parseTransactions(prefs[KEY_TRANSACTIONS]).toMutableList()
                if (txs.none { it.id == txId }) {
                    val accounts = parseAccounts(prefs[KEY_ACCOUNTS]).ifEmpty { listOf(defaultCashAccount()) }.map { acc ->
                        when (type) {
                            TransactionType.EXPENSE -> if (acc.id == sourceAccount.id) acc.copy(balance = acc.balance - amount) else acc
                            TransactionType.INCOME -> if (acc.id == sourceAccount.id) acc.copy(balance = acc.balance + amount) else acc
                            TransactionType.TRANSFER -> when (acc.id) {
                                sourceAccount.id -> acc.copy(balance = acc.balance - amount)
                                destinationAccount?.id -> acc.copy(balance = acc.balance + amount)
                                else -> acc
                            }
                            TransactionType.ADJUSTMENT -> acc
                        }
                    }
                    txs.add(
                        TransactionRecord(
                            id = txId,
                            userId = "local",
                            type = type.name,
                            amount = amount,
                            category = cleanCategory,
                            accountId = sourceAccount.id,
                            accountName = sourceAccount.name.take(50),
                            toAccountId = if (type == TransactionType.TRANSFER) destinationAccount?.id else null,
                            toAccountName = if (type == TransactionType.TRANSFER) destinationAccount?.name?.take(50) else null,
                            note = (cleanNote ?: cleanTitle).take(300),
                            recurringId = ruleId,
                            timestampEpochMs = System.currentTimeMillis().coerceAtLeast(1L)
                        )
                    )
                    prefs[KEY_ACCOUNTS] = encodeAccounts(accounts)
                    prefs[KEY_TRANSACTIONS] = encodeTransactions(txs)
                    postedCount = 1
                    lastPosted = System.currentTimeMillis().coerceAtLeast(1L)
                }
                nextDue = advanceDueTimestampMs(normalizedStart, frequency, anchorDay)
            }

            rules.add(
                RecurringTransaction(
                    id = ruleId,
                    userId = "local",
                    title = cleanTitle,
                    type = type.name,
                    amount = amount,
                    category = cleanCategory,
                    accountId = sourceAccount.id,
                    accountName = sourceAccount.name.take(50),
                    toAccountId = if (type == TransactionType.TRANSFER) destinationAccount?.id else null,
                    toAccountName = if (type == TransactionType.TRANSFER) destinationAccount?.name?.take(50) else null,
                    frequency = frequency.name,
                    startTimestampMs = normalizedStart,
                    nextDueTimestampMs = nextDue,
                    dayOfMonth = anchorDay,
                    lastPostedTimestampMs = lastPosted,
                    active = active,
                    autoPost = autoPost,
                    note = cleanNote,
                    occurrencesPosted = postedCount
                )
            )
            prefs[KEY_RECURRING] = encodeRecurring(rules)
        }
        ruleId
    }

    suspend fun updateRecurringTransaction(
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
        note: String?
    ): Result<Unit> = runCatching {
        val cleanTitle = title.trim().take(60)
        require(cleanTitle.isNotEmpty()) { "Title is required." }
        require(type != TransactionType.ADJUSTMENT) { "Adjustments cannot be recurring." }
        require(amount.isFinite() && amount > 0.0 && amount <= 100_000_000.0) { "Amount must be greater than 0." }
        if (type == TransactionType.TRANSFER) {
            require(destinationAccount != null && destinationAccount.id != sourceAccount.id) {
                "Choose two different accounts for a recurring transfer."
            }
        }
        val cleanCategory = category.trim().ifEmpty {
            when (type) {
                TransactionType.INCOME -> "Salary"
                TransactionType.TRANSFER -> "Transfer"
                else -> "Subscriptions"
            }
        }.take(40)
        val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }?.take(300)
        val normalizedDue = normalizeRecurringDateMs(nextDueTimestampMs).coerceAtLeast(1L)
        val anchorDay = extractDayOfMonth(normalizedDue)

        context.finLedgerDataStore.edit { prefs ->
            val rules = parseRecurring(prefs[KEY_RECURRING]).map { existing ->
                if (existing.id == rule.id) {
                    existing.copy(
                        title = cleanTitle,
                        type = type.name,
                        amount = amount,
                        category = cleanCategory,
                        accountId = sourceAccount.id,
                        accountName = sourceAccount.name.take(50),
                        toAccountId = if (type == TransactionType.TRANSFER) destinationAccount?.id else null,
                        toAccountName = if (type == TransactionType.TRANSFER) destinationAccount?.name?.take(50) else null,
                        frequency = frequency.name,
                        nextDueTimestampMs = normalizedDue,
                        dayOfMonth = anchorDay,
                        active = active,
                        autoPost = autoPost,
                        note = cleanNote
                    )
                } else existing
            }
            prefs[KEY_RECURRING] = encodeRecurring(rules)
        }
    }

    suspend fun toggleRecurringActive(ruleId: String, active: Boolean): Result<Unit> = runCatching {
        context.finLedgerDataStore.edit { prefs ->
            val rules = parseRecurring(prefs[KEY_RECURRING]).map {
                if (it.id == ruleId) it.copy(active = active) else it
            }
            prefs[KEY_RECURRING] = encodeRecurring(rules)
        }
    }

    suspend fun deleteRecurringTransaction(ruleId: String): Result<Unit> = runCatching {
        context.finLedgerDataStore.edit { prefs ->
            val rules = parseRecurring(prefs[KEY_RECURRING]).filterNot { it.id == ruleId }
            prefs[KEY_RECURRING] = encodeRecurring(rules)
        }
    }

    suspend fun skipRecurringOccurrence(rule: RecurringTransaction): Result<Unit> = runCatching {
        val nextDue = advanceDueTimestampMs(
            currentDueMs = rule.nextDueTimestampMs.coerceAtLeast(System.currentTimeMillis()),
            frequency = rule.recurringFrequency,
            anchorDayOfMonth = rule.dayOfMonth
        )
        context.finLedgerDataStore.edit { prefs ->
            val rules = parseRecurring(prefs[KEY_RECURRING]).map {
                if (it.id == rule.id) it.copy(nextDueTimestampMs = nextDue) else it
            }
            prefs[KEY_RECURRING] = encodeRecurring(rules)
        }
    }

    suspend fun postRecurringNow(rule: RecurringTransaction): Result<Unit> = runCatching {
        val nowMs = System.currentTimeMillis()
        context.finLedgerDataStore.edit { prefs ->
            val rules = parseRecurring(prefs[KEY_RECURRING]).toMutableList()
            val idx = rules.indexOfFirst { it.id == rule.id }
            if (idx == -1) return@edit
            val current = rules[idx]
            val accounts = parseAccounts(prefs[KEY_ACCOUNTS]).ifEmpty { listOf(defaultCashAccount()) }
            val src = accounts.firstOrNull { it.id == current.accountId }
                ?: throw IllegalStateException("Linked account no longer exists.")
            val dst = if (current.transactionType == TransactionType.TRANSFER) {
                accounts.firstOrNull { it.id == current.toAccountId }
                    ?: throw IllegalStateException("Linked destination account no longer exists.")
            } else null

            val dueMs = current.nextDueTimestampMs.coerceAtLeast(1L)
            val txId = deterministicRecurringTxId(current.id, dueMs)
            val txs = parseTransactions(prefs[KEY_TRANSACTIONS]).toMutableList()
            var postedDelta = 0
            val updatedAccounts = if (txs.none { it.id == txId }) {
                postedDelta = 1
                txs.add(
                    TransactionRecord(
                        id = txId,
                        userId = "local",
                        type = current.transactionType.name,
                        amount = current.amount,
                        category = current.category,
                        accountId = src.id,
                        accountName = src.name.take(50),
                        toAccountId = dst?.id,
                        toAccountName = dst?.name?.take(50),
                        note = (current.note?.ifBlank { current.title } ?: current.title).take(300),
                        recurringId = current.id,
                        timestampEpochMs = nowMs.coerceAtLeast(1L)
                    )
                )
                accounts.map { acc ->
                    when (current.transactionType) {
                        TransactionType.EXPENSE -> if (acc.id == src.id) acc.copy(balance = acc.balance - current.amount) else acc
                        TransactionType.INCOME -> if (acc.id == src.id) acc.copy(balance = acc.balance + current.amount) else acc
                        TransactionType.TRANSFER -> when (acc.id) {
                            src.id -> acc.copy(balance = acc.balance - current.amount)
                            dst?.id -> acc.copy(balance = acc.balance + current.amount)
                            else -> acc
                        }
                        TransactionType.ADJUSTMENT -> acc
                    }
                }
            } else accounts

            val nextDue = advanceDueTimestampMs(dueMs, current.recurringFrequency, current.dayOfMonth)
            rules[idx] = current.copy(
                nextDueTimestampMs = nextDue,
                lastPostedTimestampMs = nowMs,
                occurrencesPosted = (current.occurrencesPosted + postedDelta).coerceAtMost(100_000)
            )
            prefs[KEY_ACCOUNTS] = encodeAccounts(updatedAccounts)
            prefs[KEY_TRANSACTIONS] = encodeTransactions(txs)
            prefs[KEY_RECURRING] = encodeRecurring(rules)
        }
    }

    suspend fun processDueRecurringTransactions(nowMs: Long = System.currentTimeMillis()): Result<List<String>> = runCatching {
        val postedTitles = mutableListOf<String>()
        val cutoffMs = endOfTodayMs(nowMs)
        context.finLedgerDataStore.edit { prefs ->
            val rules = parseRecurring(prefs[KEY_RECURRING]).toMutableList()
            if (rules.isEmpty()) return@edit
            var accounts = parseAccounts(prefs[KEY_ACCOUNTS]).ifEmpty { listOf(defaultCashAccount()) }
            val txs = parseTransactions(prefs[KEY_TRANSACTIONS]).toMutableList()
            var changed = false

            for (i in rules.indices) {
                var rule = rules[i]
                if (!rule.active || !rule.autoPost || rule.nextDueTimestampMs <= 0L || rule.nextDueTimestampMs > cutoffMs) {
                    continue
                }
                val srcExists = accounts.any { it.id == rule.accountId }
                val dstExists = rule.transactionType != TransactionType.TRANSFER ||
                    accounts.any { it.id == rule.toAccountId }
                if (!srcExists || !dstExists) continue

                var loops = 0
                while (rule.nextDueTimestampMs <= cutoffMs && loops < MAX_AUTO_POST_CATCHUP_PER_RULE) {
                    val dueMs = rule.nextDueTimestampMs
                    val txId = deterministicRecurringTxId(rule.id, dueMs)
                    val alreadyExists = txs.any { it.id == txId }
                    if (!alreadyExists) {
                        val src = accounts.first { it.id == rule.accountId }
                        val dst = if (rule.transactionType == TransactionType.TRANSFER) {
                            accounts.first { it.id == rule.toAccountId }
                        } else null
                        txs.add(
                            TransactionRecord(
                                id = txId,
                                userId = "local",
                                type = rule.transactionType.name,
                                amount = rule.amount,
                                category = rule.category,
                                accountId = src.id,
                                accountName = src.name.take(50),
                                toAccountId = dst?.id,
                                toAccountName = dst?.name?.take(50),
                                note = (rule.note?.ifBlank { rule.title } ?: rule.title).take(300),
                                recurringId = rule.id,
                                timestampEpochMs = dueMs.coerceAtMost(nowMs).coerceAtLeast(1L)
                            )
                        )
                        accounts = accounts.map { acc ->
                            when (rule.transactionType) {
                                TransactionType.EXPENSE -> if (acc.id == src.id) acc.copy(balance = acc.balance - rule.amount) else acc
                                TransactionType.INCOME -> if (acc.id == src.id) acc.copy(balance = acc.balance + rule.amount) else acc
                                TransactionType.TRANSFER -> when (acc.id) {
                                    src.id -> acc.copy(balance = acc.balance - rule.amount)
                                    dst?.id -> acc.copy(balance = acc.balance + rule.amount)
                                    else -> acc
                                }
                                TransactionType.ADJUSTMENT -> acc
                            }
                        }
                        postedTitles.add(rule.title)
                        rule = rule.copy(
                            lastPostedTimestampMs = dueMs.coerceAtMost(nowMs).coerceAtLeast(1L),
                            occurrencesPosted = (rule.occurrencesPosted + 1).coerceAtMost(100_000)
                        )
                    }
                    val nextDue = advanceDueTimestampMs(dueMs, rule.recurringFrequency, rule.dayOfMonth)
                    if (nextDue <= dueMs) break
                    rule = rule.copy(nextDueTimestampMs = nextDue)
                    changed = true
                    loops++
                }
                rules[i] = rule
            }

            if (changed) {
                prefs[KEY_ACCOUNTS] = encodeAccounts(accounts)
                prefs[KEY_TRANSACTIONS] = encodeTransactions(txs)
                prefs[KEY_RECURRING] = encodeRecurring(rules)
            }
        }
        postedTitles
    }

    private fun encodeProfile(p: UserProfile): String = JSONObject().apply {
        put("currencySymbol", p.currencySymbol)
        put("showBalance", p.showBalance)
        put("monthlyBudget", p.monthlyBudget)
    }.toString()

    private fun parseProfile(raw: String?): UserProfile {
        if (raw.isNullOrBlank()) return defaultProfile()
        return try {
            val obj = JSONObject(raw)
            val budget = obj.optDouble("monthlyBudget", 0.0).takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
            UserProfile(
                id = "local_profile",
                userId = "local",
                currencySymbol = obj.optString("currencySymbol", "₹").takeIf { it in SUPPORTED_CURRENCIES } ?: "₹",
                showBalance = obj.optBoolean("showBalance", true),
                monthlyBudget = budget
            )
        } catch (_: Exception) {
            defaultProfile()
        }
    }

    private fun encodeAccounts(list: List<Account>): String {
        val arr = JSONArray()
        list.forEach { acc ->
            arr.put(JSONObject().apply {
                put("id", acc.id)
                put("name", acc.name)
                put("type", acc.type)
                put("balance", if (acc.balance.isFinite()) acc.balance else 0.0)
                put("initialBalance", if (acc.initialBalance.isFinite()) acc.initialBalance else 0.0)
                put("linkedPaymentModes", JSONArray(acc.linkedPaymentModes))
                acc.creditLimit?.takeIf { it.isFinite() }?.let { put("creditLimit", it) }
                acc.dueDay?.let { put("dueDay", it) }
                acc.statementDay?.let { put("statementDay", it) }
                acc.emiAmount?.takeIf { it.isFinite() }?.let { put("emiAmount", it) }
                acc.counterparty?.takeIf { it.isNotBlank() }?.let { put("counterparty", it) }
            })
        }
        return arr.toString()
    }

    private fun parseAccounts(raw: String?): List<Account> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    try {
                        val obj = arr.getJSONObject(i)
                        val modesArr = obj.optJSONArray("linkedPaymentModes")
                        val modes = buildList {
                            if (modesArr != null) {
                                for (j in 0 until modesArr.length()) {
                                    val m = modesArr.optString(j)
                                    if (m.isNotBlank()) add(m)
                                }
                            }
                        }
                        val bal = obj.optDouble("balance", 0.0).takeIf { it.isFinite() } ?: 0.0
                        val initBal = obj.optDouble("initialBalance", 0.0).takeIf { it.isFinite() } ?: 0.0
                        val limit = if (obj.has("creditLimit") && !obj.isNull("creditLimit")) {
                            obj.optDouble("creditLimit").takeIf { it.isFinite() && it >= 0.0 }
                        } else null
                        val emiAmt = if (obj.has("emiAmount") && !obj.isNull("emiAmount")) {
                            obj.optDouble("emiAmount").takeIf { it.isFinite() && it >= 0.0 }
                        } else null
                        add(
                            Account(
                                id = obj.getString("id"),
                                userId = "local",
                                name = obj.optString("name", "Cash"),
                                type = obj.optString("type", AccountType.CASH.name),
                                balance = bal,
                                initialBalance = initBal,
                                linkedPaymentModes = modes,
                                creditLimit = limit,
                                dueDay = if (obj.has("dueDay") && !obj.isNull("dueDay")) obj.optInt("dueDay").takeIf { it in 1..31 } else null,
                                statementDay = if (obj.has("statementDay") && !obj.isNull("statementDay")) obj.optInt("statementDay").takeIf { it in 1..31 } else null,
                                emiAmount = emiAmt,
                                counterparty = obj.optString("counterparty", "").takeIf { it.isNotBlank() }
                            )
                        )
                    } catch (_: Exception) {
                        // Skip malformed account record instead of losing entire list
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodeEmis(list: List<CreditCardEmi>): String {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(JSONObject().apply {
                put("id", e.id)
                put("accountId", e.accountId)
                put("accountName", e.accountName)
                put("title", e.title)
                put("totalAmount", e.totalAmount)
                put("monthlyInstallment", e.monthlyInstallment)
                e.interestRateAnnual?.takeIf { it.isFinite() }?.let { put("interestRateAnnual", it) }
                e.processingFee?.takeIf { it.isFinite() }?.let { put("processingFee", it) }
                put("tenureMonths", e.tenureMonths)
                put("paidMonths", e.paidMonths)
                put("remainingAmount", e.remainingAmount)
                put("billingDay", e.billingDay)
                put("limitBlocked", e.limitBlocked)
                put("startTimestampMs", e.startTimestampMs)
                put("status", e.status)
                e.lastPaidTimestampMs?.let { put("lastPaidTimestampMs", it) }
                e.note?.takeIf { it.isNotBlank() }?.let { put("note", it) }
            })
        }
        return arr.toString()
    }

    private fun parseEmis(raw: String?): List<CreditCardEmi> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    try {
                        val obj = arr.getJSONObject(i)
                        val total = obj.optDouble("totalAmount", 0.0).takeIf { it.isFinite() && it > 0.0 } ?: continue
                        val monthly = obj.optDouble("monthlyInstallment", 0.0).takeIf { it.isFinite() && it > 0.0 } ?: continue
                        val tenure = obj.optInt("tenureMonths", 1).coerceIn(1, 360)
                        val paid = obj.optInt("paidMonths", 0).coerceIn(0, tenure)
                        val rem = obj.optDouble("remainingAmount", 0.0).takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
                        add(
                            CreditCardEmi(
                                id = obj.getString("id"),
                                userId = "local",
                                accountId = obj.getString("accountId"),
                                accountName = obj.optString("accountName", "Credit Card"),
                                title = obj.optString("title", "EMI Plan"),
                                totalAmount = total,
                                monthlyInstallment = monthly,
                                interestRateAnnual = if (obj.has("interestRateAnnual") && !obj.isNull("interestRateAnnual")) {
                                    obj.optDouble("interestRateAnnual").takeIf { it.isFinite() && it >= 0.0 }
                                } else null,
                                processingFee = if (obj.has("processingFee") && !obj.isNull("processingFee")) {
                                    obj.optDouble("processingFee").takeIf { it.isFinite() && it >= 0.0 }
                                } else null,
                                tenureMonths = tenure,
                                paidMonths = paid,
                                remainingAmount = rem,
                                billingDay = obj.optInt("billingDay", 1).coerceIn(1, 31),
                                limitBlocked = obj.optBoolean("limitBlocked", true),
                                startTimestampMs = obj.optLong("startTimestampMs", System.currentTimeMillis()).coerceAtLeast(1L),
                                status = obj.optString("status", EmiStatus.ACTIVE.name),
                                lastPaidTimestampMs = if (obj.has("lastPaidTimestampMs") && !obj.isNull("lastPaidTimestampMs")) {
                                    obj.optLong("lastPaidTimestampMs").takeIf { it > 0L }
                                } else null,
                                note = obj.optString("note", "").takeIf { it.isNotBlank() }
                            )
                        )
                    } catch (_: Exception) {
                        // Skip malformed EMI entry
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodeBills(list: List<CreditCardBill>): String {
        val arr = JSONArray()
        list.forEach { b ->
            arr.put(JSONObject().apply {
                put("id", b.id)
                put("accountId", b.accountId)
                put("accountName", b.accountName)
                put("periodLabel", b.periodLabel)
                put("statementDateMs", b.statementDateMs)
                put("dueDateMs", b.dueDateMs)
                put("totalDue", b.totalDue)
                b.minimumDue?.takeIf { it.isFinite() }?.let { put("minimumDue", it) }
                put("paidAmount", b.paidAmount)
                put("status", b.status)
                b.note?.takeIf { it.isNotBlank() }?.let { put("note", it) }
            })
        }
        return arr.toString()
    }

    private fun parseBills(raw: String?): List<CreditCardBill> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    try {
                        val obj = arr.getJSONObject(i)
                        val total = obj.optDouble("totalDue", 0.0).takeIf { it.isFinite() && it > 0.0 } ?: continue
                        val paid = obj.optDouble("paidAmount", 0.0).takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
                        add(
                            CreditCardBill(
                                id = obj.getString("id"),
                                userId = "local",
                                accountId = obj.getString("accountId"),
                                accountName = obj.optString("accountName", "Credit Card"),
                                periodLabel = obj.optString("periodLabel", "Statement"),
                                statementDateMs = obj.optLong("statementDateMs", System.currentTimeMillis()).coerceAtLeast(1L),
                                dueDateMs = obj.optLong("dueDateMs", System.currentTimeMillis()).coerceAtLeast(1L),
                                totalDue = total,
                                minimumDue = if (obj.has("minimumDue") && !obj.isNull("minimumDue")) {
                                    obj.optDouble("minimumDue").takeIf { it.isFinite() && it >= 0.0 }
                                } else null,
                                paidAmount = paid,
                                status = obj.optString("status", BillStatus.UNPAID.name),
                                note = obj.optString("note", "").takeIf { it.isNotBlank() }
                            )
                        )
                    } catch (_: Exception) {
                        // Skip malformed bill entry
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodeTransactions(list: List<TransactionRecord>): String {
        val arr = JSONArray()
        list.forEach { tx ->
            arr.put(JSONObject().apply {
                put("id", tx.id)
                put("type", tx.type)
                put("amount", tx.amount)
                put("category", tx.category)
                put("accountId", tx.accountId)
                put("accountName", tx.accountName)
                if (!tx.toAccountId.isNullOrBlank()) put("toAccountId", tx.toAccountId)
                if (!tx.toAccountName.isNullOrBlank()) put("toAccountName", tx.toAccountName)
                if (!tx.paymentModeLabel.isNullOrBlank()) put("paymentModeLabel", tx.paymentModeLabel)
                if (!tx.note.isNullOrBlank()) put("note", tx.note)
                if (!tx.attachmentUri.isNullOrBlank()) put("attachmentUri", tx.attachmentUri)
                if (!tx.adjustmentDirection.isNullOrBlank()) put("adjustmentDirection", tx.adjustmentDirection)
                if (!tx.recurringId.isNullOrBlank()) put("recurringId", tx.recurringId)
                put("timestampEpochMs", tx.timestampEpochMs)
            })
        }
        return arr.toString()
    }

    private fun parseTransactions(raw: String?): List<TransactionRecord> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    try {
                        val obj = arr.getJSONObject(i)
                        val amt = obj.optDouble("amount", 0.0).takeIf { it.isFinite() && it > 0.0 } ?: continue
                        add(
                            TransactionRecord(
                                id = obj.getString("id"),
                                userId = "local",
                                type = obj.optString("type", TransactionType.EXPENSE.name),
                                amount = amt,
                                category = obj.optString("category", "Shopping"),
                                accountId = obj.optString("accountId", DEFAULT_CASH_ID),
                                accountName = obj.optString("accountName", "Cash"),
                                toAccountId = obj.optString("toAccountId", "").takeIf { it.isNotBlank() },
                                toAccountName = obj.optString("toAccountName", "").takeIf { it.isNotBlank() },
                                paymentModeLabel = obj.optString("paymentModeLabel", "").takeIf { it.isNotBlank() },
                                note = obj.optString("note", "").takeIf { it.isNotBlank() },
                                attachmentUri = obj.optString("attachmentUri", "").takeIf { isSafeLocalAttachmentUri(it) },
                                adjustmentDirection = obj.optString("adjustmentDirection", "").takeIf { it.isNotBlank() },
                                recurringId = obj.optString("recurringId", "").takeIf { it.isNotBlank() },
                                timestampEpochMs = obj.optLong("timestampEpochMs", System.currentTimeMillis()).coerceAtLeast(1L)
                            )
                        )
                    } catch (_: Exception) {
                        // Skip malformed transaction entry instead of dropping all history
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodeRecurring(list: List<RecurringTransaction>): String {
        val arr = JSONArray()
        list.forEach { r ->
            arr.put(JSONObject().apply {
                put("id", r.id)
                put("title", r.title)
                put("type", r.type)
                put("amount", if (r.amount.isFinite()) r.amount else 0.0)
                put("category", r.category)
                put("accountId", r.accountId)
                put("accountName", r.accountName)
                if (!r.toAccountId.isNullOrBlank()) put("toAccountId", r.toAccountId)
                if (!r.toAccountName.isNullOrBlank()) put("toAccountName", r.toAccountName)
                put("frequency", r.frequency)
                put("startTimestampMs", r.startTimestampMs)
                put("nextDueTimestampMs", r.nextDueTimestampMs)
                r.dayOfMonth?.let { put("dayOfMonth", it) }
                r.lastPostedTimestampMs?.let { put("lastPostedTimestampMs", it) }
                put("active", r.active)
                put("autoPost", r.autoPost)
                r.note?.takeIf { it.isNotBlank() }?.let { put("note", it) }
                put("occurrencesPosted", r.occurrencesPosted)
            })
        }
        return arr.toString()
    }

    private fun parseRecurring(raw: String?): List<RecurringTransaction> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    try {
                        val obj = arr.getJSONObject(i)
                        val amt = obj.optDouble("amount", 0.0).takeIf { it.isFinite() && it > 0.0 } ?: continue
                        val startMs = obj.optLong("startTimestampMs", System.currentTimeMillis()).coerceAtLeast(1L)
                        val nextMs = obj.optLong("nextDueTimestampMs", startMs).coerceAtLeast(1L)
                        add(
                            RecurringTransaction(
                                id = obj.getString("id"),
                                userId = "local",
                                title = obj.optString("title", "Recurring"),
                                type = obj.optString("type", TransactionType.EXPENSE.name),
                                amount = amt,
                                category = obj.optString("category", "Subscriptions"),
                                accountId = obj.optString("accountId", DEFAULT_CASH_ID),
                                accountName = obj.optString("accountName", "Cash"),
                                toAccountId = obj.optString("toAccountId", "").takeIf { it.isNotBlank() },
                                toAccountName = obj.optString("toAccountName", "").takeIf { it.isNotBlank() },
                                frequency = obj.optString("frequency", RecurringFrequency.MONTHLY.name),
                                startTimestampMs = startMs,
                                nextDueTimestampMs = nextMs,
                                dayOfMonth = if (obj.has("dayOfMonth") && !obj.isNull("dayOfMonth")) obj.optInt("dayOfMonth").takeIf { it in 1..31 } else null,
                                lastPostedTimestampMs = if (obj.has("lastPostedTimestampMs") && !obj.isNull("lastPostedTimestampMs")) obj.optLong("lastPostedTimestampMs").takeIf { it > 0L } else null,
                                active = obj.optBoolean("active", true),
                                autoPost = obj.optBoolean("autoPost", true),
                                note = obj.optString("note", "").takeIf { it.isNotBlank() },
                                occurrencesPosted = obj.optInt("occurrencesPosted", 0).coerceAtLeast(0)
                            )
                        )
                    } catch (_: Exception) {
                        // Skip malformed recurring rule
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodeDetectedAlerts(list: List<DetectedTransactionAlert>): String {
        val arr = JSONArray()
        list.forEach { a ->
            arr.put(JSONObject().apply {
                put("id", a.id)
                put("type", a.type)
                put("amount", if (a.amount.isFinite()) a.amount else 0.0)
                put("merchant", a.merchant)
                put("suggestedCategory", a.suggestedCategory)
                if (!a.accountHint.isNullOrBlank()) put("accountHint", a.accountHint)
                put("sourceApp", a.sourceApp)
                put("sourcePackage", a.sourcePackage)
                put("rawSnippet", a.rawSnippet)
                put("timestampEpochMs", a.timestampEpochMs)
                put("fingerprint", a.fingerprint)
            })
        }
        return arr.toString()
    }

    private fun parseDetectedAlerts(raw: String?): List<DetectedTransactionAlert> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    try {
                        val obj = arr.getJSONObject(i)
                        val amt = obj.optDouble("amount", 0.0).takeIf { it.isFinite() && it > 0.0 } ?: continue
                        add(
                            DetectedTransactionAlert(
                                id = obj.getString("id"),
                                type = obj.optString("type", TransactionType.EXPENSE.name),
                                amount = amt,
                                merchant = obj.optString("merchant", ""),
                                suggestedCategory = obj.optString("suggestedCategory", "Other"),
                                accountHint = obj.optString("accountHint", "").takeIf { it.isNotBlank() },
                                sourceApp = obj.optString("sourceApp", "Notification"),
                                sourcePackage = obj.optString("sourcePackage", ""),
                                rawSnippet = obj.optString("rawSnippet", ""),
                                timestampEpochMs = obj.optLong("timestampEpochMs", System.currentTimeMillis()).coerceAtLeast(1L),
                                fingerprint = obj.optString("fingerprint", "")
                            )
                        )
                    } catch (_: Exception) {
                        // Skip malformed alert
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodeStringList(list: List<String>): String {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        return arr.toString()
    }

    private fun parseStringList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val value = arr.optString(i, "")
                    if (value.isNotBlank()) add(value)
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodeSavedVoiceRecordings(list: List<SavedVoiceRecording>): String {
        val arr = JSONArray()
        list.forEach { r ->
            arr.put(JSONObject().apply {
                put("id", r.id)
                put("filePath", r.filePath)
                put("durationMs", r.durationMs)
                put("sizeBytes", r.sizeBytes)
                put("createdAtMs", r.createdAtMs)
                put("label", r.label)
            })
        }
        return arr.toString()
    }

    private fun parseSavedVoiceRecordings(raw: String?): List<SavedVoiceRecording> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "")
                    val path = obj.optString("filePath", "")
                    if (id.isBlank() || path.isBlank()) continue
                    add(
                        SavedVoiceRecording(
                            id = id,
                            filePath = path,
                            durationMs = obj.optLong("durationMs", 0L).coerceAtLeast(0L),
                            sizeBytes = obj.optLong("sizeBytes", 0L).coerceAtLeast(0L),
                            createdAtMs = obj.optLong("createdAtMs", 0L).coerceAtLeast(0L),
                            label = obj.optString("label", "")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
