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

class TrilogyHomeWidget : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val repo = LocalRepository(context)
        repo.load()
        val plans = repo.list("planer", "plans").filter {
            val s = it.data.optString("status", "")
            s != "Selesai" && s != "Batal"
        }
        val summary = if (plans.isEmpty()) {
            "Tidak ada tugas aktif. Siap santai atau tambah rencana baru!"
        } else {
            val preview = plans.take(2).joinToString("\n") {
                "• ${it.data.optString("name", "Rencana")}"
            }
            "${plans.size} tugas aktif:\n$preview"
        }

        for (widgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_trilogy_home)
            views.setTextViewText(R.id.widget_summary, summary)
            views.setOnClickPendingIntent(R.id.btn_widget_plan, launchIntent(context, "planer", 101))
            views.setOnClickPendingIntent(R.id.btn_widget_tx, launchIntent(context, "keuangan", 102))
            views.setOnClickPendingIntent(R.id.btn_widget_note, launchIntent(context, "catatan", 103))
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }

    private fun launchIntent(context: Context, moduleKey: String, reqCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra("open_module", moduleKey)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
