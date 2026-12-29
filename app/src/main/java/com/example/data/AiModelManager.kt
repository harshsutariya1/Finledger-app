package com.example.data

import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AiModelOption(
    val id: String,
    val displayName: String,
    val badge: String,
    val description: String,
    val speedLabel: String,
    val accuracyLabel: String,
    val estRpm: Int,
    val estRpd: Int,
    val defaultTimeoutMs: Long,
    val importTimeoutMs: Long
)

val FREE_GEMINI_MODELS = listOf(
    AiModelOption(
        id = "gemini-4-hydrogen",
        displayName = "Gemini 4 Hydrogen",
        badge = "BEST",
        description = "Highest intelligence for complex voice notes, multi-page PDF statements, and smart edits.",
        speedLabel = "Balanced",
        accuracyLabel = "Highest",
        estRpm = 15,
        estRpd = 250,
        defaultTimeoutMs = 38_000L,
        importTimeoutMs = 45_000L
    ),
    AiModelOption(
        id = "gemini-helium",
        displayName = "Gemini Helium",
        badge = "NEW",
        description = "Latest Hydrogen refresh with crisp reasoning, strong math & tool accuracy, and snappier latency.",
        speedLabel = "Fast",
        accuracyLabel = "Highest",
        estRpm = 15,
        estRpd = 250,
        defaultTimeoutMs = 36_000L,
        importTimeoutMs = 44_000L
    ),
    AiModelOption(
        id = "gemini-3.8-flash",
        displayName = "Gemini 3.8 Flash",
        badge = "BALANCED",
        description = "Strong general reasoning and multimodal accuracy with generous free-tier headroom.",
        speedLabel = "Fast",
        accuracyLabel = "High",
        estRpm = 15,
        estRpd = 500,
        defaultTimeoutMs = 35_000L,
        importTimeoutMs = 40_000L
    ),
    AiModelOption(
        id = "gemini-3.6-flash",
        displayName = "Gemini 3.6 Flash",
        badge = "RELIABLE",
        description = "Proven Flash model on the Gemini Developer API — gives an extra free-tier quota bucket for backup.",
        speedLabel = "Fast",
        accuracyLabel = "High",
        estRpm = 15,
        estRpd = 500,
        defaultTimeoutMs = 35_000L,
        importTimeoutMs = 40_000L
    ),
    AiModelOption(
        id = "gemini-3.5-flash-lite",
        displayName = "Gemini 3.5 Flash-Lite",
        badge = "FASTEST",
        description = "Ultra-fast responses with the largest free-tier allowance. Ideal backup when others hit limits.",
        speedLabel = "Ultra-fast",
        accuracyLabel = "Good",
        estRpm = 30,
        estRpd = 1_000,
        defaultTimeoutMs = 30_000L,
        importTimeoutMs = 35_000L
    )
)

const val DEFAULT_AI_MODEL_ID = "gemini-4-hydrogen"

fun findAiModelOption(modelId: String): AiModelOption =
    FREE_GEMINI_MODELS.firstOrNull { it.id == modelId } ?: FREE_GEMINI_MODELS.first()

enum class AiThinkingPreset(val level: ThinkingLevel, val label: String, val hint: String) {
    LOW(ThinkingLevel.LOW, "Fast", "Lower latency & fewer thought tokens"),
    MEDIUM(ThinkingLevel.MEDIUM, "Balanced", "Best mix of speed and accuracy"),
    HIGH(ThinkingLevel.HIGH, "Deep", "More reasoning for tricky requests");

    companion object {
        fun fromRaw(raw: String?): AiThinkingPreset =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MEDIUM
    }
}

data class AiModelPreferences(
    val selectedModelId: String = DEFAULT_AI_MODEL_ID,
    val thinkingPreset: AiThinkingPreset = AiThinkingPreset.MEDIUM,
    val autoFallbackEnabled: Boolean = true
)

data class AiModelUsage(
    val modelId: String,
    val dateKey: String = todayDateKey(),
    val requestsToday: Int = 0,
    val tokensToday: Long = 0L,
    val rateLimitHitsToday: Int = 0,
    val lastRateLimitedAtMs: Long = 0L,
    val cooldownUntilMs: Long = 0L,
    val recentRequestTimestamps: List<Long> = emptyList(),
    val lastUsedAtMs: Long = 0L
) {
    fun requestsInLastMinute(nowMs: Long = System.currentTimeMillis()): Int {
        val cutoff = nowMs - 60_000L
        return recentRequestTimestamps.count { it >= cutoff }
    }

    fun isCoolingDown(nowMs: Long = System.currentTimeMillis()): Boolean =
        cooldownUntilMs > nowMs

    fun remainingCooldownSec(nowMs: Long = System.currentTimeMillis()): Int =
        if (cooldownUntilMs > nowMs) ((cooldownUntilMs - nowMs + 999L) / 1000L).toInt() else 0

    fun normalizedForToday(today: String = todayDateKey()): AiModelUsage =
        if (dateKey == today) this else AiModelUsage(modelId = modelId, dateKey = today)
}

