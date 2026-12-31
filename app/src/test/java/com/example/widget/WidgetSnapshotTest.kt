package com.example.widget

import com.example.data.Account
import com.example.data.AccountType
import com.example.data.BillStatus
import com.example.data.CreditCardBill
import com.example.data.RecurringFrequency
import com.example.data.RecurringTransaction
import com.example.data.TransactionRecord
import com.example.data.TransactionType
import com.example.data.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class WidgetSnapshotTest {

    private fun msAt(year: Int, monthZeroIndexed: Int, day: Int, hour: Int = 12): Long {
        return Calendar.getInstance().apply {
            clear()
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroIndexed)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun computeWidgetSnapshot_aggregatesBalancesTodayAndMonthTotals() {
        val now = msAt(2026, Calendar.DECEMBER, 15, 14)
        val profile = UserProfile(currencySymbol = "₹", showBalance = true, monthlyBudget = 10_000.0)
        val accounts = listOf(
            Account(id = "a1", name = "HDFC", type = AccountType.BANK_ACCOUNT.name, balance = 25_000.0),
            Account(id = "a2", name = "Cash", type = AccountType.CASH.name, balance = 1_500.0),
            Account(id = "a3", name = "Visa", type = AccountType.CREDIT_CARD.name, balance = -3_000.0)
        )
        val transactions = listOf(
            // Today expense
            TransactionRecord(id = "t1", type = TransactionType.EXPENSE.name, amount = 450.0, timestampEpochMs = msAt(2026, Calendar.DECEMBER, 15, 10)),
            // Earlier this month expense
            TransactionRecord(id = "t2", type = TransactionType.EXPENSE.name, amount = 8_700.0, timestampEpochMs = msAt(2026, Calendar.DECEMBER, 5, 11)),
            // This month income
            TransactionRecord(id = "t3", type = TransactionType.INCOME.name, amount = 40_000.0, timestampEpochMs = msAt(2026, Calendar.DECEMBER, 1, 9)),
            // Transfer should NOT count toward spending or income
            TransactionRecord(id = "t4", type = TransactionType.TRANSFER.name, amount = 5_000.0, timestampEpochMs = msAt(2026, Calendar.DECEMBER, 15, 11)),
            // Last month expense should NOT count toward this month
            TransactionRecord(id = "t5", type = TransactionType.EXPENSE.name, amount = 9_999.0, timestampEpochMs = msAt(2026, Calendar.NOVEMBER, 28, 12))
        )

        val snap = computeWidgetSnapshot(
            profile = profile,
            accounts = accounts,
            transactions = transactions,
            bills = emptyList(),
            recurringRules = emptyList(),
            pendingAlertCount = 2,
            nowMs = now
        )

        assertEquals(23_500.0, snap.totalBalance, 0.001)
        assertEquals(450.0, snap.todaySpending, 0.001)
        assertEquals(9_150.0, snap.monthSpending, 0.001)
        assertEquals(40_000.0, snap.monthIncome, 0.001)
        assertEquals(850.0, snap.budgetRemaining, 0.001)
        assertEquals(92, snap.budgetPercent)
        assertTrue(snap.isBudgetWarning)
        assertEquals(2, snap.pendingAlertCount)
        assertTrue(snap.showBalance)
    }

    @Test
    fun computeWidgetSnapshot_mergesSortsAndCapsUpcomingItems() {
        val now = msAt(2026, Calendar.DECEMBER, 15, 12)
        val bills = listOf(
            CreditCardBill(
                id = "b1",
                accountName = "ICICI Amazon",
                periodLabel = "Nov 2026",
                dueDateMs = msAt(2026, Calendar.DECEMBER, 13),
                totalDue = 4_000.0,
                paidAmount = 0.0,
                status = BillStatus.UNPAID.name
            ),
            // Paid bill should be excluded
            CreditCardBill(
                id = "b2",
                accountName = "HDFC Paid",
                periodLabel = "Nov 2026",
                dueDateMs = msAt(2026, Calendar.DECEMBER, 14),
                totalDue = 2_000.0,
                paidAmount = 2_000.0,
                status = BillStatus.PAID.name
            )
        )
        val rules = listOf(
            RecurringTransaction(
                id = "r1",
                title = "Rent",
                type = TransactionType.EXPENSE.name,
                amount = 15_000.0,
                frequency = RecurringFrequency.MONTHLY.name,
                nextDueTimestampMs = msAt(2026, Calendar.DECEMBER, 20),
                active = true
            ),
            RecurringTransaction(
                id = "r2",
                title = "Salary",
                type = TransactionType.INCOME.name,
                amount = 80_000.0,
                frequency = RecurringFrequency.MONTHLY.name,
                nextDueTimestampMs = msAt(2026, Calendar.DECEMBER, 16),
                active = true
            ),
            RecurringTransaction(
                id = "r3",
                title = "Internet",
                type = TransactionType.EXPENSE.name,
                amount = 999.0,
                frequency = RecurringFrequency.MONTHLY.name,
                nextDueTimestampMs = msAt(2026, Calendar.DECEMBER, 25),
                active = true
            ),
            // Inactive rule should be excluded
            RecurringTransaction(
                id = "r4",
                title = "Paused Gym",
                type = TransactionType.EXPENSE.name,
                amount = 1_200.0,
                frequency = RecurringFrequency.MONTHLY.name,
                nextDueTimestampMs = msAt(2026, Calendar.DECEMBER, 15),
                active = false
            )
        )

        val snap = computeWidgetSnapshot(
            profile = null,
            accounts = emptyList(),
            transactions = emptyList(),
            bills = bills,
            recurringRules = rules,
            pendingAlertCount = 0,
            nowMs = now
        )

        assertEquals(4, snap.upcomingTotalCount)
        assertEquals(3, snap.upcomingItems.size)
        assertEquals("bill_b1", snap.upcomingItems[0].id)
        assertTrue(snap.upcomingItems[0].isOverdue)
        assertTrue(snap.upcomingItems[0].isBill)

        assertEquals("rec_r2", snap.upcomingItems[1].id)
        assertTrue(snap.upcomingItems[1].isIncome)
        assertFalse(snap.upcomingItems[1].isOverdue)

        assertEquals("rec_r1", snap.upcomingItems[2].id)
        assertFalse(snap.upcomingItems[2].isIncome)
    }
}
