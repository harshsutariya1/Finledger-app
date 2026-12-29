package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID

private const val TAG = "AiTransactionParser"
private const val PRIMARY_TIMEOUT_MS = 28_000L
private const val FALLBACK_TIMEOUT_MS = 32_000L

enum class AiOperationType(val label: String) {
    ADD_EXPENSE("Expense"),
    ADD_INCOME("Income"),
    ADD_TRANSFER("Transfer"),
    UPDATE_TRANSACTION("Edit Entry"),
    CREATE_ACCOUNT("New Account"),
    UPDATE_ACCOUNT("Edit Account"),
    ADJUST_BALANCE("Update Balance"),
    ADD_EMI("New EMI"),
    PAY_BILL("Pay Bill"),
    DELETE_TRANSACTION("Delete Entry"),
    DELETE_ACCOUNT("Delete Account");

    val isTransactionAdd: Boolean
        get() = this == ADD_EXPENSE || this == ADD_INCOME || this == ADD_TRANSFER

    val isDestructive: Boolean
        get() = this == DELETE_TRANSACTION || this == DELETE_ACCOUNT

    fun toTransactionType(): TransactionType = when (this) {
        ADD_INCOME -> TransactionType.INCOME
        ADD_TRANSFER -> TransactionType.TRANSFER
        else -> TransactionType.EXPENSE
    }

    companion object {
        fun fromRaw(raw: String?): AiOperationType = when (raw?.trim()?.uppercase()) {
            "ADD_INCOME", "INCOME" -> ADD_INCOME
            "ADD_TRANSFER", "TRANSFER" -> ADD_TRANSFER
            "UPDATE_TRANSACTION", "EDIT_TRANSACTION", "MODIFY_TRANSACTION", "EDIT_ENTRY" -> UPDATE_TRANSACTION
            "CREATE_ACCOUNT", "ADD_ACCOUNT" -> CREATE_ACCOUNT
            "UPDATE_ACCOUNT", "EDIT_ACCOUNT", "RENAME_ACCOUNT", "MODIFY_ACCOUNT" -> UPDATE_ACCOUNT
            "ADJUST_BALANCE", "UPDATE_BALANCE", "SET_BALANCE" -> ADJUST_BALANCE
            "ADD_EMI", "CREATE_EMI" -> ADD_EMI
            "PAY_BILL", "BILL_PAYMENT" -> PAY_BILL
            "DELETE_TRANSACTION", "REMOVE_TRANSACTION" -> DELETE_TRANSACTION
            "DELETE_ACCOUNT", "REMOVE_ACCOUNT" -> DELETE_ACCOUNT
            else -> ADD_EXPENSE
        }
    }
}

data class ParsedTransactionDraft(
    val type: TransactionType,
    val amount: Double,
    val category: String,
    val accountNameHint: String?,
    val toAccountNameHint: String?,
    val note: String,
    val timestampEpochMs: Long? = null
)

data class PlannedAiOperation(
    val id: String = UUID.randomUUID().toString(),
    val operationType: AiOperationType,
    val selected: Boolean = true,
    val amount: Double = 0.0,
    val monthlyInstallment: Double? = null,
    val tenureMonths: Int? = null,
    val paidMonths: Int? = null,
    val billingDay: Int? = null,
    val statementDay: Int? = null,
    val creditLimit: Double? = null,
    val category: String = "Other",
    val accountName: String? = null,
    val newAccountName: String? = null,
    val toAccountName: String? = null,
    val accountType: AccountType? = null,
    val counterparty: String? = null,
    val targetTransactionId: String? = null,
    val targetAccountId: String? = null,
    val targetBillId: String? = null,
    val targetTransactionType: TransactionType? = null,
    val hasExplicitAmount: Boolean = true,
    val hasExplicitCategory: Boolean = true,
    val hasExplicitNote: Boolean = true,
    val hasExplicitDateTime: Boolean = false,
    val hasExplicitAccount: Boolean = false,
    val hasExplicitToAccount: Boolean = false,
    val note: String = "",
    val timestampEpochMs: Long = System.currentTimeMillis(),
    val warning: String? = null
) {
    fun toTransactionDraft(): ParsedTransactionDraft = ParsedTransactionDraft(
        type = operationType.toTransactionType(),
        amount = amount,
        category = category,
        accountNameHint = accountName,
        toAccountNameHint = toAccountName,
        note = note,
        timestampEpochMs = timestampEpochMs
    )
}

data class AiVoicePlan(
    val transcript: String,
    val summary: String,
    val assistantNote: String? = null,
    val operations: List<PlannedAiOperation>,
    val sourceWasAudio: Boolean,
    val audioDurationMs: Long = 0L
)

