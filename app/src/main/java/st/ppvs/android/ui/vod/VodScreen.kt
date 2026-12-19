package st.ppvs.android.ui.vod

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import st.ppvs.android.domain.Vod

/**
 * VOD tab (`/vods` equivalent): `/api/vods` grouped by category, each
 * category a labeled grid of poster cards.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VodScreen(
    onVodClick: (Vod) -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: VodViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val refreshState = rememberPullToRefreshState()

    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text("VOD") }) },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.loading,
            onRefresh = viewModel::refresh,
            state = refreshState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when {
                state.categories.isEmpty() && state.loading -> LinearProgressIndicator(
                    Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                )

                state.categories.isEmpty() -> Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) { Text(state.error ?: "No VODs available") }

                else -> LazyColumn(
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    state.categories.forEach { category ->
                        if (category.vods.isNotEmpty()) {
                            item(key = "cat-${category.id}") {
                                Text(
                                    category.category,
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                            }
                            item(key = "grid-${category.id}") {
                                // Nested grid sized to content — no nested scrolling.
                                VodGrid(category.vods, onVodClick)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Adaptive grid pre-sized from its item count so the parent LazyColumn can
 * measure it fully (fixed-height parent item, non-scrolling child).
 */
@Composable
private fun VodGrid(vods: List<Vod>, onVodClick: (Vod) -> Unit) {
    // BoxWithConstraints instead of LocalConfiguration (lint
    // ConfigurationScreenWidthHeight, QA-04): size the grid from its own
    // width — the parent LazyColumn item is full-width anyway.
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val screenWidth = maxWidth
        // Mirrors GridCells.Adaptive(160.dp): floor(screen/160) columns, >= 1.
        val columns = (screenWidth.value / 160f).toInt().coerceAtLeast(1)
        val spacing = 12.dp
        val cellWidth = (screenWidth - spacing * (columns - 1) - 32.dp) / columns
        // Row height: 16:9 poster + text block + internal padding.
        val rowHeight = cellWidth * 9f / 16f + 76.dp
        val rowCount = ((vods.size + columns - 1) / columns).coerceAtLeast(1)

        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(spacing),
            verticalArrangement = Arrangement.spacedBy(spacing),
            modifier = Modifier
                .fillMaxWidth()
                .height(rowHeight * rowCount + spacing * (rowCount - 1)),
        ) {
            items(vods, key = { it.id }) { vod ->
                VodCard(vod, onVodClick)
            }
        }
    }
}

@Composable
private fun VodCard(vod: Vod, onVodClick: (Vod) -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onVodClick(vod) },
    ) {
        Column {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)),
            ) {
                AsyncImage(
                    model = vod.poster,
                    contentDescription = vod.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Column(Modifier.padding(10.dp)) {
                Text(
                    vod.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                )
                Text(
                    "${vod.views} views",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}