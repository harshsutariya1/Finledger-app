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
    private fun recurringCol(uid: String) = userDoc(uid).collection("recurring")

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

    fun observeRecurringTransactions(): Flow<List<RecurringTransaction>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/recurring"
        emitAll(
            recurringCol(uid).snapshots()
                .map { snapshot ->
                    snapshot.toObjects(RecurringTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareBy<RecurringTransaction> { if (it.active) 0 else 1 }
                                .thenBy { it.nextDueTimestampMs }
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
                        "attachmentUri" to tx.attachmentUri?.trim()?.takeIf { isSafeLocalAttachmentUri(it) },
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

            // Migrate recurring transaction rules referencing valid committed accounts
            val validRecurring = snapshot.recurringTransactions.filter { r ->
                r.accountId in validAccountIds &&
                    (r.toAccountId.isNullOrBlank() || r.toAccountId in validAccountIds) &&
                    r.amount > 0.0 &&
                    r.transactionType != TransactionType.ADJUSTMENT
            }
            path = recurringCol(uid).path
            for (chunk in validRecurring.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { r ->
                    val payload = mapOf<String, Any?>(
                        "userId" to uid,
                        "title" to r.title.trim().ifEmpty { "Recurring" }.take(60),
                        "type" to r.transactionType.name,
                        "amount" to r.amount.coerceIn(0.01, 100_000_000.0),
                        "category" to r.category.trim().ifEmpty { "Subscriptions" }.take(40),
                        "accountId" to r.accountId,
                        "accountName" to r.accountName.trim().ifEmpty { "Cash" }.take(50),
                        "toAccountId" to r.toAccountId?.takeIf { it.isNotBlank() },
                        "toAccountName" to r.toAccountName?.takeIf { it.isNotBlank() }?.take(50),
                        "frequency" to r.recurringFrequency.name,
                        "startTimestampMs" to r.startTimestampMs.coerceAtLeast(1L),
                        "nextDueTimestampMs" to r.nextDueTimestampMs.coerceAtLeast(1L),
                        "dayOfMonth" to r.dayOfMonth?.takeIf { it in 1..31 },
                        "lastPostedTimestampMs" to r.lastPostedTimestampMs?.takeIf { it > 0L },
                        "active" to r.active,
                        "autoPost" to r.autoPost,
                        "note" to r.note?.trim()?.takeIf { it.isNotEmpty() }?.take(300),
                        "occurrencesPosted" to r.occurrencesPosted.coerceIn(0, 100_000),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    batch.set(recurringCol(uid).document(r.id), payload)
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
            val previousName = docRef.get().await().getString("name").orEmpty()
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

            // Propagate renamed account name to linked transactions, EMIs, and bills
            if (previousName != trimmedName) {
                val pendingUpdates = mutableListOf<Pair<com.google.firebase.firestore.DocumentReference, Map<String, Any>>>()
                transactionsCol(uid).whereEqualTo("accountId", accountId).get().await().documents.forEach { doc ->
                    pendingUpdates.add(doc.reference to mapOf("accountName" to trimmedName, "updatedAt" to FieldValue.serverTimestamp()))
                }
                transactionsCol(uid).whereEqualTo("toAccountId", accountId).get().await().documents.forEach { doc ->
                    pendingUpdates.add(doc.reference to mapOf("toAccountName" to trimmedName, "updatedAt" to FieldValue.serverTimestamp()))
                }
                emisCol(uid).whereEqualTo("accountId", accountId).get().await().documents.forEach { doc ->
                    pendingUpdates.add(doc.reference to mapOf("accountName" to trimmedName, "updatedAt" to FieldValue.serverTimestamp()))
                }
                billsCol(uid).whereEqualTo("accountId", accountId).get().await().documents.forEach { doc ->
                    pendingUpdates.add(doc.reference to mapOf("accountName" to trimmedName, "updatedAt" to FieldValue.serverTimestamp()))
                }
                recurringCol(uid).whereEqualTo("accountId", accountId).get().await().documents.forEach { doc ->
                    pendingUpdates.add(doc.reference to mapOf("accountName" to trimmedName, "updatedAt" to FieldValue.serverTimestamp()))
                }
                recurringCol(uid).whereEqualTo("toAccountId", accountId).get().await().documents.forEach { doc ->
                    pendingUpdates.add(doc.reference to mapOf("toAccountName" to trimmedName, "updatedAt" to FieldValue.serverTimestamp()))
                }
                for (chunk in pendingUpdates.chunked(400)) {
                    val batch = db.batch()
                    chunk.forEach { (ref, map) -> batch.update(ref, map) }
                    batch.commit().await()
                }
            }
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

            val srcTxDocs = transactionsCol(uid).whereEqualTo("accountId", accountId).get().await().documents
            val dstTxDocs = transactionsCol(uid).whereEqualTo("toAccountId", accountId).get().await().documents
            val allLinkedTxs = (srcTxDocs + dstTxDocs).distinctBy { it.id }

            val survivingDeltas = mutableMapOf<String, Double>()
            allLinkedTxs.forEach { doc ->
                val type = doc.getString("type")
                val amt = doc.getDouble("amount") ?: 0.0
                if (type == TransactionType.TRANSFER.name && amt.isFinite() && amt > 0.0) {
                    val srcId = doc.getString("accountId").orEmpty()
                    val dstId = doc.getString("toAccountId").orEmpty()
                    if (srcId == accountId && dstId.isNotBlank() && dstId != accountId) {
                        survivingDeltas[dstId] = (survivingDeltas[dstId] ?: 0.0) - amt
                    } else if (dstId == accountId && srcId.isNotBlank() && srcId != accountId) {
                        survivingDeltas[srcId] = (survivingDeltas[srcId] ?: 0.0) + amt
                    }
                }
            }

            val emiDocs = emisCol(uid).whereEqualTo("accountId", accountId).get().await().documents
            val billDocs = billsCol(uid).whereEqualTo("accountId", accountId).get().await().documents
            val recSrcDocs = recurringCol(uid).whereEqualTo("accountId", accountId).get().await().documents
            val recDstDocs = recurringCol(uid).whereEqualTo("toAccountId", accountId).get().await().documents

            val deleteRefs = buildList {
                allLinkedTxs.forEach { add(it.reference) }
                emiDocs.forEach { add(it.reference) }
                billDocs.forEach { add(it.reference) }
                (recSrcDocs + recDstDocs).distinctBy { it.id }.forEach { add(it.reference) }
            }

            // First reverse surviving transfer balances safely if those accounts still exist
            val validAdjustments = survivingDeltas.entries.filter { abs(it.value) > 0.0001 && it.value.isFinite() }
                .mapNotNull { (accId, delta) ->
                    val ref = accountsCol(uid).document(accId)
                    if (ref.get().await().exists()) ref to delta else null
                }

            for (chunk in deleteRefs.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { batch.delete(it) }
                batch.commit().await()
            }

            val finalBatch = db.batch()
            validAdjustments.forEach { (ref, delta) ->
                finalBatch.update(
                    ref,
                    mapOf("balance" to FieldValue.increment(delta), "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            finalBatch.delete(docRef)
            finalBatch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun resetAllAndStartFresh(): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val txRefs = transactionsCol(uid).get().await().documents.map { it.reference }
            val emiRefs = emisCol(uid).get().await().documents.map { it.reference }
            val billRefs = billsCol(uid).get().await().documents.map { it.reference }
            val recRefs = recurringCol(uid).get().await().documents.map { it.reference }
            val accRefs = accountsCol(uid).get().await().documents.map { it.reference }

            val allRefs = txRefs + emiRefs + billRefs + recRefs + accRefs
            for (chunk in allRefs.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { batch.delete(it) }
                batch.commit().await()
            }

            // Reset user budget/visibility and seed a fresh Cash account so the app is ready immediately
            val freshCashRef = accountsCol(uid).document()
            val batch = db.batch()
            val profileDoc = userDoc(uid)
            val profileSnap = profileDoc.get().await()
            if (profileSnap.exists()) {
                batch.update(
                    profileDoc,
                    mapOf(
                        "showBalance" to true,
                        "monthlyBudget" to 0.0,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    profileDoc,
                    mapOf(
                        "userId" to uid,
                        "currencySymbol" to "₹",
                        "showBalance" to true,
                        "monthlyBudget" to 0.0,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.set(
                freshCashRef,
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
            )
            batch.commit().await()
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
            val cleanAttachment = attachmentUri?.trim()?.takeIf { isSafeLocalAttachmentUri(it) }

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
            val cleanAttachment = attachmentUri?.trim()?.takeIf { isSafeLocalAttachmentUri(it) }

            val txRef = transactionsCol(uid).document(oldTx.id)
            path = txRef.path
            val storedSnap = txRef.get().await()
            if (!storedSnap.exists()) {
                return Result.failure(IllegalStateException("This transaction was already deleted."))
            }
            val storedType = TransactionType.fromRaw(storedSnap.getString("type"))
            val storedAmount = storedSnap.getDouble("amount") ?: oldTx.amount
            val storedAccountId = storedSnap.getString("accountId").orEmpty()
            val storedToAccountId = storedSnap.getString("toAccountId")?.takeIf { it.isNotBlank() }
            val storedAdjDir = storedSnap.getString("adjustmentDirection")

            val updates = mutableMapOf<String, Any>(
                "type" to type.name,
                "amount" to amount,
                "category" to cleanCategory,
                "accountId" to sourceAccount.id,
                "accountName" to sourceAccount.name.take(50),
                "timestampEpochMs" to timestampEpochMs.coerceAtLeast(1L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            updates["toAccountId"] = if (type == TransactionType.TRANSFER) destinationAccount!!.id else FieldValue.delete()
            updates["toAccountName"] = if (type == TransactionType.TRANSFER) destinationAccount!!.name.take(50) else FieldValue.delete()
            updates["paymentModeLabel"] = cleanMode ?: FieldValue.delete()
            updates["note"] = cleanNote ?: FieldValue.delete()
            updates["attachmentUri"] = cleanAttachment ?: FieldValue.delete()
            updates["adjustmentDirection"] = if (type == TransactionType.ADJUSTMENT && !storedAdjDir.isNullOrBlank()) {
                storedAdjDir
            } else FieldValue.delete()

            val deltas = mutableMapOf<String, Double>()
            // Reverse actual stored transaction
            if (storedAccountId.isNotBlank() && storedAmount.isFinite()) {
                when (storedType) {
                    TransactionType.EXPENSE -> deltas[storedAccountId] = (deltas[storedAccountId] ?: 0.0) + storedAmount
                    TransactionType.INCOME -> deltas[storedAccountId] = (deltas[storedAccountId] ?: 0.0) - storedAmount
                    TransactionType.TRANSFER -> {
                        deltas[storedAccountId] = (deltas[storedAccountId] ?: 0.0) + storedAmount
                        storedToAccountId?.let { dstId ->
                            deltas[dstId] = (deltas[dstId] ?: 0.0) - storedAmount
                        }
                    }
                    TransactionType.ADJUSTMENT -> {
                        val isOldCredit = AdjustmentDirection.fromRaw(storedAdjDir) == AdjustmentDirection.CREDIT
                        val reverse = if (isOldCredit) -storedAmount else storedAmount
                        deltas[storedAccountId] = (deltas[storedAccountId] ?: 0.0) + reverse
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
                    val isCredit = AdjustmentDirection.fromRaw(storedAdjDir) == AdjustmentDirection.CREDIT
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
                        AccountType.CREDIT_LINE -> listOf("Credit Line", "EMI")
                        AccountType.LOAN -> listOf("EMI", "Autopay")
                        AccountType.WALLET -> listOf("Wallet Transfer", "UPI")
                        AccountType.CASH -> listOf("Cash")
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

            path = transactionsCol(uid).path
            var importedTxs = 0

            // Chunk conservatively so transactions + per-account balance updates stay well under 500 ops/batch
            for (chunk in entries.chunked(300)) {
                val batch = db.batch()
                val chunkDeltas = mutableMapOf<String, Double>()
                var chunkTxCount = 0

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
                        TransactionType.EXPENSE -> chunkDeltas[src.id] = (chunkDeltas[src.id] ?: 0.0) - amount
                        TransactionType.INCOME -> chunkDeltas[src.id] = (chunkDeltas[src.id] ?: 0.0) + amount
                        TransactionType.TRANSFER -> {
                            chunkDeltas[src.id] = (chunkDeltas[src.id] ?: 0.0) - amount
                            if (dst != null) chunkDeltas[dst.id] = (chunkDeltas[dst.id] ?: 0.0) + amount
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
                        "timestampEpochMs" to entry.timestampEpochMs.coerceAtLeast(1L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    batch.set(txRef, payload)
                    chunkTxCount++
                }

                // Commit balance increments atomically with this chunk's transactions
                chunkDeltas.entries.filter { abs(it.value) > 0.0001 }.forEach { (accId, delta) ->
                    batch.update(
                        accountsCol(uid).document(accId),
                        mapOf(
                            "balance" to FieldValue.increment(delta),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                if (chunkTxCount > 0) {
                    batch.commit().await()
                    importedTxs += chunkTxCount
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

            val storedSnap = txRef.get().await()
            if (!storedSnap.exists()) {
                return Result.success(Unit) // Already deleted; prevent double balance reversal
            }
            val storedType = TransactionType.fromRaw(storedSnap.getString("type"))
            val storedAmount = storedSnap.getDouble("amount") ?: 0.0
            val storedAccountId = storedSnap.getString("accountId").orEmpty()
            val storedToAccountId = storedSnap.getString("toAccountId")?.takeIf { it.isNotBlank() }
            val storedAdjDir = storedSnap.getString("adjustmentDirection")

            val batch = db.batch()
            batch.delete(txRef)

            val reverseDeltas = mutableMapOf<String, Double>()
            if (storedAccountId.isNotBlank() && storedAmount.isFinite() && storedAmount > 0.0) {
                when (storedType) {
                    TransactionType.EXPENSE -> reverseDeltas[storedAccountId] = storedAmount
                    TransactionType.INCOME -> reverseDeltas[storedAccountId] = -storedAmount
                    TransactionType.TRANSFER -> {
                        reverseDeltas[storedAccountId] = (reverseDeltas[storedAccountId] ?: 0.0) + storedAmount
                        storedToAccountId?.let { dstId ->
                            reverseDeltas[dstId] = (reverseDeltas[dstId] ?: 0.0) - storedAmount
                        }
                    }
                    TransactionType.ADJUSTMENT -> {
                        val isCredit = AdjustmentDirection.fromRaw(storedAdjDir) == AdjustmentDirection.CREDIT
                        val reverse = if (isCredit) -storedAmount else storedAmount
                        reverseDeltas[storedAccountId] = reverse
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
    ): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/recurring"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(60)
            require(cleanTitle.isNotEmpty()) { "Title is required." }
            require(type != TransactionType.ADJUSTMENT) { "Adjustments cannot be recurring." }
            require(amount.isFinite() && amount > 0.0 && amount <= 100_000_000.0) { "Amount must be greater than 0." }
            require(sourceAccount.id.isNotBlank()) { "Please select an account." }
            if (type == TransactionType.TRANSFER) {
                require(destinationAccount != null && destinationAccount.id.isNotBlank()) {
                    "Please select a destination account."
                }
                require(destinationAccount.id != sourceAccount.id) {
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
            val ruleRef = recurringCol(uid).document()
            path = ruleRef.path

            val nowMs = System.currentTimeMillis().coerceAtLeast(1L)
            val nextDue = if (postFirstNow) {
                advanceDueTimestampMs(normalizedStart, frequency, anchorDay)
            } else {
                normalizedStart
            }
            val rulePayload = mapOf<String, Any?>(
                "userId" to uid,
                "title" to cleanTitle,
                "type" to type.name,
                "amount" to amount,
                "category" to cleanCategory,
                "accountId" to sourceAccount.id,
                "accountName" to sourceAccount.name.take(50),
                "toAccountId" to if (type == TransactionType.TRANSFER) destinationAccount?.id else null,
                "toAccountName" to if (type == TransactionType.TRANSFER) destinationAccount?.name?.take(50) else null,
                "frequency" to frequency.name,
                "startTimestampMs" to normalizedStart,
                "nextDueTimestampMs" to nextDue,
                "dayOfMonth" to anchorDay,
                "lastPostedTimestampMs" to if (postFirstNow) nowMs else null,
                "active" to active,
                "autoPost" to autoPost,
                "note" to cleanNote,
                "occurrencesPosted" to if (postFirstNow) 1 else 0,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            val batch = db.batch()
            batch.set(ruleRef, rulePayload)

            if (postFirstNow) {
                val txId = deterministicRecurringTxId(ruleRef.id, normalizedStart)
                val txRef = transactionsCol(uid).document(txId)
                val txPayload = mapOf<String, Any?>(
                    "userId" to uid,
                    "type" to type.name,
                    "amount" to amount,
                    "category" to cleanCategory,
                    "accountId" to sourceAccount.id,
                    "accountName" to sourceAccount.name.take(50),
                    "toAccountId" to if (type == TransactionType.TRANSFER) destinationAccount?.id else null,
                    "toAccountName" to if (type == TransactionType.TRANSFER) destinationAccount?.name?.take(50) else null,
                    "note" to (cleanNote ?: cleanTitle).take(300),
                    "recurringId" to ruleRef.id,
                    "timestampEpochMs" to nowMs,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.set(txRef, txPayload)

                val srcRef = accountsCol(uid).document(sourceAccount.id)
                when (type) {
                    TransactionType.EXPENSE -> batch.update(srcRef, mapOf("balance" to FieldValue.increment(-amount), "updatedAt" to FieldValue.serverTimestamp()))
                    TransactionType.INCOME -> batch.update(srcRef, mapOf("balance" to FieldValue.increment(amount), "updatedAt" to FieldValue.serverTimestamp()))
                    TransactionType.TRANSFER -> {
                        val dstRef = accountsCol(uid).document(destinationAccount!!.id)
                        batch.update(srcRef, mapOf("balance" to FieldValue.increment(-amount), "updatedAt" to FieldValue.serverTimestamp()))
                        batch.update(dstRef, mapOf("balance" to FieldValue.increment(amount), "updatedAt" to FieldValue.serverTimestamp()))
                    }
                    TransactionType.ADJUSTMENT -> Unit
                }
            }

            batch.commit().await()
            Result.success(ruleRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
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
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/recurring/${rule.id}"
        return try {
            val uid = requireUserId()
            require(rule.id.isNotBlank()) { "Invalid recurring rule ID." }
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

            val docRef = recurringCol(uid).document(rule.id)
            path = docRef.path
            val updates = mutableMapOf<String, Any>(
                "title" to cleanTitle,
                "type" to type.name,
                "amount" to amount,
                "category" to cleanCategory,
                "accountId" to sourceAccount.id,
                "accountName" to sourceAccount.name.take(50),
                "frequency" to frequency.name,
                "nextDueTimestampMs" to normalizedDue,
                "dayOfMonth" to anchorDay,
                "active" to active,
                "autoPost" to autoPost,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            updates["toAccountId"] = if (type == TransactionType.TRANSFER) destinationAccount!!.id else FieldValue.delete()
            updates["toAccountName"] = if (type == TransactionType.TRANSFER) destinationAccount!!.name.take(50) else FieldValue.delete()
            updates["note"] = cleanNote ?: FieldValue.delete()
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleRecurringActive(ruleId: String, active: Boolean): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/recurring/$ruleId"
        return try {
            val uid = requireUserId()
            require(ruleId.isNotBlank()) { "Invalid recurring rule ID." }
            val ref = recurringCol(uid).document(ruleId)
            path = ref.path
            ref.update(mapOf("active" to active, "updatedAt" to FieldValue.serverTimestamp())).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteRecurringTransaction(ruleId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/recurring/$ruleId"
        return try {
            val uid = requireUserId()
            require(ruleId.isNotBlank()) { "Invalid recurring rule ID." }
            val ref = recurringCol(uid).document(ruleId)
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

    suspend fun skipRecurringOccurrence(rule: RecurringTransaction): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/recurring/${rule.id}"
        return try {
            val uid = requireUserId()
            require(rule.id.isNotBlank()) { "Invalid recurring rule ID." }
            val nextDue = advanceDueTimestampMs(
                currentDueMs = rule.nextDueTimestampMs.coerceAtLeast(System.currentTimeMillis()),
                frequency = rule.recurringFrequency,
                anchorDayOfMonth = rule.dayOfMonth
            )
            val ref = recurringCol(uid).document(rule.id)
            path = ref.path
            ref.update(
                mapOf(
                    "nextDueTimestampMs" to nextDue,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun postRecurringNow(rule: RecurringTransaction): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/recurring/${rule.id}"
        return try {
            val uid = requireUserId()
            require(rule.id.isNotBlank()) { "Invalid recurring rule ID." }
            val nowMs = System.currentTimeMillis().coerceAtLeast(1L)
            val posted = postSingleOccurrenceAtomic(uid = uid, ruleId = rule.id, txTimestampOverrideMs = nowMs)
            if (!posted.first) {
                return Result.failure(IllegalStateException("Could not post occurrence — verify the linked account still exists."))
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun processDueRecurringTransactions(nowMs: Long = System.currentTimeMillis()): Result<List<String>> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/recurring"
        return try {
            val uid = requireUserId()
            val cutoffMs = endOfTodayMs(nowMs)
            val ruleDocs = recurringCol(uid).get().await().documents
            val postedTitles = mutableListOf<String>()

            for (doc in ruleDocs) {
                val rule = doc.toObject(RecurringTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: continue
                if (!rule.active || !rule.autoPost || rule.nextDueTimestampMs <= 0L || rule.nextDueTimestampMs > cutoffMs) {
                    continue
                }
                path = doc.reference.path
                var nextExpectedMs = rule.nextDueTimestampMs
                var loops = 0
                while (nextExpectedMs <= cutoffMs && loops < MAX_AUTO_POST_CATCHUP_PER_RULE) {
                    val (advanced, postedNew, newNextMs) = postSingleOccurrenceAtomic(
                        uid = uid,
                        ruleId = rule.id,
                        txTimestampOverrideMs = null,
                        cutoffMs = cutoffMs
                    )
                    if (postedNew) postedTitles.add(rule.title)
                    if (!advanced || newNextMs <= nextExpectedMs) break
                    nextExpectedMs = newNextMs
                    loops++
                }
            }
            Result.success(postedTitles)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Atomically posts one due occurrence with a deterministic document ID so concurrent
     * devices or retries can never double-post the same billing cycle.
     * Returns Triple(advanced, createdTransaction, nextDueTimestampMs).
     */
    private suspend fun postSingleOccurrenceAtomic(
        uid: String,
        ruleId: String,
        txTimestampOverrideMs: Long?,
        cutoffMs: Long? = null
    ): Triple<Boolean, Boolean, Long> {
        val ruleRef = recurringCol(uid).document(ruleId)
        return db.runTransaction { txn ->
            val ruleSnap = txn.get(ruleRef)
            if (!ruleSnap.exists()) return@runTransaction Triple(false, false, 0L)
            val rule = ruleSnap.toObject(RecurringTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return@runTransaction Triple(false, false, 0L)
            if (!rule.active && txTimestampOverrideMs == null) return@runTransaction Triple(false, false, rule.nextDueTimestampMs)
            val dueMs = rule.nextDueTimestampMs.coerceAtLeast(1L)
            if (cutoffMs != null && dueMs > cutoffMs) return@runTransaction Triple(false, false, dueMs)

            val txType = rule.transactionType
            if (txType == TransactionType.ADJUSTMENT || rule.amount <= 0.0 || !rule.amount.isFinite()) {
                return@runTransaction Triple(false, false, dueMs)
            }

            val srcRef = accountsCol(uid).document(rule.accountId)
            val srcSnap = txn.get(srcRef)
            if (!srcSnap.exists()) return@runTransaction Triple(false, false, dueMs)

            val dstId = rule.toAccountId?.takeIf { it.isNotBlank() }
            val dstRef = if (txType == TransactionType.TRANSFER && dstId != null) accountsCol(uid).document(dstId) else null
            val dstSnap = dstRef?.let { txn.get(it) }
            if (txType == TransactionType.TRANSFER && (dstSnap == null || !dstSnap.exists())) {
                return@runTransaction Triple(false, false, dueMs)
            }

            val txId = deterministicRecurringTxId(rule.id, dueMs)
            val txRef = transactionsCol(uid).document(txId)
            val txSnap = txn.get(txRef)

            val nextDue = advanceDueTimestampMs(dueMs, rule.recurringFrequency, rule.dayOfMonth)
            val txTimestamp = (txTimestampOverrideMs ?: dueMs).coerceAtLeast(1L)

            if (!txSnap.exists()) {
                val srcName = srcSnap.getString("name")?.ifBlank { rule.accountName } ?: rule.accountName
                val dstName = dstSnap?.getString("name")?.ifBlank { rule.toAccountName.orEmpty() } ?: rule.toAccountName
                val txPayload = mapOf<String, Any?>(
                    "userId" to uid,
                    "type" to txType.name,
                    "amount" to rule.amount,
                    "category" to rule.category.take(40),
                    "accountId" to rule.accountId,
                    "accountName" to srcName.take(50),
                    "toAccountId" to if (txType == TransactionType.TRANSFER) dstId else null,
                    "toAccountName" to if (txType == TransactionType.TRANSFER) dstName?.take(50) else null,
                    "note" to (rule.note?.ifBlank { rule.title } ?: rule.title).take(300),
                    "recurringId" to rule.id,
                    "timestampEpochMs" to txTimestamp,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                txn.set(txRef, txPayload)

                when (txType) {
                    TransactionType.EXPENSE -> txn.update(srcRef, mapOf("balance" to FieldValue.increment(-rule.amount), "updatedAt" to FieldValue.serverTimestamp()))
                    TransactionType.INCOME -> txn.update(srcRef, mapOf("balance" to FieldValue.increment(rule.amount), "updatedAt" to FieldValue.serverTimestamp()))
                    TransactionType.TRANSFER -> {
                        txn.update(srcRef, mapOf("balance" to FieldValue.increment(-rule.amount), "updatedAt" to FieldValue.serverTimestamp()))
                        if (dstRef != null) {
                            txn.update(dstRef, mapOf("balance" to FieldValue.increment(rule.amount), "updatedAt" to FieldValue.serverTimestamp()))
                        }
                    }
                    TransactionType.ADJUSTMENT -> Unit
                }

                txn.update(
                    ruleRef,
                    mapOf(
                        "nextDueTimestampMs" to nextDue,
                        "lastPostedTimestampMs" to txTimestamp,
                        "occurrencesPosted" to (rule.occurrencesPosted + 1).coerceAtMost(100_000),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                Triple(true, true, nextDue)
            } else {
                // Already posted (e.g., on another device) — just advance the schedule cursor safely.
                txn.update(
                    ruleRef,
                    mapOf(
                        "nextDueTimestampMs" to nextDue,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                Triple(true, false, nextDue)
            }
        }.await()
    }
}
