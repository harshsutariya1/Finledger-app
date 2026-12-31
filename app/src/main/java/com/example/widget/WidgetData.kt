package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.Account
import com.example.data.BillStatus
import com.example.data.CreditCardBill
import com.example.data.RecurringTransaction
import com.example.data.TransactionRecord
import com.example.data.TransactionType
import com.example.data.UserProfile
import com.example.data.formatDateShort
import com.example.data.formatMoney
import com.example.data.formatMoneyCompact
import com.example.data.formatMonthYear
import com.example.data.formatRelativeDue
import com.example.data.isOverdue
import com.example.data.startOfTodayMs
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import kotlin.math.roundToInt

/**
 * Navigation extras passed from home screen widget taps into [MainActivity].
 */
object WidgetActions {
    const val EXTRA_WIDGET_ACTION = "extra_finledger_widget_action"
    const val ACTION_TOGGLE_PRIVACY = "com.aistudio.finledger.widget.ACTION_TOGGLE_PRIVACY"
    const val ACTION_REFRESH_ALL = "com.aistudio.finledger.widget.ACTION_REFRESH_ALL"

    const val NAV_HOME = "home"
    const val NAV_EXPENSE = "expense"
    const val NAV_INCOME = "income"
    const val NAV_TRANSFER = "transfer"
    const val NAV_AI_VOICE = "ai_voice"
    const val NAV_RECURRING = "recurring"
    const val NAV_AUTO_DETECT = "auto_detect"
    const val NAV_ACCOUNTS = "accounts"
}

data class WidgetUpcomingItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val amount: Double,
    val dueTimestampMs: Long,
    val isBill: Boolean,
    val isIncome: Boolean,
    val isOverdue: Boolean,
    val isDueToday: Boolean
)

data class WidgetSnapshot(
    val totalBalance: Double = 0.0,
    val todaySpending: Double = 0.0,
    val monthSpending: Double = 0.0,
    val monthIncome: Double = 0.0,
    val monthlyBudget: Double = 0.0,
    val currencySymbol: String = "₹",
    val showBalance: Boolean = true,
    val pendingAlertCount: Int = 0,
    val upcomingItems: List<WidgetUpcomingItem> = emptyList(),
    val upcomingTotalCount: Int = 0,
    val monthLabel: String = "",
    val updatedAtMs: Long = 0L,
    val hasData: Boolean = false
) {
    val budgetRatio: Float
        get() = if (monthlyBudget > 0.0) (monthSpending / monthlyBudget).toFloat().coerceIn(0f, 1f) else 0f

    val budgetPercent: Int
        get() = if (monthlyBudget > 0.0) ((monthSpending / monthlyBudget) * 100.0).roundToInt().coerceAtLeast(0) else 0

    val budgetRemaining: Double
        get() = monthlyBudget - monthSpending

    val isBudgetWarning: Boolean
        get() = monthlyBudget > 0.0 && monthSpending >= monthlyBudget * 0.9
}

/**
 * Pure aggregation helper used both by the app shell and unit tests.
 */
