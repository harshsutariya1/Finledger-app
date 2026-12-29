package com.example.data

import android.util.Log
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

private const val AI_ROUTER_TAG = "AiModelRouter"

data class AiModelSpec(
    val modelName: String,
    val thinkingLevel: ThinkingLevel,
    val displayName: String,
    val timeoutMs: Long
)

/**
 * Multi-model medium-thinking chain ordered by capability, with automatic failover
 * across distinct supported Gemini models on transient errors or timeouts.
 */
val DEFAULT_MEDIUM_THINKING_CHAIN = listOf(
    AiModelSpec(
        modelName = "gemini-4-hydrogen",
        thinkingLevel = ThinkingLevel.MEDIUM,
        displayName = "Gemini 4 Hydrogen",
        timeoutMs = 38_000L
    ),
    AiModelSpec(
        modelName = "gemini-helium",
        thinkingLevel = ThinkingLevel.MEDIUM,
        displayName = "Gemini Helium",
        timeoutMs = 36_000L
    ),
    AiModelSpec(
        modelName = "gemini-3.8-flash",
        thinkingLevel = ThinkingLevel.MEDIUM,
        displayName = "Gemini 3.8 Flash",
        timeoutMs = 35_000L
    ),
    AiModelSpec(
        modelName = "gemini-3.6-flash",
        thinkingLevel = ThinkingLevel.MEDIUM,
        displayName = "Gemini 3.6 Flash",
        timeoutMs = 35_000L
    ),
    AiModelSpec(
        modelName = "gemini-3.5-flash-lite",
        thinkingLevel = ThinkingLevel.MEDIUM,
        displayName = "Gemini 3.5 Flash-Lite",
        timeoutMs = 30_000L
    )
)

/**
 * Longer timeout budget for multi-page PDF / multi-image multimodal parsing under medium thinking.
 */
val IMPORT_MEDIUM_THINKING_CHAIN = listOf(
    AiModelSpec(
        modelName = "gemini-4-hydrogen",
        thinkingLevel = ThinkingLevel.MEDIUM,
        displayName = "Gemini 4 Hydrogen",
        timeoutMs = 45_000L
    ),
    AiModelSpec(
        modelName = "gemini-helium",
        thinkingLevel = ThinkingLevel.MEDIUM,
        displayName = "Gemini Helium",
        timeoutMs = 44_000L
    ),
    AiModelSpec(
        modelName = "gemini-3.8-flash",
        thinkingLevel = ThinkingLevel.MEDIUM,
        displayName = "Gemini 3.8 Flash",
        timeoutMs = 40_000L
    ),
    AiModelSpec(
        modelName = "gemini-3.6-flash",
        thinkingLevel = ThinkingLevel.MEDIUM,
        displayName = "Gemini 3.6 Flash",
        timeoutMs = 40_000L
    ),
    AiModelSpec(
        modelName = "gemini-3.5-flash-lite",
        thinkingLevel = ThinkingLevel.MEDIUM,
        displayName = "Gemini 3.5 Flash-Lite",
        timeoutMs = 35_000L
    )
)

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

/**
 * Determines whether a Firebase AI failure is transient and eligible for automatic model failover.
 * Never retries invalid requests (400), auth/App Check errors (401/403), or cancellations.
 */
fun isTransientAiFailure(e: Exception): Boolean {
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
    return e is SocketTimeoutException
}

/**
 * Executes [block] sequentially across [specs], falling back only on transient errors or timeouts.
 * Preserves cooperative cancellation and never swallows non-transient errors (e.g., HTTP 400/403).
 */