class AiTransactionParser {

    private val planSchema = Schema.obj(
        properties = mapOf(
            "transcript" to Schema.string(
                description = "Accurate transcript of what the user said (or cleaned text of what they typed). Keep original meaning in English."
            ),
            "summary" to Schema.string(
                description = "Short 1-sentence summary of all planned operations."
            ),
            "assistantNote" to Schema.string(
                description = "Optional helpful clarification, ambiguity warning, or reply if the user asked a question instead of giving an action.",
                nullable = true
            ),
            "operations" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "operationType" to Schema.enumeration(
                            values = listOf(
                                "ADD_EXPENSE",
                                "ADD_INCOME",
                                "ADD_TRANSFER",
                                "UPDATE_TRANSACTION",
                                "CREATE_ACCOUNT",
                                "UPDATE_ACCOUNT",
                                "ADJUST_BALANCE",
                                "ADD_EMI",
                                "PAY_BILL",
                                "DELETE_TRANSACTION",
                                "DELETE_ACCOUNT"
                            ),
                            description = "Type of financial operation to execute."
                        ),
                        "amount" to Schema.double(
                            description = "Amount for the action. Strictly positive for ADD_EXPENSE/ADD_INCOME/ADD_TRANSFER/ADD_EMI(total)/PAY_BILL. For UPDATE_TRANSACTION, omit if amount should stay unchanged. Can be 0 or negative (for cards/loans) for CREATE_ACCOUNT and ADJUST_BALANCE (target new balance). Omit for UPDATE_ACCOUNT/DELETE_ACCOUNT/DELETE_TRANSACTION.",
                            nullable = true
                        ),
                        "transactionType" to Schema.enumeration(
                            values = listOf("EXPENSE", "INCOME", "TRANSFER"),
                            description = "Optional new transaction type when operationType is UPDATE_TRANSACTION."
                        ),
                        "category" to Schema.string(
                            description = "Best matching category from the provided list for expense/income, or short label like 'Transfer' / 'EMI' / 'Bill'. For UPDATE_TRANSACTION, omit if category should stay unchanged.",
                            nullable = true
                        ),
                        "accountName" to Schema.string(
                            description = "Existing account name (or new account name for CREATE_ACCOUNT). For PAY_BILL, this is the CREDIT CARD/CREDIT LINE account. For UPDATE_TRANSACTION, only set if changing the source account. For UPDATE_ACCOUNT/DELETE_ACCOUNT, the current name of the account.",
                            nullable = true
                        ),
                        "newAccountName" to Schema.string(
                            description = "New renamed account name ONLY when operationType is UPDATE_ACCOUNT.",
                            nullable = true
                        ),
                        "toAccountName" to Schema.string(
                            description = "Destination account for ADD_TRANSFER (or UPDATE_TRANSACTION transfer), or funding bank/wallet account for PAY_BILL.",
                            nullable = true
                        ),
                        "accountType" to Schema.enumeration(
                            values = listOf(
                                "CASH",
                                "BANK_ACCOUNT",
                                "WALLET",
                                "CREDIT_CARD",
                                "CREDIT_LINE",
                                "LOAN",
                                "BORROWED",
                                "LENT"
                            ),
                            description = "Account type when operationType is CREATE_ACCOUNT, or new type when changing type in UPDATE_ACCOUNT."
                        ),
                        "creditLimit" to Schema.double(
                            description = "Optional credit limit or loan principal for CREATE_ACCOUNT or UPDATE_ACCOUNT.",
                            nullable = true
                        ),
                        "billingDay" to Schema.integer(
                            description = "Optional billing/due day of month (1-31) for CREATE_ACCOUNT, UPDATE_ACCOUNT, or ADD_EMI.",
                            nullable = true
                        ),
                        "statementDay" to Schema.integer(
                            description = "Optional statement generation day of month (1-31) for CREATE_ACCOUNT or UPDATE_ACCOUNT on credit cards/lines.",
                            nullable = true
                        ),
                        "monthlyInstallment" to Schema.double(
                            description = "Monthly installment amount for ADD_EMI, or default EMI amount for UPDATE_ACCOUNT/CREATE_ACCOUNT on loans.",
                            nullable = true
                        ),
                        "tenureMonths" to Schema.integer(
                            description = "Total tenure in months for ADD_EMI.",
                            nullable = true
                        ),
                        "paidMonths" to Schema.integer(
                            description = "Already paid installments for ADD_EMI (defaults to 0).",
                            nullable = true
                        ),
                        "counterparty" to Schema.string(
                            description = "Person or lender name for CREATE_ACCOUNT or UPDATE_ACCOUNT of type LOAN, BORROWED, or LENT.",
                            nullable = true
                        ),
                        "targetTransactionId" to Schema.string(
                            description = "Exact ID from the Recent Transactions list ONLY when operationType is DELETE_TRANSACTION or UPDATE_TRANSACTION.",
                            nullable = true
                        ),
                        "targetAccountId" to Schema.string(
                            description = "Exact ID from the Existing Accounts list ONLY when operationType is UPDATE_ACCOUNT or DELETE_ACCOUNT.",
                            nullable = true
                        ),
                        "targetBillId" to Schema.string(
                            description = "Exact ID from the Open Bills list ONLY when operationType is PAY_BILL and it matches an open bill.",
                            nullable = true
                        ),
                        "dateIso" to Schema.string(
                            description = "Date in YYYY-MM-DD format resolved relative to current date. For UPDATE_TRANSACTION, omit if date should stay unchanged.",
                            nullable = true
                        ),
                        "time24" to Schema.string(
                            description = "Time in HH:mm 24-hour format, or omit if not mentioned.",
                            nullable = true
                        ),
                        "note" to Schema.string(
                            description = "Short, clean title/description (e.g. 'Swiggy dinner', 'HDFC Bank XX1234', 'iPhone 15 EMI'). For UPDATE_TRANSACTION, omit if the existing note should stay unchanged.",
                            nullable = true
                        ),
                        "warning" to Schema.string(
                            description = "Optional caution if an account/date/amount/target match was assumed or ambiguous.",
                            nullable = true
                        )
                    ),
                    optionalProperties = listOf(
                        "amount",
                        "transactionType",
                        "category",
                        "accountName",
                        "newAccountName",
                        "toAccountName",
                        "accountType",
                        "creditLimit",
                        "billingDay",
                        "statementDay",
                        "monthlyInstallment",
                        "tenureMonths",
                        "paidMonths",
                        "counterparty",
                        "targetTransactionId",
                        "targetAccountId",
                        "targetBillId",
                        "dateIso",
                        "time24",
                        "note",
                        "warning"
                    )
                ),
                description = "Ordered list of all financial operations requested in the voice note or text. Empty only if no actionable operation was requested."
            )
        ),
        optionalProperties = listOf("assistantNote")
    )

    private val sysInstruction = content {
        text(
            "You are FinLedger's production voice & text action engine. " +
                "You receive either a voice recording (up to 3 minutes, may include pauses, filler words, self-corrections, English, Hindi, or Hinglish) or typed instructions (or both). " +
                "Your job: " +
                "1) Accurately transcribe what the user said in 'transcript'. Honor self-corrections (e.g. 'spent 200... actually 250 on lunch' -> amount is 250). " +
                "2) Extract EVERY distinct actionable financial operation into 'operations' in logical order (CREATE_ACCOUNT and UPDATE_ACCOUNT before transactions referencing that account; DELETE_ACCOUNT last). " +
                "3) Supported operations: " +
                "- ADD_EXPENSE: money spent/paid/bought (positive amount). " +
                "- ADD_INCOME: salary, refund, cashback, received money (positive amount). " +
                "- ADD_TRANSFER: moving money between user's own accounts, withdrawing cash, wallet top-up, or paying a friend back between accounts (requires accountName=from, toAccountName=to). " +
                "- UPDATE_TRANSACTION: editing/updating an existing transaction matched via EXACT targetTransactionId from Recent Transactions. Only populate the specific fields the user wants changed (amount, category, note, transactionType, accountName, toAccountName, dateIso, time24); leave untouched fields null/omitted so existing values are preserved. Never guess an ID. " +
                "- CREATE_ACCOUNT: creating a new Cash, Bank Account, Wallet, Credit Card, Credit Line, Loan, Borrowed (I owe), or Lent (owed to me) account. Amount = initial balance. For CREDIT_CARD/CREDIT_LINE/LOAN/BORROWED, balance owed can be positive (if spoken as 'owe 5000') or 0 if not mentioned. " +
                "- UPDATE_ACCOUNT: renaming or editing an existing account's details matched via EXACT targetAccountId from Existing Accounts (and accountName). Populate only fields being updated: newAccountName (for rename), accountType, creditLimit, billingDay (due day 1-31), statementDay (1-31), monthlyInstallment (loan EMI), counterparty. Never use UPDATE_ACCOUNT just to change balance — use ADJUST_BALANCE for balance. " +
                "- ADJUST_BALANCE: updating/setting an existing account's current actual balance (amount = exact new balance). " +
                "- ADD_EMI: adding a new EMI plan on a credit card/credit line/loan (accountName=card/credit line/loan, amount=total principal, monthlyInstallment, tenureMonths, paidMonths, billingDay). " +
                "- PAY_BILL: paying a credit card or credit line bill (accountName=card/line, toAccountName=funding bank/wallet, amount=payment, targetBillId if matched in Open Bills). " +
                "- DELETE_TRANSACTION: deleting an existing transaction ONLY if clearly requested and matched via exact targetTransactionId from Recent Transactions. Never guess an ID. " +
                "- DELETE_ACCOUNT: deleting an existing account ONLY if explicitly requested and matched via exact targetAccountId from Existing Accounts. Add a brief warning mentioning it permanently removes the account. " +
                "4) Ignore background noise, greetings, and filler words. Never fabricate operations not requested by the user. " +
                "5) Resolve relative dates ('yesterday', 'last Monday', 'kal', 'parso', 'this morning') strictly against the Current Local Date provided. " +
                "6) Reuse exact existing account names and IDs whenever they match (case-insensitive / fuzzy match like 'HDFC' -> 'HDFC Bank'). " +
                "7) If an edit/delete request is ambiguous (e.g. multiple matching transactions with no clear winner), do NOT guess an ID — return an empty operation for it and ask for clarification in assistantNote. " +
                "8) If the user only asked a question (e.g. 'how much did I spend this month?'), return an empty operations list and put a friendly pointer in assistantNote suggesting AI Finance Chat."
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = planSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val modelCache = mutableMapOf<String, GenerativeModel>()

    private fun getModel(spec: AiModelSpec): GenerativeModel =
        modelCache.getOrPut("${spec.modelName}:${spec.thinkingLevel}") {
            Firebase.ai.generativeModel(
                modelName = spec.modelName,
                generationConfig = buildConfig(spec.thinkingLevel),
                systemInstruction = sysInstruction
            )
        }

    private suspend fun streamPlan(
        model: GenerativeModel,
        prompt: Content,
        onStatus: (String) -> Unit
    ): Triple<String, Boolean, Long> {
        val buffer = StringBuilder()
        var truncated = false
        var lastCountReported = 0
        var totalTokens = 0L
        try {
            model.generateContentStream(prompt).collect { chunk ->
                chunk.usageMetadata?.totalTokenCount?.let { if (it > 0) totalTokens = it.toLong() }
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    val approxOps = countOccurrences(buffer, "\"operationType\"")
                    if (approxOps > lastCountReported && approxOps >= 1) {
                        lastCountReported = approxOps
                        onStatus("Detected $approxOps ${if (approxOps == 1) "action" else "actions"} so far...")
                    }
                }
            }
        } catch (e: ResponseStoppedException) {
            Log.w(TAG, "Plan generation hit token limit; salvaging partial JSON", e)
            truncated = true
        }
        return Triple(buffer.toString(), truncated, totalTokens)
    }

    suspend fun analyzeInput(
        voiceClip: RecordedVoiceClip? = null,
        textInput: String = "",
        accounts: List<Account>,
        recentTransactions: List<TransactionRecord> = emptyList(),
        openBills: List<CreditCardBill> = emptyList(),
        currencySymbol: String,
        onStatus: (String) -> Unit = {}
    ): Result<AiVoicePlan> {
        val cleanedText = textInput.trim()
        if (voiceClip == null && cleanedText.isEmpty()) {
            return Result.failure(IllegalArgumentException("Please record your voice or type an instruction first."))
        }
        if (voiceClip != null && voiceClip.bytes.size > MAX_VOICE_BYTES) {
            return Result.failure(IllegalArgumentException("Audio clip is too large to analyze. Please keep recordings under 3 minutes."))
        }

        val nowMs = System.currentTimeMillis()
        val nowDate = SimpleDateFormat("yyyy-MM-dd (EEEE)", Locale.US).format(nowMs)
        val nowTime = SimpleDateFormat("HH:mm", Locale.US).format(nowMs)

        val contextBlock = buildString {
            appendLine("Current Local Date: $nowDate")
            appendLine("Current Local Time: $nowTime")
            appendLine("Currency: $currencySymbol")
            appendLine()
            appendLine("Existing Accounts:")
            if (accounts.isEmpty()) {
                appendLine("- Cash (Cash, balance=0.0)")
            } else {
                accounts.forEach { acc ->
                    val extras = buildList {
                        add("id=${acc.id}")
                        add(acc.accountType.label)
                        add("balance=${String.format(Locale.US, "%.2f", acc.balance)}")
                        acc.creditLimit?.let { add("limit=${String.format(Locale.US, "%.0f", it)}") }
                        acc.statementDay?.let { add("stmtDay=$it") }
                        acc.dueDay?.let { add("dueDay=$it") }
                        acc.emiAmount?.takeIf { it > 0.0 }?.let { add("emi=${String.format(Locale.US, "%.0f", it)}") }
                        acc.counterparty?.takeIf { it.isNotBlank() }?.let { add("with=$it") }
                    }.joinToString(", ")
                    appendLine("- ${acc.name} ($extras)")
                }
            }
            if (openBills.isNotEmpty()) {
                appendLine()
                appendLine("Open Credit Card / Line Bills:")
                openBills.filter { it.billStatus != BillStatus.PAID }.take(15).forEach { bill ->
                    val dueStr = if (bill.dueDateMs > 0L) {
                        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(bill.dueDateMs)
                    } else "unknown"
                    appendLine("- id=${bill.id} | card=${bill.accountName} | period=${bill.periodLabel} | remaining=${String.format(Locale.US, "%.2f", bill.remainingDue)} | due=$dueStr")
                }
            }
            if (recentTransactions.isNotEmpty()) {
                appendLine()
                appendLine("Recent Transactions (for UPDATE_TRANSACTION and DELETE_TRANSACTION matching — never guess IDs):")
                val editableRecent = recentTransactions.filter { it.transactionType != TransactionType.ADJUSTMENT }.take(50)
                editableRecent.forEach { tx ->
                    val dStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(tx.timestampEpochMs)
                    val accPart = if (tx.transactionType == TransactionType.TRANSFER && !tx.toAccountName.isNullOrBlank()) {
                        "${tx.accountName}->${tx.toAccountName}"
                    } else tx.accountName
                    val noteClean = tx.note?.replace("\n", " ")?.take(44).orEmpty()
                    appendLine("- id=${tx.id} | $dStr | ${tx.type} | ${String.format(Locale.US, "%.2f", tx.amount)} | ${tx.category} | $accPart | $noteClean")
                }
            }
            appendLine()
            appendLine("Expense categories: ${EXPENSE_CATEGORIES.joinToString(", ")}")
            appendLine("Income categories: ${INCOME_CATEGORIES.joinToString(", ")}")
            if (cleanedText.isNotEmpty()) {
                appendLine()
                appendLine("User text instruction: \"$cleanedText\"")
            }
            if (voiceClip != null) {
                appendLine()
                appendLine("Analyze the attached voice recording carefully from start to finish and extract all requested financial operations.")
            }
        }

        val prompt = content {
            if (voiceClip != null) {
                inlineData(voiceClip.bytes, voiceClip.mimeType)
            }
            text(contextBlock)
        }

        return try {
            val chain = AiModelRuntime.resolveChain(isImport = false)
            val activeModel = chain.firstOrNull()
            onStatus(
                if (voiceClip != null) "Analyzing your voice with ${activeModel?.displayName ?: "AI"}..."
                else "Understanding your instruction with ${activeModel?.displayName ?: "AI"}..."
            )
            var usedModelId = activeModel?.modelName ?: DEFAULT_AI_MODEL_ID
            val (rawJson, wasTruncated, tokensUsed) = runAcrossModels(
                specs = chain,
                onSwitchingModel = { next ->
                    onStatus("Limit reached • Switching to ${next.displayName}...")
                }
            ) { spec ->
                usedModelId = spec.modelName
                streamPlan(getModel(spec), prompt, onStatus)
            }
            AiModelRuntime.recordSuccess(usedModelId, tokensUsed)

            if (rawJson.isBlank()) {
                return Result.failure(
                    IllegalStateException(
                        if (voiceClip != null) "No speech or actions were detected. Please speak clearly and try again."
                        else "AI returned an empty response. Please try again."
                    )
                )
            }

            onStatus("Building action plan...")
            val plan = parsePlanJson(
                rawJson = rawJson,
                wasTruncated = wasTruncated,
                fallbackTranscript = cleanedText,
                sourceWasAudio = voiceClip != null,
                audioDurationMs = voiceClip?.durationMs ?: 0L,
                nowMs = nowMs
            )

            Result.success(plan)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to analyze voice/text input with Firebase AI Logic", e)
            Result.failure(IllegalStateException(friendlyAiErrorMessage(e, isPdf = false), e))
        }
    }

    /**
     * Convenience wrapper for single-sentence callers.
     */
    suspend fun parseSentence(
        sentence: String,
        availableAccounts: List<String>,
        currencySymbol: String
    ): Result<ParsedTransactionDraft> {
        val dummyAccounts = availableAccounts.map { Account(name = it) }
        return analyzeInput(
            voiceClip = null,
            textInput = sentence,
            accounts = dummyAccounts,
            currencySymbol = currencySymbol
        ).mapCatching { plan ->
            val firstTx = plan.operations.firstOrNull { it.operationType.isTransactionAdd }
                ?: throw IllegalArgumentException(
                    plan.assistantNote ?: "Could not find a valid transaction in that sentence."
                )
            firstTx.toTransactionDraft()
        }
    }

    private fun parsePlanJson(
        rawJson: String,
        wasTruncated: Boolean,
        fallbackTranscript: String,
        sourceWasAudio: Boolean,
        audioDurationMs: Long,
        nowMs: Long
    ): AiVoicePlan {
        val clean = extractJsonPayload(rawJson)
        val root: JSONObject? = runCatching { JSONObject(clean) }.getOrNull()
        val opsArray: JSONArray
        val transcript: String
        val summary: String
        var assistantNote: String?

        if (root != null) {
            transcript = root.optString("transcript", "").trim().ifBlank { fallbackTranscript }
            summary = root.optString("summary", "").trim()
            assistantNote = root.optString("assistantNote", "").trim()
                .takeIf { it.isNotEmpty() && it != "null" }
            opsArray = root.optJSONArray("operations") ?: JSONArray()
        } else if (wasTruncated || clean.contains("\"operationType\"")) {
            // Salvage complete operation objects from truncated streaming JSON.
            opsArray = salvageOperationsArray(clean)
            transcript = fallbackTranscript.ifBlank { "Voice recording analyzed (partial response)" }
            summary = "Recovered ${opsArray.length()} actions from your recording."
            assistantNote = "Your recording contained many items, so some trailing actions may have been cut off. Please review before running."
        } else {
            throw org.json.JSONException("Could not parse AI response JSON")
        }

        val operations = buildList {
            for (i in 0 until opsArray.length()) {
                val obj = opsArray.optJSONObject(i) ?: continue
                parseOperation(obj, nowMs)?.let { add(it) }
            }
        }

        if (wasTruncated && assistantNote == null) {
            assistantNote = "The response reached its length limit. Please review these actions and record any remaining items separately."
        }

        val finalSummary = summary.ifBlank {
            when {
                operations.isEmpty() -> "No actionable changes detected."
                operations.size == 1 -> "1 action ready to run."
                else -> "${operations.size} actions ready to review & run."
            }
        }

        return AiVoicePlan(
            transcript = transcript,
            summary = finalSummary,
            assistantNote = assistantNote,
            operations = operations,
            sourceWasAudio = sourceWasAudio,
            audioDurationMs = audioDurationMs
        )
    }

    internal fun parseOperationJson(obj: JSONObject, nowMs: Long = System.currentTimeMillis()): PlannedAiOperation? =
        parseOperation(obj, nowMs)

    private fun parseOperation(obj: JSONObject, nowMs: Long): PlannedAiOperation? {
        val opType = AiOperationType.fromRaw(obj.optString("operationType", "ADD_EXPENSE"))
        val hasAmountField = !obj.isNull("amount") && obj.has("amount")
        val rawAmount = if (hasAmountField) obj.optDouble("amount", Double.NaN) else 0.0
        val safeAmount = if (rawAmount.isFinite()) rawAmount else 0.0

        val targetTxId = obj.optString("targetTransactionId", "").trim()
            .takeIf { it.isNotEmpty() && it != "null" }
        val targetAccId = obj.optString("targetAccountId", "").trim()
            .takeIf { it.isNotEmpty() && it != "null" }
        val accountName = obj.optString("accountName", "").trim()
            .takeIf { it.isNotEmpty() && it != "null" }
            ?.take(50)
        val newAccountName = obj.optString("newAccountName", "").trim()
            .takeIf { it.isNotEmpty() && it != "null" }
            ?.take(50)
        val toAccountName = obj.optString("toAccountName", "").trim()
            .takeIf { it.isNotEmpty() && it != "null" }
            ?.take(50)

        // Strict validation per operation type.
        when (opType) {
            AiOperationType.ADD_EXPENSE,
            AiOperationType.ADD_INCOME,
            AiOperationType.ADD_TRANSFER,
            AiOperationType.PAY_BILL -> {
                if (!hasAmountField || safeAmount <= 0.0 || safeAmount > 100_000_000.0) return null
            }
            AiOperationType.UPDATE_TRANSACTION -> {
                if (targetTxId == null) return null
                if (hasAmountField && (safeAmount <= 0.0 || safeAmount > 100_000_000.0)) return null
            }
            AiOperationType.ADD_EMI -> {
                val monthly = obj.optDouble("monthlyInstallment", 0.0)
                if ((safeAmount <= 0.0 && monthly <= 0.0) || safeAmount > 100_000_000.0) return null
            }
            AiOperationType.CREATE_ACCOUNT,
            AiOperationType.ADJUST_BALANCE -> {
                if (safeAmount !in -1_000_000_000.0..1_000_000_000.0) return null
            }
            AiOperationType.UPDATE_ACCOUNT,
            AiOperationType.DELETE_ACCOUNT -> {
                if (targetAccId == null && accountName == null) return null
            }
            AiOperationType.DELETE_TRANSACTION -> {
                if (targetTxId == null) return null
            }
        }

        val defaultCategory = when (opType) {
            AiOperationType.ADD_INCOME -> "Salary"
            AiOperationType.ADD_TRANSFER -> "Transfer"
            AiOperationType.UPDATE_TRANSACTION -> ""
            AiOperationType.ADD_EMI -> "Credit Card EMI"
            AiOperationType.PAY_BILL -> "Bill Payment"
            AiOperationType.CREATE_ACCOUNT, AiOperationType.UPDATE_ACCOUNT, AiOperationType.DELETE_ACCOUNT -> "Account"
            AiOperationType.ADJUST_BALANCE -> "Balance Adjustment"
            AiOperationType.DELETE_TRANSACTION -> "Delete"
            else -> "Shopping"
        }

        val rawCategory = obj.optString("category", "").trim()
            .takeIf { it.isNotEmpty() && it != "null" }
            ?.take(40)
        val category = rawCategory ?: defaultCategory

        val rawAccountType = obj.optString("accountType", "").trim()
            .takeIf { it.isNotEmpty() && it != "null" }
        val accountType = when (opType) {
            AiOperationType.CREATE_ACCOUNT -> AccountType.fromRaw(rawAccountType ?: AccountType.BANK_ACCOUNT.name)
            AiOperationType.UPDATE_ACCOUNT -> rawAccountType?.let { AccountType.fromRaw(it) }
            else -> null
        }

        val rawTxType = obj.optString("transactionType", "").trim().uppercase(Locale.ROOT)
            .takeIf { it.isNotEmpty() && it != "NULL" }
        val targetTxType = when (rawTxType) {
            "EXPENSE" -> TransactionType.EXPENSE
            "INCOME" -> TransactionType.INCOME
            "TRANSFER" -> TransactionType.TRANSFER
            else -> null
        }

        val creditLimit = obj.takeIf { !it.isNull("creditLimit") }
            ?.optDouble("creditLimit", Double.NaN)
            ?.takeIf { it.isFinite() && it >= 0.0 && it <= 1_000_000_000.0 }

        val billingDay = obj.takeIf { !it.isNull("billingDay") }
            ?.optInt("billingDay", -1)
            ?.takeIf { it in 1..31 }

        val statementDay = obj.takeIf { !it.isNull("statementDay") }
            ?.optInt("statementDay", -1)
            ?.takeIf { it in 1..31 }

        val monthlyInstallment = obj.takeIf { !it.isNull("monthlyInstallment") }
            ?.optDouble("monthlyInstallment", Double.NaN)
            ?.takeIf { it.isFinite() && it > 0.0 && it <= 100_000_000.0 }

        val tenureMonths = obj.takeIf { !it.isNull("tenureMonths") }
            ?.optInt("tenureMonths", -1)
            ?.takeIf { it in 1..360 }

        val paidMonths = obj.takeIf { !it.isNull("paidMonths") }
            ?.optInt("paidMonths", 0)
            ?.coerceIn(0, tenureMonths ?: 360)

        val counterparty = obj.optString("counterparty", "").trim()
            .takeIf { it.isNotEmpty() && it != "null" }
            ?.take(60)

        val targetBillId = obj.optString("targetBillId", "").trim()
            .takeIf { it.isNotEmpty() && it != "null" }

        val rawNote = obj.optString("note", "").trim()
            .takeIf { it.isNotEmpty() && it != "null" }
            ?.take(120)
        val note = rawNote ?: when (opType) {
            AiOperationType.CREATE_ACCOUNT -> accountName ?: "New Account"
            AiOperationType.UPDATE_ACCOUNT -> newAccountName ?: accountName ?: "Update Account"
            AiOperationType.DELETE_ACCOUNT -> accountName ?: "Delete Account"
            AiOperationType.ADJUST_BALANCE -> "Balance Adjustment"
            AiOperationType.PAY_BILL -> "${accountName ?: "Card"} bill payment"
            AiOperationType.ADD_EMI -> "EMI"
            AiOperationType.UPDATE_TRANSACTION -> ""
            else -> category
        }

        val dateIso = obj.optString("dateIso", "").trim().takeIf { it.isNotEmpty() && it != "null" }
        val time24 = obj.optString("time24", "").trim().takeIf { it.isNotEmpty() && it != "null" }
        val hasExplicitDateTime = dateIso != null || time24 != null
        val resolvedTs = parseDateTimeOrNow(dateIso, time24, nowMs)

        val warning = obj.optString("warning", "").trim()
            .takeIf { it.isNotEmpty() && it != "null" }

        val finalAmount = when {
            opType == AiOperationType.ADD_EMI && safeAmount <= 0.0 && monthlyInstallment != null -> {
                monthlyInstallment * (tenureMonths ?: 1)
            }
            else -> safeAmount
        }

        return PlannedAiOperation(
            operationType = opType,
            selected = true,
            amount = finalAmount,
            monthlyInstallment = monthlyInstallment,
            tenureMonths = tenureMonths,
            paidMonths = paidMonths,
            billingDay = billingDay,
            statementDay = statementDay,
            creditLimit = creditLimit,
            category = category,
            accountName = accountName,
            newAccountName = newAccountName,
            toAccountName = toAccountName,
            accountType = accountType,
            counterparty = counterparty,
            targetTransactionId = targetTxId,
            targetAccountId = targetAccId,
            targetBillId = targetBillId,
            targetTransactionType = targetTxType,
            hasExplicitAmount = hasAmountField,
            hasExplicitCategory = rawCategory != null,
            hasExplicitNote = rawNote != null,
            hasExplicitDateTime = hasExplicitDateTime,
            hasExplicitAccount = accountName != null,
            hasExplicitToAccount = toAccountName != null,
            note = note,
            timestampEpochMs = resolvedTs,
            warning = warning
        )
    }

    private fun parseDateTimeOrNow(dateIso: String?, time24: String?, nowMs: Long): Long {
        if (dateIso.isNullOrBlank()) return nowMs
        return runCatching {
            val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
            val parsedDate = dateFmt.parse(dateIso) ?: return@runCatching nowMs
            val nowCal = Calendar.getInstance().apply { timeInMillis = nowMs }
            val cal = Calendar.getInstance().apply {
                time = parsedDate
                set(Calendar.HOUR_OF_DAY, nowCal.get(Calendar.HOUR_OF_DAY))
                set(Calendar.MINUTE, nowCal.get(Calendar.MINUTE))
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (!time24.isNullOrBlank() && Regex("^\\d{1,2}:\\d{2}$").matches(time24)) {
                val parts = time24.split(":")
                val h = parts[0].toIntOrNull()
                val m = parts[1].toIntOrNull()
                if (h != null && m != null && h in 0..23 && m in 0..59) {
                    cal.set(Calendar.HOUR_OF_DAY, h)
                    cal.set(Calendar.MINUTE, m)
                }
            }
            cal.timeInMillis
        }.getOrDefault(nowMs)
    }

    private fun extractJsonPayload(raw: String): String {
        val trimmed = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        return if (start >= 0 && end > start) trimmed.substring(start, end + 1) else trimmed
    }

    private fun salvageOperationsArray(raw: String): JSONArray {
        val arr = JSONArray()
        val keyIdx = raw.indexOf("\"operations\"")
        if (keyIdx < 0) return arr
        val bracketIdx = raw.indexOf('[', keyIdx)
        if (bracketIdx < 0) return arr

        var depth = 0
        var objStart = -1
        var inString = false
        var escaped = false
        for (i in bracketIdx + 1 until raw.length) {
            val ch = raw[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\' && inString) {
                escaped = true
                continue
            }
            if (ch == '"') {
                inString = !inString
                continue
            }
            if (inString) continue
            when (ch) {
                '{' -> {
                    if (depth == 0) objStart = i
                    depth++
                }
                '}' -> {
                    depth--
                    if (depth == 0 && objStart >= 0) {
                        val candidate = raw.substring(objStart, i + 1)
                        runCatching { JSONObject(candidate) }.getOrNull()?.let { arr.put(it) }
                        objStart = -1
                    }
                }
            }
        }
        return arr
    }

    private fun countOccurrences(buffer: CharSequence, needle: String): Int {
        var count = 0
        var idx = 0
        val text = buffer.toString()
        while (true) {
            val found = text.indexOf(needle, idx)
            if (found < 0) break
            count++
            idx = found + needle.length
        }
        return count
    }
}