fun todayDateKey(nowMs: Long = System.currentTimeMillis()): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMs))

fun isRateLimitOrQuotaError(e: Exception): Boolean {
    if (e is QuotaExceededException) return true
    if (e is ServerException) {
        val msg = e.message.orEmpty().lowercase()
        return Regex("\\b429\\b").containsMatchIn(msg) ||
            "quota" in msg ||
            "rate limit" in msg ||
            "resource exhausted" in msg ||
            "resource_exhausted" in msg ||
            "too many requests" in msg
    }
    val msg = e.message.orEmpty().lowercase()
    return Regex("\\b429\\b").containsMatchIn(msg) ||
        "quota" in msg ||
        "rate limit" in msg ||
        "resource_exhausted" in msg
}

/**
 * Coordinates the user's preferred Gemini model, thinking preset, auto-fallback ordering,
 * and on-device estimated usage/rate-limit tracking across every AI entry point.
 */
object AiModelRuntime {
    private const val RATE_LIMIT_COOLDOWN_MS = 60_000L
    private const val MAX_RECENT_TIMESTAMPS = 80

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var backingStore: LocalStore? = null

    private val _preferences = MutableStateFlow(AiModelPreferences())
    val preferences: StateFlow<AiModelPreferences> = _preferences.asStateFlow()

    private val _usageMap = MutableStateFlow<Map<String, AiModelUsage>>(emptyMap())
    val usageMap: StateFlow<Map<String, AiModelUsage>> = _usageMap.asStateFlow()

    private val _lastFallbackMessage = MutableStateFlow<String?>(null)
    val lastFallbackMessage: StateFlow<String?> = _lastFallbackMessage.asStateFlow()

    @Volatile
    private var initialized = false

    fun attachStore(store: LocalStore) {
        backingStore = store
        if (initialized) return
        initialized = true
        scope.launch {
            launch {
                store.aiModelPreferencesFlow.collect { prefs ->
                    _preferences.value = prefs
                }
            }
            launch {
                store.aiModelUsageFlow.collect { usage ->
                    _usageMap.value = normalizeAllForToday(usage)
                }
            }
        }
    }

    private fun normalizeAllForToday(map: Map<String, AiModelUsage>): Map<String, AiModelUsage> {
        val today = todayDateKey()
        return FREE_GEMINI_MODELS.associate { opt ->
            opt.id to (map[opt.id]?.normalizedForToday(today) ?: AiModelUsage(modelId = opt.id, dateKey = today))
        }
    }

    /**
     * Returns the ordered chain of [AiModelSpec] to attempt for an AI request.
     * The user's selected model is always prioritized first; if it is currently cooling down
     * from a real 429/quota hit and auto-fallback is enabled, healthy backups are tried ahead
     * of it and it stays as a last-resort fallback.
     */
    fun resolveChain(isImport: Boolean): List<AiModelSpec> {
        val prefs = _preferences.value
        val nowMs = System.currentTimeMillis()
        val usage = _usageMap.value
        val selected = findAiModelOption(prefs.selectedModelId)

        val candidates = if (prefs.autoFallbackEnabled) {
            buildList {
                add(selected)
                FREE_GEMINI_MODELS.forEach { if (it.id != selected.id) add(it) }
            }
        } else {
            listOf(selected)
        }

        val ordered = if (prefs.autoFallbackEnabled && candidates.size > 1) {
            val healthy = candidates.filterNot { (usage[it.id]?.isCoolingDown(nowMs) == true) }
            val cooling = candidates.filter { (usage[it.id]?.isCoolingDown(nowMs) == true) }
            (healthy + cooling).ifEmpty { candidates }
        } else {
            candidates
        }

        return ordered.map { opt ->
            AiModelSpec(
                modelName = opt.id,
                thinkingLevel = prefs.thinkingPreset.level,
                displayName = opt.displayName,
                timeoutMs = if (isImport) opt.importTimeoutMs else opt.defaultTimeoutMs
            )
        }
    }

    fun recordSuccess(modelId: String, tokensUsed: Long = 0L) {
        val nowMs = System.currentTimeMillis()
        val today = todayDateKey(nowMs)
        val currentMap = normalizeAllForToday(_usageMap.value).toMutableMap()
        val current = currentMap[modelId]?.normalizedForToday(today) ?: AiModelUsage(modelId = modelId, dateKey = today)
        val recent = (current.recentRequestTimestamps.filter { it >= nowMs - 60_000L } + nowMs)
            .takeLast(MAX_RECENT_TIMESTAMPS)
        val updated = current.copy(
            dateKey = today,
            requestsToday = current.requestsToday + 1,
            tokensToday = current.tokensToday + tokensUsed.coerceAtLeast(0L),
            recentRequestTimestamps = recent,
            lastUsedAtMs = nowMs
        )
        currentMap[modelId] = updated
        _usageMap.value = currentMap
        persistUsage(currentMap)
    }

