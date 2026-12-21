package com.example.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong

data class BillingCycleInfo(
    val lastStatementDateMs: Long,
    val nextStatementDateMs: Long,
    val nextDueDateMs: Long,
    val periodLabel: String
)

data class CreditCardSummary(
    val owedBalance: Double,
    val blockedEmiPrincipal: Double,
    val totalUsedForLimit: Double,
    val availableCredit: Double?,
    val utilizationRatio: Float?,
    val unbilledSpends: Double,
    val unpaidBillsTotal: Double,
    val unpaidBillCount: Int,
    val activeEmiCount: Int,
    val activeEmiMonthlyTotal: Double,
    val cycleInfo: BillingCycleInfo?
)

/**
 * Standard reducing-balance monthly EMI formula.
 * Falls back cleanly to principal / tenure for 0% no-cost EMIs.
 */
fun calculateReducingEmi(
    principal: Double,
    annualRatePercent: Double,
    tenureMonths: Int
): Double {
    if (!principal.isFinite() || principal <= 0.0 || tenureMonths <= 0) return 0.0
    val safeRate = if (annualRatePercent.isFinite() && annualRatePercent > 0.0) annualRatePercent else 0.0
    if (safeRate == 0.0) {
        return ((principal / tenureMonths) * 100.0).roundToLong() / 100.0
    }
    val monthlyRate = safeRate / 12.0 / 100.0
    val factor = (1.0 + monthlyRate).pow(tenureMonths)
    val denom = factor - 1.0
    if (!denom.isFinite() || denom <= 0.0) {
        return ((principal / tenureMonths) * 100.0).roundToLong() / 100.0
    }
    val emi = principal * monthlyRate * factor / denom
    return if (emi.isFinite()) (emi * 100.0).roundToLong() / 100.0 else 0.0
}

/**
 * Computes a Calendar date safely clamping day-of-month for short months (Feb, Apr, Jun, Sep, Nov).
 */
fun clampDayInMonth(year: Int, monthZeroIndexed: Int, dayOfMonth: Int): Long {
    val cal = Calendar.getInstance().apply {
        clear()
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, monthZeroIndexed)
        set(Calendar.DAY_OF_MONTH, 1)
        val maxDay = getActualMaximum(Calendar.DAY_OF_MONTH)
        set(Calendar.DAY_OF_MONTH, dayOfMonth.coerceIn(1, maxDay))
        set(Calendar.HOUR_OF_DAY, 12)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return cal.timeInMillis
}

/**
 * Computes the next upcoming date for a recurring monthly day-of-month (1..31).
 */
fun nextOccurrenceOfDay(dayOfMonth: Int, nowMs: Long = System.currentTimeMillis()): Long {
    val now = Calendar.getInstance().apply { timeInMillis = nowMs }
    val year = now.get(Calendar.YEAR)
    val month = now.get(Calendar.MONTH)
    val candidate = clampDayInMonth(year, month, dayOfMonth)
    return if (candidate >= startOfDayMs(nowMs)) {
        candidate
    } else {
        val next = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, 1)
        }
        clampDayInMonth(next.get(Calendar.YEAR), next.get(Calendar.MONTH), dayOfMonth)
    }
}

fun previousOccurrenceOfDay(dayOfMonth: Int, nowMs: Long = System.currentTimeMillis()): Long {
    val now = Calendar.getInstance().apply { timeInMillis = nowMs }
    val year = now.get(Calendar.YEAR)
    val month = now.get(Calendar.MONTH)
    val candidate = clampDayInMonth(year, month, dayOfMonth)
    return if (candidate <= nowMs) {
        candidate
    } else {
        val prev = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, -1)
        }
        clampDayInMonth(prev.get(Calendar.YEAR), prev.get(Calendar.MONTH), dayOfMonth)
    }
}