fun computeWidgetSnapshot(
    profile: UserProfile?,
    accounts: List<Account>,
    transactions: List<TransactionRecord>,
    bills: List<CreditCardBill>,
    recurringRules: List<RecurringTransaction>,
    pendingAlertCount: Int,
    nowMs: Long = System.currentTimeMillis()
): WidgetSnapshot {
    val nowCal = Calendar.getInstance().apply { timeInMillis = nowMs }
    val curYear = nowCal.get(Calendar.YEAR)
    val curMonth = nowCal.get(Calendar.MONTH)
    val curDayOfYear = nowCal.get(Calendar.DAY_OF_YEAR)

    var todaySpending = 0.0
    var monthSpending = 0.0
    var monthIncome = 0.0

    val txCal = Calendar.getInstance()
    for (tx in transactions) {
        if (!tx.amount.isFinite() || tx.amount <= 0.0) continue
        txCal.timeInMillis = tx.timestampEpochMs
        if (txCal.get(Calendar.YEAR) != curYear) continue
        val sameMonth = txCal.get(Calendar.MONTH) == curMonth
        val sameDay = txCal.get(Calendar.DAY_OF_YEAR) == curDayOfYear
        when (tx.transactionType) {
            TransactionType.EXPENSE -> {
                if (sameMonth) monthSpending += tx.amount
                if (sameDay) todaySpending += tx.amount
            }
            TransactionType.INCOME -> {
                if (sameMonth) monthIncome += tx.amount
            }
            else -> Unit
        }
    }

    val totalBalance = accounts.sumOf { if (it.balance.isFinite()) it.balance else 0.0 }
    val todayStartMs = startOfTodayMs(nowMs)

    val combinedUpcoming = buildList {
        bills.filter { it.billStatus != BillStatus.PAID && it.remainingDue > 0.009 && it.dueDateMs > 0L }
            .forEach { bill ->
                val overdue = isOverdue(bill.dueDateMs, nowMs)
                val dueToday = startOfTodayMs(bill.dueDateMs) == todayStartMs
                val title = bill.accountName.ifBlank { "Credit Card Bill" }
                val periodPart = bill.periodLabel.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
                add(
                    WidgetUpcomingItem(
                        id = "bill_${bill.id}",
                        title = "$title$periodPart",
                        subtitle = formatRelativeDue(bill.dueDateMs, nowMs),
                        amount = bill.remainingDue,
                        dueTimestampMs = bill.dueDateMs,
                        isBill = true,
                        isIncome = false,
                        isOverdue = overdue,
                        isDueToday = dueToday
                    )
                )
            }

        recurringRules.filter { it.active && it.nextDueTimestampMs > 0L && it.amount.isFinite() && it.amount > 0.0 }
            .forEach { rule ->
                val overdue = isOverdue(rule.nextDueTimestampMs, nowMs)
                val dueToday = startOfTodayMs(rule.nextDueTimestampMs) == todayStartMs
                val dueText = formatRelativeDue(rule.nextDueTimestampMs, nowMs)
                val subtitle = if (rule.accountName.isNotBlank()) {
                    "$dueText • ${rule.accountName}"
                } else {
                    dueText
                }
                add(
                    WidgetUpcomingItem(
                        id = "rec_${rule.id}",
                        title = rule.title.ifBlank { rule.category },
                        subtitle = subtitle,
                        amount = rule.amount,
                        dueTimestampMs = rule.nextDueTimestampMs,
                        isBill = false,
                        isIncome = rule.transactionType == TransactionType.INCOME,
                        isOverdue = overdue,
                        isDueToday = dueToday
                    )
                )
            }
    }.sortedBy { it.dueTimestampMs }

    return WidgetSnapshot(
        totalBalance = totalBalance,
        todaySpending = todaySpending,
        monthSpending = monthSpending,
        monthIncome = monthIncome,
        monthlyBudget = (profile?.monthlyBudget ?: 0.0).coerceAtLeast(0.0),
        currencySymbol = profile?.currencySymbol?.ifBlank { "₹" } ?: "₹",
        showBalance = profile?.showBalance ?: true,
        pendingAlertCount = pendingAlertCount.coerceAtLeast(0),
        upcomingItems = combinedUpcoming.take(3),
        upcomingTotalCount = combinedUpcoming.size,
        monthLabel = formatMonthYear(nowMs),
        updatedAtMs = nowMs,
        hasData = true
    )
}

object WidgetDataStore {
    private const val PREFS_NAME = "finledger_widget_prefs"
    private const val KEY_SNAPSHOT_JSON = "snapshot_json"
    private const val KEY_LAST_PROFILE_SHOW_BALANCE = "last_profile_show_balance"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(context: Context): WidgetSnapshot {
        val raw = prefs(context).getString(KEY_SNAPSHOT_JSON, null)
        if (raw.isNullOrBlank()) {
            return WidgetSnapshot(monthLabel = formatMonthYear(System.currentTimeMillis()))
        }
        return parseSnapshot(raw)
    }

