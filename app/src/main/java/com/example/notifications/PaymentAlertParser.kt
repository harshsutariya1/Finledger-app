package com.example.notifications

import com.example.data.Account
import com.example.data.AccountType
import com.example.data.EXPENSE_CATEGORIES
import com.example.data.INCOME_CATEGORIES
import com.example.data.TransactionType
import com.example.data.matchesCategoryQuery
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToLong

data class DetectedTransactionAlert(
    val id: String = "det_${UUID.randomUUID().toString().replace("-", "").take(16)}",
    val type: String = TransactionType.EXPENSE.name,
    val amount: Double = 0.0,
    val merchant: String = "",
    val suggestedCategory: String = "Other",
    val accountHint: String? = null,
    val sourceApp: String = "Notification",
    val sourcePackage: String = "",
    val rawSnippet: String = "",
    val timestampEpochMs: Long = System.currentTimeMillis(),
    val fingerprint: String = ""
) {
    val transactionType: TransactionType
        get() = TransactionType.fromRaw(type).let {
            if (it == TransactionType.INCOME) TransactionType.INCOME else TransactionType.EXPENSE
        }

    val notificationId: Int
        get() = 40_000 + (id.hashCode() and 0x3FFF)
}

data class SamplePaymentAlert(
    val label: String,
    val sourceApp: String,
    val text: String
)

val SAMPLE_PAYMENT_ALERTS: List<SamplePaymentAlert> = listOf(
    SamplePaymentAlert(
        label = "Swiggy ₹450",
        sourceApp = "Google Pay",
        text = "Paid ₹450.00 to Swiggy via Google Pay UPI"
    ),
    SamplePaymentAlert(
        label = "Salary ₹65,000",
        sourceApp = "Messages",
        text = "Your HDFC Bank A/c XX1234 is credited with INR 65,000.00 by SALARY on 26-12-26"
    ),
    SamplePaymentAlert(
        label = "Amazon Card ₹1,299",
        sourceApp = "Messages",
        text = "Spent Rs.1,299 on ICICI Credit Card ending 4321 at Amazon on 26-Dec"
    ),
    SamplePaymentAlert(
        label = "Refund ₹899",
        sourceApp = "PhonePe",
        text = "Refund of Rs.899.00 from Flipkart credited to your account XX5678"
    )
)

object PaymentAlertParser {

    private const val DEDUP_BUCKET_MS = 3 * 60 * 1000L

    private val IGNORE_KEYWORDS = listOf(
        "otp",
        "one time password",
        "verification code",
        "security code",
        "cvv",
        "failed",
        "declined",
        "unsuccessful",
        "insufficient balance",
        "insufficient funds",
        "cancelled",
        "canceled",
        "pre-approved",
        "preapproved",
        "get up to",
        "win up to",
        "flat rs",
        "flat ₹",
        "apply now",
        "offer valid",
        "voucher",
        "promo",
        "cashback up to",
        "earn up to",
        "bill generated",
        "statement generated",
        "minimum due",
        "total amount due",
        "payment reminder",
        "due reminder",
        "will be debited",
        "auto-debit reminder",
        "upcoming payment",
        "request from",
        "requested money",
        "has requested"
    )

    private val DEBIT_KEYWORDS = listOf(
        "debited",
        "paid",
        "spent",
        "sent",
        "withdrawn",
        "withdrawal",
        "charged",
        "purchase",
        "purchased",
        "transferred to",
        "payment of",
        "deducted",
        "auto-debited",
        "autodebited"
    )

    private val CREDIT_KEYWORDS = listOf(
        "credited",
        "received",
        "deposited",
        "refund",
        "refunded",
        "reversed",
        "cashback received",
        "got cashback",
        "salary",
        "added to your",
        "settled to"
    )

