package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.math.abs

class FinLedgerRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) { "User must be signed in with Google before accessing Firestore." }
        return uid
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)
    private fun accountsCol(uid: String) = userDoc(uid).collection("accounts")
    private fun transactionsCol(uid: String) = userDoc(uid).collection("transactions")
    private fun emisCol(uid: String) = userDoc(uid).collection("emis")
    private fun billsCol(uid: String) = userDoc(uid).collection("bills")

    fun observeUserProfile(): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            userDoc(uid).snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeAccounts(): Flow<List<Account>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/accounts"
        emitAll(
            accountsCol(uid).snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Account::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareBy<Account> { if (it.accountType == AccountType.CASH) 0 else 1 }
                                .thenBy { it.name.lowercase() }
                        )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeTransactions(): Flow<List<TransactionRecord>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/transactions"
        emitAll(
            transactionsCol(uid)
                .orderBy("timestampEpochMs", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(TransactionRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeEmis(): Flow<List<CreditCardEmi>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/emis"
        emitAll(
            emisCol(uid).snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CreditCardEmi::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareBy<CreditCardEmi> { if (it.emiStatus == EmiStatus.ACTIVE) 0 else 1 }
                                .thenBy { it.billingDay }
                                .thenBy { it.title.lowercase() }
                        )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeBills(): Flow<List<CreditCardBill>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/bills"
        emitAll(
            billsCol(uid)
                .orderBy("statementDateMs", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CreditCardBill::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureStarterData(): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val profileRef = userDoc(uid)
            path = profileRef.path
            val profileSnap = profileRef.get().await()
            if (!profileSnap.exists()) {
                val profilePayload = mapOf(
                    "userId" to uid,
                    "currencySymbol" to "₹",
                    "showBalance" to true,
                    "monthlyBudget" to 0.0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                profileRef.set(profilePayload).await()
            }

            val existingAccounts = accountsCol(uid).limit(1).get().await()
            if (existingAccounts.isEmpty) {
                val cashRef = accountsCol(uid).document("cash_default")
                path = cashRef.path
                val cashPayload = mapOf(
                    "userId" to uid,
                    "name" to "Cash",
                    "type" to AccountType.CASH.name,
                    "balance" to 0.0,
                    "initialBalance" to 0.0,
                    "linkedPaymentModes" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                cashRef.set(cashPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Uploads all locally saved guest data into the signed-in user's Firestore collections.
     * Accounts are committed before transactions so security-rule exists() checks pass.
     */
    suspend fun migrateLocalData(snapshot: LocalSnapshot): Result<Pair<Int, Int>> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val profileRef = userDoc(uid)
            path = profileRef.path
            val profileSnap = profileRef.get().await()
            if (!profileSnap.exists()) {
                profileRef.set(
                    mapOf(
                        "userId" to uid,
                        "currencySymbol" to snapshot.profile.currencySymbol.takeIf { it in SUPPORTED_CURRENCIES }.orEmpty().ifEmpty { "₹" },
                        "showBalance" to snapshot.profile.showBalance,
                        "monthlyBudget" to snapshot.profile.monthlyBudget.coerceAtLeast(0.0),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else if (snapshot.hasCustomProfileChanges) {
                profileRef.update(
                    mapOf(
                        "currencySymbol" to snapshot.profile.currencySymbol.takeIf { it in SUPPORTED_CURRENCIES }.orEmpty().ifEmpty { "₹" },
                        "showBalance" to snapshot.profile.showBalance,
                        "monthlyBudget" to snapshot.profile.monthlyBudget.coerceAtLeast(0.0),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            // Fetch existing remote account IDs to avoid overwriting existing cloud accounts
            path = accountsCol(uid).path
            val existingRemoteIds = accountsCol(uid).get().await().documents.map { it.id }.toSet()

            var migratedAccounts = 0
            val accountChunks = snapshot.accounts.chunked(400)
            for (chunk in accountChunks) {
                val batch = db.batch()
                var hasOps = false
                chunk.forEach { acc ->
                    val accRef = accountsCol(uid).document(acc.id)
                    if (acc.id !in existingRemoteIds) {
                        val payload = mapOf<String, Any?>(
                            "userId" to uid,
                            "name" to acc.name.trim().ifEmpty { "Account" }.take(50),
                            "type" to acc.accountType.name,
                            "balance" to acc.balance.coerceIn(-1_000_000_000.0, 1_000_000_000.0),
                            "initialBalance" to acc.initialBalance.coerceIn(-1_000_000_000.0, 1_000_000_000.0),
                            "linkedPaymentModes" to acc.linkedPaymentModes.take(10),
                            "creditLimit" to acc.creditLimit?.takeIf { it >= 0.0 && it <= 1_000_000_000.0 },
                            "dueDay" to acc.dueDay?.takeIf { it in 1..31 },
                            "statementDay" to acc.statementDay?.takeIf { it in 1..31 },
                            "emiAmount" to acc.emiAmount?.takeIf { it.isFinite() && it in 0.0..100_000_000.0 },
                            "counterparty" to acc.counterparty?.trim()?.takeIf { it.isNotEmpty() }?.take(60),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        ).filterValues { it != null }
                        batch.set(accRef, payload)
                        migratedAccounts++
                        hasOps = true
                    } else if (acc.id == LocalStore.DEFAULT_CASH_ID && kotlin.math.abs(acc.balance) > 0.001) {
                        // Merge local cash balance delta into existing cloud default cash account
                        batch.update(
                            accRef,
                            mapOf(
                                "balance" to FieldValue.increment(acc.balance),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        migratedAccounts++
                        hasOps = true
                    }
                }
                if (hasOps) batch.commit().await()
            }

            // Ensure default cash exists if neither local nor remote had any accounts
            if (existingRemoteIds.isEmpty() && snapshot.accounts.isEmpty()) {
                accountsCol(uid).document(LocalStore.DEFAULT_CASH_ID).set(
                    mapOf(
                        "userId" to uid,
                        "name" to "Cash",
                        "type" to AccountType.CASH.name,
                        "balance" to 0.0,
                        "initialBalance" to 0.0,
                        "linkedPaymentModes" to emptyList<String>(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            // Now commit transactions referencing those committed accounts
            val validAccountIds = existingRemoteIds + snapshot.accounts.map { it.id }.toSet()
            val validTransactions = snapshot.transactions.filter { tx ->
                tx.accountId in validAccountIds &&
                    (tx.toAccountId.isNullOrBlank() || tx.toAccountId in validAccountIds) &&
                    tx.amount > 0.0
            }

            path = transactionsCol(uid).path
            var migratedTxs = 0
            for (chunk in validTransactions.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { tx ->
                    val txRef = transactionsCol(uid).document(tx.id)
                    val payload = mapOf<String, Any?>(
                        "userId" to uid,
                        "type" to tx.transactionType.name,
                        "amount" to tx.amount.coerceAtMost(100_000_000.0),
                        "category" to tx.category.trim().ifEmpty { "Shopping" }.take(40),
                        "accountId" to tx.accountId,
                        "accountName" to tx.accountName.trim().ifEmpty { "Cash" }.take(50),
                        "toAccountId" to tx.toAccountId?.takeIf { it.isNotBlank() },
                        "toAccountName" to tx.toAccountName?.takeIf { it.isNotBlank() }?.take(50),
                        "paymentModeLabel" to tx.paymentModeLabel?.takeIf { it.isNotBlank() }?.take(40),
                        "note" to tx.note?.takeIf { it.isNotBlank() }?.take(300),
                        "tags" to tx.tags.take(10),
                        "attachmentUri" to tx.attachmentUri?.takeIf { it.isNotBlank() }?.take(500),
                        "adjustmentDirection" to tx.adjustmentDirection?.takeIf { it == "CREDIT" || it == "DEBIT" },
                        "timestampEpochMs" to tx.timestampEpochMs.coerceAtLeast(1L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    batch.set(txRef, payload)
                    migratedTxs++
                }
                batch.commit().await()
            }

            // Migrate credit card EMIs referencing valid committed accounts
            val validEmis = snapshot.emis.filter { it.accountId in validAccountIds && it.totalAmount > 0.0 && it.monthlyInstallment > 0.0 }
            path = emisCol(uid).path
            for (chunk in validEmis.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { e ->
                    val tenure = e.tenureMonths.coerceIn(1, 360)
                    val paid = e.paidMonths.coerceIn(0, tenure)
                    val payload = mapOf<String, Any?>(
                        "userId" to uid,
                        "accountId" to e.accountId,
                        "accountName" to e.accountName.trim().ifEmpty { "Credit Card" }.take(50),
                        "title" to e.title.trim().ifEmpty { "EMI" }.take(60),
                        "totalAmount" to e.totalAmount.coerceIn(0.01, 100_000_000.0),
                        "monthlyInstallment" to e.monthlyInstallment.coerceIn(0.01, 100_000_000.0),
                        "interestRateAnnual" to e.interestRateAnnual?.takeIf { it.isFinite() && it in 0.0..100.0 },
                        "processingFee" to e.processingFee?.takeIf { it.isFinite() && it in 0.0..1_000_000.0 },
                        "tenureMonths" to tenure,
                        "paidMonths" to paid,
                        "remainingAmount" to e.remainingAmount.coerceIn(0.0, 100_000_000.0),
                        "billingDay" to e.billingDay.coerceIn(1, 31),
                        "limitBlocked" to e.limitBlocked,
                        "startTimestampMs" to e.startTimestampMs.coerceAtLeast(1L),
                        "status" to e.emiStatus.name,
                        "lastPaidTimestampMs" to e.lastPaidTimestampMs?.takeIf { it > 0L },
                        "note" to e.note?.trim()?.takeIf { it.isNotEmpty() }?.take(200),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    batch.set(emisCol(uid).document(e.id), payload)
                }
                batch.commit().await()
            }

            // Migrate credit card bills referencing valid committed accounts
            val validBills = snapshot.bills.filter { it.accountId in validAccountIds && it.totalDue > 0.0 }
            path = billsCol(uid).path
            for (chunk in validBills.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { b ->
                    val payload = mapOf<String, Any?>(
                        "userId" to uid,
                        "accountId" to b.accountId,
                        "accountName" to b.accountName.trim().ifEmpty { "Credit Card" }.take(50),
                        "periodLabel" to b.periodLabel.trim().ifEmpty { "Statement" }.take(40),
                        "statementDateMs" to b.statementDateMs.coerceAtLeast(1L),
                        "dueDateMs" to b.dueDateMs.coerceAtLeast(1L),
                        "totalDue" to b.totalDue.coerceIn(0.01, 100_000_000.0),
                        "minimumDue" to b.minimumDue?.takeIf { it.isFinite() && it in 0.0..100_000_000.0 },
                        "paidAmount" to b.paidAmount.coerceIn(0.0, 100_000_000.0),
                        "status" to b.billStatus.name,
                        "note" to b.note?.trim()?.takeIf { it.isNotEmpty() }?.take(200),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    batch.set(billsCol(uid).document(b.id), payload)
                }
                batch.commit().await()
            }

            Result.success(migratedAccounts to migratedTxs)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePreferences(
        currencySymbol: String? = null,
        showBalance: Boolean? = null,
        monthlyBudget: Double? = null
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = userDoc(uid)
            path = docRef.path
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (currencySymbol != null && currencySymbol in SUPPORTED_CURRENCIES) {
                updates["currencySymbol"] = currencySymbol
            }
            if (showBalance != null) {
                updates["showBalance"] = showBalance
            }
            if (monthlyBudget != null && monthlyBudget >= 0.0) {
                updates["monthlyBudget"] = monthlyBudget
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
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
    ): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/accounts"
        return try {
            val uid = requireUserId()
            val trimmedName = name.trim()
            require(trimmedName.isNotEmpty() && trimmedName.length <= 50) {
                "Account name must be 1 to 50 characters."
            }
            require(initialBalance.isFinite() && initialBalance in -1_000_000_000.0..1_000_000_000.0) {
                "Initial balance is out of supported range."
            }
            val cleanedModes = linkedPaymentModes
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .take(10)
            val cleanLimit = creditLimit?.takeIf { it.isFinite() && it >= 0.0 && it <= 1_000_000_000.0 }
            val cleanDueDay = dueDay?.takeIf { it in 1..31 }
            val cleanStatementDay = statementDay?.takeIf { it in 1..31 }
            val cleanEmiAmount = emiAmount?.takeIf { it.isFinite() && it >= 0.0 && it <= 100_000_000.0 }
            val cleanCounterparty = counterparty?.trim()?.takeIf { it.isNotEmpty() }?.take(60)

            val docRef = accountsCol(uid).document()
            path = docRef.path
            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "name" to trimmedName,
                "type" to type.name,
                "balance" to initialBalance,
                "initialBalance" to initialBalance,
                "linkedPaymentModes" to cleanedModes,
                "creditLimit" to cleanLimit,
                "dueDay" to cleanDueDay,
                "statementDay" to cleanStatementDay,
                "emiAmount" to cleanEmiAmount,
                "counterparty" to cleanCounterparty,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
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
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/accounts/$accountId"
        return try {
            val uid = requireUserId()
            val trimmedName = name.trim()
            require(accountId.isNotBlank()) { "Invalid account ID." }
            require(trimmedName.isNotEmpty() && trimmedName.length <= 50) {
                "Account name must be 1 to 50 characters."
            }
            val cleanedModes = linkedPaymentModes
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .take(10)
            val cleanLimit = creditLimit?.takeIf { it.isFinite() && it >= 0.0 && it <= 1_000_000_000.0 }
            val cleanDueDay = dueDay?.takeIf { it in 1..31 }
            val cleanStatementDay = statementDay?.takeIf { it in 1..31 }
            val cleanEmiAmount = emiAmount?.takeIf { it.isFinite() && it >= 0.0 && it <= 100_000_000.0 }
            val cleanCounterparty = counterparty?.trim()?.takeIf { it.isNotEmpty() }?.take(60)

            val docRef = accountsCol(uid).document(accountId)
            path = docRef.path
            val updates = mutableMapOf<String, Any>(
                "name" to trimmedName,
                "type" to type.name,
                "linkedPaymentModes" to cleanedModes,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            updates["creditLimit"] = cleanLimit ?: FieldValue.delete()
            updates["dueDay"] = cleanDueDay ?: FieldValue.delete()
            updates["statementDay"] = cleanStatementDay ?: FieldValue.delete()
            updates["emiAmount"] = cleanEmiAmount ?: FieldValue.delete()
            updates["counterparty"] = cleanCounterparty ?: FieldValue.delete()
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adjustAccountBalance(
        account: Account,
        newBalance: Double,
        note: String = "Balance Adjustment"
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/accounts/${account.id}"
        return try {
            val uid = requireUserId()
            require(account.id.isNotBlank()) { "Account ID must not be blank." }
            require(newBalance.isFinite() && newBalance in -1_000_000_000.0..1_000_000_000.0) { "Balance is out of range." }
            val delta = newBalance - account.balance
            if (abs(delta) < 0.001) return Result.success(Unit)

            val direction = if (delta >= 0.0) AdjustmentDirection.CREDIT else AdjustmentDirection.DEBIT
            val txRef = transactionsCol(uid).document()
            val accRef = accountsCol(uid).document(account.id)
            path = txRef.path

            val cleanNote = note.trim().ifEmpty { "Balance Adjustment" }.take(300)
            val txPayload = mapOf(
                "userId" to uid,
                "type" to TransactionType.ADJUSTMENT.name,
                "amount" to abs(delta),
                "category" to "Balance Adjustment",
                "accountId" to account.id,
                "accountName" to account.name.take(50),
                "note" to cleanNote,
                "tags" to emptyList<String>(),
                "adjustmentDirection" to direction.name,
                "timestampEpochMs" to System.currentTimeMillis(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val batch = db.batch()
            batch.set(txRef, txPayload)
            batch.update(
                accRef,
                mapOf(
                    "balance" to newBalance,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAccount(accountId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/accounts/$accountId"
        return try {
            val uid = requireUserId()
            require(accountId.isNotBlank()) { "Account ID must not be blank." }
            val docRef = accountsCol(uid).document(accountId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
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
    ): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/transactions"
        return try {
            val uid = requireUserId()
            require(amount.isFinite() && amount > 0.0 && amount <= 100_000_000.0) {
                "Amount must be greater than 0."
            }
            require(sourceAccount.id.isNotBlank()) { "Please select an account." }
            if (type == TransactionType.TRANSFER) {
                require(destinationAccount != null && destinationAccount.id.isNotBlank()) {
                    "Please select a destination account."
                }
                require(destinationAccount.id != sourceAccount.id) {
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

            val txRef = transactionsCol(uid).document()
            path = txRef.path

            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "type" to type.name,
                "amount" to amount,
                "category" to cleanCategory,
                "accountId" to sourceAccount.id,
                "accountName" to sourceAccount.name.take(50),
                "toAccountId" to if (type == TransactionType.TRANSFER) destinationAccount?.id else null,
                "toAccountName" to if (type == TransactionType.TRANSFER) destinationAccount?.name?.take(50) else null,
                "paymentModeLabel" to cleanMode,
                "note" to cleanNote,
                "tags" to cleanTags,
                "attachmentUri" to cleanAttachment,
                "timestampEpochMs" to timestampEpochMs.coerceAtLeast(1L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            val batch = db.batch()
            batch.set(txRef, payload)

            val srcRef = accountsCol(uid).document(sourceAccount.id)
            when (type) {
                TransactionType.EXPENSE -> {
                    batch.update(
                        srcRef,
                        mapOf(
                            "balance" to FieldValue.increment(-amount),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                TransactionType.INCOME -> {
                    batch.update(
                        srcRef,
                        mapOf(
                            "balance" to FieldValue.increment(amount),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                TransactionType.TRANSFER -> {
                    val dstRef = accountsCol(uid).document(destinationAccount!!.id)
                    batch.update(
                        srcRef,
                        mapOf(
                            "balance" to FieldValue.increment(-amount),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    batch.update(
                        dstRef,
                        mapOf(
                            "balance" to FieldValue.increment(amount),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                TransactionType.ADJUSTMENT -> Unit
            }

            batch.commit().await()
            Result.success(txRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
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
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/transactions/${oldTx.id}"
        return try {
            val uid = requireUserId()
            require(oldTx.id.isNotBlank()) { "Transaction ID must not be blank." }
            require(amount.isFinite() && amount > 0.0 && amount <= 100_000_000.0) { "Amount must be greater than 0." }
            require(sourceAccount.id.isNotBlank()) { "Please select an account." }
            if (type == TransactionType.TRANSFER) {
                require(destinationAccount != null && destinationAccount.id.isNotBlank()) {
                    "Please select a destination account."
                }
                require(destinationAccount.id != sourceAccount.id) {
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

            val txRef = transactionsCol(uid).document(oldTx.id)
            path = txRef.path

            val updates = mutableMapOf<String, Any>(
                "type" to type.name,
                "amount" to amount,
                "category" to cleanCategory,
                "accountId" to sourceAccount.id,
                "accountName" to sourceAccount.name.take(50),
                "tags" to cleanTags,
                "timestampEpochMs" to timestampEpochMs.coerceAtLeast(1L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            updates["toAccountId"] = if (type == TransactionType.TRANSFER) destinationAccount!!.id else FieldValue.delete()
            updates["toAccountName"] = if (type == TransactionType.TRANSFER) destinationAccount!!.name.take(50) else FieldValue.delete()
            updates["paymentModeLabel"] = cleanMode ?: FieldValue.delete()
            updates["note"] = cleanNote ?: FieldValue.delete()
            updates["attachmentUri"] = cleanAttachment ?: FieldValue.delete()
            updates["adjustmentDirection"] = if (type == TransactionType.ADJUSTMENT && !oldTx.adjustmentDirection.isNullOrBlank()) {
                oldTx.adjustmentDirection
            } else FieldValue.delete()

            val deltas = mutableMapOf<String, Double>()
            // Reverse old transaction
            if (oldTx.accountId.isNotBlank()) {
                when (oldTx.transactionType) {
                    TransactionType.EXPENSE -> deltas[oldTx.accountId] = (deltas[oldTx.accountId] ?: 0.0) + oldTx.amount
                    TransactionType.INCOME -> deltas[oldTx.accountId] = (deltas[oldTx.accountId] ?: 0.0) - oldTx.amount
                    TransactionType.TRANSFER -> {
                        deltas[oldTx.accountId] = (deltas[oldTx.accountId] ?: 0.0) + oldTx.amount
                        oldTx.toAccountId?.takeIf { it.isNotBlank() }?.let { dstId ->
                            deltas[dstId] = (deltas[dstId] ?: 0.0) - oldTx.amount
                        }
                    }
                    TransactionType.ADJUSTMENT -> {
                        val reverse = if (oldTx.isCreditEntry) -oldTx.amount else oldTx.amount
                        deltas[oldTx.accountId] = (deltas[oldTx.accountId] ?: 0.0) + reverse
                    }
                }
            }
            // Apply new transaction
            when (type) {
                TransactionType.EXPENSE -> deltas[sourceAccount.id] = (deltas[sourceAccount.id] ?: 0.0) - amount
                TransactionType.INCOME -> deltas[sourceAccount.id] = (deltas[sourceAccount.id] ?: 0.0) + amount
                TransactionType.TRANSFER -> {
                    deltas[sourceAccount.id] = (deltas[sourceAccount.id] ?: 0.0) - amount
                    val dstId = destinationAccount!!.id
                    deltas[dstId] = (deltas[dstId] ?: 0.0) + amount
                }
                TransactionType.ADJUSTMENT -> {
                    val isCredit = AdjustmentDirection.fromRaw(oldTx.adjustmentDirection) == AdjustmentDirection.CREDIT
                    deltas[sourceAccount.id] = (deltas[sourceAccount.id] ?: 0.0) + if (isCredit) amount else -amount
                }
            }

            val batch = db.batch()
            batch.update(txRef, updates)
            deltas.forEach { (accId, delta) ->
                if (abs(delta) > 0.0001 && delta.isFinite()) {
                    val accRef = accountsCol(uid).document(accId)
                    // Skip balance adjustment if the referenced account was previously deleted
                    val exists = accRef.get().await().exists()
                    if (exists) {
                        batch.update(
                            accRef,
                            mapOf(
                                "balance" to FieldValue.increment(delta),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Imports Paytm statement transactions atomically: commits any newly suggested accounts
     * first so Firestore security-rule exists() checks pass, then commits transactions and balance deltas.
     */
    suspend fun importBatch(
        newAccountsToCreate: List<Pair<String, AccountType>>,
        entries: List<PendingImportTransaction>
    ): Result<Pair<Int, Int>> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            path = accountsCol(uid).path
            val existingDocs = accountsCol(uid).get().await()
            val allAccounts = existingDocs.toObjects(Account::class.java).toMutableList()
            val byName = allAccounts.associateBy { it.name.lowercase().trim() }.toMutableMap()

            var createdAccounts = 0
            val newAccEntries = newAccountsToCreate
                .map { it.first.trim().take(50) to it.second }
                .filter { (name, _) -> name.isNotEmpty() && name.lowercase() !in byName }
                .distinctBy { it.first.lowercase() }

            for (chunk in newAccEntries.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { (cleanName, accType) ->
                    val docRef = accountsCol(uid).document()
                    val modes = when (accType) {
                        AccountType.CREDIT_CARD -> listOf("Credit Card")
                        AccountType.WALLET -> listOf("Wallet Transfer", "UPI")
                        else -> listOf("UPI")
                    }
                    batch.set(
                        docRef,
                        mapOf(
                            "userId" to uid,
                            "name" to cleanName,
                            "type" to accType.name,
                            "balance" to 0.0,
                            "initialBalance" to 0.0,
                            "linkedPaymentModes" to modes,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    val created = Account(
                        id = docRef.id,
                        userId = uid,
                        name = cleanName,
                        type = accType.name,
                        balance = 0.0,
                        initialBalance = 0.0,
                        linkedPaymentModes = modes
                    )
                    allAccounts.add(created)
                    byName[cleanName.lowercase()] = created
                    createdAccounts++
                }
                batch.commit().await()
            }

            if (allAccounts.isEmpty()) {
                return Result.failure(IllegalStateException("Please create at least one account before importing."))
            }

            val balDeltas = mutableMapOf<String, Double>()
            path = transactionsCol(uid).path
            var importedTxs = 0

            for (chunk in entries.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { entry ->
                    val src = byName[entry.resolvedAccountName.lowercase().trim()]
                        ?: allAccounts.firstOrNull { it.id == entry.resolvedAccountId }
                        ?: allAccounts.first()

                    val dst = if (entry.type == TransactionType.TRANSFER) {
                        val candidate = entry.resolvedToAccountName?.let { byName[it.lowercase().trim()] }
                            ?: allAccounts.firstOrNull { it.id == entry.resolvedToAccountId }
                        if (candidate != null && candidate.id != src.id) candidate else null
                    } else null

                    val effectiveType = if (entry.type == TransactionType.TRANSFER && dst == null) {
                        TransactionType.EXPENSE
                    } else entry.type

                    if (!entry.amount.isFinite() || entry.amount <= 0.0) return@forEach
                    val amount = entry.amount.coerceIn(0.01, 100_000_000.0)
                    when (effectiveType) {
                        TransactionType.EXPENSE -> balDeltas[src.id] = (balDeltas[src.id] ?: 0.0) - amount
                        TransactionType.INCOME -> balDeltas[src.id] = (balDeltas[src.id] ?: 0.0) + amount
                        TransactionType.TRANSFER -> {
                            balDeltas[src.id] = (balDeltas[src.id] ?: 0.0) - amount
                            if (dst != null) balDeltas[dst.id] = (balDeltas[dst.id] ?: 0.0) + amount
                        }
                        TransactionType.ADJUSTMENT -> Unit
                    }

                    val txRef = transactionsCol(uid).document()
                    val payload = mapOf<String, Any?>(
                        "userId" to uid,
                        "type" to effectiveType.name,
                        "amount" to amount,
                        "category" to entry.category.trim().ifEmpty { "Other" }.take(40),
                        "accountId" to src.id,
                        "accountName" to src.name.take(50),
                        "toAccountId" to dst?.id,
                        "toAccountName" to dst?.name?.take(50),
                        "paymentModeLabel" to entry.paymentMode?.trim()?.takeIf { it.isNotEmpty() }?.take(40),
                        "note" to entry.note.trim().takeIf { it.isNotEmpty() }?.take(300),
                        "tags" to (entry.tags + "paytm-import").map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(10),
                        "timestampEpochMs" to entry.timestampEpochMs.coerceAtLeast(1L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    batch.set(txRef, payload)
                    importedTxs++
                }
                batch.commit().await()
            }

            if (balDeltas.isNotEmpty()) {
                val deltaList = balDeltas.entries.filter { abs(it.value) > 0.0001 }
                for (chunk in deltaList.chunked(400)) {
                    val batch = db.batch()
                    chunk.forEach { (accId, delta) ->
                        batch.update(
                            accountsCol(uid).document(accId),
                            mapOf(
                                "balance" to FieldValue.increment(delta),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    batch.commit().await()
                }
            }

            Result.success(createdAccounts to importedTxs)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTransaction(tx: TransactionRecord): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/transactions/${tx.id}"
        return try {
            val uid = requireUserId()
            require(tx.id.isNotBlank()) { "Transaction ID must not be blank." }
            val txRef = transactionsCol(uid).document(tx.id)
            path = txRef.path

            val batch = db.batch()
            batch.delete(txRef)

            val reverseDeltas = mutableMapOf<String, Double>()
            if (tx.accountId.isNotBlank() && tx.amount.isFinite()) {
                when (tx.transactionType) {
                    TransactionType.EXPENSE -> reverseDeltas[tx.accountId] = tx.amount
                    TransactionType.INCOME -> reverseDeltas[tx.accountId] = -tx.amount
                    TransactionType.TRANSFER -> {
                        reverseDeltas[tx.accountId] = (reverseDeltas[tx.accountId] ?: 0.0) + tx.amount
                        tx.toAccountId?.takeIf { it.isNotBlank() }?.let { dstId ->
                            reverseDeltas[dstId] = (reverseDeltas[dstId] ?: 0.0) - tx.amount
                        }
                    }
                    TransactionType.ADJUSTMENT -> {
                        val reverse = if (tx.isCreditEntry) -tx.amount else tx.amount
                        reverseDeltas[tx.accountId] = reverse
                    }
                }
            }
            reverseDeltas.forEach { (accId, delta) ->
                if (abs(delta) > 0.0001 && delta.isFinite()) {
                    val accRef = accountsCol(uid).document(accId)
                    // Avoid aborting deletion if the user already deleted that account
                    if (accRef.get().await().exists()) {
                        batch.update(
                            accRef,
                            mapOf("balance" to FieldValue.increment(delta), "updatedAt" to FieldValue.serverTimestamp())
                        )
                    }
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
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
    ): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/emis"
        return try {
            val uid = requireUserId()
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

            val docRef = emisCol(uid).document()
            path = docRef.path
            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "accountId" to account.id,
                "accountName" to account.name.take(50),
                "title" to cleanTitle,
                "totalAmount" to totalAmount,
                "monthlyInstallment" to monthlyInstallment,
                "interestRateAnnual" to interestRateAnnual?.takeIf { it.isFinite() && it in 0.0..100.0 },
                "processingFee" to processingFee?.takeIf { it.isFinite() && it in 0.0..1_000_000.0 },
                "tenureMonths" to safeTenure,
                "paidMonths" to safePaid,
                "remainingAmount" to remainingPrincipal,
                "billingDay" to billingDay.coerceIn(1, 31),
                "limitBlocked" to limitBlocked,
                "startTimestampMs" to startTimestampMs.coerceAtLeast(1L),
                "status" to safeStatus.name,
                "note" to note?.trim()?.takeIf { it.isNotEmpty() }?.take(200),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun postEmiInstallment(
        emi: CreditCardEmi,
        chargeAccount: Account,
        amount: Double = emi.monthlyInstallment,
        note: String? = null,
        timestampEpochMs: Long = System.currentTimeMillis()
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/emis/${emi.id}"
        return try {
            val uid = requireUserId()
            require(emi.id.isNotBlank()) { "Invalid EMI ID." }
            require(amount.isFinite() && amount > 0.0 && amount <= 100_000_000.0) { "Amount must be greater than 0." }
            val nextPaid = (emi.paidMonths + 1).coerceAtMost(emi.tenureMonths)
            val perMonthPrincipal = if (emi.tenureMonths > 0) emi.totalAmount / emi.tenureMonths else emi.remainingAmount
            val nextRemaining = if (nextPaid >= emi.tenureMonths) 0.0 else (emi.remainingAmount - perMonthPrincipal).coerceAtLeast(0.0)
            val nextStatus = if (nextPaid >= emi.tenureMonths) EmiStatus.CLOSED else EmiStatus.ACTIVE
            val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }?.take(300)
                ?: "${emi.title} (EMI $nextPaid/${emi.tenureMonths})".take(300)

            val txRef = transactionsCol(uid).document()
            val emiRef = emisCol(uid).document(emi.id)
            val accRef = accountsCol(uid).document(chargeAccount.id)
            path = emiRef.path

            val batch = db.batch()
            batch.set(
                txRef,
                mapOf(
                    "userId" to uid,
                    "type" to TransactionType.EXPENSE.name,
                    "amount" to amount,
                    "category" to "Credit Card EMI",
                    "accountId" to chargeAccount.id,
                    "accountName" to chargeAccount.name.take(50),
                    "note" to cleanNote,
                    "tags" to listOf("emi"),
                    "timestampEpochMs" to timestampEpochMs.coerceAtLeast(1L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                accRef,
                mapOf(
                    "balance" to FieldValue.increment(-amount),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                emiRef,
                mapOf(
                    "paidMonths" to nextPaid,
                    "remainingAmount" to nextRemaining,
                    "status" to nextStatus.name,
                    "lastPaidTimestampMs" to timestampEpochMs.coerceAtLeast(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun closeEmi(
        emi: CreditCardEmi,
        foreclosureAmount: Double? = null,
        payFromAccount: Account? = null,
        timestampEpochMs: Long = System.currentTimeMillis()
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/emis/${emi.id}"
        return try {
            val uid = requireUserId()
            require(emi.id.isNotBlank()) { "Invalid EMI ID." }
            val emiRef = emisCol(uid).document(emi.id)
            path = emiRef.path

            val batch = db.batch()
            if (foreclosureAmount != null && foreclosureAmount.isFinite() && foreclosureAmount > 0.0 && payFromAccount != null) {
                val safeAmt = foreclosureAmount.coerceAtMost(100_000_000.0)
                val txRef = transactionsCol(uid).document()
                val accRef = accountsCol(uid).document(payFromAccount.id)
                batch.set(
                    txRef,
                    mapOf(
                        "userId" to uid,
                        "type" to TransactionType.EXPENSE.name,
                        "amount" to safeAmt,
                        "category" to "Credit Card EMI",
                        "accountId" to payFromAccount.id,
                        "accountName" to payFromAccount.name.take(50),
                        "note" to "${emi.title} (EMI Foreclosure)".take(300),
                        "tags" to listOf("emi", "foreclosure"),
                        "timestampEpochMs" to timestampEpochMs.coerceAtLeast(1L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    accRef,
                    mapOf(
                        "balance" to FieldValue.increment(-safeAmt),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.update(
                emiRef,
                mapOf(
                    "paidMonths" to emi.tenureMonths,
                    "remainingAmount" to 0.0,
                    "status" to EmiStatus.CLOSED.name,
                    "lastPaidTimestampMs" to timestampEpochMs.coerceAtLeast(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteEmi(emiId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/emis/$emiId"
        return try {
            val uid = requireUserId()
            require(emiId.isNotBlank()) { "Invalid EMI ID." }
            val ref = emisCol(uid).document(emiId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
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
    ): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/bills"
        return try {
            val uid = requireUserId()
            val cleanLabel = periodLabel.trim().take(40)
            require(cleanLabel.isNotEmpty()) { "Billing period label is required." }
            require(totalDue.isFinite() && totalDue > 0.0 && totalDue <= 100_000_000.0) { "Total due must be greater than 0." }
            val safePaid = paidAmount.takeIf { it.isFinite() && it >= 0.0 }?.coerceAtMost(100_000_000.0) ?: 0.0
            val status = when {
                safePaid >= totalDue - 0.01 -> BillStatus.PAID
                safePaid > 0.0 -> BillStatus.PARTIAL
                else -> BillStatus.UNPAID
            }
            val docRef = billsCol(uid).document()
            path = docRef.path
            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "accountId" to account.id,
                "accountName" to account.name.take(50),
                "periodLabel" to cleanLabel,
                "statementDateMs" to statementDateMs.coerceAtLeast(1L),
                "dueDateMs" to dueDateMs.coerceAtLeast(1L),
                "totalDue" to totalDue,
                "minimumDue" to minimumDue?.takeIf { it.isFinite() && it in 0.0..100_000_000.0 },
                "paidAmount" to safePaid,
                "status" to status.name,
                "note" to note?.trim()?.takeIf { it.isNotEmpty() }?.take(200),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun payBill(
        bill: CreditCardBill,
        creditCardAccount: Account,
        fundingAccount: Account,
        amount: Double,
        note: String? = null,
        timestampEpochMs: Long = System.currentTimeMillis()
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/bills/${bill.id}"
        return try {
            val uid = requireUserId()
            require(bill.id.isNotBlank()) { "Invalid bill ID." }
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

            val txRef = transactionsCol(uid).document()
            val srcRef = accountsCol(uid).document(fundingAccount.id)
            val dstRef = accountsCol(uid).document(creditCardAccount.id)
            val billRef = billsCol(uid).document(bill.id)
            path = billRef.path

            val batch = db.batch()
            batch.set(
                txRef,
                mapOf(
                    "userId" to uid,
                    "type" to TransactionType.TRANSFER.name,
                    "amount" to amount,
                    "category" to "Credit Card Bill",
                    "accountId" to fundingAccount.id,
                    "accountName" to fundingAccount.name.take(50),
                    "toAccountId" to creditCardAccount.id,
                    "toAccountName" to creditCardAccount.name.take(50),
                    "note" to cleanNote,
                    "tags" to listOf("cc-bill"),
                    "timestampEpochMs" to timestampEpochMs.coerceAtLeast(1L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(srcRef, mapOf("balance" to FieldValue.increment(-amount), "updatedAt" to FieldValue.serverTimestamp()))
            batch.update(dstRef, mapOf("balance" to FieldValue.increment(amount), "updatedAt" to FieldValue.serverTimestamp()))
            batch.update(
                billRef,
                mapOf(
                    "paidAmount" to newPaid,
                    "status" to newStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteBill(billId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/bills/$billId"
        return try {
            val uid = requireUserId()
            require(billId.isNotBlank()) { "Invalid bill ID." }
            val ref = billsCol(uid).document(billId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
