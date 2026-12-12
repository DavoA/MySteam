package com.davoa.mysteam.ui.search

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.ui.unit.sp
import com.davoa.mysteam.data.regionOf
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardActions
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.davoa.mysteam.Graph
import com.davoa.mysteam.data.Game
import com.davoa.mysteam.data.Load
import com.davoa.mysteam.ui.common.*
import com.davoa.mysteam.ui.nav.Routes
import com.davoa.mysteam.ui.theme.palette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Store tags for the filter sheet (Steam tag ids). */
val SEARCH_TAGS = listOf(
    19 to "Экшен", 21 to "Приключения", 122 to "RPG", 9 to "Стратегия", 599 to "Симулятор",
    1774 to "Шутер", 1695 to "Открытый мир", 1662 to "Выживание", 1667 to "Хоррор", 1716 to "Рогалик",
    29482 to "Соулслайк", 1742 to "Сюжетная", 3859 to "Мультиплеер", 1685 to "Кооператив",
    1625 to "Платформер", 1664 to "Головоломка", 699 to "Гонки", 701 to "Спорт", 4085 to "Аниме",
    3964 to "Пиксельная графика", 492 to "Инди", 597 to "Казуальная", 113 to "Бесплатная",
)

val SEARCH_SORTS = listOf(
    "" to "По релевантности",
    "Reviews_DESC" to "По отзывам",
    "Price_ASC" to "Сначала дешёвые",
    "Released_DESC" to "Новые",
)

data class SearchFilters(
    val tags: Set<Int> = emptySet(),
    val maxPrice: Int? = null,
    val onlySale: Boolean = false,
    val sort: String = "",
) {
    val active: Boolean get() = tags.isNotEmpty() || maxPrice != null || onlySale || sort.isNotEmpty()
    val count: Int get() = tags.size + (if (maxPrice != null) 1 else 0) + (if (onlySale) 1 else 0) + (if (sort.isNotEmpty()) 1 else 0)
}

class SearchVM : ViewModel() {
    val query = MutableStateFlow("")
    val filters = MutableStateFlow(SearchFilters())
    var state by mutableStateOf<Load<List<Game>>?>(null)
        private set
    var total by mutableIntStateOf(0)
        private set