    fun recordRateLimitHit(modelId: String) {
        val nowMs = System.currentTimeMillis()
        val today = todayDateKey(nowMs)
        val currentMap = normalizeAllForToday(_usageMap.value).toMutableMap()
        val current = currentMap[modelId]?.normalizedForToday(today) ?: AiModelUsage(modelId = modelId, dateKey = today)
        val recent = (current.recentRequestTimestamps.filter { it >= nowMs - 60_000L } + nowMs)
            .takeLast(MAX_RECENT_TIMESTAMPS)
        val updated = current.copy(
            dateKey = today,
            requestsToday = current.requestsToday + 1,
            rateLimitHitsToday = current.rateLimitHitsToday + 1,
            lastRateLimitedAtMs = nowMs,
            cooldownUntilMs = nowMs + RATE_LIMIT_COOLDOWN_MS,
            recentRequestTimestamps = recent,
            lastUsedAtMs = nowMs
        )
        currentMap[modelId] = updated
        _usageMap.value = currentMap
        persistUsage(currentMap)
    }

    fun recordFallbackSwitch(fromModelName: String, toModelName: String, reason: String) {
        val fromLabel = findAiModelOption(fromModelName).displayName
        val toLabel = findAiModelOption(toModelName).displayName
        _lastFallbackMessage.value = "$fromLabel hit $reason — switched to $toLabel"
    }

    fun clearFallbackNotice() {
        _lastFallbackMessage.value = null
    }

    fun updatePreferences(
        selectedModelId: String? = null,
        thinkingPreset: AiThinkingPreset? = null,
        autoFallbackEnabled: Boolean? = null
    ) {
        val current = _preferences.value
        val next = current.copy(
            selectedModelId = selectedModelId?.let { findAiModelOption(it).id } ?: current.selectedModelId,
            thinkingPreset = thinkingPreset ?: current.thinkingPreset,
            autoFallbackEnabled = autoFallbackEnabled ?: current.autoFallbackEnabled
        )
        _preferences.value = next
        backingStore?.let { store ->
            scope.launch {
                store.saveAiModelPreferences(next)
            }
        }
    }

    fun resetAllUsageCounters() {
        val today = todayDateKey()
        val fresh = FREE_GEMINI_MODELS.associate { it.id to AiModelUsage(modelId = it.id, dateKey = today) }
        _usageMap.value = fresh
        _lastFallbackMessage.value = null
        persistUsage(fresh)
    }

    private fun persistUsage(map: Map<String, AiModelUsage>) {
        backingStore?.let { store ->
            scope.launch {
                store.saveAiModelUsage(map)
            }
        }
    }

    internal fun encodeUsageMap(map: Map<String, AiModelUsage>): String {
        val arr = JSONArray()
        map.values.forEach { u ->
            arr.put(JSONObject().apply {
                put("modelId", u.modelId)
                put("dateKey", u.dateKey)
                put("requestsToday", u.requestsToday)
                put("tokensToday", u.tokensToday)
                put("rateLimitHitsToday", u.rateLimitHitsToday)
                put("lastRateLimitedAtMs", u.lastRateLimitedAtMs)
                put("cooldownUntilMs", u.cooldownUntilMs)
                put("lastUsedAtMs", u.lastUsedAtMs)
                val tsArr = JSONArray()
                u.recentRequestTimestamps.takeLast(MAX_RECENT_TIMESTAMPS).forEach { tsArr.put(it) }
                put("recentRequestTimestamps", tsArr)
            })
        }
        return arr.toString()
    }

    internal fun decodeUsageMap(raw: String?): Map<String, AiModelUsage> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val arr = JSONArray(raw)
            val result = mutableMapOf<String, AiModelUsage>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("modelId", "")
                if (id.isBlank()) continue
                val tsList = buildList {
                    val tsArr = obj.optJSONArray("recentRequestTimestamps")
                    if (tsArr != null) {
                        for (j in 0 until tsArr.length()) {
                            val ts = tsArr.optLong(j, 0L)
                            if (ts > 0L) add(ts)
                        }
                    }
                }
                result[id] = AiModelUsage(
                    modelId = id,
                    dateKey = obj.optString("dateKey", todayDateKey()),
                    requestsToday = obj.optInt("requestsToday", 0).coerceAtLeast(0),
                    tokensToday = obj.optLong("tokensToday", 0L).coerceAtLeast(0L),
                    rateLimitHitsToday = obj.optInt("rateLimitHitsToday", 0).coerceAtLeast(0),
                    lastRateLimitedAtMs = obj.optLong("lastRateLimitedAtMs", 0L).coerceAtLeast(0L),
                    cooldownUntilMs = obj.optLong("cooldownUntilMs", 0L).coerceAtLeast(0L),
                    recentRequestTimestamps = tsList,
                    lastUsedAtMs = obj.optLong("lastUsedAtMs", 0L).coerceAtLeast(0L)
                )
            }
            result
        }.getOrDefault(emptyMap())
    }
}
