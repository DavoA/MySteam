package com.davoa.mysteam.ui.more

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.davoa.mysteam.Graph
import com.davoa.mysteam.data.Img
import com.davoa.mysteam.ui.common.GameImage
import com.davoa.mysteam.ui.common.bounceClick
import com.davoa.mysteam.ui.common.enterAnim
import com.davoa.mysteam.ui.theme.palette

/** A game row that only knows the app id: the name comes from the library or the store. */
@Composable
fun AppRow(
    appId: Int,
    index: Int,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: @Composable RowScope.() -> Unit = {},
    onClick: () -> Unit,
) {
    val p = palette
    var name by remember(appId) {
        mutableStateOf(Graph.api.ownedGame(appId)?.name ?: Graph.api.cachedDetails(appId)?.name)
    }
    if (name == null) {
        LaunchedEffect(appId) { name = runCatching { Graph.api.details(appId).name }.getOrNull() ?: "Игра $appId" }
    }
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
            Img.defaults(appId),
            Modifier
                .width(104.dp)
                .aspectRatio(460f / 215f)
                .clip(RoundedCornerShape(p.radius)),
            title = name,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name ?: "…", color = p.text, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, color = p.textMuted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        trailing()
    }
}

@Composable
fun NeedLogin() {
    Text(
        "Нужны вход в Steam и API ключ в настройках.",
        color = palette.textMuted,
        modifier = Modifier.padding(24.dp),
    )
}
