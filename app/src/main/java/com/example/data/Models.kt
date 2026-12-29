package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AccountType(val label: String, val groupTitle: String, val isLiability: Boolean) {
    CASH("Cash", "Cash", false),
    BANK_ACCOUNT("Bank Account", "Bank Accounts", false),
    WALLET("Wallet", "Wallets", false),
    CREDIT_CARD("Credit Card", "Credit Cards", true),
    CREDIT_LINE("Credit Line", "Credit Lines", true),
    LOAN("Loan", "Loans & EMIs", true),
    BORROWED("Borrowed", "Borrowed (I Owe)", true),
    LENT("Lent", "Lent (Owed to Me)", false);

    companion object {
        val displayOrder: List<AccountType> = listOf(
            CASH, BANK_ACCOUNT, WALLET, CREDIT_CARD, CREDIT_LINE, LOAN, BORROWED, LENT
        )

        fun fromRaw(raw: String?): AccountType =
            entries.firstOrNull { it.name == raw } ?: BANK_ACCOUNT
    }
}

enum class TransactionType(val label: String) {
    EXPENSE("Expense"),
    INCOME("Income"),
    TRANSFER("Transfer"),
    ADJUSTMENT("Adjustment");

    companion object {
        fun fromRaw(raw: String?): TransactionType =
            entries.firstOrNull { it.name == raw } ?: EXPENSE
    }
}

enum class AdjustmentDirection {
    CREDIT,
    DEBIT;

    companion object {
        fun fromRaw(raw: String?): AdjustmentDirection =
            entries.firstOrNull { it.name == raw } ?: CREDIT
    }
}

enum class EmiStatus(val label: String) {
    ACTIVE("Active"),
    CLOSED("Closed");

