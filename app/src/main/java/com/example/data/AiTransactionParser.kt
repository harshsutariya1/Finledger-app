package com.example.data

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
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiTransactionParser"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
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

data class ParsedTransactionDraft(
    val type: TransactionType,
    val amount: Double,
    val category: String,
    val accountNameHint: String?,
    val toAccountNameHint: String?,
    val note: String,
    val tags: List<String>
)

class AiTransactionParser {

    private val transactionSchema = Schema.obj(
        properties = mapOf(
            "type" to Schema.enumeration(
                values = listOf("EXPENSE", "INCOME", "TRANSFER"),
                description = "Transaction type inferred from user sentence."
            ),
            "amount" to Schema.double(
                description = "Positive numeric amount extracted from the sentence."
            ),
            "category" to Schema.string(
                description = "Best matching category from the provided list."
            ),
            "accountName" to Schema.string(
                description = "Best matching source account name from the provided list, or empty string if unspecified.",
                nullable = true
            ),
            "toAccountName" to Schema.string(
                description = "Destination account name for TRANSFER, or empty string otherwise.",
                nullable = true
            ),
            "note" to Schema.string(
                description = "Short clean title/note summarizing what the transaction was for (e.g., Milk, Dinner, Salary)."
            ),
            "tags" to Schema.array(
                items = Schema.string(),
                description = "Up to 3 short lowercase tags such as groceries, vacation, amazon, business."
            )
        ),
        optionalProperties = listOf("accountName", "toAccountName")
    )

    private val sysInstruction = content {
        text(
            "You are a fast, accurate personal finance parser. Convert a single casual sentence into a structured JSON transaction. " +
                "Pick the closest category and account name from the lists provided by the user. " +
                "Amounts must always be strictly positive numbers."
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = transactionSchema
        maxOutputTokens = 4096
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

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun parseSentence(
        sentence: String,
        availableAccounts: List<String>,
        currencySymbol: String
    ): Result<ParsedTransactionDraft> {
        val cleaned = sentence.trim()
        if (cleaned.isEmpty()) {
            return Result.failure(IllegalArgumentException("Please type or say a transaction first."))
        }
        val prompt = buildString {
            appendLine("User sentence: \"$cleaned\"")
            appendLine("Currency: $currencySymbol")
            appendLine("Available accounts: ${availableAccounts.joinToString(", ").ifBlank { "Cash" }}")
            appendLine("Expense categories: ${EXPENSE_CATEGORIES.joinToString(", ")}")
            appendLine("Income categories: ${INCOME_CATEGORIES.joinToString(", ")}")
            appendLine("Suggested tags: ${PRESET_TAGS.joinToString(", ")}")
        }
        return try {
            val jsonString = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            if (jsonString.isBlank()) {
                return Result.failure(IllegalStateException("AI returned an empty response. Please try again."))
            }
            val cleanJson = extractJsonPayload(jsonString)
            val json = JSONObject(cleanJson)
            val typeRaw = json.optString("type", "EXPENSE")
            val parsedType = when (typeRaw.uppercase()) {
                "INCOME" -> TransactionType.INCOME
                "TRANSFER" -> TransactionType.TRANSFER
                else -> TransactionType.EXPENSE
            }
            val amount = json.optDouble("amount", 0.0)
            if (!amount.isFinite() || amount <= 0.0 || amount > 100_000_000.0) {
                return Result.failure(IllegalArgumentException("Could not find a valid positive amount in that sentence."))
            }
            val category = json.optString("category", "").trim().ifBlank {
                if (parsedType == TransactionType.INCOME) "Salary" else "Shopping"
            }.take(40)
            val accName = json.optString("accountName", "").trim().takeIf { it.isNotBlank() && it != "null" }?.take(50)
            val toAccName = json.optString("toAccountName", "").trim().takeIf { it.isNotBlank() && it != "null" }?.take(50)
            val note = json.optString("note", "").trim().ifBlank { cleaned.take(60) }.take(300)
            val tagsArr = json.optJSONArray("tags")
            val tags = buildList {
                if (tagsArr != null) {
                    for (i in 0 until tagsArr.length()) {
                        val t = tagsArr.optString(i).trim().take(24)
                        if (t.isNotEmpty() && t != "null") add(t)
                    }
                }
            }.distinct().take(3)

            Result.success(
                ParsedTransactionDraft(
                    type = parsedType,
                    amount = amount,
                    category = category,
                    accountNameHint = accName,
                    toAccountNameHint = toAccName,
                    note = note,
                    tags = tags
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI parsing timed out after fallback attempt", e)
            Result.failure(Exception("AI parsing timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse transaction sentence with Firebase AI Logic", e)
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
}