    init {
        viewModelScope.launch {
            combine(query, filters) { q, f -> q to f }.collectLatest { (q, f) ->
                if (q.isBlank() && !f.active) {
                    state = null
                    return@collectLatest
                }
                delay(350)
                state = Load.Loading
                state = try {
                    if (f.active) {
                        val page = Graph.api.searchAdvanced(q.trim(), f.tags.toList(), f.maxPrice, f.onlySale, f.sort, 0)
                        total = page.total
                        Load.Ready(page.items)
                    } else {
                        val list = Graph.api.search(q.trim())
                        total = list.size
                        Load.Ready(list)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Load.Error(friendly(e))
                }
            }
        }
    }
}

@Composable
fun SearchScreen(nav: NavController) {
    val p = palette
    val vm: SearchVM = viewModel()
    val query by vm.query.collectAsState()
    val filters by vm.filters.collectAsState()
    var sheet by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val voice = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val said = result.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!said.isNullOrBlank()) vm.query.value = said
    }
    // Point the camera at a box, poster or screen — the title is read with on-device text recognition
    val camera = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.TakePicturePreview(),
    ) { bitmap ->
        if (bitmap != null) {
            com.davoa.mysteam.ui.search.TitleScanner.read(bitmap) { title ->
                if (title.isNullOrBlank()) {
                    android.widget.Toast.makeText(context, "Не смог прочитать название — попробуй ближе", android.widget.Toast.LENGTH_SHORT).show()
                } else {
                    vm.query.value = title
                }
            }
        }
    }
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    Column(Modifier.fillMaxSize()) {
        Text(
            "Поиск",
            style = MaterialTheme.typography.headlineLarge,
            color = p.text,
            modifier = Modifier
                .statusBarsPadding()
                .padding(start = 20.dp, top = 16.dp, bottom = 12.dp),
        )
        Row(
            Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(p.radius + 8.dp))
                .background(p.surface)
                .border(1.dp, p.outline, RoundedCornerShape(p.radius + 8.dp))
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, null, tint = p.primary)
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text("Название игры…", color = p.textMuted, style = MaterialTheme.typography.bodyLarge)
                }
                BasicTextField(
                    value = query,
                    onValueChange = { vm.query.value = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = p.text),
                    cursorBrush = SolidColor(p.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focus),
                )
            }
            if (query.isNotEmpty()) {
                Icon(
                    Icons.Rounded.Close,
                    null,
                    tint = p.textMuted,
                    modifier = Modifier.bounceClick { vm.query.value = "" },
                )
                Spacer(Modifier.width(10.dp))
            }
            Icon(
                Icons.Rounded.Mic,
                "Голосовой поиск",
                tint = p.textMuted,
                modifier = Modifier
                    .bounceClick {
                        val intent = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(
                                android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
                            )
                            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
                            putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Скажи название игры")
                        }
                        runCatching { voice.launch(intent) }.onFailure {
                            android.widget.Toast.makeText(context, "Голосовой ввод недоступен на телефоне", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                    .padding(horizontal = 4.dp),
            )
            Icon(
                Icons.Rounded.PhotoCamera,
                "Сканировать название",
                tint = p.textMuted,
                modifier = Modifier
                    .bounceClick {
                        runCatching { camera.launch(null) }.onFailure {
                            android.widget.Toast.makeText(context, "Нет приложения камеры", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                    .padding(horizontal = 6.dp),
            )
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier
                    .bounceClick { sheet = true }
                    .clip(CircleShape)
                    .background(if (filters.active) p.primary else p.surfaceHi)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Tune, null, tint = if (filters.active) p.onPrimary else p.text, modifier = Modifier.size(18.dp))
                    if (filters.active) {
                        Spacer(Modifier.width(4.dp))
                        Text("${filters.count}", color = p.onPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }
        if (filters.active) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (filters.onlySale) item { PillChip("Со скидкой", true) { vm.filters.value = filters.copy(onlySale = false) } }
                filters.maxPrice?.let { mp -> item { PillChip("до ${regionOf(Graph.prefs.region.value).money(mp)}", true) { vm.filters.value = filters.copy(maxPrice = null) } } }
                items(filters.tags.toList()) { t ->
                    PillChip(SEARCH_TAGS.firstOrNull { it.first == t }?.second ?: "#$t", true) {
                        vm.filters.value = filters.copy(tags = filters.tags - t)
                    }
                }
                item { PillChip("Сбросить", false) { vm.filters.value = SearchFilters() } }
            }
        }

        if (sheet) {
            FilterSheet(filters, onChange = { vm.filters.value = it }, onDismiss = { sheet = false })
        }
        AnimatedContent(
            targetState = vm.state,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
            contentKey = { it?.javaClass },
            label = "search",
            modifier = Modifier.fillMaxSize(),
        ) { state ->
            when (state) {
                null -> SearchHint()
                is Load.Loading -> Box(Modifier.fillMaxSize().padding(top = 60.dp), contentAlignment = Alignment.TopCenter) {
                    CircularProgressIndicator(color = p.primary)
                }
                is Load.Error -> ErrorView(state.message) { vm.query.value = vm.query.value.trim() + " " }
                is Load.Ready -> {
                    if (state.data.isEmpty()) {
                        Text(
                            "Ничего не найдено",
                            color = p.textMuted,
                            modifier = Modifier.padding(24.dp),
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(top = 12.dp, bottom = 120.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            itemsIndexed(state.data, key = { _, g -> g.appId }) { i, g ->
                                SearchRow(g, i, Modifier.animateItem()) {
                                    focusManager.clearFocus()
                                    nav.navigate(Routes.game(g.appId, "search", g.images.firstOrNull()))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun FilterSheet(filters: SearchFilters, onChange: (SearchFilters) -> Unit, onDismiss: () -> Unit) {
    val p = palette
    val region = regionOf(Graph.prefs.region.value)
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = p.surface) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
        ) {
            Text("Фильтры", color = p.text, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(16.dp))
            Text("Цена", color = p.textMuted, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PillChip("Любая", filters.maxPrice == null) { onChange(filters.copy(maxPrice = null)) }
                region.steps.forEach { step ->
                    PillChip("до ${region.money(step)}", filters.maxPrice == step) { onChange(filters.copy(maxPrice = step)) }
                }
                PillChip("Только со скидкой", filters.onlySale, Icons.Rounded.LocalOffer) { onChange(filters.copy(onlySale = !filters.onlySale)) }
            }
            Spacer(Modifier.height(18.dp))
            Text("Сортировка", color = p.textMuted, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SEARCH_SORTS.forEach { (key, label) ->
                    PillChip(label, filters.sort == key) { onChange(filters.copy(sort = key)) }
                }
            }
            Spacer(Modifier.height(18.dp))
            Text("Жанры и метки", color = p.textMuted, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SEARCH_TAGS.forEach { (id, label) ->
                    val on = id in filters.tags
                    PillChip(label, on) { onChange(filters.copy(tags = if (on) filters.tags - id else filters.tags + id)) }
                }
            }
            Spacer(Modifier.height(20.dp))
            PillChip("Сбросить всё", false) { onChange(SearchFilters()) }
        }
    }
}

@Composable
private fun SearchHint() {
    val p = palette
    val t = rememberInfiniteTransition(label = "hint")
    val bob = t.animateFloat(
        initialValue = -8f,
        targetValue = 8f,
        animationSpec = infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bob",
    )
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 80.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Rounded.SportsEsports,
            null,
            tint = p.primary,
            modifier = Modifier
                .size(72.dp)
                .graphicsLayer {
                    translationY = bob.value
                    rotationZ = bob.value * 0.8f
                },
        )
        Spacer(Modifier.height(16.dp))
        Text("Найди любую игру в Steam", color = p.text, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text("или открой фильтры — жанры, цена, скидки", color = p.textMuted, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(4.dp))
        Text("Цены сразу для твоего региона", color = p.textMuted, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun SearchRow(game: Game, index: Int, modifier: Modifier, onClick: () -> Unit) {
    val p = palette
    Row(
        modifier
            .enterAnim(index)
            .bounceClick(onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(p.radius + 4.dp))
            .background(p.surface)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GameImage(
            game.images,
            Modifier
                .width(132.dp)
                .aspectRatio(460f / 215f)
                .sharedImage("img-search-${game.appId}")
                .clip(RoundedCornerShape(p.radius)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                game.name,
                color = p.text,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            PriceTag(game)
        }
    }
}
