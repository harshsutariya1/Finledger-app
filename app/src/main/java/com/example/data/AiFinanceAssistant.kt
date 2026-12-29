package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.TextPart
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
import java.util.Date
import java.util.Locale
import java.util.UUID

private const val CHAT_TAG = "AiFinanceAssistant"
private const val ACTION_PLAN_OPEN = "<ACTION_PLAN>"
private const val ACTION_PLAN_CLOSE = "</ACTION_PLAN>"
private const val MAX_DETAILED_TX_ROWS = 450

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val isStreaming: Boolean = false,
    val isError: Boolean = false,
    val isStopped: Boolean = false,
    val failedPrompt: String? = null,
    val timestampMs: Long = System.currentTimeMillis(),
    val proposedActions: List<PlannedAiOperation> = emptyList(),
    val isApplyingActions: Boolean = false,
    val actionsApplied: Boolean = false,
    val actionsDismissed: Boolean = false,
    val actionsResultSummary: String? = null,
    val actionsError: String? = null
)

data class AiChatReply(
    val visibleText: String,
    val proposedActions: List<PlannedAiOperation> = emptyList()
)

class AiFinanceAssistant {

    private fun buildModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstruction: Content
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = systemInstruction
    )

    private fun buildFinancialContext(
        accounts: List<Account>,
        transactions: List<TransactionRecord>,
        profile: UserProfile?,
        currencySymbol: String,
        emis: List<CreditCardEmi> = emptyList(),
        bills: List<CreditCardBill> = emptyList()
    ): String {
        val nowMs = System.currentTimeMillis()
        val now = Calendar.getInstance().apply { timeInMillis = nowMs }
        val curYear = now.get(Calendar.YEAR)
        val curMonth = now.get(Calendar.MONTH)

        val sortedTxs = transactions.sortedByDescending { it.timestampEpochMs }
        val assets = accounts.filter { it.balance >= 0.0 }.sumOf { it.balance }
        val liabilities = accounts.filter { it.balance < 0.0 }.sumOf { -it.balance }
        val netWorth = accounts.sumOf { it.balance }

        val monthTxs = sortedTxs.filter { tx ->
            val c = Calendar.getInstance().apply { timeInMillis = tx.timestampEpochMs }
            c.get(Calendar.YEAR) == curYear && c.get(Calendar.MONTH) == curMonth
        }
        val monthSpending = monthTxs.filter { it.transactionType == TransactionType.EXPENSE }.sumOf { it.amount }
        val monthIncome = monthTxs.filter { it.transactionType == TransactionType.INCOME }.sumOf { it.amount }
        val monthTransfers = monthTxs.filter { it.transactionType == TransactionType.TRANSFER }.sumOf { it.amount }
        val totalSpending = sortedTxs.filter { it.transactionType == TransactionType.EXPENSE }.sumOf { it.amount }
        val totalIncome = sortedTxs.filter { it.transactionType == TransactionType.INCOME }.sumOf { it.amount }
        val totalTransfers = sortedTxs.filter { it.transactionType == TransactionType.TRANSFER }.sumOf { it.amount }

        val expenseByCategory = sortedTxs
            .filter { it.transactionType == TransactionType.EXPENSE }
            .groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.amount } to list.size }
            .entries.sortedByDescending { it.value.first }

        val incomeByCategory = sortedTxs
            .filter { it.transactionType == TransactionType.INCOME }
            .groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.amount } to list.size }
            .entries.sortedByDescending { it.value.first }

        val monthCategoryTotals = monthTxs
            .filter { it.transactionType == TransactionType.EXPENSE }
            .groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.amount } to list.size }
            .entries.sortedByDescending { it.value.first }

        // Group ALL transactions by month (covers queries about prior months even beyond row cap)
        val monthKeyFmt = SimpleDateFormat("yyyy-MM", Locale.US)
        val monthLabelFmt = SimpleDateFormat("MMM yyyy", Locale.US)
        val shortDateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val monthlyGroups = sortedTxs
            .groupBy { monthKeyFmt.format(Date(it.timestampEpochMs)) }
            .entries.sortedByDescending { it.key }
            .take(18)

        // Top merchants / notes across ALL expenses
        val topMerchants = sortedTxs
            .filter { it.transactionType == TransactionType.EXPENSE && !it.note.isNullOrBlank() }
            .groupBy { it.note!!.trim().lowercase(Locale.ROOT).take(36) }
            .map { (_, list) ->
                val display = list.first().note!!.trim().take(36)
                Triple(display, list.sumOf { it.amount }, list.size)
            }
            .sortedByDescending { it.second }
            .take(25)

        val dateRange = if (sortedTxs.isNotEmpty()) {
            "${formatDateFull(sortedTxs.last().timestampEpochMs)} to ${formatDateFull(sortedTxs.first().timestampEpochMs)}"
        } else "No transactions yet"

        return buildString {
            appendLine("You are FinLedger's accurate, helpful personal finance assistant AND action editor.")
            appendLine("Answer using ONLY the user's real financial data provided below.")
            appendLine("Do accurate arithmetic directly from the provided totals, monthly summaries, and ledger rows.")
            appendLine("If some older transactions are beyond the detailed row list, rely on the exact Monthly, Category, and Merchant summaries and transparently mention the row window if needed.")
            appendLine("Format amounts consistently with '$currencySymbol'. Be concise and well-structured using short bullets when helpful.")
            appendLine("Never invent transactions, dates, accounts, or balances.")
            appendLine("Avoid raw markdown headings or tables; use clean plain text, optional **bold** for key figures, and '- ' bullet lines.")
            appendLine()
            appendLine("=== EDITING & ACTIONS CAPABILITY ===")
            appendLine("When the user asks a QUESTION only, answer normally with NO action tag.")
            appendLine("When the user asks to EDIT, UPDATE, RENAME, MODIFY, ADJUST, ADD, PAY, or DELETE existing transactions or accounts (or create a new account/EMI/transaction), FIRST write a brief friendly summary of the exact change(s) you are proposing, and THEN append EXACTLY ONE tag block at the very end:")
            appendLine("<ACTION_PLAN>[ { ... } ]</ACTION_PLAN>")
            appendLine("Inside <ACTION_PLAN>, output a valid JSON array of operation objects (no markdown fences). Supported operationType values:")
            appendLine("- UPDATE_TRANSACTION: requires EXACT targetTransactionId from the ledger. Include ONLY fields the user wants changed (amount, transactionType [EXPENSE|INCOME|TRANSFER], category, note, accountName, toAccountName, dateIso [YYYY-MM-DD], time24 [HH:mm]). Leave untouched fields omitted/null.")
            appendLine("- DELETE_TRANSACTION: requires EXACT targetTransactionId.")
            appendLine("- UPDATE_ACCOUNT: requires EXACT targetAccountId from ACCOUNTS (plus accountName). Optional fields to update: newAccountName (for rename), accountType [CASH|BANK_ACCOUNT|WALLET|CREDIT_CARD|CREDIT_LINE|LOAN|BORROWED|LENT], creditLimit, billingDay (due day 1-31), statementDay (1-31), monthlyInstallment (loan EMI), counterparty. Use ADJUST_BALANCE for balance changes, not UPDATE_ACCOUNT.")
            appendLine("- ADJUST_BALANCE: requires targetAccountId and/or accountName, amount = exact new balance.")
            appendLine("- CREATE_ACCOUNT: accountName, accountType, amount (initial balance), optional creditLimit, billingDay, statementDay, monthlyInstallment, counterparty.")
            appendLine("- DELETE_ACCOUNT: requires EXACT targetAccountId and accountName. Include a warning field noting it permanently deletes the account.")
            appendLine("- ADD_EXPENSE / ADD_INCOME / ADD_TRANSFER: amount (>0), category, accountName, toAccountName (for transfer), note, dateIso, time24.")
            appendLine("- ADD_EMI: accountName (card/credit line/loan), amount (total principal), monthlyInstallment, tenureMonths, paidMonths, billingDay, note.")
            appendLine("- PAY_BILL: accountName (card/line), toAccountName (funding bank/wallet), amount, targetBillId (optional), note.")
            appendLine("STRICT SAFETY: NEVER guess an ID. If multiple transactions/accounts match ambiguously, ask the user a short clarifying question and DO NOT include <ACTION_PLAN>.")
            appendLine("Expense categories: ${EXPENSE_CATEGORIES.joinToString(", ")}")
            appendLine("Income categories: ${INCOME_CATEGORIES.joinToString(", ")}")
            appendLine()
            appendLine("=== SNAPSHOT (${formatDateFull(nowMs)}) ===")
            appendLine("Currency: $currencySymbol | Data Span: $dateRange")
            appendLine("Net Worth: ${formatMoney(netWorth, currencySymbol)} | Assets: ${formatMoney(assets, currencySymbol)} | Liabilities: ${formatMoney(liabilities, currencySymbol)}")
            profile?.monthlyBudget?.takeIf { it > 0.0 }?.let { budget ->
                val pct = if (budget > 0.0) ((monthSpending / budget) * 100.0).toInt() else 0
                appendLine("Monthly Budget: ${formatMoney(budget, currencySymbol)} ($pct% used this month)")
            }
            appendLine("Current Month (${formatMonthYear(nowMs)}): Spent ${formatMoney(monthSpending, currencySymbol)}, Income ${formatMoney(monthIncome, currencySymbol)}, Transfers ${formatMoney(monthTransfers, currencySymbol)}, Net ${formatMoney(monthIncome - monthSpending, currencySymbol)} (${monthTxs.size} entries)")
            appendLine("All-Time (${sortedTxs.size} entries): Spent ${formatMoney(totalSpending, currencySymbol)}, Income ${formatMoney(totalIncome, currencySymbol)}, Transfers ${formatMoney(totalTransfers, currencySymbol)}, Net ${formatMoney(totalIncome - totalSpending, currencySymbol)}")

            appendLine()
            appendLine("=== ACCOUNTS (${accounts.size}) ===")
            accounts.forEach { acc ->
                val meta = buildList {
                    add("id=${acc.id}")
                    acc.counterparty?.takeIf { it.isNotBlank() }?.let { add("with: $it") }
                    acc.creditLimit?.takeIf { it > 0.0 }?.let { add("limit/principal: ${formatMoney(it, currencySymbol)}") }
                    acc.statementDay?.let { add("stmt day: $it") }
                    acc.dueDay?.let { add("due day: $it") }
                    acc.emiAmount?.takeIf { it > 0.0 }?.let { add("EMI: ${formatMoney(it, currencySymbol)}") }
                    if (acc.accountType == AccountType.CREDIT_CARD || acc.accountType == AccountType.CREDIT_LINE) {
                        val summary = computeCreditCardSummary(acc, emis, bills, sortedTxs)
                        summary.availableCredit?.let { add("avail: ${formatMoney(it, currencySymbol)}") }
                        if (summary.blockedEmiPrincipal > 0.0) add("EMI blocked: ${formatMoney(summary.blockedEmiPrincipal, currencySymbol)}")
                        if (summary.unpaidBillsTotal > 0.0) add("unpaid bills: ${formatMoney(summary.unpaidBillsTotal, currencySymbol)}")
                    }
                    if (acc.linkedPaymentModes.isNotEmpty()) add("modes: ${acc.linkedPaymentModes.joinToString("/")}")
                }
                val suffix = if (meta.isNotEmpty()) " (${meta.joinToString(", ")})" else ""
                appendLine("- ${acc.name} [${acc.accountType.label}]: ${formatMoney(acc.balance, currencySymbol)}$suffix")
            }

            if (emis.isNotEmpty()) {
                appendLine()
                appendLine("=== EMIs (${emis.size}) ===")
                emis.forEach { e ->
                    appendLine("- ${e.title} on ${e.accountName} [${e.emiStatus.label}]: ${formatMoney(e.monthlyInstallment, currencySymbol)}/mo | ${e.paidMonths}/${e.tenureMonths} paid | rem ${formatMoney(e.remainingAmount, currencySymbol)} | bill day ${e.billingDay}")
                }
            }

            if (bills.isNotEmpty()) {
                appendLine()
                appendLine("=== CREDIT CARD / LINE BILLS (${bills.size}) ===")
                bills.sortedByDescending { it.dueDateMs }.take(30).forEach { b ->
                    appendLine("- id=${b.id} | ${b.accountName} (${b.periodLabel}) [${b.billStatus.label}]: total ${formatMoney(b.totalDue, currencySymbol)}, paid ${formatMoney(b.paidAmount, currencySymbol)}, rem ${formatMoney(b.remainingDue, currencySymbol)}, due ${formatDateFull(b.dueDateMs)}")
                }
            }

            appendLine()
            appendLine("=== MONTHLY SUMMARY (ALL TRANSACTIONS, up to 18 months) ===")
            if (monthlyGroups.isEmpty()) {
                appendLine("(No monthly data yet)")
            } else {
                monthlyGroups.forEach { (_, list) ->
                    val label = monthLabelFmt.format(Date(list.first().timestampEpochMs))
                    val spent = list.filter { it.transactionType == TransactionType.EXPENSE }.sumOf { it.amount }
                    val inc = list.filter { it.transactionType == TransactionType.INCOME }.sumOf { it.amount }
                    val trf = list.filter { it.transactionType == TransactionType.TRANSFER }.sumOf { it.amount }
                    val topCats = list.filter { it.transactionType == TransactionType.EXPENSE }
                        .groupBy { it.category }
                        .mapValues { (_, l) -> l.sumOf { it.amount } }
                        .entries.sortedByDescending { it.value }
                        .take(3)
                        .joinToString(", ") { "${it.key}: ${formatMoneyCompact(it.value, currencySymbol)}" }
                    val catNote = if (topCats.isNotEmpty()) " | top: $topCats" else ""
                    appendLine("- $label (${list.size} tx): spent ${formatMoneyCompact(spent, currencySymbol)}, inc ${formatMoneyCompact(inc, currencySymbol)}, net ${formatMoneyCompact(inc - spent, currencySymbol)}, trf ${formatMoneyCompact(trf, currencySymbol)}$catNote")
                }
            }

            appendLine()
            appendLine("=== THIS MONTH EXPENSE BY CATEGORY ===")
            if (monthCategoryTotals.isEmpty()) {
                appendLine("(None logged this month)")
            } else {
                monthCategoryTotals.forEach { (cat, pair) ->
                    appendLine("- $cat: ${formatMoney(pair.first, currencySymbol)} (${pair.second} tx)")
                }
            }

            appendLine()
            appendLine("=== ALL-TIME EXPENSE BY CATEGORY ===")
            if (expenseByCategory.isEmpty()) {
                appendLine("(None logged yet)")
            } else {
                expenseByCategory.forEach { (cat, pair) ->
                    appendLine("- $cat: ${formatMoney(pair.first, currencySymbol)} (${pair.second} tx)")
                }
            }

            if (incomeByCategory.isNotEmpty()) {
                appendLine()
                appendLine("=== ALL-TIME INCOME BY CATEGORY ===")
                incomeByCategory.forEach { (cat, pair) ->
                    appendLine("- $cat: ${formatMoney(pair.first, currencySymbol)} (${pair.second} tx)")
                }
            }

            if (topMerchants.isNotEmpty()) {
                appendLine()
                appendLine("=== TOP EXPENSE MERCHANTS / NOTES (ALL TIME) ===")
                topMerchants.forEach { (label, sum, count) ->
                    appendLine("- $label: ${formatMoneyCompact(sum, currencySymbol)} ($count tx)")
                }
            }

            appendLine()
            val shownCount = minOf(sortedTxs.size, MAX_DETAILED_TX_ROWS)
            appendLine("=== TRANSACTION LEDGER ($shownCount of ${sortedTxs.size} most recent) ===")
            appendLine("Format: id|date time|type|amt|category|account|mode|note")
            if (sortedTxs.isEmpty()) {
                appendLine("(No transactions logged yet)")
            } else {
                val timeFmt = SimpleDateFormat("HH:mm", Locale.US)
                sortedTxs.filter { it.transactionType != TransactionType.ADJUSTMENT }
                    .take(MAX_DETAILED_TX_ROWS)
                    .forEach { tx ->
                        val date = shortDateFmt.format(Date(tx.timestampEpochMs))
                        val time = timeFmt.format(Date(tx.timestampEpochMs))
                        val typeCode = when (tx.transactionType) {
                            TransactionType.EXPENSE -> "EXP"
                            TransactionType.INCOME -> "INC"
                            TransactionType.TRANSFER -> "TRF"
                            TransactionType.ADJUSTMENT -> "ADJ"
                        }
                        val accPart = if (tx.transactionType == TransactionType.TRANSFER) {
                            "${tx.accountName}->${tx.toAccountName.orEmpty()}"
                        } else tx.accountName
                        val modePart = tx.paymentModeLabel?.trim().orEmpty()
                        val notePart = tx.note?.replace("\n", " ")?.replace("|", "/")?.trim()?.take(60).orEmpty()
                        appendLine("${tx.id}|$date $time|$typeCode|${formatMoneyCompact(tx.amount, currencySymbol)}|${tx.category}|$accPart|$modePart|$notePart")
                    }
            }
        }
    }

    private fun buildNormalizedHistory(historyMessages: List<ChatMessage>): List<Content> {
        val cleaned = mutableListOf<ChatMessage>()
        // Drop any orphaned user message whose immediately following reply errored out
        for (i in historyMessages.indices) {
            val msg = historyMessages[i]
            if (msg.isError || msg.isStreaming || msg.text.isBlank()) continue
            if (msg.isUser) {
                val next = historyMessages.getOrNull(i + 1)
                if (next != null && !next.isUser && (next.isError || next.text.isBlank())) {
                    continue
                }
            }
            cleaned.add(msg)
        }

        val normalizedHistory = mutableListOf<Content>()
        cleaned.takeLast(16).forEach { msg ->
            val role = if (msg.isUser) "user" else "model"
            if (normalizedHistory.isEmpty() && role == "model") return@forEach
            val last = normalizedHistory.lastOrNull()
            if (last != null && last.role == role) {
                val prevText = last.parts.filterIsInstance<TextPart>().joinToString("\n") { it.text }
                normalizedHistory[normalizedHistory.lastIndex] = content(role = role) {
                    text("$prevText\n${msg.text}")
                }
            } else {
                normalizedHistory.add(content(role = role) { text(msg.text) })
            }
        }
        if (normalizedHistory.lastOrNull()?.role == "user") {
            normalizedHistory.removeAt(normalizedHistory.lastIndex)
        }
        return normalizedHistory
    }

    private fun hideActionTagWhileStreaming(raw: String): String {
        val openIdx = raw.indexOf(ACTION_PLAN_OPEN)
        if (openIdx >= 0) return raw.substring(0, openIdx).trimEnd()
        // Avoid flickering a partial opening tag like "<ACTION_"
        val partialStart = raw.lastIndexOf('<')
        if (partialStart >= 0 && ACTION_PLAN_OPEN.startsWith(raw.substring(partialStart))) {
            return raw.substring(0, partialStart).trimEnd()
        }
        return raw
    }

    private fun parseChatReply(raw: String): AiChatReply {
        val openIdx = raw.indexOf(ACTION_PLAN_OPEN)
        if (openIdx < 0) {
            return AiChatReply(visibleText = raw.trim())
        }
        val visibleText = raw.substring(0, openIdx).trim()
        val closeIdx = raw.indexOf(ACTION_PLAN_CLOSE, openIdx + ACTION_PLAN_OPEN.length)
        val payloadRaw = if (closeIdx > openIdx) {
            raw.substring(openIdx + ACTION_PLAN_OPEN.length, closeIdx)
        } else {
            raw.substring(openIdx + ACTION_PLAN_OPEN.length)
        }.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        val startBracket = payloadRaw.indexOf('[')
        val endBracket = payloadRaw.lastIndexOf(']')
        val parser = AiTransactionParser()
        val nowMs = System.currentTimeMillis()

        val actions = runCatching {
            val arrayJson = if (startBracket >= 0 && endBracket > startBracket) {
                payloadRaw.substring(startBracket, endBracket + 1)
            } else {
                payloadRaw
            }
            val arr = JSONArray(arrayJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    parser.parseOperationJson(obj, nowMs)?.let { add(it) }
                }
            }
        }.onFailure { err ->
            Log.w(CHAT_TAG, "Could not parse chat ACTION_PLAN payload", err)
        }.getOrDefault(emptyList())

        val finalVisible = visibleText.ifBlank {
            if (actions.isNotEmpty()) {
                "Here ${if (actions.size == 1) "is the change" else "are the ${actions.size} changes"} I prepared. Review and tap Apply to save:"
            } else ""
        }
        return AiChatReply(visibleText = finalVisible, proposedActions = actions)
    }

    private suspend fun streamOnce(
        model: GenerativeModel,
        history: List<Content>,
        userMessage: String,
        onChunk: (String) -> Unit
    ): Pair<String, Long> {
        val chat = model.startChat(history = history)
        val acc = StringBuilder()
        var totalTokens = 0L
        chat.sendMessageStream(userMessage).collect { chunk ->
            chunk.usageMetadata?.totalTokenCount?.let { if (it > 0) totalTokens = it.toLong() }
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                acc.append(delta)
                onChunk(hideActionTagWhileStreaming(acc.toString()))
            }
        }
        return acc.toString() to totalTokens
    }

    suspend fun sendMessageStream(
        userMessage: String,
        historyMessages: List<ChatMessage>,
        accounts: List<Account>,
        transactions: List<TransactionRecord>,
        profile: UserProfile?,
        currencySymbol: String,
        emis: List<CreditCardEmi> = emptyList(),
        bills: List<CreditCardBill> = emptyList(),
        onChunk: (String) -> Unit
    ): Result<AiChatReply> {
        val sysInstruction = content {
            text(buildFinancialContext(accounts, transactions, profile, currencySymbol, emis, bills))
        }
        val normalizedHistory = buildNormalizedHistory(historyMessages)

        return try {
            val chain = AiModelRuntime.resolveChain(isImport = false)
            var usedModelId = chain.firstOrNull()?.modelName ?: DEFAULT_AI_MODEL_ID
            val (fullText, tokensUsed) = runAcrossModels(
                specs = chain,
                onSwitchingModel = { next ->
                    Log.w(CHAT_TAG, "Switching chat fallback to ${next.modelName} (${next.thinkingLevel})")
                    onChunk("")
                }
            ) { spec ->
                usedModelId = spec.modelName
                val model = buildModel(spec.modelName, spec.thinkingLevel, sysInstruction)
                streamOnce(model, normalizedHistory, userMessage, onChunk)
            }
            AiModelRuntime.recordSuccess(usedModelId, tokensUsed)

            if (fullText.isBlank()) {
                Result.failure(IllegalStateException("AI returned an empty response. Please try again."))
            } else {
                val parsed = parseChatReply(fullText)
                Result.success(parsed)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(CHAT_TAG, "AI chat failed", e)
            Result.failure(IllegalStateException(friendlyAiErrorMessage(e, isPdf = false), e))
        }
    }
}