    companion object {
        fun fromRaw(raw: String?): EmiStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class BillStatus(val label: String) {
    UNPAID("Unpaid"),
    PARTIAL("Partial"),
    PAID("Paid");

    companion object {
        fun fromRaw(raw: String?): BillStatus =
            entries.firstOrNull { it.name == raw } ?: UNPAID
    }
}

enum class RecurringFrequency(val label: String, val shortLabel: String) {
    DAILY("Daily", "day"),
    WEEKLY("Weekly", "wk"),
    MONTHLY("Monthly", "mo"),
    QUARTERLY("Quarterly", "qtr"),
    YEARLY("Yearly", "yr");

    companion object {
        fun fromRaw(raw: String?): RecurringFrequency =
            entries.firstOrNull { it.name == raw } ?: MONTHLY
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val currencySymbol: String = "₹",
    val showBalance: Boolean = true,
    val monthlyBudget: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Account(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val type: String = AccountType.BANK_ACCOUNT.name,
    val balance: Double = 0.0,
    val initialBalance: Double = 0.0,
    val linkedPaymentModes: List<String> = emptyList(),
    val creditLimit: Double? = null,
    val dueDay: Int? = null,
    val statementDay: Int? = null,
    val emiAmount: Double? = null,
    val counterparty: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val accountType: AccountType get() = AccountType.fromRaw(type)
}

@Keep
@IgnoreExtraProperties
data class CreditCardEmi(
    @DocumentId val id: String = "",
    val userId: String = "",
    val accountId: String = "",
    val accountName: String = "",
    val title: String = "",
    val totalAmount: Double = 0.0,
    val monthlyInstallment: Double = 0.0,
    val interestRateAnnual: Double? = null,
    val processingFee: Double? = null,
    val tenureMonths: Int = 1,
    val paidMonths: Int = 0,
    val remainingAmount: Double = 0.0,
    val billingDay: Int = 1,
    val limitBlocked: Boolean = true,
    val startTimestampMs: Long = 0L,
    val status: String = EmiStatus.ACTIVE.name,
    val lastPaidTimestampMs: Long? = null,
    val note: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val emiStatus: EmiStatus get() = EmiStatus.fromRaw(status)
    val remainingMonths: Int get() = (tenureMonths - paidMonths).coerceAtLeast(0)
}

@Keep
@IgnoreExtraProperties
data class CreditCardBill(
    @DocumentId val id: String = "",
    val userId: String = "",
    val accountId: String = "",
    val accountName: String = "",
    val periodLabel: String = "",
    val statementDateMs: Long = 0L,
    val dueDateMs: Long = 0L,
    val totalDue: Double = 0.0,
    val minimumDue: Double? = null,
    val paidAmount: Double = 0.0,
    val status: String = BillStatus.UNPAID.name,
    val note: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val billStatus: BillStatus get() = BillStatus.fromRaw(status)
    val remainingDue: Double get() = (totalDue - paidAmount).coerceAtLeast(0.0)
}

@Keep
@IgnoreExtraProperties
data class RecurringTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val type: String = TransactionType.EXPENSE.name,
    val amount: Double = 0.0,
    val category: String = "Subscriptions",
    val accountId: String = "",
    val accountName: String = "",
    val toAccountId: String? = null,
    val toAccountName: String? = null,
    val frequency: String = RecurringFrequency.MONTHLY.name,
    val startTimestampMs: Long = 0L,
    val nextDueTimestampMs: Long = 0L,
    val dayOfMonth: Int? = null,
    val lastPostedTimestampMs: Long? = null,
    val active: Boolean = true,
    val autoPost: Boolean = true,
    val note: String? = null,
    val occurrencesPosted: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val transactionType: TransactionType get() = TransactionType.fromRaw(type)
    val recurringFrequency: RecurringFrequency get() = RecurringFrequency.fromRaw(frequency)
}

@Keep
@IgnoreExtraProperties
data class TransactionRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val type: String = TransactionType.EXPENSE.name,
    val amount: Double = 0.0,
    val category: String = "Shopping",
    val accountId: String = "",
    val accountName: String = "",
    val toAccountId: String? = null,
    val toAccountName: String? = null,
    val paymentModeLabel: String? = null,
    val note: String? = null,
    val attachmentUri: String? = null,
    val adjustmentDirection: String? = null,
    val recurringId: String? = null,
    val timestampEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val transactionType: TransactionType get() = TransactionType.fromRaw(type)
    val isCreditEntry: Boolean
        get() = when (transactionType) {
            TransactionType.INCOME -> true
            TransactionType.ADJUSTMENT -> AdjustmentDirection.fromRaw(adjustmentDirection) == AdjustmentDirection.CREDIT
            else -> false
        }
}

val EXPENSE_CATEGORIES = listOf(
    "Shopping",
    "Food & Dining",
    "Groceries",
    "Coffee & Snacks",
    "Transport",
    "Fuel",
    "Parking & Tolls",
    "Bills & Utilities",
    "Recharge",
    "Rent",
    "Home Maintenance",
    "Loan EMI",
    "Credit Card EMI",
    "Card Fees & Interest",
    "Insurance",
    "Taxes",
    "Health & Medical",
    "Pharmacy",
    "Fitness & Gym",
    "Personal Care",
    "Clothing",
    "Electronics",
    "Entertainment",
    "Movies & Events",
    "Gaming",
    "Subscriptions",
    "Travel",
    "Hotels & Flights",
    "Education",
    "Books & Stationery",
    "Kids & Family",
    "Pets",
    "Gifts & Charity",
    "Investments & SIP",
    "Business Expense",
    "Legal & Professional",
    "Lending",
    "Other"
)

val INCOME_CATEGORIES = listOf(
    "Salary",
    "Bonus",
    "Freelance",
    "Business Income",
    "Dividends",
    "Interest",
    "Capital Gains",
    "Rental Income",
    "Pension",
    "Scholarship",
    "Government Benefit",
    "Commission & Tips",
    "Gift",
    "Refund",
    "Cashback & Rewards",
    "Insurance Payout",
    "Asset Sale",
    "Loan Received",
    "Repayment Received",
    "Other Income"
)

val PAYMENT_MODE_SUGGESTIONS = listOf(
    "UPI",
    "Debit Card",
    "Credit Card",
    "Net Banking",
    "Autopay",
    "Wallet Transfer",
    "EMI",
    "Cash"
)

val SUPPORTED_CURRENCIES = listOf("₹", "$", "€", "£")
