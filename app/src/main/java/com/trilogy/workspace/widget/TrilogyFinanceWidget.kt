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
        val monthPrefix = LocalDate.now().toString().take(7)

        var balance = accounts.sumOf { it.data.optDouble("initial_balance", 0.0) }
        var monthExpense = 0.0
        for (rec in txs) {
            val d = rec.data
            val type = d.optString("type", "expense")
            val amt = d.optDouble("amount_idr", d.optDouble("amount", 0.0))
            when (type) {
                "income" -> balance += amt
                "expense" -> {
                    balance -= amt
                    val dt = d.optString("tx_datetime", d.optString("occurred_at", ""))
                    if (dt.startsWith(monthPrefix)) monthExpense += amt
                }
            }
        }

        val nf = NumberFormat.getNumberInstance(Locale("id", "ID")).apply { maximumFractionDigits = 0 }
        val balStr = "${if (balance < 0) "-" else ""}Rp ${nf.format(abs(balance))}"
        val expStr = "Pengeluaran bulan ini: Rp ${nf.format(abs(monthExpense))}"

        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra("open_module", "keuangan")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            201,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        for (widgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_trilogy_finance)
            views.setTextViewText(R.id.widget_fin_balance, balStr)
            views.setTextViewText(R.id.widget_fin_expense, expStr)
            views.setOnClickPendingIntent(R.id.widget_finance_root, pi)
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }
}
