package com.example.data

data class CategoryGroup(
    val title: String,
    val categories: List<String>
)

val EXPENSE_CATEGORY_GROUPS: List<CategoryGroup> = listOf(
    CategoryGroup(
        title = "Everyday",
        categories = listOf(
            "Food & Dining",
            "Groceries",
            "Coffee & Snacks",
            "Shopping",
            "Personal Care",
            "Clothing"
        )
    ),
    CategoryGroup(
        title = "Bills & Home",
        categories = listOf(
            "Bills & Utilities",
            "Recharge",
            "Rent",
            "Home Maintenance",
            "Subscriptions"
        )
    ),
    CategoryGroup(
        title = "Transport & Travel",
        categories = listOf(
            "Transport",
            "Fuel",
            "Parking & Tolls",
            "Travel",
            "Hotels & Flights"
        )
    ),
    CategoryGroup(
        title = "Health & Lifestyle",
        categories = listOf(
            "Health & Medical",
            "Pharmacy",
            "Fitness & Gym",
            "Entertainment",
            "Movies & Events",
            "Gaming",
            "Electronics"
        )
    ),
    CategoryGroup(
        title = "Money & Obligations",
        categories = listOf(
            "Loan EMI",
            "Credit Card EMI",
            "Card Fees & Interest",
            "Insurance",
            "Taxes",
            "Investments & SIP",
            "Lending"
        )
    ),
    CategoryGroup(
        title = "Family, Work & Other",
        categories = listOf(
            "Education",
            "Books & Stationery",
            "Kids & Family",
            "Pets",
            "Gifts & Charity",
            "Business Expense",
            "Legal & Professional",
            "Other"
        )
    )
)

val INCOME_CATEGORY_GROUPS: List<CategoryGroup> = listOf(
    CategoryGroup(
        title = "Work & Business",
        categories = listOf(
            "Salary",
            "Bonus",
            "Freelance",
            "Business Income",
            "Commission & Tips"
        )
    ),
    CategoryGroup(
        title = "Investments & Passive",
        categories = listOf(
            "Dividends",
            "Interest",
            "Capital Gains",
            "Rental Income",
            "Asset Sale",
            "Pension"
        )
    ),
    CategoryGroup(
        title = "Refunds & Benefits",
        categories = listOf(
            "Refund",
            "Cashback & Rewards",
            "Gift",
            "Insurance Payout",
            "Scholarship",
            "Government Benefit"
        )
    ),
    CategoryGroup(
        title = "Loans & Other",
        categories = listOf(
            "Repayment Received",
            "Loan Received",
            "Other Income"
        )
    )
)

