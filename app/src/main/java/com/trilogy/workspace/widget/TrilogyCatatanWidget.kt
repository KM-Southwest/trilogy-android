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

/**
 * Widget Home Screen khusus Rebound with Pride (Catatan).
 * Menampilkan ringkasan notebook/halaman serta maksimal 3 halaman disematkan / terbaru.
 */
class TrilogyCatatanWidget : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val repo = LocalRepository(context)
        repo.load()
        val notebooks = repo.list("catatan", "notebooks")
        val lockedNbIds = notebooks.filter {
            val v = it.data.opt("is_locked")
            v == true || v == 1 || v == "1" || v.toString().equals("true", true)
        }.map { it.syncId }.toSet()

        val visiblePages = repo.list("catatan", "pages").filter {
            val nbUid = it.data.optString("notebook_uid", "")
            nbUid !in lockedNbIds
        }.sortedWith(
            compareByDescending<com.trilogy.workspace.data.LocalRecord> {
                val p = it.data.opt("is_pinned")
                p == true || p == 1 || p == "1" || p.toString().equals("true", true)
            }.thenByDescending { it.updatedAt }
        )

        val summary = "${notebooks.size} notebook · ${visiblePages.size} halaman"
        val items = visiblePages.take(3).map { p ->
            val pin = p.data.opt("is_pinned")
            val isPin = pin == true || pin == 1 || pin == "1" || pin.toString().equals("true", true)
            (if (isPin) "📌 " else "• ") + p.data.optString("title", "(Tanpa judul)")
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            putExtra("open_module", "catatan")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPi = PendingIntent.getActivity(
            context,
            301,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val quickInboxIntent = Intent(context, MainActivity::class.java).apply {
            putExtra("open_module", "catatan")
            putExtra("open_quick_inbox", true)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val quickInboxPi = PendingIntent.getActivity(
            context,
            302,
            quickInboxIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        for (widgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_trilogy_catatan)
            views.setTextViewText(R.id.widget_catatan_summary, summary)
            views.setTextViewText(R.id.widget_catatan_item1, items.getOrNull(0) ?: "Belum ada catatan")
            views.setTextViewText(R.id.widget_catatan_item2, items.getOrNull(1) ?: "")
            views.setTextViewText(R.id.widget_catatan_item3, items.getOrNull(2) ?: "")
            views.setOnClickPendingIntent(R.id.widget_catatan_root, openPi)
            views.setOnClickPendingIntent(R.id.widget_catatan_quick, quickInboxPi)
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }
}