suspend fun <T> runAcrossModels(
    specs: List<AiModelSpec> = DEFAULT_MEDIUM_THINKING_CHAIN,
    onSwitchingModel: (AiModelSpec) -> Unit = {},
    block: suspend (AiModelSpec) -> T
): T {
    require(specs.isNotEmpty()) { "At least one AI model spec is required." }
    var lastError: Exception? = null
    for (index in specs.indices) {
        val spec = specs[index]
        val hasNext = index < specs.lastIndex
        if (index > 0) {
            onSwitchingModel(spec)
        }
        try {
            return withTimeout(spec.timeoutMs) {
                block(spec)
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            lastError = e
            if (!hasNext) throw e
            val next = specs[index + 1]
            AiModelRuntime.recordFallbackSwitch(spec.modelName, next.modelName, "timeout")
            Log.w(AI_ROUTER_TAG, "${spec.modelName} (${spec.thinkingLevel}) timed out after ${spec.timeoutMs}ms; trying fallback ${next.modelName}", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val isRateLimited = isRateLimitOrQuotaError(e)
            if (isRateLimited) {
                AiModelRuntime.recordRateLimitHit(spec.modelName)
            }
            if (!hasNext || !isTransientAiFailure(e)) {
                throw e
            }
            lastError = e
            val next = specs[index + 1]
            val reason = if (isRateLimited) "rate limit" else "temporary overload"
            AiModelRuntime.recordFallbackSwitch(spec.modelName, next.modelName, reason)
            Log.w(AI_ROUTER_TAG, "${spec.modelName} (${spec.thinkingLevel}) hit $reason; trying fallback ${next.modelName}", e)
        }
    }
    throw lastError ?: IllegalStateException("All AI models failed.")
}

/**
 * Converts low-level network, timeout, quota, and AI exceptions into clear, actionable messages.
 */
fun friendlyAiErrorMessage(error: Throwable, isPdf: Boolean = false): String {
    val chain = generateSequence(error) { it.cause }.toList()
    val rawMsg = error.message.orEmpty().lowercase()

    return when {
        chain.any { it is UnknownHostException || it is ConnectException } ||
            "unable to resolve host" in rawMsg ||
            "network is unreachable" in rawMsg -> {
            "No internet connection. Please check your Wi-Fi or mobile data and try again."
        }
        chain.any { it is TimeoutCancellationException || it is RequestTimeoutException || it is SocketTimeoutException } ||
            "timed out" in rawMsg || "deadline exceeded" in rawMsg -> {
            if (isPdf) {
                "Reading the statement took too long. Try selecting fewer pages or images at a time."
            } else {
                "The assistant took too long to respond. Please try again."
            }
        }
        chain.any { it is ResponseStoppedException } -> {
            if (isPdf) {
                "The statement was too large to read in one go. Try uploading fewer pages or images at a time."
            } else {
                "The response was cut short. Please try asking a more specific question."
            }
        }
        "app check" in rawMsg || Regex("\\b403\\b").containsMatchIn(rawMsg) -> {
            "Security verification failed (App Check). Please reopen the app and try again, or contact support if using a custom build."
        }
        chain.any { it is QuotaExceededException } ||
            Regex("\\b429\\b").containsMatchIn(rawMsg) ||
            "quota" in rawMsg || "rate limit" in rawMsg || "resource_exhausted" in rawMsg -> {
            "AI is temporarily busy due to high demand. Please wait a few seconds and try again."
        }
        Regex("\\b(?:503|504)\\b").containsMatchIn(rawMsg) || "overloaded" in rawMsg || "unavailable" in rawMsg -> {
            "The AI service is temporarily unavailable. Please try again shortly."
        }
        chain.any { it is JSONException } -> {
            if (isPdf) {
                "Could not cleanly read the statement format. Please ensure it is a clear, readable PDF or image (not password-locked)."
            } else {
                "Received an unreadable AI response. Please try again."
            }
        }
        chain.any { it is IOException } && isPdf -> {
            "Could not read the selected file(s). Please pick the PDF or image again from your device storage."
        }
        !error.localizedMessage.isNullOrBlank() -> error.localizedMessage!!
        else -> if (isPdf) "Could not import the statement PDF or image. Please try again."
        else "Something went wrong. Please try again."
    }
}
