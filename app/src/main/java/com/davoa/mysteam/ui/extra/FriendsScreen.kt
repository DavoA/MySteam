package com.davoa.mysteam.ui.extra

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.davoa.mysteam.Graph
import com.davoa.mysteam.data.AchievementPair
import com.davoa.mysteam.data.CommonGame
import com.davoa.mysteam.data.Friend
import com.davoa.mysteam.data.Img
import com.davoa.mysteam.data.Load
import com.davoa.mysteam.ui.common.*
import com.davoa.mysteam.ui.game.hoursText
import com.davoa.mysteam.ui.nav.Routes
import com.davoa.mysteam.ui.theme.palette

private val IN_GAME = Color(0xFF90BA3C)

@Composable
private fun friendColor(f: Friend): Color = when {
    f.game != null -> IN_GAME
    f.online -> palette.primary
    else -> palette.textMuted
}

private fun friendStatus(f: Friend): String = when {
    f.game != null -> "Играет в ${f.game}"
    f.state == 1 -> "В сети"
    f.state == 2 -> "Занят"
    f.state == 3 || f.state == 4 -> "Отошёл"
    f.state != 0 -> "В сети"
    else -> "Не в сети"
}

@Composable
private fun NeedKey(p: com.davoa.mysteam.ui.theme.Palette) {
    Text(
        "Нужны вход в Steam и API ключ в настройках. Список друзей должен быть открыт в настройках приватности.",
        color = p.textMuted,
        modifier = Modifier.padding(24.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FriendsScreen(nav: NavController) {
    val p = palette
    val steamId by Graph.prefs.steamId.collectAsState()
    val key by Graph.prefs.apiKey.collectAsState()
    val id = steamId
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar("Друзья", onBack = { nav.popBackStack() })
        if (id == null || key.isBlank()) {
            NeedKey(p)
            return@Column
        }
        val vm = rememberAsync("friends-$id-${key.hashCode()}") { Graph.api.friends(id, key) }
        PullToRefreshBox(isRefreshing = vm.refreshing, onRefresh = { vm.load(refresh = true) }, modifier = Modifier.fillMaxSize()) {
            when (val s = vm.state) {
                is Load.Loading -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    repeat(7) { SkeletonBox(Modifier.fillMaxWidth().height(68.dp)) }
                }
                is Load.Error -> ErrorView(s.message) { vm.load() }
                is Load.Ready -> {
                    val list = s.data
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) {
                        item {
                            Text(
                                "В сети: ${list.count { it.online }} из ${list.size}",
                                color = p.textMuted,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                            )
                        }
                        itemsIndexed(list, key = { _, f -> f.steamId }) { i, f ->
                            FriendRow(f, i % 12, Modifier.animateItem()) { nav.navigate(Routes.friend(f.steamId)) }
                        }
                        if (list.isEmpty()) {
                            item { Text("Список друзей пуст или скрыт.", color = p.textMuted, modifier = Modifier.padding(24.dp)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FriendRow(f: Friend, index: Int, modifier: Modifier, onClick: () -> Unit) {
    val p = palette
    val color = friendColor(f)
    Row(
        modifier
            .enterAnim(index)
            .bounceClick(onClick)
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(p.radius + 4.dp))
            .background(p.surface)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = f.avatar,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .border(2.dp, color, CircleShape)
                .background(p.surfaceHi),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(f.name, color = p.text, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(friendStatus(f), color = color, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ------------------------------------------------------------ friend page

@Composable
fun FriendScreen(nav: NavController, friendId: String) {
    val p = palette
    val steamId by Graph.prefs.steamId.collectAsState()
    val key by Graph.prefs.apiKey.collectAsState()
    val id = steamId
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar("Сравнение", onBack = { nav.popBackStack() })
        if (id == null || key.isBlank()) {
            NeedKey(p)
            return@Column
        }
        val vm = rememberAsync("cmp-$friendId-${key.hashCode()}") { Graph.api.friendCompare(id, friendId, key) }
        when (val s = vm.state) {
            is Load.Loading -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SkeletonBox(Modifier.fillMaxWidth().height(150.dp))
                repeat(5) { SkeletonBox(Modifier.fillMaxWidth().height(64.dp)) }
            }
            is Load.Error -> ErrorView(s.message) { vm.load() }
            is Load.Ready -> {
                val c = s.data
                var sortByTheirs by rememberSaveable { mutableStateOf(false) }
                val common = remember(c, sortByTheirs) {
                    if (sortByTheirs) c.common.sortedByDescending { it.theirMinutes } else c.common
                }
                val maxMinutes = remember(c) { c.common.maxOfOrNull { maxOf(it.myMinutes, it.theirMinutes) }?.coerceAtLeast(1) ?: 1 }
                LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
                    item {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .enterAnim(0)
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            AsyncImage(
                                model = c.friend.avatar,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(96.dp)
                                    .clip(CircleShape)
                                    .border(3.dp, friendColor(c.friend), CircleShape),
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(c.friend.name, color = p.text, style = MaterialTheme.typography.headlineSmall)
                            Text(friendStatus(c.friend), color = friendColor(c.friend), fontSize = 13.sp)
                        }
                    }
                    if (c.theirsPrivate) {
                        item {
                            Text(
                                "Библиотека друга скрыта настройками приватности — сравнить игры не получится.",
                                color = p.textMuted,
                                modifier = Modifier.padding(20.dp),
                            )
                        }
                    } else {
                        item {
                            Row(
                                Modifier
                                    .padding(horizontal = 16.dp)
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                MiniStat("${countUp(c.common.size)}", "общих игр", Modifier.weight(1f))
                                MiniStat("${countUp(c.onlyMine)}", "только у тебя", Modifier.weight(1f))
                                MiniStat("${countUp(c.onlyTheirs)}", "только у друга", Modifier.weight(1f))
                            }
                        }
                        item {
                            val cw = rememberAsync("cw-$friendId") { Graph.api.commonWishlist(id, friendId) }
                            val both = (cw.state as? Load.Ready)?.data.orEmpty()
                            if (both.isNotEmpty()) {
                                Column {
                                    SectionHeader("Хотите оба · ${both.size}")
                                    Text(
                                        "Игры из ваших вишлистов — можно взять вместе на распродаже",
                                        color = p.textMuted,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 8.dp),
                                    )
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        itemsIndexed(both, key = { _, g -> g.appId }) { i, g ->
                                            GameCapsule(g, "cw", i, width = 200.dp) {
                                                nav.navigate(Routes.game(g.appId, "cw", g.images.firstOrNull()))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            Column {
                                SectionHeader("Общие игры")
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    item { PillChip("Больше у вас обоих", !sortByTheirs) { sortByTheirs = false } }
                                    item { PillChip("Больше у друга", sortByTheirs) { sortByTheirs = true } }
                                }
                                Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                                    Legend(p.primary, "ты")
                                    Spacer(Modifier.width(14.dp))
                                    Legend(p.accent, c.friend.name)
                                }
                            }
                        }
                        itemsIndexed(common, key = { _, g -> g.appId }) { i, g ->
                            CommonRow(g, maxMinutes, i % 12, Modifier.animateItem()) {
                                nav.navigate(Routes.compareAchievements(friendId, g.appId))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Legend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(label, color = palette.textMuted, fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
private fun MiniStat(value: String, label: String, modifier: Modifier) {
    val p = palette
    Column(
        modifier
            .clip(RoundedCornerShape(p.radius + 4.dp))
            .background(p.surface)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, color = p.text, fontWeight = FontWeight.Black, fontSize = 20.sp)
        Text(label, color = p.textMuted, fontSize = 11.sp)
    }
}

@Composable
private fun CommonRow(g: CommonGame, maxMinutes: Int, index: Int, modifier: Modifier, onClick: () -> Unit) {
    val p = palette
    val mine by animateFloatAsState(g.myMinutes / maxMinutes.toFloat(), tween(800), label = "mine")
    val theirs by animateFloatAsState(g.theirMinutes / maxMinutes.toFloat(), tween(800), label = "theirs")
    Row(
        modifier
            .enterAnim(index)
            .bounceClick(onClick)
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(p.radius + 4.dp))
            .background(p.surface)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GameImage(
            listOf(Img.header(g.appId), Img.headerOld(g.appId)),
            Modifier
                .width(96.dp)
                .aspectRatio(460f / 215f)
                .clip(RoundedCornerShape(p.radius)),
            title = g.name,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(g.name, color = p.text, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            HoursBar(mine, hoursText(g.myMinutes), p.primary)
            Spacer(Modifier.height(3.dp))
            HoursBar(theirs, hoursText(g.theirMinutes), p.accent)
        }
    }
}

@Composable
private fun HoursBar(fraction: Float, label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .weight(1f)
                .height(6.dp)
                .clip(CircleShape)
                .background(palette.surfaceHi),
        ) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .clip(CircleShape)
                    .background(color),
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(label, color = palette.textMuted, fontSize = 10.sp, modifier = Modifier.width(56.dp), maxLines = 1)
    }
}

// --------------------------------------------- achievements, you vs friend

@Composable
fun CompareAchievementsScreen(nav: NavController, friendId: String, appId: Int) {
    val p = palette
    val steamId by Graph.prefs.steamId.collectAsState()
    val key by Graph.prefs.apiKey.collectAsState()
    val id = steamId
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(Graph.api.ownedGame(appId)?.name ?: "Достижения", onBack = { nav.popBackStack() })
        if (id == null || key.isBlank()) {
            NeedKey(p)
            return@Column
        }
        val vm = rememberAsync("cmpach-$friendId-$appId-${key.hashCode()}") {
            Graph.api.compareAchievements(id, friendId, key, appId)
        }
        when (val s = vm.state) {
            is Load.Loading -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(7) { SkeletonBox(Modifier.fillMaxWidth().height(64.dp)) }
            }
            is Load.Error -> ErrorView(s.message) { vm.load() }
            is Load.Ready -> {
                val list = s.data
                if (list.isEmpty()) {
                    Text("У этой игры нет достижений", color = p.textMuted, modifier = Modifier.padding(24.dp))
                    return@Column
                }
                val mine = list.count { it.achievement.achieved }
                val theirs = list.count { it.theirs == true }
                val hidden = list.all { it.theirs == null }
                LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
                    item {
                        Row(
                            Modifier
                                .padding(16.dp)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            MiniStat("$mine / ${list.size}", "у тебя", Modifier.weight(1f))
                            MiniStat(if (hidden) "скрыто" else "$theirs / ${list.size}", "у друга", Modifier.weight(1f))
                        }
                    }
                    itemsIndexed(
                        list.sortedByDescending { (if (it.achievement.achieved) 1 else 0) + (if (it.theirs == true) 1 else 0) },
                        key = { _, a -> a.achievement.apiName },
                    ) { i, a -> PairRow(a, i % 12) }
                }
            }
        }
    }
}

@Composable
private fun PairRow(a: AchievementPair, index: Int) {
    val p = palette
    val ach = a.achievement
    Row(
        Modifier
            .enterAnim(index)
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(p.radius + 4.dp))
            .background(p.surface)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = if (ach.achieved || a.theirs == true) ach.icon else ach.iconGray.ifBlank { ach.icon },
            contentDescription = null,
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(p.radius))
                .background(p.surfaceHi),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(ach.name, color = p.text, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (ach.description.isNotBlank()) {
                Text(ach.description, color = p.textMuted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Check(ach.achieved, p.primary)
        Spacer(Modifier.width(8.dp))
        Check(a.theirs == true, p.accent)
    }
}

@Composable
private fun Check(done: Boolean, color: Color) {
    Icon(
        if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
        null,
        tint = if (done) color else palette.outline,
        modifier = Modifier.size(24.dp),
    )
}
