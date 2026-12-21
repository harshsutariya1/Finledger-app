package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import java.util.Calendar
import java.util.UUID

private const val CHAT_TAG = "AiFinanceAssistant"
private const val CHAT_PRIMARY_TIMEOUT_MS = 25_000L
private const val CHAT_FALLBACK_TIMEOUT_MS = 35_000L

private val CHAT_TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val CHAT_NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val CHAT_TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val isStreaming: Boolean = false,
    val isError: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

class AiFinanceAssistant {

    private fun isTransient(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || CHAT_NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return CHAT_TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                CHAT_TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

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
        val now = Calendar.getInstance()
        val curYear = now.get(Calendar.YEAR)
        val curMonth = now.get(Calendar.MONTH)

        val assets = accounts.filter { it.balance >= 0.0 }.sumOf { it.balance }
        val liabilities = accounts.filter { it.balance < 0.0 }.sumOf { -it.balance }
        val netWorth = accounts.sumOf { it.balance }

        val monthTxs = transactions.filter { tx ->
            val c = Calendar.getInstance().apply { timeInMillis = tx.timestampEpochMs }
            c.get(Calendar.YEAR) == curYear && c.get(Calendar.MONTH) == curMonth
        }
        val monthSpending = monthTxs.filter { it.transactionType == TransactionType.EXPENSE }.sumOf { it.amount }
        val monthIncome = monthTxs.filter { it.transactionType == TransactionType.INCOME }.sumOf { it.amount }
        val totalSpending = transactions.filter { it.transactionType == TransactionType.EXPENSE }.sumOf { it.amount }
        val totalIncome = transactions.filter { it.transactionType == TransactionType.INCOME }.sumOf { it.amount }

        val categoryTotals = transactions
            .filter { it.transactionType == TransactionType.EXPENSE }
            .groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
            .entries.sortedByDescending { it.value }

        val monthCategoryTotals = monthTxs
            .filter { it.transactionType == TransactionType.EXPENSE }
            .groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
            .entries.sortedByDescending { it.value }

        return buildString {
            appendLine("You are FinLedger's helpful, accurate personal finance assistant.")
            appendLine("Answer the user's questions using ONLY the real financial data provided below.")
            appendLine("Be concise, clear, and well-structured with bullet points when helpful.")
            appendLine("Always format monetary values with the currency symbol '$currencySymbol'.")
            appendLine("Never invent transactions or balances that are not in the data.")
            appendLine("If the user asks for advice, base it strictly on their actual spending, income, loans, and accounts.")
            appendLine()
            appendLine("=== SNAPSHOT (${formatDateFull(System.currentTimeMillis())}) ===")
            appendLine("Currency: $currencySymbol")
            appendLine("Net Worth: ${formatMoney(netWorth, currencySymbol)}")
            appendLine("Total Assets: ${formatMoney(assets, currencySymbol)}")
            appendLine("Total Liabilities (owed): ${formatMoney(liabilities, currencySymbol)}")
            profile?.monthlyBudget?.takeIf { it > 0.0 }?.let {
                appendLine("Monthly Budget: ${formatMoney(it, currencySymbol)}")
            }
            appendLine("Current Month (${formatMonthYear(System.currentTimeMillis())}) Spending: ${formatMoney(monthSpending, currencySymbol)}")
            appendLine("Current Month Income: ${formatMoney(monthIncome, currencySymbol)}")
            appendLine("All-Time Logged Spending: ${formatMoney(totalSpending, currencySymbol)}")
            appendLine("All-Time Logged Income: ${formatMoney(totalIncome, currencySymbol)}")
            appendLine("Total Transactions Count: ${transactions.size}")
            appendLine()
            appendLine("=== ACCOUNTS (${accounts.size}) ===")
            accounts.forEach { acc ->
                val meta = buildList {
                    acc.counterparty?.takeIf { it.isNotBlank() }?.let { add("with/lender: $it") }
                    acc.creditLimit?.takeIf { it > 0.0 }?.let { add("limit/principal: ${formatMoney(it, currencySymbol)}") }
                    acc.statementDay?.let { add("statement day: $it") }
                    acc.dueDay?.let { add("due day: $it") }
                    acc.emiAmount?.takeIf { it > 0.0 }?.let { add("monthly loan EMI: ${formatMoney(it, currencySymbol)}") }
                    if (acc.accountType == AccountType.CREDIT_CARD) {
                        val summary = computeCreditCardSummary(acc, emis, bills, transactions)
                        summary.availableCredit?.let { add("available credit: ${formatMoney(it, currencySymbol)}") }
                        if (summary.blockedEmiPrincipal > 0.0) add("EMI blocked: ${formatMoney(summary.blockedEmiPrincipal, currencySymbol)}")
                    }
                    if (acc.linkedPaymentModes.isNotEmpty()) add("modes: ${acc.linkedPaymentModes.joinToString("/")}")
                }
                val suffix = if (meta.isNotEmpty()) " (${meta.joinToString(", ")})" else ""
                appendLine("- ${acc.name} [${acc.accountType.label}]: ${formatMoney(acc.balance, currencySymbol)}$suffix")
            }
            if (emis.isNotEmpty()) {
                appendLine()
                appendLine("=== CREDIT CARD EMIs (${emis.size}) ===")
                emis.forEach { e ->
                    appendLine("- ${e.title} on ${e.accountName} [${e.emiStatus.label}]: ${formatMoney(e.monthlyInstallment, currencySymbol)}/mo | ${e.paidMonths}/${e.tenureMonths} paid | remaining principal ${formatMoney(e.remainingAmount, currencySymbol)} | billed day ${e.billingDay}")
                }
            }
            if (bills.isNotEmpty()) {
                appendLine()
                appendLine("=== CREDIT CARD BILLS (${bills.size}) ===")
                bills.take(30).forEach { b ->
                    appendLine("- ${b.accountName} (${b.periodLabel}) [${b.billStatus.label}]: total ${formatMoney(b.totalDue, currencySymbol)}, paid ${formatMoney(b.paidAmount, currencySymbol)}, remaining ${formatMoney(b.remainingDue, currencySymbol)}, due ${formatDateFull(b.dueDateMs)}")
                }
            }
            appendLine()
            appendLine("=== THIS MONTH EXPENSE BY CATEGORY ===")
            if (monthCategoryTotals.isEmpty()) {
                appendLine("(None logged this month)")
            } else {
                monthCategoryTotals.forEach { (cat, sum) ->
                    appendLine("- $cat: ${formatMoney(sum, currencySymbol)}")
                }
            }
            appendLine()
            appendLine("=== ALL-TIME EXPENSE BY CATEGORY ===")
            if (categoryTotals.isEmpty()) {
                appendLine("(None logged yet)")
            } else {
                categoryTotals.forEach { (cat, sum) ->
                    appendLine("- $cat: ${formatMoney(sum, currencySymbol)}")
                }
            }
            appendLine()
            appendLine("=== RECENT TRANSACTIONS (up to 150 most recent) ===")
            if (transactions.isEmpty()) {
                appendLine("(No transactions logged yet)")
            } else {
                transactions.take(150).forEach { tx ->
                    val date = formatDateFull(tx.timestampEpochMs)
                    val accPart = if (tx.transactionType == TransactionType.TRANSFER) {
                        "${tx.accountName} -> ${tx.toAccountName.orEmpty()}"
                    } else tx.accountName
                    val notePart = tx.note?.takeIf { it.isNotBlank() }?.let { " | note: $it" }.orEmpty()
                    val tagsPart = if (tx.tags.isNotEmpty()) " | tags: ${tx.tags.joinToString(",")}" else ""
                    val modePart = tx.paymentModeLabel?.takeIf { it.isNotBlank() }?.let { " | via: $it" }.orEmpty()
                    appendLine("- [$date] ${tx.type} ${formatMoney(tx.amount, currencySymbol)} | ${tx.category} | $accPart$modePart$notePart$tagsPart")
                }
            }
        }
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
    ): Result<String> {
        val sysInstruction = content {
            text(buildFinancialContext(accounts, transactions, profile, currencySymbol, emis, bills))
        }
        val normalizedHistory = mutableListOf<Content>()
        historyMessages
            .filter { !it.isError && it.text.isNotBlank() && !it.isStreaming }
            .takeLast(16)
            .forEach { msg ->
                val role = if (msg.isUser) "user" else "model"
                if (normalizedHistory.isEmpty() && role == "model") {
                    // Gemini requires chat history to start with a user turn
                    return@forEach
                }
                val last = normalizedHistory.lastOrNull()
                if (last != null && last.role == role) {
                    // Merge consecutive turns of the same role to preserve strict alternation
                    val prevText = last.parts
                        .filterIsInstance<com.google.firebase.ai.type.TextPart>()
                        .joinToString("\n") { it.text }
                    normalizedHistory[normalizedHistory.lastIndex] = content(role = role) {
                        text("$prevText\n${msg.text}")
                    }
                } else {
                    normalizedHistory.add(content(role = role) { text(msg.text) })
                }
            }
        // History must end with a model turn because sendMessageStream sends a user turn next
        if (normalizedHistory.lastOrNull()?.role == "user") {
            normalizedHistory.removeAt(normalizedHistory.lastIndex)
        }

        val primary = buildModel("gemini-4-hydrogen", ThinkingLevel.LOW, sysInstruction)
        val fallback = buildModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, sysInstruction)

