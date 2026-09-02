package com.JOSEPH.sportreminder.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.JOSEPH.sportreminder.ui.theme.SynthMuted
import com.JOSEPH.sportreminder.ui.theme.SynthNeonCyan
import com.JOSEPH.sportreminder.ui.theme.SynthSurfaceVariant
import kotlin.math.abs

private val ITEM_HEIGHT = 40.dp

// Picker à molette (défilement + accroche/snap) réutilisé pour "Pour le kiff" (minutes) et les
// 3 molettes de l'écran de report de notification (date/heure/minute, voir
// NotificationActionScreen) : une simple LazyColumn qui s'accroche item par item, l'index affiché
// au centre étant déterminé via layoutInfo (l'item visible le plus proche du centre du
// viewport) plutôt que firstVisibleItemIndex, pour rester exact quel que soit le contentPadding.
@Composable
fun WheelPicker(
    values: List<String>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    visibleItemCount: Int = 3
) {
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = selectedIndex)
    val flingBehavior = rememberSnapFlingBehavior(listState)
    val sidePadding = ITEM_HEIGHT * (visibleItemCount / 2)

    val centeredIndex by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            // viewportSize inclut le contentPadding (sidePadding) mais l'offset des items en est
            // décompté : utiliser viewportSize/2 décale le centre calculé d'un item entier vers le
            // bas par rapport au centre réellement affiché (la molette met en évidence l'item du
            // dessous). viewportStart/EndOffset sont eux exprimés dans le même référentiel que
            // l'offset des items, padding inclus, donc leur milieu est le bon centre.
            val viewportCenter = (info.viewportStartOffset + info.viewportEndOffset) / 2
            info.visibleItemsInfo
                .minByOrNull { abs((it.offset + it.size / 2) - viewportCenter) }
                ?.index
                ?.coerceIn(0, values.lastIndex)
                ?: selectedIndex
        }
    }
    LaunchedEffect(centeredIndex) { onSelectedIndexChange(centeredIndex) }

    Box(
        modifier = modifier.height(ITEM_HEIGHT * visibleItemCount),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(ITEM_HEIGHT)
                .background(SynthSurfaceVariant, RoundedCornerShape(8.dp))
        )
        LazyColumn(
            state = listState,
            flingBehavior = flingBehavior,
            contentPadding = PaddingValues(vertical = sidePadding),
            modifier = Modifier.fillMaxWidth()
        ) {
            itemsIndexed(values) { index, value ->
                val isSelected = index == centeredIndex
                Box(
                    modifier = Modifier.fillMaxWidth().height(ITEM_HEIGHT),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        value,
                        color = if (isSelected) SynthNeonCyan else SynthMuted,
                        fontSize = if (isSelected) 22.sp else 16.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
        }
    }
}