    private val KNOWN_PAYMENT_PACKAGES = mapOf(
        "com.google.android.apps.nbu.paisa.user" to "Google Pay",
        "com.phonepe.app" to "PhonePe",
        "net.one97.paytm" to "Paytm",
        "in.org.npci.upiapp" to "BHIM",
        "in.amazon.mShop.android.shopping" to "Amazon Pay",
        "com.dreamplug.androidapp" to "CRED",
        "com.naviapp" to "Navi",
        "indwin.c3.shareapp" to "Slice",
        "money.jupiter" to "Jupiter",
        "com.epifi.paisa" to "Fi Money",
        "com.fampay.in" to "FamPay",
        "com.google.android.apps.messaging" to "Messages",
        "com.samsung.android.messaging" to "Messages",
        "com.android.mms" to "Messages",
        "com.snapwork.hdfc" to "HDFC Bank",
        "com.csam.icici.bank.imobile" to "ICICI iMobile",
        "com.sbi.lotusintouch" to "SBI YONO",
        "com.axis.mobile" to "Axis Mobile",
        "com.msf.kbank.mobile" to "Kotak Bank",
        "com.idfcfirstbank.optimus" to "IDFC FIRST",
        "com.revolut.revolut" to "Revolut",
        "co.uk.getmondo" to "Monzo"
    )

    private val KNOWN_BANK_NAMES = listOf(
        "HDFC", "ICICI", "SBI", "Axis", "Kotak", "IDFC", "IndusInd", "Yes Bank",
        "PNB", "Bank of Baroda", "BOB", "Canara", "Union Bank", "Paytm",
        "PhonePe", "Google Pay", "GPay", "Amazon Pay", "CRED", "OneCard",
        "Amex", "American Express", "Citi", "HSBC", "Chase", "Bank of America",
        "Wells Fargo", "Revolut", "Monzo", "HSBC"
    )

    private val AMOUNT_REGEX = Regex(
        """(?i)(?:₹|rs\.?|inr|\$|€|£)\s*([0-9]{1,3}(?:,[0-9]{2,3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)"""
    )

    private val AMOUNT_AFTER_VERB_REGEX = Regex(
        """(?i)(?:debited|credited|paid|sent|spent|received|charged|withdrawn|refund(?:ed)?)\s+(?:by|for|with|of)?\s*([0-9]{1,3}(?:,[0-9]{2,3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)"""
    )

    private val ACCOUNT_DIGITS_REGEX = Regex(
        """(?i)(?:a/c|acct?|account|card)\s*(?:no\.?\s*)?(?:ending\s*(?:with|in)?\s*|x+|\*+)?([0-9]{4})\b"""
    )

    private val MERCHANT_PATTERNS = listOf(
        Regex("""(?i)\b(?:paid|sent|transferred)\s+(?:(?:₹|rs\.?|inr|\$|€|£)\s*[0-9,]+(?:\.[0-9]{1,2})?\s+)?to\s+([A-Za-z0-9&.'\- ]{2,40})"""),
        Regex("""(?i)\b(?:spent|charged|purchase(?:d)?)\s+(?:.+?\s+)?at\s+([A-Za-z0-9&.'\- ]{2,40})"""),
        Regex("""(?i)\b(?:received|refund(?:ed)?|credited)\s+(?:.+?\s+)?(?:from|by)\s+([A-Za-z0-9&.'\- ]{2,40})"""),
        Regex("""(?i)\bto\s+([A-Za-z0-9&.'\- ]{2,35})(?=\s+(?:on|via|using|ref|upi|from|avl|bal)\b|[.,]|$)"""),
        Regex("""(?i)\bat\s+([A-Za-z0-9&.'\- ]{2,35})(?=\s+(?:on|via|using|ref|avl|bal)\b|[.,]|$)"""),
        Regex("""(?i)\bfrom\s+([A-Za-z0-9&.'\- ]{2,35})(?=\s+(?:on|via|using|ref|upi|to|into|credited|avl|bal)\b|[.,]|$)""")
    )

    private val NOISE_TAIL_REGEX = Regex(
        """(?i)\s+(?:on|via|using|through|ref(?:\s*no)?|upi|utr|avl|avail(?:able)?|bal(?:ance)?|not\s+you|info|if\s+not|for\s+more|call|sms|dated)\b.*$"""
    )

    fun friendlySourceName(packageName: String, fallbackLabel: String? = null): String {
        KNOWN_PAYMENT_PACKAGES[packageName]?.let { return it }
        if (!fallbackLabel.isNullOrBlank()) return fallbackLabel.take(30)
        return packageName.substringAfterLast('.')
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
            .ifBlank { "Notification" }
    }