        return try {
            val fullText = try {
                withTimeout(CHAT_PRIMARY_TIMEOUT_MS) {
                    val chat = primary.startChat(history = normalizedHistory)
                    val acc = StringBuilder()
                    chat.sendMessageStream(userMessage).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            acc.append(delta)
                            onChunk(acc.toString())
                        }
                    }
                    acc.toString()
                }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                Log.w(CHAT_TAG, "Primary chat model timed out; falling back", e)
                onChunk("")
                withTimeout(CHAT_FALLBACK_TIMEOUT_MS) {
                    val chat = fallback.startChat(history = normalizedHistory)
                    val acc = StringBuilder()
                    chat.sendMessageStream(userMessage).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            acc.append(delta)
                            onChunk(acc.toString())
                        }
                    }
                    acc.toString()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isTransient(e)) throw e
                Log.w(CHAT_TAG, "Primary chat model transient error; falling back", e)
                onChunk("")
                withTimeout(CHAT_FALLBACK_TIMEOUT_MS) {
                    val chat = fallback.startChat(history = normalizedHistory)
                    val acc = StringBuilder()
                    chat.sendMessageStream(userMessage).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            acc.append(delta)
                            onChunk(acc.toString())
                        }
                    }
                    acc.toString()
                }
            }
            if (fullText.isBlank()) {
                Result.failure(IllegalStateException("AI returned an empty response. Please try again."))
            } else {
                Result.success(fullText)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(CHAT_TAG, "Chat timed out after fallback", e)
            Result.failure(Exception("Response timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(CHAT_TAG, "AI chat failed", e)
            Result.failure(e)
        }
    }
}
