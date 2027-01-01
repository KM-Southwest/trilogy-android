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
import java.time.LocalDate

class TrilogyPlanerWidget : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val repo = LocalRepository(context)
        repo.load()
        val today = LocalDate.now().toString()
        val plans = repo.list("planer", "plans")
            .filterNot { it.data.optBoolean("archived", false) }
            .sortedByDescending { it.data.optBoolean("pinned", false) }
        val activeToday = plans.filter {
            val d = it.data
            val y = d.optString("target_datetime", "").take(10)
            d.optString("status", "") != "Done" && y == today
        }
        val overdue = plans.filter {
            val d = it.data
            val y = d.optString("target_datetime", "").take(10)
            d.optString("status", "") != "Done" && y.isNotEmpty() && y < today && y != "null"
        }
        val topLines = (overdue + activeToday).take(3).mapIndexed { i, rec ->
            val star = if (rec.data.optBoolean("pinned", false)) "★ " else ""
            "${i + 1}. $star${rec.data.optString("name", "(Tanpa judul)")}"
        }
        val summary = if (topLines.isEmpty()) {
            "Semua rencana hari ini beres!"
        } else {
            topLines.joinToString("\n")
        }
        val countText = "Hari ini: ${activeToday.size}  •  Overdue: ${overdue.size}"

        val openIntent = Intent(context, MainActivity::class.java).apply {
            putExtra("open_module", "planer")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPi = PendingIntent.getActivity(
            context,
            301,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        for (widgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_trilogy_planer)
            views.setTextViewText(R.id.widget_planer_count, countText)
            views.setTextViewText(R.id.widget_planer_list, summary)
            views.setOnClickPendingIntent(R.id.widget_planer_root, openPi)
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }

    companion object {
        fun refreshAll(context: Context) {
            try {
                val mgr = AppWidgetManager.getInstance(context)
                val comp = android.content.ComponentName(context, TrilogyPlanerWidget::class.java)
                val ids = mgr.getAppWidgetIds(comp)
                if (ids.isNotEmpty()) {
                    TrilogyPlanerWidget().onUpdate(context, mgr, ids)
                }
            } catch (_: Exception) {
            }
        }
    }
}
