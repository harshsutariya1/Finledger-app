package com.example.data

import android.content.Context
import android.net.Uri
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

private const val PDF_TAG = "PaytmPdfParser"
private const val PDF_MAX_BYTES = 19 * 1024 * 1024 // Keep safely under 20MB inline limit
private const val PDF_PRIMARY_TIMEOUT_MS = 28_000L
private const val PDF_FALLBACK_TIMEOUT_MS = 32_000L

private val PDF_TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val PDF_NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val PDF_TRANSIENT_PHRASES = listOf(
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

data class SuggestedNewAccount(
    val id: String = UUID.randomUUID().toString(),
    val originalLabel: String,
    val name: String,
    val type: AccountType,
    val shouldCreate: Boolean = true,
    val transactionCount: Int = 0
)

data class PendingImportTransaction(
    val id: String = UUID.randomUUID().toString(),
    val type: TransactionType,
    val amount: Double,
    val category: String,
    val note: String,
    val detectedAccountLabel: String,
    val resolvedAccountId: String? = null,
    val resolvedAccountName: String,
    val detectedToAccountLabel: String? = null,
    val resolvedToAccountId: String? = null,
    val resolvedToAccountName: String? = null,
    val paymentMode: String? = null,
    val tags: List<String> = emptyList(),
    val timestampEpochMs: Long,
    val isDuplicate: Boolean = false,
    val selected: Boolean = true
)

data class PaytmImportPreview(
    val statementTitle: String,
    val suggestedAccounts: List<SuggestedNewAccount>,
    val transactions: List<PendingImportTransaction>
)

class PaytmPdfParser {

    private val statementSchema = Schema.obj(
        properties = mapOf(
            "statementTitle" to Schema.string(
                description = "Short label like 'Paytm Statement Nov 2026' or period found in the PDF."
            ),
            "detectedAccounts" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string(
                            description = "Clean short bank/wallet/card account name from the statement, e.g. 'HDFC Bank XX1234', 'SBI XX4321', 'Paytm Wallet', 'Axis Credit Card'."
                        ),
                        "type" to Schema.enumeration(
                            values = listOf("BANK_ACCOUNT", "WALLET", "CREDIT_CARD"),
                            description = "Account type inferred from the statement."
                        )
                    )
                ),
                description = "Unique list of all source/destination bank accounts, wallets, and credit cards appearing in the Paytm PDF."
            ),
            "transactions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "dateIso" to Schema.string(
                            description = "Transaction date in YYYY-MM-DD format."
                        ),
                        "time24" to Schema.string(
                            description = "Transaction time in HH:mm 24-hour format, or 12:00 if absent."
                        ),
                        "type" to Schema.enumeration(
                            values = listOf("EXPENSE", "INCOME", "TRANSFER"),
                            description = "EXPENSE for money paid/debited, INCOME for money received/refund/cashback/credited, TRANSFER for self-transfer between user's own accounts."
                        ),
                        "amount" to Schema.double(
                            description = "Strictly positive transaction amount."
                        ),
                        "category" to Schema.string(
                            description = "Best matching category from the provided list."
                        ),
                        "note" to Schema.string(
                            description = "Short clean description with merchant/recipient name (max 80 chars)."
                        ),
                        "accountName" to Schema.string(
                            description = "Exact matching account name from detectedAccounts representing which bank/wallet/card was used."
                        ),
                        "toAccountName" to Schema.string(
                            description = "Destination account name from detectedAccounts if type is TRANSFER, otherwise empty string.",
                            nullable = true
                        ),
                        "paymentMode" to Schema.string(
                            description = "Payment mode such as UPI, Wallet Transfer, Debit Card, Credit Card, Net Banking.",
                            nullable = true
                        ),
                        "tags" to Schema.array(
                            items = Schema.string(),
                            description = "Up to 2 short lowercase tags."
                        )
                    ),
                    optionalProperties = listOf("toAccountName", "paymentMode")
                ),
                description = "All individual transactions found across all pages and linked bank accounts in the Paytm PDF."
            )
        )
    )

    private val sysInstruction = content {
        text(
            "You are an expert Indian bank & Paytm passbook PDF parser. " +
                "Extract EVERY financial transaction from all pages and ALL linked bank accounts, UPI accounts, Paytm Wallet, Paytm Postpaid, and Credit Cards inside the Paytm PDF statement. " +
                "For each transaction, accurately identify whether money went out (EXPENSE), came in (INCOME), or moved between the user's own accounts (TRANSFER). " +
                "Ignore header rows, opening/closing balance summaries, page numbers, disclaimers, and failed/cancelled transactions. " +
                "Amounts must always be strictly positive numbers. Dates must be YYYY-MM-DD."
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = statementSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = sysInstruction
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = sysInstruction
        )
    }

    private fun isTransient(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || PDF_NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return PDF_TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                PDF_TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PDF_PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(PDF_TAG, "Primary PDF model timed out; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransient(e)) throw e
            Log.w(PDF_TAG, "Primary PDF model hit transient error; falling back", e)
        }
        return withTimeout(PDF_FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun parsePaytmPdf(
        context: Context,
        pdfUri: Uri,
        existingAccounts: List<Account>,
        existingTransactions: List<TransactionRecord>
    ): Result<PaytmImportPreview> {
        return try {
            val pdfBytes = withContext(Dispatchers.IO) {
                val input = context.contentResolver.openInputStream(pdfUri)
                    ?: throw IllegalArgumentException("Could not open the selected PDF file.")
                input.use { stream ->
                    val buffer = ByteArray(8192)
                    val out = ByteArrayOutputStream()
                    var total = 0
                    while (true) {
                        val read = stream.read(buffer)
                        if (read == -1) break
                        total += read
                        if (total > PDF_MAX_BYTES) {
                            throw IllegalArgumentException(
                                "PDF file is too large (max 19 MB). Try exporting a shorter date range from Paytm."
                            )
                        }
                        out.write(buffer, 0, read)
                    }
                    val bytes = out.toByteArray()
                    if (bytes.isEmpty()) throw IllegalArgumentException("The selected PDF file is empty.")
                    bytes
                }
            }

            val prompt = content {
                inlineData(pdfBytes, "application/pdf")
                text(
                    buildString {
                        appendLine("Parse this Paytm Passbook / Statement PDF completely and return JSON.")
                        appendLine("Existing user accounts in FinLedger: ${existingAccounts.joinToString(", ") { "${it.name} (${it.accountType.label})" }.ifBlank { "Cash" }}")
                        appendLine("If a statement bank/wallet clearly matches one of the existing accounts (same bank name and/or last 4 digits), reuse that exact existing account name.")
                        appendLine("Otherwise use a clean name including the bank and last 4 digits if visible (e.g. 'HDFC Bank XX1234', 'SBI XX5678', 'Paytm Wallet').")
                        appendLine("Expense categories: ${EXPENSE_CATEGORIES.joinToString(", ")}")
                        appendLine("Income categories: ${INCOME_CATEGORIES.joinToString(", ")}")
                    }
                )
            }

            val jsonString = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            if (jsonString.isBlank()) {
                return Result.failure(IllegalStateException("AI returned an empty response while reading the PDF."))
            }

            val root = JSONObject(extractJsonPayload(jsonString))
            val title = root.optString("statementTitle", "Paytm Statement").trim().ifBlank { "Paytm Statement" }.take(80)

            // Parse detected accounts keyed by normalized label to avoid case duplicates
            val detectedArr = root.optJSONArray("detectedAccounts")
            val detectedMap = linkedMapOf<String, Pair<String, AccountType>>()
            if (detectedArr != null) {
                for (i in 0 until detectedArr.length()) {
                    val obj = detectedArr.optJSONObject(i) ?: continue
                    val name = obj.optString("name", "").trim().take(50)
                    if (name.isEmpty()) continue
                    val key = normalize(name)
                    if (key.isEmpty()) continue
                    val type = when (obj.optString("type", "BANK_ACCOUNT").uppercase(Locale.ROOT)) {
                        "WALLET" -> AccountType.WALLET
                        "CREDIT_CARD" -> AccountType.CREDIT_CARD
                        else -> AccountType.BANK_ACCOUNT
                    }
                    if (key !in detectedMap) detectedMap[key] = name to type
                }
            }

            // Parse transactions
            val txArr = root.optJSONArray("transactions")
            val dateParsers = listOf(
                SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply { isLenient = false },
                SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply { isLenient = false },
                SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
            )
            val parsedTxs = mutableListOf<PendingImportTransaction>()

            if (txArr != null) {
                for (i in 0 until txArr.length()) {
                    val obj = txArr.optJSONObject(i) ?: continue
                    val amount = obj.optDouble("amount", 0.0)
                    if (!amount.isFinite() || amount <= 0.0 || amount > 100_000_000.0) continue

                    val dateIso = obj.optString("dateIso", "").trim()
                    val time24 = obj.optString("time24", "12:00").trim().ifBlank { "12:00" }
                    val epochMs = parseTimestamp(dateIso, time24, dateParsers)

                    val type = when (obj.optString("type", "EXPENSE").uppercase(Locale.ROOT)) {
                        "INCOME" -> TransactionType.INCOME
                        "TRANSFER" -> TransactionType.TRANSFER
                        else -> TransactionType.EXPENSE
                    }
                    val category = obj.optString("category", "").trim().ifBlank {
                        when (type) {
                            TransactionType.INCOME -> "Other Income"
                            TransactionType.TRANSFER -> "Transfer"
                            else -> "Other"
                        }
                    }.take(40)
                    val note = obj.optString("note", "").trim().ifBlank { category }.take(300)
                    val rawAccountName = obj.optString("accountName", "Paytm Wallet").trim().ifBlank { "Paytm Wallet" }.take(50)
                    val rawToAccountName = obj.optString("toAccountName", "").trim().takeIf { it.isNotEmpty() && it != "null" }?.take(50)
                    val paymentMode = obj.optString("paymentMode", "").trim().takeIf { it.isNotEmpty() && it != "null" }?.take(40)

                    val tagsArr = obj.optJSONArray("tags")
                    val tags = buildList {
                        if (tagsArr != null) {
                            for (j in 0 until tagsArr.length()) {
                                val t = tagsArr.optString(j).trim().take(24)
                                if (t.isNotEmpty() && t != "null") add(t)
                            }
                        }
                    }.distinct().take(2)

                    val srcKey = normalize(rawAccountName)
                    val canonicalSrcName = detectedMap[srcKey]?.first ?: rawAccountName
                    if (srcKey.isNotEmpty() && srcKey !in detectedMap) {
                        val inferred = when {
                            rawAccountName.contains("wallet", ignoreCase = true) -> AccountType.WALLET
                            rawAccountName.contains("credit", ignoreCase = true) || rawAccountName.contains("card", ignoreCase = true) -> AccountType.CREDIT_CARD
                            else -> AccountType.BANK_ACCOUNT
                        }
                        detectedMap[srcKey] = rawAccountName to inferred
                    }
                    val canonicalDstName = rawToAccountName?.let { dst ->
                        val dstKey = normalize(dst)
                        val existingLabel = detectedMap[dstKey]?.first
                        if (dstKey.isNotEmpty() && dstKey !in detectedMap) {
                            val inferred = when {
                                dst.contains("wallet", ignoreCase = true) -> AccountType.WALLET
                                dst.contains("credit", ignoreCase = true) || dst.contains("card", ignoreCase = true) -> AccountType.CREDIT_CARD
                                else -> AccountType.BANK_ACCOUNT
                            }
                            detectedMap[dstKey] = dst to inferred
                        }
                        existingLabel ?: dst
                    }

                    val matchedSrc = matchExistingAccount(canonicalSrcName, existingAccounts)
                    val matchedDst = canonicalDstName?.let { matchExistingAccount(it, existingAccounts) }

                    // Detect likely duplicates (same amount within 24h and similar type)
                    val isDup = existingTransactions.any { ex ->
                        abs(ex.amount - amount) < 0.01 &&
                            ex.transactionType == type &&
                            abs(ex.timestampEpochMs - epochMs) < 86_400_000L
                    }

                    parsedTxs.add(
                        PendingImportTransaction(
                            type = type,
                            amount = amount,
                            category = category,
                            note = note,
                            detectedAccountLabel = canonicalSrcName,
                            resolvedAccountId = matchedSrc?.id,
                            resolvedAccountName = matchedSrc?.name ?: canonicalSrcName,
                            detectedToAccountLabel = canonicalDstName,
                            resolvedToAccountId = matchedDst?.id,
                            resolvedToAccountName = matchedDst?.name ?: canonicalDstName,
                            paymentMode = paymentMode,
                            tags = tags,
                            timestampEpochMs = epochMs,
                            isDuplicate = isDup,
                            selected = !isDup
                        )
                    )
                }
            }

            if (parsedTxs.isEmpty()) {
                return Result.failure(
                    IllegalStateException("No transactions could be found in this PDF. Please verify it is a readable Paytm statement PDF.")
                )
            }

            // Build suggested accounts that don't exist yet in FinLedger
            val txCountByLabel = mutableMapOf<String, Int>()
            parsedTxs.forEach { tx ->
                txCountByLabel[tx.detectedAccountLabel] = (txCountByLabel[tx.detectedAccountLabel] ?: 0) + 1
                tx.detectedToAccountLabel?.let { toLabel ->
                    txCountByLabel[toLabel] = (txCountByLabel[toLabel] ?: 0) + 1
                }
            }

            val suggested = detectedMap.values
                .filter { (label, _) -> matchExistingAccount(label, existingAccounts) == null }
                .filter { (label, _) -> (txCountByLabel[label] ?: 0) > 0 }
                .map { (label, accType) ->
                    SuggestedNewAccount(
                        originalLabel = label,
                        name = label,
                        type = accType,
                        shouldCreate = true,
                        transactionCount = txCountByLabel[label] ?: 0
                    )
                }

            Result.success(
                PaytmImportPreview(
                    statementTitle = title,
                    suggestedAccounts = suggested,
                    transactions = parsedTxs.sortedByDescending { it.timestampEpochMs }
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(PDF_TAG, "Paytm PDF parse timed out", e)
            Result.failure(Exception("PDF analysis timed out. Try a smaller date range from Paytm."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(PDF_TAG, "Paytm PDF parsing failed", e)
            Result.failure(e)
        }
    }

    private fun extractJsonPayload(raw: String): String {
        val trimmed = raw.trim()
        val unfenced = trimmed
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = unfenced.indexOf('{')
        val end = unfenced.lastIndexOf('}')
        return if (start >= 0 && end > start) unfenced.substring(start, end + 1) else unfenced
    }

    private fun parseTimestamp(dateIso: String, time24: String, parsers: List<SimpleDateFormat>): Long {
        if (dateIso.isBlank()) return System.currentTimeMillis()
        val candidates = listOf("$dateIso $time24", dateIso)
        for (candidate in candidates) {
            for (parser in parsers) {
                val parsed = runCatching { parser.parse(candidate)?.time }.getOrNull()
                if (parsed != null && parsed > 0L) return parsed
            }
        }
        return System.currentTimeMillis()
    }

    private fun matchExistingAccount(label: String, accounts: List<Account>): Account? {
        val norm = normalize(label)
        if (norm.isEmpty()) return null

        // 1. Exact case-insensitive match
        accounts.firstOrNull { normalize(it.name) == norm }?.let { return it }

        // 2. Match last 4 digits if present in both
        val digits = Regex("\\d{4}").find(label)?.value
        if (digits != null) {
            accounts.firstOrNull { acc ->
                acc.name.contains(digits) && sharesKeyToken(label, acc.name)
            }?.let { return it }
        }

        // 3. Direct substring match
        accounts.firstOrNull { acc ->
            val an = normalize(acc.name)
            an.length >= 3 && (norm.contains(an) || an.contains(norm))
        }?.let { return it }

        return null
    }

    private fun normalize(s: String): String =
        s.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")

    private fun sharesKeyToken(a: String, b: String): Boolean {
        val stop = setOf("bank", "account", "card", "credit", "debit", "saving", "savings", "pay", "ltd", "the")
        val tokensA = a.lowercase(Locale.ROOT).split(Regex("[^a-z]+")).filter { it.length >= 3 && it !in stop }.toSet()
        val tokensB = b.lowercase(Locale.ROOT).split(Regex("[^a-z]+")).filter { it.length >= 3 && it !in stop }.toSet()
        return tokensA.intersect(tokensB).isNotEmpty()
    }
}