    /**
     * Persists the latest app data snapshot while preserving a user's independent
     * home-screen privacy toggle unless the in-app profile preference itself changed.
     */
    fun syncFromApp(context: Context, snapshot: WidgetSnapshot) {
        val sp = prefs(context)
        val hasLast = sp.contains(KEY_LAST_PROFILE_SHOW_BALANCE)
        val lastProfileShow = if (hasLast) sp.getBoolean(KEY_LAST_PROFILE_SHOW_BALANCE, true) else snapshot.showBalance
        val effectiveShow = if (!hasLast || snapshot.showBalance != lastProfileShow) {
            snapshot.showBalance
        } else {
            load(context).showBalance
        }
        sp.edit()
            .putBoolean(KEY_LAST_PROFILE_SHOW_BALANCE, snapshot.showBalance)
            .putString(KEY_SNAPSHOT_JSON, encodeSnapshot(snapshot.copy(showBalance = effectiveShow)))
            .apply()
        refreshAllWidgets(context)
    }

    fun saveAndRefresh(context: Context, snapshot: WidgetSnapshot) {
        prefs(context).edit().putString(KEY_SNAPSHOT_JSON, encodeSnapshot(snapshot)).apply()
        refreshAllWidgets(context)
    }

    /**
     * Toggles the widget privacy masking immediately without opening the app.
     */
    fun togglePrivacyAndRefresh(context: Context): Boolean {
        val current = load(context)
        val nextShowBalance = !current.showBalance
        saveAndRefresh(context, current.copy(showBalance = nextShowBalance))
        return nextShowBalance
    }

    /**
     * Updates just the pending auto-detected transaction alert count from background receivers/services.
     */
    fun updatePendingAlertCount(context: Context, count: Int) {
        val current = load(context)
        val safeCount = count.coerceAtLeast(0)
        if (current.pendingAlertCount != safeCount) {
            saveAndRefresh(context, current.copy(pendingAlertCount = safeCount))
        }
    }

    fun refreshAllWidgets(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext) ?: return
        val snapshot = load(appContext)

        updateProvider(appContext, manager, SnapshotWidgetProvider::class.java) { id ->
            WidgetRenderers.buildSnapshotViews(appContext, snapshot, id)
        }
        updateProvider(appContext, manager, QuickActionsWidgetProvider::class.java) { id ->
            WidgetRenderers.buildQuickActionsViews(appContext, snapshot, id)
        }
        updateProvider(appContext, manager, DailyPulseWidgetProvider::class.java) { id ->
            WidgetRenderers.buildDailyPulseViews(appContext, snapshot, id)
        }
        updateProvider(appContext, manager, UpcomingBillsWidgetProvider::class.java) { id ->
            WidgetRenderers.buildUpcomingBillsViews(appContext, snapshot, id)
        }
    }

    private fun updateProvider(
        context: Context,
        manager: AppWidgetManager,
        clazz: Class<*>,
        builder: (Int) -> RemoteViews
    ) {
        val ids = manager.getAppWidgetIds(ComponentName(context, clazz))
        if (ids.isEmpty()) return
        for (id in ids) {
            runCatching {
                manager.updateAppWidget(id, builder(id))
            }
        }
    }

    private fun encodeSnapshot(s: WidgetSnapshot): String {
        val arr = JSONArray()
        s.upcomingItems.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("subtitle", item.subtitle)
                    put("amount", if (item.amount.isFinite()) item.amount else 0.0)
                    put("dueTimestampMs", item.dueTimestampMs)
                    put("isBill", item.isBill)
                    put("isIncome", item.isIncome)
                    put("isOverdue", item.isOverdue)
                    put("isDueToday", item.isDueToday)
                }
            )
        }
        return JSONObject().apply {
            put("totalBalance", if (s.totalBalance.isFinite()) s.totalBalance else 0.0)
            put("todaySpending", if (s.todaySpending.isFinite()) s.todaySpending else 0.0)
            put("monthSpending", if (s.monthSpending.isFinite()) s.monthSpending else 0.0)
            put("monthIncome", if (s.monthIncome.isFinite()) s.monthIncome else 0.0)
            put("monthlyBudget", if (s.monthlyBudget.isFinite()) s.monthlyBudget else 0.0)
            put("currencySymbol", s.currencySymbol)
            put("showBalance", s.showBalance)
            put("pendingAlertCount", s.pendingAlertCount)
            put("upcomingTotalCount", s.upcomingTotalCount)
            put("monthLabel", s.monthLabel)
            put("updatedAtMs", s.updatedAtMs)
            put("hasData", s.hasData)
            put("upcomingItems", arr)
        }.toString()
    }

    private fun parseSnapshot(raw: String): WidgetSnapshot {
        return runCatching {
            val obj = JSONObject(raw)
            val arr = obj.optJSONArray("upcomingItems") ?: JSONArray()
            val items = buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val amt = o.optDouble("amount", 0.0).takeIf { it.isFinite() } ?: continue
                    val dueMs = o.optLong("dueTimestampMs", 0L)
                    add(
                        WidgetUpcomingItem(
                            id = o.optString("id", "item_$i"),
                            title = o.optString("title", "Upcoming"),
                            subtitle = o.optString("subtitle", if (dueMs > 0L) formatDateShort(dueMs) else ""),
                            amount = amt,
                            dueTimestampMs = dueMs,
                            isBill = o.optBoolean("isBill", false),
                            isIncome = o.optBoolean("isIncome", false),
                            isOverdue = o.optBoolean("isOverdue", false),
                            isDueToday = o.optBoolean("isDueToday", false)
                        )
                    )
                }
            }
            WidgetSnapshot(
                totalBalance = obj.optDouble("totalBalance", 0.0).takeIf { it.isFinite() } ?: 0.0,
                todaySpending = obj.optDouble("todaySpending", 0.0).takeIf { it.isFinite() } ?: 0.0,
                monthSpending = obj.optDouble("monthSpending", 0.0).takeIf { it.isFinite() } ?: 0.0,
                monthIncome = obj.optDouble("monthIncome", 0.0).takeIf { it.isFinite() } ?: 0.0,
                monthlyBudget = obj.optDouble("monthlyBudget", 0.0).takeIf { it.isFinite() } ?: 0.0,
                currencySymbol = obj.optString("currencySymbol", "₹").ifBlank { "₹" },
                showBalance = obj.optBoolean("showBalance", true),
                pendingAlertCount = obj.optInt("pendingAlertCount", 0).coerceAtLeast(0),
                upcomingItems = items,
                upcomingTotalCount = obj.optInt("upcomingTotalCount", items.size).coerceAtLeast(items.size),
                monthLabel = obj.optString("monthLabel", formatMonthYear(System.currentTimeMillis())),
                updatedAtMs = obj.optLong("updatedAtMs", 0L),
                hasData = obj.optBoolean("hasData", true)
            )
        }.getOrElse {
            WidgetSnapshot(monthLabel = formatMonthYear(System.currentTimeMillis()))
        }
    }
}

