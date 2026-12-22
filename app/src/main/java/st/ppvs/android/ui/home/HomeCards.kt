package st.ppvs.android.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import st.ppvs.android.data.db.WatchHistoryEntity
import st.ppvs.android.domain.Stream
import st.ppvs.android.domain.StreamCategory
import st.ppvs.android.ui.components.StreamCard

/**
 * Per-category `LazyVerticalGrid` of stream cards, pre-sized from its item
 * count so the parent LazyColumn can measure it fully (fixed-height parent
 * item, non-scrolling child — same pattern as the VOD grid).
 */
@Composable
internal fun CategoryGrid(
    streams: List<Stream>,
    now: Long,
    onStreamClick: (Stream) -> Unit,
    favoriteIds: Set<Long>,
    onFavoriteClick: (Stream) -> Unit,
) {
    // BoxWithConstraints instead of LocalConfiguration (lint
    // ConfigurationScreenWidthHeight, QA-04): size the grid from its own
    // width — the parent LazyColumn item is full-width anyway.
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val screenWidth = maxWidth
        // Mirrors GridCells.Adaptive(170.dp): floor(screen/170) columns, >= 1.
        val columns = (screenWidth.value / 170f).toInt().coerceAtLeast(1)
        val spacing = 12.dp
        val cellWidth = (screenWidth - spacing * (columns - 1) - 32.dp) / columns
        // Row height: 16:9 poster + text block + internal padding.
        val rowHeight = cellWidth * 9f / 16f + 76.dp
        val rowCount = ((streams.size + columns - 1) / columns).coerceAtLeast(1)

        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(spacing),
            verticalArrangement = Arrangement.spacedBy(spacing),
            modifier = Modifier
                .fillMaxWidth()
                .height(rowHeight * rowCount + spacing * (rowCount - 1)),
        ) {
            items(streams, key = { it.id }) { stream ->
                StreamCard(
                    stream = stream,
                    nowMillis = now,
                    onClick = { onStreamClick(stream) },
                    modifier = Modifier.fillMaxWidth(),
                    isFavorite = stream.id in favoriteIds,
                    onFavoriteClick = { onFavoriteClick(stream) },
                )
            }
        }
    }
}

/**
 * Compact "recently watched" card: poster + name, no countdown/live badge
 * (the entry is a watch snapshot, not a live schedule record — a stale
 * "LIVE" chip would misrepresent offline streams). Tapping opens the
 * stream's player by id.
 */
@Composable
internal fun HistoryCard(
    entry: WatchHistoryEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.width(280.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                if (entry.poster != null) {
                    AsyncImage(
                        model = entry.poster,
                        contentDescription = entry.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Text(
                text = entry.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            )
        }
    }
}

/** True when the stream is airing now: always-live, or started and not ended. */
fun Stream.isLiveNow(nowMillis: Long): Boolean {
    val now = nowMillis / 1000
    if (alwaysLive) return true
    if (!hasKnownStart) return false
    val started = startsAt <= now
    val ended = endsAt > 0 && now >= endsAt
    return started && !ended
}

@Composable
internal fun CategoryChips(
    categories: List<StreamCategory>,
    onJump: (Int) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(categories, key = { it.id }) { category ->
            FilterChip(
                selected = false,
                onClick = { onJump(category.id) },
                label = { Text("${category.category} (${category.streams.size})") },
            )
        }
    }
}

@Composable
internal fun SectionHeader(title: String) {
    // Vice City section headers: pink, ExtraBold — the neon signage layer.
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}

@Composable
internal fun EmptyHome(error: String?, onRetry: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(error ?: "Nothing scheduled right now")
            Spacer(Modifier.height(8.dp))
            FilterChip(selected = false, onClick = onRetry, label = { Text("Retry") })
        }
    }
}