    fun isLikelyPaymentSource(packageName: String, combinedText: String): Boolean {
        if (packageName.isBlank()) return true
        if (packageName in KNOWN_PAYMENT_PACKAGES) return true
        val pkg = packageName.lowercase(Locale.US)
        if (pkg.contains("bank") || pkg.contains("pay") || pkg.contains("upi") ||
            pkg.contains("wallet") || pkg.contains("card") || pkg.contains("fin") ||
            pkg.contains("sms") || pkg.contains("messag") || pkg.contains("mms") ||
            pkg.contains("cred") || pkg.contains("money")
        ) return true
        // Allow unknown bank apps only if text explicitly contains bank/card/account wording
        val lower = combinedText.lowercase(Locale.US)
        return lower.contains("a/c") || lower.contains("account") ||
            lower.contains("upi") || lower.contains("credit card") ||
            lower.contains("debit card") || lower.contains("avl bal")
    }

    fun parse(
        title: String,
        body: String,
        packageName: String = "",
        sourceAppLabel: String? = null,
        timestampEpochMs: Long = System.currentTimeMillis()
    ): DetectedTransactionAlert? {
        val cleanTitle = title.trim()
        val cleanBody = body.trim()
        val combined = listOf(cleanTitle, cleanBody).filter { it.isNotBlank() }.joinToString(" • ")
        if (combined.length < 6) return null
        if (!isLikelyPaymentSource(packageName, combined)) return null

        val lower = combined.lowercase(Locale.US)
        if (IGNORE_KEYWORDS.any { lower.contains(it) }) return null

        val type = detectType(lower) ?: return null
        val amount = extractAmount(combined) ?: return null
        if (amount <= 0.0 || amount > 100_000_000.0) return null

        val merchant = extractMerchant(cleanTitle, cleanBody, type)
        val accountHint = extractAccountHint(combined, sourceAppLabel ?: KNOWN_PAYMENT_PACKAGES[packageName])
        val category = suggestCategory(merchant, combined, type)
        val sourceApp = friendlySourceName(packageName, sourceAppLabel)

        val roundedPaise = (amount * 100.0).roundToLong()
        val bucket = timestampEpochMs / DEDUP_BUCKET_MS
        val fingerprint = "${type.name}_${roundedPaise}_$bucket"

        return DetectedTransactionAlert(
            type = type.name,
            amount = amount,
            merchant = merchant,
            suggestedCategory = category,
            accountHint = accountHint,
            sourceApp = sourceApp,
            sourcePackage = packageName,
            rawSnippet = combined.take(220),
            timestampEpochMs = timestampEpochMs,
            fingerprint = fingerprint
        )
    }

    private fun detectType(lower: String): TransactionType? {
        val hasRefundOrCredit = CREDIT_KEYWORDS.any { lower.contains(it) }
        val hasDebit = DEBIT_KEYWORDS.any { lower.contains(it) }

        return when {
            lower.contains("refund") || lower.contains("reversed") -> TransactionType.INCOME
            hasDebit && hasRefundOrCredit -> {
                val debitIdx = DEBIT_KEYWORDS.filter { lower.contains(it) }.minOfOrNull { lower.indexOf(it) } ?: Int.MAX_VALUE
                val creditIdx = CREDIT_KEYWORDS.filter { lower.contains(it) }.minOfOrNull { lower.indexOf(it) } ?: Int.MAX_VALUE
                if (lower.contains("credited to your") || lower.contains("credited to a/c")) {
                    TransactionType.INCOME
                } else if (debitIdx <= creditIdx) {
                    TransactionType.EXPENSE
                } else {
                    TransactionType.INCOME
                }
            }
            hasDebit -> TransactionType.EXPENSE
            hasRefundOrCredit -> TransactionType.INCOME
            else -> null
        }
    }

    private fun extractAmount(text: String): Double? {
        val direct = AMOUNT_REGEX.find(text)?.groupValues?.getOrNull(1)
        val raw = direct ?: AMOUNT_AFTER_VERB_REGEX.find(text)?.groupValues?.getOrNull(1) ?: return null
        val cleaned = raw.replace(",", "")
        return cleaned.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
    }