private fun startOfDayMs(epochMs: Long): Long = Calendar.getInstance().apply {
    timeInMillis = epochMs
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

fun computeBillingCycleInfo(
    statementDay: Int?,
    dueDay: Int?,
    nowMs: Long = System.currentTimeMillis()
): BillingCycleInfo {
    val effectiveStmtDay = statementDay?.takeIf { it in 1..31 } ?: run {
        // Default: estimate statement date ~18 days before due day, or 1st of month
        if (dueDay != null && dueDay in 1..31) {
            val est = dueDay - 18
            if (est > 0) est else est + 30
        } else 1
    }
    val effectiveDueDay = dueDay?.takeIf { it in 1..31 } ?: run {
        val est = effectiveStmtDay + 18
        if (est <= 28) est else (est - 28).coerceIn(1, 28)
    }

    val lastStmt = previousOccurrenceOfDay(effectiveStmtDay, nowMs)
    val nextStmt = if (clampDayInMonth(
            Calendar.getInstance().apply { timeInMillis = nowMs }.get(Calendar.YEAR),
            Calendar.getInstance().apply { timeInMillis = nowMs }.get(Calendar.MONTH),
            effectiveStmtDay
        ) > nowMs
    ) {
        nextOccurrenceOfDay(effectiveStmtDay, nowMs)
    } else {
        val cal = Calendar.getInstance().apply {
            timeInMillis = lastStmt
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, 1)
        }
        clampDayInMonth(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), effectiveStmtDay)
    }

    // Due date for the latest statement falls on the first occurrence of dueDay after lastStmt
    val lastStmtCal = Calendar.getInstance().apply { timeInMillis = lastStmt }
    var dueMs = clampDayInMonth(
        lastStmtCal.get(Calendar.YEAR),
        lastStmtCal.get(Calendar.MONTH),
        effectiveDueDay
    )
    if (dueMs <= lastStmt) {
        lastStmtCal.set(Calendar.DAY_OF_MONTH, 1)
        lastStmtCal.add(Calendar.MONTH, 1)
        dueMs = clampDayInMonth(
            lastStmtCal.get(Calendar.YEAR),
            lastStmtCal.get(Calendar.MONTH),
            effectiveDueDay
        )
    }

    val label = SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(Date(lastStmt))
    return BillingCycleInfo(
        lastStatementDateMs = lastStmt,
        nextStatementDateMs = nextStmt,
        nextDueDateMs = dueMs,
        periodLabel = label
    )
}

fun computeCreditCardSummary(
    account: Account,
    emis: List<CreditCardEmi>,
    bills: List<CreditCardBill>,
    transactions: List<TransactionRecord>,
    nowMs: Long = System.currentTimeMillis()
): CreditCardSummary {
    val cardEmis = emis.filter { it.accountId == account.id && it.emiStatus == EmiStatus.ACTIVE }
    val cardBills = bills.filter { it.accountId == account.id }
    val unpaidBills = cardBills.filter { it.billStatus != BillStatus.PAID && it.remainingDue > 0.009 }

    val owedBalance = if (account.balance < 0.0) abs(account.balance) else 0.0
    val blockedEmiPrincipal = cardEmis
        .filter { it.limitBlocked }
        .sumOf { it.remainingAmount.coerceAtLeast(0.0) }
    val totalUsed = owedBalance + blockedEmiPrincipal

    val limit = account.creditLimit?.takeIf { it.isFinite() && it > 0.0 }
    val available = limit?.let { (it - totalUsed).coerceAtLeast(0.0) }
    val ratio = limit?.let { (totalUsed / it).toFloat().coerceIn(0f, 1f) }

    val cycleInfo = if (account.statementDay != null || account.dueDay != null) {
        computeBillingCycleInfo(account.statementDay, account.dueDay, nowMs)
    } else null

    val latestBillStmtMs = cardBills.maxOfOrNull { it.statementDateMs }
    val unbilledCutoffMs = latestBillStmtMs ?: cycleInfo?.lastStatementDateMs ?: 0L
    val unbilledSpends = transactions
        .filter {
            it.accountId == account.id &&
                it.transactionType == TransactionType.EXPENSE &&
                it.timestampEpochMs > unbilledCutoffMs
        }
        .sumOf { it.amount }

    return CreditCardSummary(
        owedBalance = owedBalance,
        blockedEmiPrincipal = blockedEmiPrincipal,
        totalUsedForLimit = totalUsed,
        availableCredit = available,
        utilizationRatio = ratio,
        unbilledSpends = unbilledSpends,
        unpaidBillsTotal = unpaidBills.sumOf { it.remainingDue },
        unpaidBillCount = unpaidBills.size,
        activeEmiCount = cardEmis.size,
        activeEmiMonthlyTotal = cardEmis.sumOf { it.monthlyInstallment },
        cycleInfo = cycleInfo
    )
}

fun isDueSoon(dueDateMs: Long, nowMs: Long = System.currentTimeMillis(), windowDays: Int = 7): Boolean {
    val diffMs = dueDateMs - startOfDayMs(nowMs)
    return diffMs in 0L..(windowDays * 86_400_000L)
}

fun isOverdue(dueDateMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean {
    return dueDateMs < startOfDayMs(nowMs)
}
