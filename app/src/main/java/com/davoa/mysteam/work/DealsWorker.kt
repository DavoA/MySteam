package com.davoa.mysteam.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.davoa.mysteam.Graph
import com.davoa.mysteam.MainActivity
import com.davoa.mysteam.R
import com.davoa.mysteam.data.WidgetDeal
import com.davoa.mysteam.widget.DealsWidget
import java.util.concurrent.TimeUnit

/**
 * Runs every few hours: refreshes the widget and sends notifications about new
 * wishlist discounts and price alerts that were hit.
 */
class DealsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        Graph.init(applicationContext)
        val prefs = Graph.prefs
        val api = Graph.api
        val steamId = prefs.steamId.value

        val wishlist = if (steamId != null) {
            runCatching { api.wishlistGames(steamId) }.getOrNull() ?: return Result.retry()
        } else emptyList()
        val onSale = wishlist.filter { it.discount > 0 }.sortedByDescending { it.discount }

        prefs.setWidgetDeals(onSale.take(6).map { WidgetDeal(it.name.ifBlank { "Игра ${it.appId}" }, it.discount, it.finalPrice.orEmpty()) })
        DealsWidget.updateAll(applicationContext)

        if (!prefs.notify.value) return Result.success()

        // New or deeper wishlist discounts
        val seen = prefs.intMap("notified")
        val fresh = onSale.filter { (seen[it.appId] ?: 0) < it.discount && it.name.isNotBlank() }
        if (fresh.isNotEmpty()) {
            val title = if (fresh.size == 1) {
                "Скидка ${fresh[0].discount}% на ${fresh[0].name}"
            } else {
                "Скидки на ${fresh.size} игр из вишлиста"
            }
            val text = fresh.take(5).joinToString("\n") { "-${it.discount}%  ${it.name}  ${it.finalPrice.orEmpty()}" }
            notify(applicationContext, 1001, title, text)
        }
        // Remember current discounts; finished sales drop out so the next sale notifies again
        prefs.setIntMap("notified", onSale.associate { it.appId to it.discount })

        // Price alerts
        val watches = prefs.watches.value
        if (watches.isNotEmpty()) {
            val prices = runCatching { api.prices(watches.map { it.appId }) }.getOrDefault(emptyMap())
            val fired = prefs.intMap("watch_fired").toMutableMap()
            watches.forEachIndexed { i, w ->
                val p = prices[w.appId] ?: return@forEachIndexed
                val cents = p.cents ?: return@forEachIndexed
                val last = fired[w.appId]
                if (cents <= w.maxCents && (last == null || cents < last)) {
                    notify(
                        applicationContext,
                        2000 + i,
                        "${w.name} подешевела",
                        "Сейчас ${p.final ?: "дешевле"} — это не больше твоего порога ${w.label}",
                    )
                    fired[w.appId] = cents
                } else if (cents > w.maxCents) {
                    fired.remove(w.appId)
                }
            }
            prefs.setIntMap("watch_fired", fired)
        }
        return Result.success()
    }

    companion object {
        private const val CHANNEL = "deals"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<DealsWorker>(6, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork("deals", ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun runNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<DealsWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("deals-now", ExistingWorkPolicy.REPLACE, request)
        }

        fun canNotify(context: Context): Boolean =
            Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED

        private fun notify(context: Context, id: Int, title: String, text: String) {
            if (!canNotify(context)) return
            val manager = context.getSystemService(NotificationManager::class.java)
            if (manager.getNotificationChannel(CHANNEL) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(CHANNEL, "Скидки", NotificationManager.IMPORTANCE_DEFAULT),
                )
            }
            val open = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val notification = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(title)
                .setContentText(text.lineSequence().first())
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            try {
                NotificationManagerCompat.from(context).notify(id, notification)
            } catch (_: SecurityException) {
            }
        }
    }
}