    private fun extractMerchant(title: String, body: String, type: TransactionType): String {
        val sources = listOf(body, title, "$title $body")
        for (source in sources) {
            for (pattern in MERCHANT_PATTERNS) {
                val candidate = pattern.find(source)?.groupValues?.getOrNull(1)?.let(::cleanMerchantName)
                if (!candidate.isNullOrBlank()) return candidate
            }
        }
        // Fallback: if title looks like a merchant name (short, no amount/digits)
        val cleanedTitle = title.replace(Regex("""^(paid|received|payment to|payment from)\s+""", RegexOption.IGNORE_CASE), "")
            .trim()
        if (cleanedTitle.length in 2..32 &&
            !cleanedTitle.contains(Regex("""[0-9]{3,}""")) &&
            !cleanedTitle.contains(Regex("""(?i)(alert|bank|sms|transaction|debited|credited|upi)"""))
        ) {
            return cleanMerchantName(cleanedTitle).orEmpty()
        }
        return if (type == TransactionType.INCOME) "Detected Income" else "Detected Payment"
    }

    private fun cleanMerchantName(raw: String): String? {
        var cleaned = raw
            .replace(NOISE_TAIL_REGEX, "")
            .replace(Regex("""\b[a-zA-Z0-9._-]+@[a-zA-Z]+\b"""), "") // strip raw VPA handles
            .replace(Regex("""^[:\-–\s]+|[:\-–.,\s]+$"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (cleaned.length < 2) return null
        val lower = cleaned.lowercase(Locale.US)
        if (lower in setOf("your", "you", "the", "a/c", "account", "card", "upi", "bank", "inr", "rs")) return null
        // Remove trailing currency codes or card fragments
        cleaned = cleaned.replace(Regex("""(?i)\s+(?:rs|inr|usd|eur|gbp)$"""), "").trim()
        if (cleaned.length < 2) return null
        return cleaned.take(40)
    }

    private fun extractAccountHint(text: String, fallbackApp: String?): String? {
        val lower = text.lowercase(Locale.US)
        val bank = KNOWN_BANK_NAMES.firstOrNull { lower.contains(it.lowercase(Locale.US)) }
        val cardWord = if (lower.contains("credit card")) "Credit Card" else null
        val digits = ACCOUNT_DIGITS_REGEX.find(text)?.groupValues?.getOrNull(1)
        val parts = buildList {
            if (bank != null) add(bank)
            if (cardWord != null && (bank == null || !bank.contains("card", ignoreCase = true))) add(cardWord)
            if (digits != null) add("••$digits")
        }
        if (parts.isNotEmpty()) return parts.joinToString(" ")
        return fallbackApp?.takeIf { it != "Messages" && it != "Notification" }
    }

    private fun suggestCategory(merchant: String, rawText: String, type: TransactionType): String {
        val probe = "$merchant $rawText".lowercase(Locale.US)
        val allowed = if (type == TransactionType.INCOME) INCOME_CATEGORIES else EXPENSE_CATEGORIES

        if (type == TransactionType.INCOME) {
            return when {
                probe.contains("salary") || probe.contains("payroll") || probe.contains("stipend") -> "Salary"
                probe.contains("refund") || probe.contains("reversal") -> "Refund"
                probe.contains("cashback") || probe.contains("reward") -> "Cashback & Rewards"
                probe.contains("dividend") -> "Dividends"
                probe.contains("interest") -> "Interest"
                probe.contains("bonus") || probe.contains("incentive") -> "Bonus"
                else -> allowed.firstOrNull { matchesCategoryQuery(it, merchant) } ?: "Other Income"
            }
        }

        // Expense direct fast-matches for high-frequency merchants
        val direct = when {
            listOf("swiggy", "zomato", "dominos", "mcdonald", "kfc", "burger", "pizza", "restaurant", "cafe", "dining").any { probe.contains(it) } -> "Food & Dining"
            listOf("blinkit", "zepto", "instamart", "bigbasket", "dmart", "grocer", "supermarket", "jiomart").any { probe.contains(it) } -> "Groceries"
            listOf("starbucks", "chai", "coffee", "tea", "bakery").any { probe.contains(it) } -> "Coffee & Snacks"
            listOf("uber", "ola", "rapido", "metro", "cab", "auto").any { probe.contains(it) } -> "Transport"
            listOf("petrol", "diesel", "cng", "indian oil", "hpcl", "bpcl", "shell", "fuel").any { probe.contains(it) } -> "Fuel"
            listOf("fastag", "toll", "parking").any { probe.contains(it) } -> "Parking & Tolls"
            listOf("netflix", "spotify", "prime", "hotstar", "disney", "youtube", "chatgpt", "icloud", "google one").any { probe.contains(it) } -> "Subscriptions"
            listOf("electricity", "power", "water", "broadband", "jiofiber", "wifi").any { probe.contains(it) } -> "Bills & Utilities"
            listOf("recharge", "jio", "airtel", "vi ", "bsnl", "prepaid", "postpaid", "dth").any { probe.contains(it) } -> "Recharge"
            listOf("amazon", "flipkart", "myntra", "meesho", "nykaa", "ajio", "mall").any { probe.contains(it) } -> "Shopping"
            listOf("pharmacy", "1mg", "pharmeasy", "apollo", "medicine", "chemist").any { probe.contains(it) } -> "Pharmacy"
            listOf("hospital", "clinic", "doctor", "lab", "dentist").any { probe.contains(it) } -> "Health & Medical"
            listOf("bookmyshow", "pvr", "inox", "movie", "cinema").any { probe.contains(it) } -> "Movies & Events"
            listOf("indigo", "makemytrip", "irctc", "flight", "hotel", "airbnb", "oyo").any { probe.contains(it) } -> "Hotels & Flights"
            listOf("gym", "cult", "fitness").any { probe.contains(it) } -> "Fitness & Gym"
            listOf("zerodha", "groww", "mutual fund", "sip", "nps").any { probe.contains(it) } -> "Investments & SIP"
            listOf("insurance", "lic", "policy", "premium").any { probe.contains(it) } -> "Insurance"
            listOf("emi").any { probe.contains(it) } -> "Loan EMI"
            listOf("rent").any { probe.contains(it) } -> "Rent"
            else -> null
        }
        if (direct != null && direct in allowed) return direct

        return allowed.firstOrNull { matchesCategoryQuery(it, merchant) } ?: "Other"
    }

    /**
     * Picks the best matching FinLedger account using the parsed bank/card hint, digits, or raw text.
     */
    fun matchAccount(alert: DetectedTransactionAlert, accounts: List<Account>): Account? {
        if (accounts.isEmpty()) return null
        val haystack = listOfNotNull(alert.accountHint, alert.rawSnippet, alert.sourceApp)
            .joinToString(" ")
            .lowercase(Locale.US)

        // 1. Exact 4-digit match inside account name
        val digits = ACCOUNT_DIGITS_REGEX.find(alert.rawSnippet)?.groupValues?.getOrNull(1)
        if (digits != null) {
            accounts.firstOrNull { it.name.contains(digits) }?.let { return it }
        }

        // 2. Credit card preference if the alert explicitly says "credit card"
        if (haystack.contains("credit card")) {
            val cards = accounts.filter { it.accountType == AccountType.CREDIT_CARD }
            val matchedCard = cards.firstOrNull { acc ->
                val token = acc.name.lowercase(Locale.US).split(" ", "-", "_").firstOrNull { it.length >= 3 }
                token != null && haystack.contains(token)
            }
            if (matchedCard != null) return matchedCard
            if (cards.size == 1) return cards.first()
        }

        // 3. Bank / wallet name token match (longest match wins)
        val bestByName = accounts
            .mapNotNull { acc ->
                val tokens = acc.name.lowercase(Locale.US)
                    .split(" ", "-", "_")
                    .filter { it.length >= 3 && it !in setOf("bank", "account", "card", "credit", "debit", "main", "my", "the") }
                val score = tokens.count { haystack.contains(it) }
                if (score > 0) acc to score else null
            }
            .maxByOrNull { it.second }
            ?.first
        if (bestByName != null) return bestByName

        // 4. Fallback to first bank account for bank alerts, else first account
        return accounts.firstOrNull { it.accountType == AccountType.BANK_ACCOUNT }
            ?: accounts.firstOrNull { it.accountType == AccountType.WALLET }
            ?: accounts.firstOrNull()
    }
}
