package com.davoa.mysteam.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.davoa.mysteam.Graph
import com.davoa.mysteam.data.Img
import com.davoa.mysteam.data.Load
import com.davoa.mysteam.ui.common.*
import com.davoa.mysteam.ui.nav.Routes
import com.davoa.mysteam.ui.theme.palette

private enum class Owner(val title: String) {
    ALL("Все"),
    MINE("Мои"),
    FAMILY("От семьи"),
    BACKLOG("В бэклоге"),
}

private enum class LibSort(val title: String) {
    HOURS("Больше часов"),
    RECENT("Недавние"),
    NAME("По алфавиту"),
}

@Composable
fun LibraryScreen(nav: NavController) {
    val p = palette
    val steamId by Graph.prefs.steamId.collectAsState()
    val key by Graph.prefs.apiKey.collectAsState()
    val id = steamId

    Column(Modifier.fillMaxSize()) {
        ScreenTopBar("Библиотека", onBack = { nav.popBackStack() })
        if (id == null || key.isBlank()) {
            Text(
                "Нужны вход и Steam Web API ключ (в настройках).",
                color = p.textMuted,
                modifier = Modifier.padding(24.dp),
            )
            return@Column
        }
        val vm = rememberAsync("library-$id-${key.hashCode()}") { Graph.api.library(id, key) }
        var owner by rememberSaveable { mutableStateOf(Owner.ALL) }
        var query by rememberSaveable { mutableStateOf("") }
        var sort by rememberSaveable { mutableStateOf(LibSort.HOURS) }

        Row(
            Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(p.radius + 8.dp))
                .background(p.surface)
                .border(1.dp, p.outline, RoundedCornerShape(p.radius + 8.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, null, tint = p.primary)
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Text("Найти в библиотеке", color = p.textMuted)
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = p.text),
                    cursorBrush = SolidColor(p.primary),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(LibSort.entries) { option ->
                PillChip(option.title, sort == option) { sort = option }
            }
        }

        when (val s = vm.state) {
            is Load.Loading -> LazyVerticalGrid(
                columns = GridCells.Adaptive(108.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(12) { SkeletonBox(Modifier.fillMaxWidth().aspectRatio(600f / 900f)) }
            }
            is Load.Error -> ErrorView(s.message) { vm.load() }
            is Load.Ready -> {
                val lib = s.data
                val games = remember(lib, query, sort, owner) {
                    val q = query.trim().lowercase()
                    val byOwner = when (owner) {
                        Owner.ALL -> lib.games
                        Owner.MINE -> lib.games.filter { it.mine != false }
                        Owner.FAMILY -> lib.games.filter { it.mine == false }
                        Owner.BACKLOG -> lib.games.filter { it.appId in Graph.local.backlog.value }
                    }
                    val filtered = if (q.isEmpty()) byOwner else byOwner.filter { it.name.lowercase().contains(q) }
                    when (sort) {
                        LibSort.HOURS -> filtered.sortedByDescending { it.minutes }
                        LibSort.RECENT -> filtered.sortedByDescending { it.lastPlayed }
                        LibSort.NAME -> filtered.sortedBy { it.name.lowercase() }
                    }
                }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(108.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding(),
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                            ) {
                                Owner.entries.forEach { o ->
                                    PillChip(o.title, owner == o) { owner = o }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            val note = when {
                                !lib.familyKnown && owner != Owner.ALL ->
                                    "Чтобы отделить игры семьи, войди через кнопку «Войти через Steam» (выйди и войди заново в настройках)."
                                lib.familyKnown && !lib.inFamily && owner == Owner.FAMILY -> "Ты не состоишь в семейной группе Steam."
                                else -> null
                            }
                            if (note != null) {
                                Text(note, color = p.accent, style = MaterialTheme.typography.bodySmall)
                                Spacer(Modifier.height(6.dp))
                            }
                            Text(
                                "Игр: ${games.size}",
                                color = p.textMuted,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                    itemsIndexed(games, key = { _, g -> g.appId }) { i, g ->
                        PortraitCard(g, i % 9, "lib", width = null, modifier = Modifier.animateItem()) {
                            if (g.mine != false && g.minutes > 0) {
                                nav.navigate(Routes.achievements(g.appId))
                            } else {
                                nav.navigate(Routes.game(g.appId, "lib", g.portraitUrls.firstOrNull()))
                            }
                        }
                    }
                }
            }
        }
    }
}
