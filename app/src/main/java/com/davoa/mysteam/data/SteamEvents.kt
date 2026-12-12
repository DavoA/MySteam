package com.davoa.mysteam.data

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** Steam sales and fests, from Steamworks "Upcoming events". They start at 10:00 Pacific time. */
data class SteamEvent(val title: String, val start: LocalDate, val end: LocalDate, val bigSale: Boolean) {
    val startsAt: ZonedDateTime get() = start.atTime(10, 0).atZone(PT)
    val endsAt: ZonedDateTime get() = end.atTime(10, 0).atZone(PT)

    companion object {
        val PT: ZoneId = ZoneId.of("America/Los_Angeles")
    }
}

object SteamEvents {
    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)

    val all = listOf(
        SteamEvent("Зимняя распродажа", d(2026, 12, 17), d(2027, 1, 4), true),
        SteamEvent("Фестиваль настольных компаньонов", d(2027, 1, 14), d(2027, 1, 18), false),
        SteamEvent("Фестиваль симуляторов магазина", d(2027, 1, 25), d(2027, 2, 1), false),
        SteamEvent("Фестиваль овец", d(2027, 2, 4), d(2027, 2, 8), false),
        SteamEvent("Фестиваль кооператива на одном экране", d(2027, 2, 8), d(2027, 2, 15), false),
        SteamEvent("Steam Next Fest", d(2027, 2, 22), d(2027, 3, 1), false),
        SteamEvent("Фестиваль ритм-игр", d(2027, 3, 8), d(2027, 3, 15), false),
        SteamEvent("Весенняя распродажа", d(2027, 3, 18), d(2027, 3, 25), true),
        SteamEvent("Динозавры против роботов", d(2027, 3, 29), d(2027, 4, 5), false),
        SteamEvent("Фестиваль гонок", d(2027, 4, 12), d(2027, 4, 19), false),
        SteamEvent("Фестиваль ведьм", d(2027, 4, 22), d(2027, 4, 26), false),
        SteamEvent("Фестиваль файтингов", d(2027, 4, 26), d(2027, 5, 3), false),
        SteamEvent("Фестиваль стратегий в реальном времени", d(2027, 5, 10), d(2027, 5, 17), false),
        SteamEvent("Фестиваль альпинизма", d(2027, 5, 31), d(2027, 6, 3), false),
        SteamEvent("Steam Next Fest", d(2027, 6, 14), d(2027, 6, 21), false),
        SteamEvent("Летняя распродажа", d(2027, 6, 24), d(2027, 7, 8), true),
    )

    fun upcoming(now: ZonedDateTime = ZonedDateTime.now()): List<SteamEvent> =
        all.filter { it.endsAt.isAfter(now) }

    /** The current or next big sale. */
    fun nextSale(now: ZonedDateTime = ZonedDateTime.now()): SteamEvent? =
        upcoming(now).firstOrNull { it.bigSale }
}