object WidgetRenderers {
    private val COLOR_CORAL = Color.parseColor("#EB6B6B")
    private val COLOR_MINT = Color.parseColor("#62C899")
    private val COLOR_SKY = Color.parseColor("#56BEF5")
    private val COLOR_AMBER = Color.parseColor("#E5AA4C")
    private val COLOR_TEXT_SECONDARY = Color.parseColor("#9AA2B1")

    private fun navPendingIntent(
        context: Context,
        requestCode: Int,
        action: String
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(WidgetActions.EXTRA_WIDGET_ACTION, action)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun togglePrivacyPendingIntent(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, WidgetActionReceiver::class.java).apply {
            action = WidgetActions.ACTION_TOGGLE_PRIVACY
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun maskedMoney(amount: Double, currency: String, show: Boolean, compact: Boolean = false): String {
        if (!show) return "$currency••••"
        return if (compact) formatMoneyCompact(amount, currency) else formatMoney(amount, currency)
    }

    fun buildSnapshotViews(context: Context, snapshot: WidgetSnapshot, appWidgetId: Int): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_snapshot)
        val baseReq = 10_000 + (appWidgetId * 10)
        val cur = snapshot.currencySymbol
        val show = snapshot.showBalance

        views.setTextViewText(R.id.widget_snap_month, snapshot.monthLabel.ifBlank { formatMonthYear(System.currentTimeMillis()) })
        views.setTextViewText(
            R.id.widget_snap_balance,
            if (show) formatMoney(snapshot.totalBalance, cur) else "$cur••••••"
        )
        views.setTextViewText(R.id.widget_snap_spending, maskedMoney(snapshot.monthSpending, cur, show, compact = true))
        views.setTextViewText(R.id.widget_snap_income, maskedMoney(snapshot.monthIncome, cur, show, compact = true))

        views.setImageViewResource(
            R.id.widget_snap_privacy_btn,
            if (show) R.drawable.ic_widget_eye else R.drawable.ic_widget_eye_off
        )

        if (snapshot.pendingAlertCount > 0) {
            views.setViewVisibility(R.id.widget_snap_alert_badge, View.VISIBLE)
            val label = if (snapshot.pendingAlertCount == 1) "1 alert" else "${snapshot.pendingAlertCount} alerts"
            views.setTextViewText(R.id.widget_snap_alert_badge, label)
            views.setOnClickPendingIntent(
                R.id.widget_snap_alert_badge,
                navPendingIntent(context, baseReq + 7, WidgetActions.NAV_AUTO_DETECT)
            )
        } else {
            views.setViewVisibility(R.id.widget_snap_alert_badge, View.GONE)
        }

        if (snapshot.monthlyBudget > 0.0) {
            views.setViewVisibility(R.id.widget_snap_budget_group, View.VISIBLE)
            val pct = snapshot.budgetPercent
            val text = if (show) {
                "$pct% of ${formatMoneyCompact(snapshot.monthlyBudget, cur)}"
            } else {
                "$pct% used"
            }
            views.setTextViewText(R.id.widget_snap_budget_text, text)
            views.setTextColor(R.id.widget_snap_budget_text, if (snapshot.isBudgetWarning) COLOR_CORAL else COLOR_SKY)
            val progressVal = (snapshot.budgetRatio * 100f).roundToInt().coerceIn(0, 100)
            views.setViewVisibility(
                R.id.widget_snap_budget_bar_ok,
                if (snapshot.isBudgetWarning) View.GONE else View.VISIBLE
            )
            views.setViewVisibility(
                R.id.widget_snap_budget_bar_warn,
                if (snapshot.isBudgetWarning) View.VISIBLE else View.GONE
            )
            views.setProgressBar(R.id.widget_snap_budget_bar_ok, 100, progressVal, false)
            views.setProgressBar(R.id.widget_snap_budget_bar_warn, 100, progressVal, false)
        } else {
            views.setViewVisibility(R.id.widget_snap_budget_group, View.GONE)
        }

        views.setOnClickPendingIntent(R.id.widget_snap_root, navPendingIntent(context, baseReq + 0, WidgetActions.NAV_HOME))
        views.setOnClickPendingIntent(R.id.widget_snap_privacy_btn, togglePrivacyPendingIntent(context, baseReq + 1))
        views.setOnClickPendingIntent(R.id.widget_snap_btn_expense, navPendingIntent(context, baseReq + 2, WidgetActions.NAV_EXPENSE))
        views.setOnClickPendingIntent(R.id.widget_snap_btn_income, navPendingIntent(context, baseReq + 3, WidgetActions.NAV_INCOME))
        views.setOnClickPendingIntent(R.id.widget_snap_btn_transfer, navPendingIntent(context, baseReq + 4, WidgetActions.NAV_TRANSFER))
        views.setOnClickPendingIntent(R.id.widget_snap_btn_ai, navPendingIntent(context, baseReq + 5, WidgetActions.NAV_AI_VOICE))
        return views
    }

