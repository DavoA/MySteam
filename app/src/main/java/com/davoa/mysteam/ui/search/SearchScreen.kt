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
import kotlinx.coroutines.launch

class SearchVM : ViewModel() {
    val query = MutableStateFlow("")
    var state by mutableStateOf<Load<List<Game>>?>(null)
        private set

    init {
        viewModelScope.launch {
            query.collectLatest { q ->
                if (q.isBlank()) {
                    state = null
                    return@collectLatest
                }
                delay(350)
                state = Load.Loading
                state = try {
                    Load.Ready(Graph.api.search(q.trim()))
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
            }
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
