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

        val key = prefs.apiKey.value
        // Friends widget
        if (steamId != null && key.isNotBlank()) {
            runCatching {
                val friends = api.friends(steamId, key)
                val online = friends.filter { it.online }
                val lines = online.take(6).joinToString("\n") { f -> if (f.game != null) "🎮 ${f.name} — ${f.game}" else "🟢 ${f.name}" }
                prefs.setWidgetText("friends", "В сети: ${online.size} из ${friends.size}\n$lines")
            }
        }
        com.davoa.mysteam.widget.FriendsWidget.updateAll(applicationContext)
        com.davoa.mysteam.widget.SaleWidget.updateAll(applicationContext)

        // Price history for wishlist games and price alerts
        runCatching {
            val ids = (wishlist.map { it.appId } + prefs.watches.value.map { it.appId }).distinct().take(200)
            if (ids.isNotEmpty()) {
                api.prices(ids).forEach { (id, p) -> Graph.local.recordPrice(id, p.cents, p.currency) }
            }
        }

        val now = System.currentTimeMillis()
        val canPush = canNotify(applicationContext)

        // Discount radar: big discounts on well-reviewed games of your favourite genres
        if (prefs.radar.value && canPush && now - prefs.longValue("radar_time") > 12 * 3600_000L) {
            runCatching {
                val min = prefs.radarMin.value
                val seenRadar = prefs.intMap("radar_seen").toMutableMap()
                val found = prefs.radarTags.value.take(4).flatMap { tag ->
                    runCatching {
                        api.searchAdvanced("", listOf(tag), null, onlySale = true, sort = "Reviews_DESC", start = 0).items
                    }.getOrDefault(emptyList())
                }.distinctBy { it.appId }
                    .filter { it.discount >= min && (it.rating ?: 0) >= 80 && (seenRadar[it.appId] ?: 0) < it.discount }
                    .sortedByDescending { it.discount }
                if (found.isNotEmpty()) {
                    val text = found.take(5).joinToString("\n") { "-${it.discount}%  ${it.name}  ${it.finalPrice.orEmpty()}" }
                    notify(applicationContext, 4001, "Скидочный радар: ${found.size} находок", text)
                }
                found.forEach { seenRadar[it.appId] = it.discount }
                prefs.setIntMap("radar_seen", seenRadar)
                prefs.setLongValue("radar_time", now)
            }
        }

        // A day before the big sale ends: remind about the purchase plan
        runCatching {
            val zNow = java.time.ZonedDateTime.now()
            val sale = com.davoa.mysteam.data.SteamEvents.nextSale(zNow)
            if (sale != null && canPush && zNow.isAfter(sale.startsAt)) {
                val hoursLeft = java.time.Duration.between(zNow, sale.endsAt).toHours()
                val tag = sale.title + sale.start
                if (hoursLeft in 0..30 && prefs.stringValue("sale_reminded") != tag) {
                    val plan = Graph.local.plan.value
                    val planned = wishlist.filter { it.appId in plan && it.discount > 0 }
                    val text = if (planned.isEmpty()) {
                        "Осталось меньше суток — загляни в вишлист, пока скидки не закончились."
                    } else {
                        "В плане покупок ${planned.size} игр со скидкой: " + planned.take(4).joinToString(", ") { it.name }
                    }
                    notify(applicationContext, 4002, "${sale.title} заканчивается", text)
                    prefs.setStringValue("sale_reminded", tag)
                }
            }
        }

        // "Haven't played in a while" — at most once a week, only when the game got news
        if (prefs.idleReminder.value && canPush && steamId != null && key.isNotBlank() &&
            now - prefs.longValue("idle_time") > 6 * 24 * 3600_000L
        ) {
            runCatching {
                val nowSec = now / 1000
                val candidates = api.library(steamId, key).games
                    .filter { it.mine != false && it.minutes >= 120 && it.lastPlayed > 0 }
                    .filter { (nowSec - it.lastPlayed) / 86400 in 30..150 }
                    .sortedByDescending { it.minutes }
                    .take(5)
                for (g in candidates) {
                    val news = runCatching { api.news(g.appId).firstOrNull() }.getOrNull() ?: continue
                    if (news.date > g.lastPlayed) {
                        val days = (nowSec - g.lastPlayed) / 86400
                        notify(
                            applicationContext,
                            4003,
                            "Давно не заходил в ${g.name}",
                            "Ты не запускал игру уже $days дн., а там вышло: ${news.title}",
                        )
                        break
                    }
                }
                prefs.setLongValue("idle_time", now)
            }
        }

        // New free game on Epic
        if (prefs.notifyEpic.value && canPush) {
            runCatching {
                val now2 = Graph.epic.now()
                val seenKey = prefs.stringValue("epic_notified").split("|").toSet()
                val fresh = now2.current.filter { it.id !in seenKey && !it.mystery }
                if (fresh.isNotEmpty()) {
                    val until = fresh.first().end?.atZone(java.time.ZoneId.systemDefault())
                        ?.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM, HH:mm", java.util.Locale("ru")))
                    notify(
                        applicationContext,
                        5001,
                        "Epic раздаёт: " + fresh.joinToString(", ") { it.title },
                        "Бесплатно навсегда, если забрать" + (until?.let { " до $it" } ?: ""),
                    )
                }
                prefs.setStringValue("epic_notified", now2.current.joinToString("|") { it.id })
            }
        }

        // Big updates in the games you play
        if (prefs.notifyNews.value && steamId != null && key.isNotBlank()) {
            runCatching {
                api.recentGames(steamId, key).take(6).forEachIndexed { i, g ->
                    val latest = runCatching { api.news(g.appId).firstOrNull() }.getOrNull() ?: return@forEachIndexed
                    val seen = Graph.local.newsSeen(g.appId)
                    if (seen != 0L && latest.date > seen && DealsWorker.canNotify(applicationContext)) {
                        notify(applicationContext, 3000 + i, "${g.name}: ${latest.title}", latest.text.take(200))
                    }
                    if (latest.date > seen) Graph.local.setNewsSeen(g.appId, latest.date)
                }
            }
        }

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
                .setSmallIcon(R.drawable.ic_launcher_mono)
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