    fun buildQuickActionsViews(context: Context, snapshot: WidgetSnapshot, appWidgetId: Int): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_quick_actions)
        val baseReq = 20_000 + (appWidgetId * 10)
        val cur = snapshot.currencySymbol
        val show = snapshot.showBalance

        val todayText = if (show) {
            "Today ${formatMoneyCompact(snapshot.todaySpending, cur)}"
        } else {
            "Today $cur••••"
        }
        views.setTextViewText(R.id.widget_qa_today, todayText)

        if (snapshot.pendingAlertCount > 0) {
            views.setViewVisibility(R.id.widget_qa_alert_badge, View.VISIBLE)
            val label = if (snapshot.pendingAlertCount == 1) "1 alert" else "${snapshot.pendingAlertCount} alerts"
            views.setTextViewText(R.id.widget_qa_alert_badge, label)
            views.setOnClickPendingIntent(
                R.id.widget_qa_alert_badge,
                navPendingIntent(context, baseReq + 6, WidgetActions.NAV_AUTO_DETECT)
            )
        } else {
            views.setViewVisibility(R.id.widget_qa_alert_badge, View.GONE)
        }

        views.setOnClickPendingIntent(R.id.widget_qa_root, navPendingIntent(context, baseReq + 0, WidgetActions.NAV_HOME))
        views.setOnClickPendingIntent(R.id.widget_qa_btn_expense, navPendingIntent(context, baseReq + 1, WidgetActions.NAV_EXPENSE))
        views.setOnClickPendingIntent(R.id.widget_qa_btn_income, navPendingIntent(context, baseReq + 2, WidgetActions.NAV_INCOME))
        views.setOnClickPendingIntent(R.id.widget_qa_btn_transfer, navPendingIntent(context, baseReq + 3, WidgetActions.NAV_TRANSFER))
        views.setOnClickPendingIntent(R.id.widget_qa_btn_ai, navPendingIntent(context, baseReq + 4, WidgetActions.NAV_AI_VOICE))
        return views
    }

    fun buildDailyPulseViews(context: Context, snapshot: WidgetSnapshot, appWidgetId: Int): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_daily_pulse)
        val baseReq = 30_000 + (appWidgetId * 10)
        val cur = snapshot.currencySymbol
        val show = snapshot.showBalance

        views.setTextViewText(
            R.id.widget_pulse_today,
            maskedMoney(snapshot.todaySpending, cur, show, compact = true)
        )
        views.setImageViewResource(
            R.id.widget_pulse_privacy_btn,
            if (show) R.drawable.ic_widget_eye else R.drawable.ic_widget_eye_off
        )

        if (snapshot.monthlyBudget > 0.0) {
            val left = snapshot.budgetRemaining
            val label = if (left >= 0.0) "BUDGET LEFT" else "OVER BUDGET"
            views.setTextViewText(R.id.widget_pulse_sub_label, label)
            views.setTextColor(R.id.widget_pulse_sub_label, if (left < 0.0) COLOR_CORAL else COLOR_TEXT_SECONDARY)
            val valText = if (show) {
                formatMoneyCompact(kotlin.math.abs(left), cur)
            } else {
                "$cur••••"
            }
            views.setTextViewText(R.id.widget_pulse_sub_value, valText)
            views.setTextColor(R.id.widget_pulse_sub_value, if (snapshot.isBudgetWarning) COLOR_CORAL else COLOR_SKY)

            val progressVal = (snapshot.budgetRatio * 100f).roundToInt().coerceIn(0, 100)
            views.setViewVisibility(
                R.id.widget_pulse_budget_bar_ok,
                if (snapshot.isBudgetWarning) View.GONE else View.VISIBLE
            )
            views.setViewVisibility(
                R.id.widget_pulse_budget_bar_warn,
                if (snapshot.isBudgetWarning) View.VISIBLE else View.GONE
            )
            views.setProgressBar(R.id.widget_pulse_budget_bar_ok, 100, progressVal, false)
            views.setProgressBar(R.id.widget_pulse_budget_bar_warn, 100, progressVal, false)
        } else {
            views.setTextViewText(R.id.widget_pulse_sub_label, "THIS MONTH")
            views.setTextColor(R.id.widget_pulse_sub_label, COLOR_TEXT_SECONDARY)
            views.setTextViewText(
                R.id.widget_pulse_sub_value,
                maskedMoney(snapshot.monthSpending, cur, show, compact = true)
            )
            views.setTextColor(R.id.widget_pulse_sub_value, COLOR_TEXT_SECONDARY)
            views.setViewVisibility(R.id.widget_pulse_budget_bar_ok, View.GONE)
            views.setViewVisibility(R.id.widget_pulse_budget_bar_warn, View.GONE)
        }

        views.setOnClickPendingIntent(R.id.widget_pulse_root, navPendingIntent(context, baseReq + 0, WidgetActions.NAV_HOME))
        views.setOnClickPendingIntent(R.id.widget_pulse_privacy_btn, togglePrivacyPendingIntent(context, baseReq + 1))
        views.setOnClickPendingIntent(R.id.widget_pulse_btn_add, navPendingIntent(context, baseReq + 2, WidgetActions.NAV_EXPENSE))
        views.setOnClickPendingIntent(R.id.widget_pulse_btn_ai, navPendingIntent(context, baseReq + 3, WidgetActions.NAV_AI_VOICE))
        return views
    }

    fun buildUpcomingBillsViews(context: Context, snapshot: WidgetSnapshot, appWidgetId: Int): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_upcoming_bills)
        val baseReq = 40_000 + (appWidgetId * 10)
        val cur = snapshot.currencySymbol
        val show = snapshot.showBalance

        val items = snapshot.upcomingItems.take(3)
        views.setTextViewText(
            R.id.widget_up_count,
            if (snapshot.upcomingTotalCount > 0) "${snapshot.upcomingTotalCount} active" else "All clear"
        )

        val rowIds = listOf(
            Triple(R.id.widget_up_row_1, R.id.widget_up_bar_1, Triple(R.id.widget_up_title_1, R.id.widget_up_sub_1, R.id.widget_up_amt_1)),
            Triple(R.id.widget_up_row_2, R.id.widget_up_bar_2, Triple(R.id.widget_up_title_2, R.id.widget_up_sub_2, R.id.widget_up_amt_2)),
            Triple(R.id.widget_up_row_3, R.id.widget_up_bar_3, Triple(R.id.widget_up_title_3, R.id.widget_up_sub_3, R.id.widget_up_amt_3))
        )

        if (items.isEmpty()) {
            views.setViewVisibility(R.id.widget_up_empty, View.VISIBLE)
            rowIds.forEach { views.setViewVisibility(it.first, View.GONE) }
        } else {
            views.setViewVisibility(R.id.widget_up_empty, View.GONE)
            rowIds.forEachIndexed { idx, (rowId, barId, textIds) ->
                val item = items.getOrNull(idx)
                if (item == null) {
                    views.setViewVisibility(rowId, View.GONE)
                } else {
                    views.setViewVisibility(rowId, View.VISIBLE)
                    val (titleId, subId, amtId) = textIds
                    views.setTextViewText(titleId, item.title)

                    // Recompute relative label cleanly against current time for periodic refreshes
                    val dueLabel = if (item.dueTimestampMs > 0L) {
                        formatRelativeDue(item.dueTimestampMs)
                    } else {
                        item.subtitle
                    }
                    val tagPart = if (item.isBill) "Card bill • " else ""
                    views.setTextViewText(subId, "$tagPart$dueLabel")

                    val overdueNow = item.dueTimestampMs > 0L && isOverdue(item.dueTimestampMs)
                    val dueTodayNow = item.dueTimestampMs > 0L && startOfTodayMs(item.dueTimestampMs) == startOfTodayMs()

                    val barColor = when {
                        overdueNow -> COLOR_CORAL
                        dueTodayNow -> COLOR_AMBER
                        item.isIncome -> COLOR_MINT
                        item.isBill -> COLOR_CORAL
                        else -> COLOR_SKY
                    }
                    views.setInt(barId, "setBackgroundColor", barColor)

                    val subColor = when {
                        overdueNow -> COLOR_CORAL
                        dueTodayNow -> COLOR_AMBER
                        else -> COLOR_TEXT_SECONDARY
                    }
                    views.setTextColor(subId, subColor)

                    val prefix = if (item.isIncome) "+" else ""
                    val amtText = if (show) {
                        "$prefix${formatMoneyCompact(item.amount, cur)}"
                    } else {
                        "$cur••••"
                    }
                    views.setTextViewText(amtId, amtText)
                    views.setTextColor(amtId, if (item.isIncome) COLOR_MINT else Color.parseColor("#F5F7FA"))

                    val targetAction = if (item.isBill) WidgetActions.NAV_ACCOUNTS else WidgetActions.NAV_RECURRING
                    views.setOnClickPendingIntent(
                        rowId,
                        navPendingIntent(context, baseReq + 1 + idx, targetAction)
                    )
                }
            }
        }

        views.setOnClickPendingIntent(R.id.widget_up_root, navPendingIntent(context, baseReq + 0, WidgetActions.NAV_RECURRING))
        views.setOnClickPendingIntent(R.id.widget_up_view_all, navPendingIntent(context, baseReq + 5, WidgetActions.NAV_RECURRING))
        return views
    }
}
