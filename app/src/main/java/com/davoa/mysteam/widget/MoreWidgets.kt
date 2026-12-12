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
import com.davoa.mysteam.data.SteamEvents
import com.davoa.mysteam.work.DealsWorker
import java.time.Duration
import java.time.ZonedDateTime

private fun openApp(context: Context, code: Int): PendingIntent = PendingIntent.getActivity(
    context,
    code,
    Intent(context, MainActivity::class.java),
    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
)

private fun updateAllOf(context: Context, cls: Class<*>, views: (Context) -> RemoteViews) {
    val manager = AppWidgetManager.getInstance(context)
    manager.getAppWidgetIds(ComponentName(context, cls)).forEach { manager.updateAppWidget(it, views(context)) }
}

/** Countdown to the next big Steam sale. */
class SaleWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, views(context)) }
    }

    companion object {
        fun views(context: Context): RemoteViews {
            val v = RemoteViews(context.packageName, R.layout.widget_sale)
            val now = ZonedDateTime.now()
            val sale = SteamEvents.nextSale(now)
            if (sale == null) {
                v.setTextViewText(R.id.sale_title, "Распродажи")
                v.setTextViewText(R.id.sale_days, "—")
                v.setTextViewText(R.id.sale_caption, "дата пока неизвестна")
            } else {
                val running = now.isAfter(sale.startsAt)
                val days = Duration.between(now, if (running) sale.endsAt else sale.startsAt).toDays()
                v.setTextViewText(R.id.sale_title, sale.title)
                v.setTextViewText(R.id.sale_days, days.toString())
                v.setTextViewText(R.id.sale_caption, if (running) "дн. до конца — уже идёт!" else "дн. до начала")
            }
            v.setOnClickPendingIntent(R.id.widget_root, openApp(context, 2))
            return v
        }

        fun updateAll(context: Context) = updateAllOf(context, SaleWidget::class.java) { views(it) }
    }
}

/** Which friends are online and what they play. */
class FriendsWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, views(context)) }
    }

    override fun onEnabled(context: Context) {
        DealsWorker.runNow(context)
    }

    companion object {
        fun views(context: Context): RemoteViews {
            Graph.init(context)
            val v = RemoteViews(context.packageName, R.layout.widget_friends)
            val text = Graph.prefs.widgetText("friends").ifBlank {
                if (Graph.prefs.apiKey.value.isBlank()) "Нужны вход и API ключ в MySteam" else "Загружаю…"
            }
            v.setTextViewText(R.id.widget_list, text)
            v.setOnClickPendingIntent(R.id.widget_root, openApp(context, 3))
            return v
        }

        fun updateAll(context: Context) = updateAllOf(context, FriendsWidget::class.java) { views(it) }
    }
}
