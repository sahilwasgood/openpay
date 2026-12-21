package org.openpay.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/** Deliberately dependency-free RemoteViews widget: no Glance, tiny APK. */
class OpenPayWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) {
            val views = RemoteViews(context.packageName, R.layout.widget_openpay)
            val last = try { AppStore(context).loadPayments().firstOrNull() } catch (e: Exception) { null }
            views.setTextViewText(
                R.id.widget_subtitle,
                last?.let { "₹" + NativeCore.formatRupees(it.paise) + " · " + it.state } ?: "Tap to open"
            )
            val intent = Intent(context, MainActivity::class.java)
            val pending = PendingIntent.getActivity(
                context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pending)
            manager.updateAppWidget(id, views)
        }
    }
}
