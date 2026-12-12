package com.davoa.mysteam.ui.store

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.davoa.mysteam.Graph
import com.davoa.mysteam.data.Game
import com.davoa.mysteam.data.regionOf
import com.davoa.mysteam.ui.common.*
import com.davoa.mysteam.ui.nav.Routes
import com.davoa.mysteam.ui.theme.palette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class DealsVM : ViewModel() {
    val items = mutableStateListOf<Game>()
    var total by mutableIntStateOf(0)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var maxPrice by mutableStateOf<Int?>(null)
        private set
    var sort by mutableStateOf("Reviews_DESC")
        private set
    var started = false
        private set

    private var offset = 0
    private var end = false
    private var generation = 0

    fun reset(max: Int?, newSort: String) {
        started = true
        maxPrice = max
        sort = newSort
        generation++
        items.clear()
        offset = 0
        end = false
        error = null
        loading = false
        total = 0
        loadMore()
    }

    fun loadMore() {
        if (loading || end) return
        loading = true
        error = null
        val gen = generation
        viewModelScope.launch {
            try {
                val page = Graph.api.deals(maxPrice, offset, sort)
                if (gen != generation) return@launch
                offset += page.raw
                val seen = items.map { it.appId }.toHashSet()
                items.addAll(page.items.filter { seen.add(it.appId) })
                total = page.total
                if (page.raw == 0 || offset >= page.total) end = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (gen == generation) error = friendly(e)
            } finally {
                if (gen == generation) loading = false
            }
        }
    }
}

private val SORTS = listOf(
    "Reviews_DESC" to "Популярные",
    "Price_ASC" to "Сначала дешёвые",
    "Released_DESC" to "Новые",
)

@Composable
fun DealsScreen(nav: NavController) {
    val p = palette
    val cc by Graph.prefs.region.collectAsState()
    val region = regionOf(cc)
    val vm: DealsVM = viewModel(key = "deals-$cc") { DealsVM() }
    LaunchedEffect(vm) {
        if (!vm.started) vm.reset(region.steps[1], "Reviews_DESC")
    }
    val grid = rememberLazyGridState()
    val nearEnd by remember {
        derivedStateOf {
            val last = grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            vm.items.isNotEmpty() && last >= vm.items.size - 6
        }
    }
    LaunchedEffect(nearEnd) { if (nearEnd) vm.loadMore() }

    Column(Modifier.fillMaxSize()) {
        ScreenTopBar("Скидки", onBack = { nav.popBackStack() })
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(region.steps) { step ->
                PillChip("до ${region.money(step)}", vm.maxPrice == step) { vm.reset(step, vm.sort) }
            }
            item { PillChip("Любая цена", vm.maxPrice == null) { vm.reset(null, vm.sort) } }
        }
        Spacer(Modifier.height(8.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(SORTS) { (key, label) ->
                PillChip(label, vm.sort == key) { vm.reset(vm.maxPrice, key) }
            }
        }
        AnimatedContent(
            targetState = vm.total,
            transitionSpec = { (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut()) },
            label = "total",
        ) { total ->
            Text(
                if (total > 0) "Найдено игр: ${formatNumber(total)}" else " ",
                color = p.textMuted,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            )
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            state = grid,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
        ) {
            itemsIndexed(vm.items, key = { _, g -> g.appId }) { i, g ->
                DealCard(g, i % 6, Modifier.animateItem()) {
                    nav.navigate(Routes.game(g.appId, "deal", g.images.firstOrNull()))
                }
            }
            if (vm.loading) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = p.primary)
                    }
                }
            }
            val err = vm.error
            if (err != null) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    ErrorView(err) { vm.loadMore() }
                }
            }
            if (!vm.loading && err == null && vm.items.isEmpty() && vm.started) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        "Ничего не нашлось с такими фильтрами",
                        color = p.textMuted,
                        modifier = Modifier.padding(24.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DealCard(game: Game, index: Int, modifier: Modifier, onClick: () -> Unit) {
    val p = palette
    Column(
        modifier
            .enterAnim(index)
            .bounceClick(onClick),
    ) {
        GameImage(
            game.images,
            Modifier
                .fillMaxWidth()
                .aspectRatio(460f / 215f)
                .sharedImage("img-deal-${game.appId}")
                .clip(RoundedCornerShape(p.radius)),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            game.name,
            color = p.text,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            minLines = 2,
        )
        Spacer(Modifier.height(4.dp))
        PriceTag(game)
    }
}
