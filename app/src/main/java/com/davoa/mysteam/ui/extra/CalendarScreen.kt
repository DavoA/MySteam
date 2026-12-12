package com.davoa.mysteam.ui.extra

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.davoa.mysteam.data.SteamEvent
import com.davoa.mysteam.data.SteamEvents
import com.davoa.mysteam.ui.common.ScreenTopBar
import com.davoa.mysteam.ui.common.enterAnim
import com.davoa.mysteam.ui.theme.palette
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayFormat = DateTimeFormatter.ofPattern("d MMMM", Locale("ru"))
private val timeFormat = DateTimeFormatter.ofPattern("d MMMM, HH:mm", Locale("ru"))

@Composable
fun CalendarScreen(nav: NavController) {
    val p = palette
    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            now = ZonedDateTime.now()
        }
    }
    val events = remember(now.toLocalDate()) { SteamEvents.upcoming(now) }
    val sale = remember(now.toLocalDate()) { SteamEvents.nextSale(now) }

    Column(Modifier.fillMaxSize()) {
        ScreenTopBar("Календарь распродаж", onBack = { nav.popBackStack() })
        LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
            if (sale != null) {
                item { SaleCountdown(sale, now) }
            }
            item {
                Text(
                    "Все события начинаются в 10:00 по тихоокеанскому времени (в 22:00 по Еревану).",
                    color = p.textMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                )
            }
            itemsIndexed(events) { i, e -> EventRow(e, now, i) }
            item {
                Text(
                    "Даты — из расписания Steamworks. Осенняя распродажа 2027 пока без даты.",
                    color = p.textMuted,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(20.dp),
                )
            }
        }
    }
}

@Composable
private fun SaleCountdown(e: SteamEvent, now: ZonedDateTime) {
    val p = palette
    val running = now.isAfter(e.startsAt)
    val target = if (running) e.endsAt else e.startsAt
    val left = Duration.between(now, target).coerceAtLeast(Duration.ZERO)
    val days = left.toDays()
    val hours = left.toHours() % 24
    val minutes = left.toMinutes() % 60
    val seconds = left.seconds % 60
    val local = target.withZoneSameInstant(ZoneId.systemDefault())
    Column(
        Modifier
            .enterAnim(0)
            .padding(16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(p.radius + 10.dp))
            .background(Brush.linearGradient(listOf(p.primary.copy(alpha = 0.3f), p.accent.copy(alpha = 0.25f))))
            .border(1.dp, p.primary.copy(alpha = 0.5f), RoundedCornerShape(p.radius + 10.dp))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(e.title, color = p.text, style = MaterialTheme.typography.headlineSmall)
        Text(
            if (running) "Идёт сейчас · закончится ${local.format(timeFormat)}" else "Начнётся ${local.format(timeFormat)}",
            color = p.textMuted,
            fontSize = 13.sp,
        )
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TimeBox(days.toInt(), "дн.")
            TimeBox(hours.toInt(), "ч.")
            TimeBox(minutes.toInt(), "мин.")
            TimeBox(seconds.toInt(), "сек.")
        }
    }
}

@Composable
private fun TimeBox(value: Int, label: String) {
    val p = palette
    Column(
        Modifier
            .clip(RoundedCornerShape(p.radius + 2.dp))
            .background(p.surface)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AnimatedContent(
            targetState = value,
            transitionSpec = { (slideInVertically { -it } + fadeIn()) togetherWith (slideOutVertically { it } + fadeOut()) },
            label = "time",
        ) { v ->
            Text(v.toString().padStart(2, '0'), color = p.text, fontWeight = FontWeight.Black, fontSize = 26.sp)
        }
        Text(label, color = p.textMuted, fontSize = 11.sp)
    }
}

@Composable
private fun EventRow(e: SteamEvent, now: ZonedDateTime, index: Int) {
    val p = palette
    val running = now.isAfter(e.startsAt) && now.isBefore(e.endsAt)
    val daysLeft = Duration.between(now, e.startsAt).toDays()
    Row(
        Modifier
            .enterAnim(index)
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(p.radius + 4.dp))
            .background(p.surface)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(if (e.bigSale) p.accent else p.primary.copy(alpha = 0.6f)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                e.title,
                color = p.text,
                fontWeight = if (e.bigSale) FontWeight.ExtraBold else FontWeight.SemiBold,
                fontSize = if (e.bigSale) 16.sp else 14.sp,
            )
            Text("${e.start.format(dayFormat)} — ${e.end.format(dayFormat)}", color = p.textMuted, fontSize = 12.sp)
        }
        Text(
            when {
                running -> "идёт"
                daysLeft <= 0 -> "завтра"
                else -> "через $daysLeft дн."
            },
            color = if (running) p.accent else p.primary,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
        )
    }
}
