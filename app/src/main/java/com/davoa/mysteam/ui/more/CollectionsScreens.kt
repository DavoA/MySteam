package com.davoa.mysteam.ui.more

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.davoa.mysteam.Graph
import com.davoa.mysteam.data.Backlog
import com.davoa.mysteam.ui.common.*
import com.davoa.mysteam.ui.game.hoursText
import com.davoa.mysteam.ui.nav.Routes
import com.davoa.mysteam.ui.theme.palette

/** Games sorted into "want to play / playing / done / dropped". */
@Composable
fun BacklogScreen(nav: NavController) {
    val p = palette
    val backlog by Graph.local.backlog.collectAsState()
    var tab by rememberSaveable { mutableStateOf(Backlog.WANT) }
    val list = backlog.filterValues { it == tab }.keys.toList()
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar("Бэклог", onBack = { nav.popBackStack() })
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(Backlog.entries) { b ->
                PillChip("${b.title} · ${backlog.count { it.value == b }}", tab == b) { tab = b }
            }
        }
        val total = backlog.size
        if (total > 0) {
            val done = backlog.count { it.value == Backlog.DONE }
            Text(
                "Пройдено $done из $total отмеченных",
                color = p.textMuted,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            )
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
            itemsIndexed(list, key = { _, id -> id }) { i, id ->
                val minutes = Graph.api.ownedGame(id)?.minutes
                AppRow(
                    id,
                    i,
                    Modifier.animateItem(),
                    subtitle = minutes?.let { if (it == 0) "не запускал" else "наиграно ${hoursText(it)}" },
                ) { nav.navigate(Routes.game(id, "bl", null)) }
            }
            if (list.isEmpty()) {
                item {
                    Text(
                        "Пусто. Статус ставится на странице игры кнопкой «Статус».",
                        color = p.textMuted,
                        modifier = Modifier.padding(24.dp),
                    )
                }
            }
        }
    }
}

/** Your own shelves of games. */
@Composable
fun ShelvesScreen(nav: NavController) {
    val p = palette
    val shelves by Graph.local.shelves.collectAsState()
    var create by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar("Полки", onBack = { nav.popBackStack() }) {
            RoundIconButton(Icons.Rounded.Add) { create = true }
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
            itemsIndexed(shelves, key = { _, s -> s.id }) { i, s ->
                Row(
                    Modifier
                        .animateItem()
                        .enterAnim(i)
                        .bounceClick { nav.navigate(Routes.shelf(s.id)) }
                        .padding(horizontal = 16.dp, vertical = 5.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(p.radius + 4.dp))
                        .background(p.surface)
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Bookmark, null, tint = p.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.name, color = p.text, fontWeight = FontWeight.Bold)
                        Text("игр: ${s.appIds.size}", color = p.textMuted, fontSize = 12.sp)
                    }
                    Icon(
                        Icons.Rounded.Delete,
                        null,
                        tint = p.textMuted,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { Graph.local.deleteShelf(s.id) }
                            .padding(6.dp),
                    )
                }
            }
            if (shelves.isEmpty()) {
                item {
                    Text(
                        "Полок пока нет. Создай, например, «Кооп с друзьями» или «На вечер», а игры добавляй со страницы игры.",
                        color = p.textMuted,
                        modifier = Modifier.padding(24.dp),
                    )
                }
            }
        }
    }
    if (create) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { create = false },
            containerColor = p.surface,
            title = { Text("Новая полка", color = p.text) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                )
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    Graph.local.addShelf(name.trim())
                    create = false
                }) { Text("Создать", color = p.primary) }
            },
            dismissButton = { TextButton(onClick = { create = false }) { Text("Отмена", color = p.textMuted) } },
        )
    }
}

@Composable
fun ShelfScreen(nav: NavController, shelfId: Long) {
    val p = palette
    val shelves by Graph.local.shelves.collectAsState()
    val shelf = shelves.firstOrNull { it.id == shelfId }
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(shelf?.name ?: "Полка", onBack = { nav.popBackStack() })
        if (shelf == null) return@Column
        LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
            itemsIndexed(shelf.appIds, key = { _, id -> id }) { i, id ->
                AppRow(
                    id,
                    i,
                    Modifier.animateItem(),
                    trailing = {
                        Icon(
                            Icons.Rounded.Delete,
                            null,
                            tint = p.textMuted,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { Graph.local.toggleOnShelf(shelf.id, id) }
                                .padding(6.dp),
                        )
                    },
                ) { nav.navigate(Routes.game(id, "shelf", null)) }
            }
            if (shelf.appIds.isEmpty()) {
                item { Text("Полка пустая. Добавляй игры с их страниц.", color = p.textMuted, modifier = Modifier.padding(24.dp)) }
            }
        }
    }
}
