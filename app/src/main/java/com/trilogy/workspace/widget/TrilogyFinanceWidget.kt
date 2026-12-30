package com.trilogy.workspace.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.trilogy.workspace.MainActivity
import com.trilogy.workspace.R
import com.trilogy.workspace.data.LocalRepository
import java.text.NumberFormat
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs

class TrilogyFinanceWidget : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val repo = LocalRepository(context)
        repo.load()
        val accounts = repo.list("keuangan", "accounts")
        val txs = repo.list("keuangan", "transactions")
        val budgets = repo.list("keuangan", "category_budgets")
        val snapshots = repo.list("keuangan", "daily_limit_snapshots")

        val today = LocalDate.now()
        val todayStr = today.toString()
        val monthPrefix = todayStr.take(7)

        var balance = accounts.sumOf { it.data.optDouble("initial_balance", 0.0) }
        var monthExpense = 0.0
        var todayExpense = 0.0
        for (rec in txs) {
            val d = rec.data
            val type = d.optString("tx_type", d.optString("type", "expense"))
            val amt = d.optDouble("amount_idr", d.optDouble("amount", 0.0))
            val dt = d.optString("occurred_at", d.optString("tx_datetime", ""))
            when (type) {
                "income" -> balance += amt
                "expense" -> {
                    balance -= amt
                    if (dt.startsWith(monthPrefix)) monthExpense += amt
                    if (dt.startsWith(todayStr)) todayExpense += amt
                }
                "transfer" -> {
                    // Net balance across all accounts stays unchanged unless there's an admin fee
                    val fee = d.optDouble("admin_fee", 0.0)
                    if (fee > 0.0) balance -= fee
                }
            }
        }

        val nf = NumberFormat.getNumberInstance(Locale("id", "ID")).apply { maximumFractionDigits = 0 }
        val balStr = "${if (balance < 0) "-" else ""}Rp ${nf.format(abs(balance))}"
        val expStr = "Keluar bulan ini: Rp ${nf.format(abs(monthExpense))}"

        // Daily limit remaining: prefer today's snapshot, else derive from total monthly budget
        val snapshotLimit = snapshots.firstOrNull {
            it.data.optString("date_ymd", "") == todayStr
        }?.data?.optDouble("daily_limit_idr", 0.0) ?: 0.0

        val totalMonthlyBudget = budgets.sumOf { it.data.optDouble("monthly_limit", 0.0) }
        val dailyLeftStr = when {
            snapshotLimit > 0.0 -> {
                val left = snapshotLimit - todayExpense
                "Sisa batas harian: ${if (left < 0) "-" else ""}Rp ${nf.format(abs(left))}"
            }
            totalMonthlyBudget > 0.0 -> {
                val remainingDays = (today.lengthOfMonth() - today.dayOfMonth + 1).coerceAtLeast(1)
                val dailyLeft = (totalMonthlyBudget - monthExpense) / remainingDays
                "Estimasi harian: ${if (dailyLeft < 0) "-" else ""}Rp ${nf.format(abs(dailyLeft))}"
            }
            else -> "Keluar hari ini: Rp ${nf.format(abs(todayExpense))}"
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            putExtra("open_module", "keuangan")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPi = PendingIntent.getActivity(
            context,
            201,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val quickAddIntent = Intent(context, MainActivity::class.java).apply {
            putExtra("open_module", "keuangan")
            putExtra("open_keu_tab", 0)
            putExtra("quick_add_tx", true)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val quickAddPi = PendingIntent.getActivity(
            context,
            202,
            quickAddIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        for (widgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_trilogy_finance)
            views.setTextViewText(R.id.widget_fin_balance, balStr)
            views.setTextViewText(R.id.widget_fin_expense, expStr)
            views.setTextViewText(R.id.widget_fin_daily_left, dailyLeftStr)
            views.setOnClickPendingIntent(R.id.widget_finance_root, openPi)
            views.setOnClickPendingIntent(R.id.widget_fin_quick_add, quickAddPi)
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }
}