private val CATEGORY_SEARCH_KEYWORDS: Map<String, List<String>> = mapOf(
    "Food & Dining" to listOf("swiggy", "zomato", "restaurant", "lunch", "dinner", "breakfast", "meal", "eat", "cafe", "pizza", "burger"),
    "Groceries" to listOf("blinkit", "zepto", "instamart", "bigbasket", "dmart", "milk", "vegetable", "fruit", "supermarket", "ration"),
    "Coffee & Snacks" to listOf("tea", "chai", "coffee", "starbucks", "bakery", "snacks", "juice", "biscuit", "ice cream"),
    "Shopping" to listOf("amazon", "flipkart", "myntra", "meesho", "mall", "order", "purchase", "buy"),
    "Transport" to listOf("uber", "ola", "rapido", "cab", "auto", "metro", "bus", "train", "rickshaw", "commute"),
    "Fuel" to listOf("petrol", "diesel", "cng", "gas", "hp", "indian oil", "shell", "bharat petroleum"),
    "Parking & Tolls" to listOf("fastag", "toll", "parking", "valet"),
    "Bills & Utilities" to listOf("electricity", "power", "water", "wifi", "broadband", "internet", "jiofiber", "airtel", "gas bill", "utility"),
    "Recharge" to listOf("jio", "airtel", "vi", "bsnl", "mobile", "prepaid", "postpaid", "dth", "sim", "data"),
    "Rent" to listOf("landlord", "house", "flat", "pg", "hostel", "lease", "room"),
    "Home Maintenance" to listOf("plumber", "electrician", "repair", "cleaning", "maid", "cook", "furniture", "paint", "hardware"),
    "Loan EMI" to listOf("home loan", "car loan", "personal loan", "education loan", "installment", "debt"),
    "Credit Card EMI" to listOf("emi", "no cost emi", "card installment"),
    "Card Fees & Interest" to listOf("annual fee", "late fee", "interest", "gst", "charge", "surcharge", "forex"),
    "Insurance" to listOf("lic", "health insurance", "term", "car insurance", "bike insurance", "policy", "premium"),
    "Taxes" to listOf("income tax", "gst", "tds", "property tax", "challan", "itr"),
    "Health & Medical" to listOf("doctor", "hospital", "clinic", "checkup", "test", "lab", "dentist", "consultation"),
    "Pharmacy" to listOf("medicine", "medical", "tablet", "1mg", "pharmeasy", "apollo", "chemist", "drug"),
    "Fitness & Gym" to listOf("gym", "workout", "yoga", "protein", "cult", "sports", "membership", "trainer"),
    "Personal Care" to listOf("salon", "haircut", "barber", "spa", "skincare", "grooming", "makeup", "nykaa"),
    "Clothing" to listOf("shirt", "jeans", "shoes", "dress", "zara", "h&m", "apparel", "fashion", "wear"),
    "Electronics" to listOf("phone", "laptop", "mobile", "charger", "earphones", "headphones", "gadget", "tv", "apple", "samsung"),
    "Entertainment" to listOf("fun", "party", "outing", "club", "pub", "leisure"),
    "Movies & Events" to listOf("movie", "cinema", "bookmyshow", "pvr", "inox", "concert", "ticket", "show"),
    "Gaming" to listOf("game", "steam", "ps5", "xbox", "bgmi", "valorant", "nintendo", "play store"),
    "Subscriptions" to listOf("netflix", "spotify", "prime", "youtube", "hotstar", "disney", "icloud", "google one", "chatgpt", "notion", "saas", "ott"),
    "Travel" to listOf("trip", "vacation", "holiday", "tour", "irctc", "makemytrip"),
    "Hotels & Flights" to listOf("flight", "indigo", "airline", "hotel", "airbnb", "oyo", "booking", "resort"),
    "Education" to listOf("fees", "tuition", "school", "college", "course", "udemy", "coursera", "exam", "coaching"),
    "Books & Stationery" to listOf("book", "notebook", "pen", "kindle", "study", "print", "xerox"),
    "Kids & Family" to listOf("parents", "mom", "dad", "baby", "child", "diaper", "toy", "family"),
    "Pets" to listOf("dog", "cat", "vet", "pet food", "grooming"),
    "Gifts & Charity" to listOf("gift", "birthday", "wedding", "donation", "charity", "temple", "ngo"),
    "Investments & SIP" to listOf("sip", "mutual fund", "stock", "share", "zerodha", "groww", "fd", "ppf", "nps", "gold", "crypto", "etf"),
    "Business Expense" to listOf("office", "client", "vendor", "software", "domain", "hosting", "ads", "marketing"),
    "Legal & Professional" to listOf("lawyer", "ca", "accountant", "consultant", "notary", "legal", "audit"),
    "Lending" to listOf("lent", "loan to friend", "borrow", "gave money"),
    "Salary" to listOf("paycheck", "wage", "stipend", "pay", "monthly salary", "payroll", "ctc"),
    "Bonus" to listOf("incentive", "appraisal", "diwali bonus", "performance", "perk"),
    "Freelance" to listOf("client", "project", "gig", "contract", "consulting", "invoice"),
    "Business Income" to listOf("sales", "revenue", "profit", "store", "shop"),
    "Dividends" to listOf("dividend", "payout", "stock yield"),
    "Interest" to listOf("fd interest", "savings interest", "bank interest", "yield"),
    "Capital Gains" to listOf("stock profit", "mutual fund profit", "ltcg", "stcg"),
    "Rental Income" to listOf("tenant", "rent received", "property income"),
    "Refund" to listOf("return", "reversal", "failed txn", "chargeback"),
    "Cashback & Rewards" to listOf("cashback", "reward", "coupon", "points", "scratch card"),
    "Repayment Received" to listOf("returned", "paid back", "repaid", "settled"),
    "Loan Received" to listOf("borrowed", "disbursed", "credit"),
    "Asset Sale" to listOf("sold", "olx", "resale", "second hand")
)

fun matchesCategoryQuery(category: String, query: String): Boolean {
    val cleanQuery = query.trim().lowercase()
    if (cleanQuery.isEmpty()) return true
    if (category.lowercase().contains(cleanQuery)) return true
    val keywords = CATEGORY_SEARCH_KEYWORDS[category].orEmpty()
    return keywords.any { it.contains(cleanQuery) || cleanQuery.contains(it) }
}

/**
 * Returns up to [limit] quick-pick categories prioritizing the user's most recently used
 * categories for this transaction type, filled with high-frequency defaults.
 */
fun suggestedCategories(
    type: TransactionType,
    transactions: List<TransactionRecord>,
    limit: Int = 6
): List<String> {
    val allowed = if (type == TransactionType.INCOME) INCOME_CATEGORIES else EXPENSE_CATEGORIES
    val defaults = if (type == TransactionType.INCOME) {
        listOf("Salary", "Freelance", "Bonus", "Interest", "Refund", "Cashback & Rewards")
    } else {
        listOf("Food & Dining", "Groceries", "Shopping", "Transport", "Bills & Utilities", "Subscriptions", "Fuel")
    }
    val recent = transactions
        .asSequence()
        .filter { it.transactionType == type && it.category in allowed }
        .map { it.category }
        .distinct()
        .take(limit)
        .toList()
    return (recent + defaults).distinct().filter { it in allowed }.take(limit)
}

fun categoryGroupsFor(type: TransactionType): List<CategoryGroup> =
    if (type == TransactionType.INCOME) INCOME_CATEGORY_GROUPS else EXPENSE_CATEGORY_GROUPS
