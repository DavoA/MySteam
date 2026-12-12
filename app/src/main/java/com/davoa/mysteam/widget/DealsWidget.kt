package com.davoa.mysteam.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.davoa.mysteam.Graph
import com.davoa.mysteam.MainActivity
import com.davoa.mysteam.R
import com.davoa.mysteam.work.DealsWorker
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Home-screen widget with the biggest discounts from your wishlist. */
class DealsWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        Graph.init(context)
        ids.forEach { manager.updateAppWidget(it, views(context)) }
        if (Graph.prefs.widgetTime() == 0L) DealsWorker.runNow(context)
    }

    override fun onEnabled(context: Context) {
        DealsWorker.runNow(context)
    }

    companion object {
        fun views(context: Context): RemoteViews {
            Graph.init(context)
            val prefs = Graph.prefs
            val deals = prefs.widgetDeals()
            val views = RemoteViews(context.packageName, R.layout.widget_deals)
            val text = when {
                prefs.steamId.value == null -> "Войди в MySteam, чтобы видеть скидки из вишлиста"
                deals.isEmpty() && prefs.widgetTime() == 0L -> "Загружаю…"
                deals.isEmpty() -> "Сейчас в вишлисте нет скидок"
                else -> deals.joinToString("\n") { "-${it.discount}%  ${it.name}  ${it.price}" }
            }
            views.setTextViewText(R.id.widget_list, text)
            val time = prefs.widgetTime()
            views.setTextViewText(
                R.id.widget_time,
                if (time == 0L) "" else "обновлено " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(time)),
            )
            val open = PendingIntent.getActivity(
                context,
                1,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            views.setOnClickPendingIntent(R.id.widget_root, open)
            return views
        }

        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, DealsWidget::class.java))
            ids.forEach { manager.updateAppWidget(it, views(context)) }
        }
    }
}
