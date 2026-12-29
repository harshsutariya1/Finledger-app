package com.example.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.min

const val MAX_AUTO_POST_CATCHUP_PER_RULE = 12

data class RecurringTemplate(
    val title: String,
    val type: TransactionType,
    val category: String,
    val frequency: RecurringFrequency,
    val suggestedAmount: Double? = null
)

val RECURRING_TEMPLATES: List<RecurringTemplate> = listOf(
    RecurringTemplate("Salary", TransactionType.INCOME, "Salary", RecurringFrequency.MONTHLY),
    RecurringTemplate("Rent", TransactionType.EXPENSE, "Rent", RecurringFrequency.MONTHLY),
    RecurringTemplate("Electricity Bill", TransactionType.EXPENSE, "Bills & Utilities", RecurringFrequency.MONTHLY),
    RecurringTemplate("Wi-Fi / Broadband", TransactionType.EXPENSE, "Bills & Utilities", RecurringFrequency.MONTHLY),
    RecurringTemplate("Mobile Recharge", TransactionType.EXPENSE, "Recharge", RecurringFrequency.MONTHLY),
    RecurringTemplate("Netflix", TransactionType.EXPENSE, "Subscriptions", RecurringFrequency.MONTHLY),
    RecurringTemplate("Spotify", TransactionType.EXPENSE, "Subscriptions", RecurringFrequency.MONTHLY),
    RecurringTemplate("Gym", TransactionType.EXPENSE, "Fitness & Gym", RecurringFrequency.MONTHLY),
    RecurringTemplate("SIP Investment", TransactionType.EXPENSE, "Investments & SIP", RecurringFrequency.MONTHLY),
    RecurringTemplate("Insurance", TransactionType.EXPENSE, "Insurance", RecurringFrequency.YEARLY)
)

/**
 * Normalizes a picked timestamp to a predictable local posting time (09:00 AM)
 * so daily/monthly checks behave cleanly across time zones and days.
 */
fun normalizeRecurringDateMs(epochMs: Long, hourOfDay: Int = 9, minute: Int = 0): Long {
    val cal = Calendar.getInstance().apply {
        timeInMillis = epochMs
        set(Calendar.HOUR_OF_DAY, hourOfDay)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return cal.timeInMillis
}

fun extractDayOfMonth(epochMs: Long): Int =
    Calendar.getInstance().apply { timeInMillis = epochMs }.get(Calendar.DAY_OF_MONTH).coerceIn(1, 31)

fun startOfTodayMs(nowMs: Long = System.currentTimeMillis()): Long {
    return Calendar.getInstance().apply {
        timeInMillis = nowMs
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

fun endOfTodayMs(nowMs: Long = System.currentTimeMillis()): Long {
    return Calendar.getInstance().apply {
        timeInMillis = nowMs
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }.timeInMillis
}

fun isRecurringDue(rule: RecurringTransaction, nowMs: Long = System.currentTimeMillis()): Boolean {
    return rule.active && rule.nextDueTimestampMs > 0L && rule.nextDueTimestampMs <= endOfTodayMs(nowMs)
}

/**
 * Advances a recurring due timestamp by one cycle, clamping to the end of shorter months
 * while remembering [anchorDayOfMonth] (e.g., Jan 31 -> Feb 28 -> Mar 31).
 */
fun advanceDueTimestampMs(
    currentDueMs: Long,
    frequency: RecurringFrequency,
    anchorDayOfMonth: Int? = null
): Long {
    val cal = Calendar.getInstance().apply { timeInMillis = currentDueMs }
    val targetDay = (anchorDayOfMonth ?: cal.get(Calendar.DAY_OF_MONTH)).coerceIn(1, 31)
    val hour = cal.get(Calendar.HOUR_OF_DAY)
    val minute = cal.get(Calendar.MINUTE)

    when (frequency) {
        RecurringFrequency.DAILY -> {
            cal.add(Calendar.DAY_OF_MONTH, 1)
        }
        RecurringFrequency.WEEKLY -> {
            cal.add(Calendar.DAY_OF_MONTH, 7)
        }
        RecurringFrequency.MONTHLY -> {
            cal.set(Calendar.DAY_OF_MONTH, 1)
            cal.add(Calendar.MONTH, 1)
            val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
            cal.set(Calendar.DAY_OF_MONTH, min(targetDay, maxDay))
        }
        RecurringFrequency.QUARTERLY -> {
            cal.set(Calendar.DAY_OF_MONTH, 1)
            cal.add(Calendar.MONTH, 3)
            val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
            cal.set(Calendar.DAY_OF_MONTH, min(targetDay, maxDay))
        }
        RecurringFrequency.YEARLY -> {
            cal.set(Calendar.DAY_OF_MONTH, 1)
            cal.add(Calendar.YEAR, 1)
            val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
            cal.set(Calendar.DAY_OF_MONTH, min(targetDay, maxDay))
        }
    }
    cal.set(Calendar.HOUR_OF_DAY, hour)
    cal.set(Calendar.MINUTE, minute)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
}

/**
 * Deterministic occurrence key (yyyyMMdd) for idempotent duplicate-free auto-posting.
 */
fun recurringOccurrenceKey(dueTimestampMs: Long): String =
    SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(dueTimestampMs))

fun deterministicRecurringTxId(ruleId: String, dueTimestampMs: Long): String {
    val cleanRule = ruleId.replace(Regex("[^a-zA-Z0-9_\\-]"), "").take(80)
    return "rec_${cleanRule}_${recurringOccurrenceKey(dueTimestampMs)}"
}

fun formatRelativeDue(nextDueMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    val dueDayStart = startOfTodayMs(nextDueMs)
    val todayStart = startOfTodayMs(nowMs)
    val diffDays = ((dueDayStart - todayStart) / 86_400_000L).toInt()
    return when {
        diffDays < -1 -> "Overdue ${-diffDays}d"
        diffDays == -1 -> "Due yesterday"
        diffDays == 0 -> "Due today"
        diffDays == 1 -> "Tomorrow"
        diffDays in 2..7 -> "In $diffDays days"
        else -> formatDateShort(nextDueMs)
    }
}

fun monthlyEquivalentAmount(rule: RecurringTransaction): Double {
    if (!rule.active || !rule.amount.isFinite() || rule.amount <= 0.0) return 0.0
    return when (rule.recurringFrequency) {
        RecurringFrequency.DAILY -> rule.amount * 30.0
        RecurringFrequency.WEEKLY -> rule.amount * (52.0 / 12.0)
        RecurringFrequency.MONTHLY -> rule.amount
        RecurringFrequency.QUARTERLY -> rule.amount / 3.0
        RecurringFrequency.YEARLY -> rule.amount / 12.0
    }
}
