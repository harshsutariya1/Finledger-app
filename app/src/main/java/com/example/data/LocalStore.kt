package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.abs

private val Context.finLedgerDataStore by preferencesDataStore(name = "finledger_local_store")

data class LocalSnapshot(
    val profile: UserProfile,
    val accounts: List<Account>,
    val transactions: List<TransactionRecord>,
    val hasCustomProfileChanges: Boolean
) {
    /**
     * True when the user has created meaningful local records (more than just the
     * untouched default 0-balance Cash account) that should be uploaded on Google Sign-In.
     */
    val hasDataToMigrate: Boolean
        get() = transactions.isNotEmpty() ||
            accounts.any { it.id != LocalStore.DEFAULT_CASH_ID || abs(it.balance) > 0.001 || it.linkedPaymentModes.isNotEmpty() } ||
            hasCustomProfileChanges
}

class LocalStore(private val context: Context) {

    companion object {
        const val DEFAULT_CASH_ID = "cash_default"
        private val KEY_PROFILE = stringPreferencesKey("local_profile_json")
        private val KEY_ACCOUNTS = stringPreferencesKey("local_accounts_json")
        private val KEY_TRANSACTIONS = stringPreferencesKey("local_transactions_json")
        private val KEY_PROFILE_MODIFIED = stringPreferencesKey("local_profile_modified")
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
        }
    }

    suspend fun getSnapshot(): LocalSnapshot {
        val prefs = context.finLedgerDataStore.data.first()
        val accounts = parseAccounts(prefs[KEY_ACCOUNTS])
        return LocalSnapshot(
            profile = parseProfile(prefs[KEY_PROFILE]),
            accounts = sortAccounts(accounts.ifEmpty { listOf(defaultCashAccount()) }),
            transactions = parseTransactions(prefs[KEY_TRANSACTIONS]).sortedByDescending { it.timestampEpochMs },
            hasCustomProfileChanges = prefs[KEY_PROFILE_MODIFIED] == "true"
        )
    }

    suspend fun clearAllAfterMigration() {
        context.finLedgerDataStore.edit { prefs ->
            prefs.remove(KEY_PROFILE)
            prefs.remove(KEY_ACCOUNTS)
            prefs.remove(KEY_TRANSACTIONS)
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
        counterparty: String? = null
    ): Result<String> = runCatching {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty() && trimmed.length <= 50) { "Account name must be 1 to 50 characters." }
        val cleanedModes = linkedPaymentModes.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(10)
        val cleanCounterparty = counterparty?.trim()?.takeIf { it.isNotEmpty() }?.take(60)
        val cleanLimit = creditLimit?.takeIf { it.isFinite() && it >= 0.0 && it <= 1_000_000_000.0 }
        val cleanDueDay = dueDay?.takeIf { it in 1..31 }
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
        counterparty: String? = null
    ): Result<Unit> = runCatching {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty() && trimmed.length <= 50) { "Account name must be 1 to 50 characters." }
        val cleanedModes = linkedPaymentModes.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(10)
        val cleanCounterparty = counterparty?.trim()?.takeIf { it.isNotEmpty() }?.take(60)
        val cleanLimit = creditLimit?.takeIf { it.isFinite() && it >= 0.0 && it <= 1_000_000_000.0 }
        val cleanDueDay = dueDay?.takeIf { it in 1..31 }
        context.finLedgerDataStore.edit { prefs ->
            val accounts = parseAccounts(prefs[KEY_ACCOUNTS]).map { acc ->
                if (acc.id == accountId) acc.copy(
                    name = trimmed,
                    type = type.name,
                    linkedPaymentModes = cleanedModes,
                    creditLimit = cleanLimit,
                    dueDay = cleanDueDay,
                    counterparty = cleanCounterparty
                ) else acc
            }
            prefs[KEY_ACCOUNTS] = encodeAccounts(accounts)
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
                    tags = emptyList(),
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
            val accounts = parseAccounts(prefs[KEY_ACCOUNTS]).filterNot { it.id == accountId }
            prefs[KEY_ACCOUNTS] = encodeAccounts(accounts)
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
        tags: List<String> = emptyList(),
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
        val cleanAttachment = attachmentUri?.trim()?.takeIf { it.isNotEmpty() }?.take(500)
        val cleanTags = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(10)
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
                    tags = cleanTags,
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
        tags: List<String> = emptyList(),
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
        val cleanAttachment = attachmentUri?.trim()?.takeIf { it.isNotEmpty() }?.take(500)
        val cleanTags = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(10)

        context.finLedgerDataStore.edit { prefs ->
            val accounts = parseAccounts(prefs[KEY_ACCOUNTS]).ifEmpty { listOf(defaultCashAccount()) }.map { acc ->
                var bal = acc.balance
                // Reverse old effect
                when (oldTx.transactionType) {
                    TransactionType.EXPENSE -> if (acc.id == oldTx.accountId) bal += oldTx.amount
                    TransactionType.INCOME -> if (acc.id == oldTx.accountId) bal -= oldTx.amount
                    TransactionType.TRANSFER -> {
                        if (acc.id == oldTx.accountId) bal += oldTx.amount
                        if (acc.id == oldTx.toAccountId) bal -= oldTx.amount
                    }
                    TransactionType.ADJUSTMENT -> {
                        if (acc.id == oldTx.accountId) {
                            bal += if (oldTx.isCreditEntry) -oldTx.amount else oldTx.amount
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
                            val isCredit = AdjustmentDirection.fromRaw(oldTx.adjustmentDirection) == AdjustmentDirection.CREDIT
                            bal += if (isCredit) amount else -amount
                        }
                    }
                }
                acc.copy(balance = bal)
            }
            val txs = parseTransactions(prefs[KEY_TRANSACTIONS]).map { existing ->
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
                        tags = cleanTags,
                        attachmentUri = cleanAttachment,
                        adjustmentDirection = if (type == TransactionType.ADJUSTMENT) oldTx.adjustmentDirection else null,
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
                            AccountType.WALLET -> listOf("Wallet Transfer", "UPI")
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
                        tags = (entry.tags + "paytm-import").map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(10),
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
            val txs = parseTransactions(prefs[KEY_TRANSACTIONS]).filterNot { it.id == tx.id }
            val accounts = parseAccounts(prefs[KEY_ACCOUNTS]).map { acc ->
                when (tx.transactionType) {
                    TransactionType.EXPENSE -> if (acc.id == tx.accountId) acc.copy(balance = acc.balance + tx.amount) else acc
                    TransactionType.INCOME -> if (acc.id == tx.accountId) acc.copy(balance = acc.balance - tx.amount) else acc
                    TransactionType.TRANSFER -> when (acc.id) {
                        tx.accountId -> acc.copy(balance = acc.balance + tx.amount)
                        tx.toAccountId -> acc.copy(balance = acc.balance - tx.amount)
                        else -> acc
                    }
                    TransactionType.ADJUSTMENT -> {
                        if (acc.id == tx.accountId) {
                            val reverse = if (tx.isCreditEntry) -tx.amount else tx.amount
                            acc.copy(balance = acc.balance + reverse)
                        } else acc
                    }
                }
            }
            prefs[KEY_ACCOUNTS] = encodeAccounts(accounts)
            prefs[KEY_TRANSACTIONS] = encodeTransactions(txs)
        }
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
                put("tags", JSONArray(tx.tags))
                if (!tx.attachmentUri.isNullOrBlank()) put("attachmentUri", tx.attachmentUri)
                if (!tx.adjustmentDirection.isNullOrBlank()) put("adjustmentDirection", tx.adjustmentDirection)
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
                        val tagsArr = obj.optJSONArray("tags")
                        val tags = buildList {
                            if (tagsArr != null) {
                                for (j in 0 until tagsArr.length()) {
                                    val t = tagsArr.optString(j)
                                    if (t.isNotBlank()) add(t)
                                }
                            }
                        }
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
                                tags = tags,
                                attachmentUri = obj.optString("attachmentUri", "").takeIf { it.isNotBlank() },
                                adjustmentDirection = obj.optString("adjustmentDirection", "").takeIf { it.isNotBlank() },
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
}
