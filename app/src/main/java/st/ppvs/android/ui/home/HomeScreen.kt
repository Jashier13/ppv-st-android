package st.ppvs.android.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material3.TextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import st.ppvs.android.data.db.WatchHistoryEntity
import st.ppvs.android.domain.Stream
import st.ppvs.android.domain.StreamCategory
import st.ppvs.android.ui.components.StreamCard
import st.ppvs.android.ui.streams.StreamsViewModel

/** One row of the home LazyColumn; categories carry their API id for jump chips. */
private sealed interface HomeSection {
    data object CacheBanner : HomeSection
    data class ErrorBanner(val message: String) : HomeSection
    data object Chips : HomeSection
    data object RecentlyWatchedHeader : HomeSection
    data class RecentlyWatchedRow(val entries: List<WatchHistoryEntity>) : HomeSection
    data object HeroHeader : HomeSection
    data object HeroRow : HomeSection
    data class CategoryHeader(val category: StreamCategory) : HomeSection
    data class CategoryGrid(val category: StreamCategory) : HomeSection
}

/**
 * Home screen (`ppv-st-research.md` §4/§7): category jump chips (API ids) →
 * "Live now" hero → per-category `LazyVerticalGrid`s of stream cards.
 * Pull-to-refresh re-fetches `/api/streams`; offline fallback is the Room
 * cache (StreamsViewModel keeps the cached schedule visible when the network
 * fails).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onStreamClick: (Stream) -> Unit,
    onStreamsClick: () -> Unit,
    modifier: Modifier = Modifier,
    onMultiviewClick: () -> Unit = {},
    onRequestClick: () -> Unit = {},
    viewModel: StreamsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Ticking clock so countdown chips update without a full recompose storm.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }

    val schedule = state.schedule
    val refreshState = rememberPullToRefreshState()
    val listState = remember { LazyListState() }
    val scope = rememberCoroutineScope()

    // Build the section list here so jump chips can resolve category id → index.
    val liveNow = schedule?.categories
        ?.flatMap { it.streams }
        ?.filter { it.isLiveNow(now) }
        .orEmpty()
    val sections = remember(schedule, state.error, liveNow, state.recentlyWatched) {
        buildList {
            if (schedule?.fromCache == true) add(HomeSection.CacheBanner)
            state.error?.let { add(HomeSection.ErrorBanner(it)) }
            add(HomeSection.Chips)
            if (state.recentlyWatched.isNotEmpty()) {
                add(HomeSection.RecentlyWatchedHeader)
                add(HomeSection.RecentlyWatchedRow(state.recentlyWatched))
            }
            if (liveNow.isNotEmpty()) {
                add(HomeSection.HeroHeader)
                add(HomeSection.HeroRow)
            }
            schedule?.categories?.forEach { category ->
                if (category.streams.isNotEmpty()) {
                    add(HomeSection.CategoryHeader(category))
                    add(HomeSection.CategoryGrid(category))
                }
            }
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("ppv.st") },
                actions = {
                    IconButton(onClick = onMultiviewClick) {
                        Icon(
                            Icons.Filled.GridView,
                            contentDescription = "Multiview",
                        )
                    }
                    IconButton(onClick = onRequestClick) {
                        Icon(
                            Icons.Filled.AddCircleOutline,
                            contentDescription = "Request a stream",
                        )
                    }
                    Text(
                        "Streams",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier
                            .clickable(onClick = onStreamsClick)
                            .padding(horizontal = 16.dp),
                    )
                },
            )
        },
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
                schedule == null && state.loading -> Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) { LinearProgressIndicator(Modifier.fillMaxWidth(0.5f)) }

                schedule == null -> EmptyHome(
                    error = state.error,
                    onRetry = viewModel::refresh,
                )

                else -> HomeContent(
                    sections = sections,
                    liveNow = liveNow,
                    now = now,
                    onStreamClick = onStreamClick,
                    listState = listState,
                    favoriteIds = state.favoriteIds,
                    onFavoriteClick = viewModel::toggleFavorite,
                    onClearHistory = viewModel::clearWatchHistory,
                    onCategoryJump = { categoryId ->
                        val index = sections.indexOfFirst {
                            it is HomeSection.CategoryHeader && it.category.id == categoryId
                        }
                        if (index >= 0) scope.launch { listState.animateScrollToItem(index) }
                    },
                )
            }
        }
    }
}

@Composable
private fun HomeContent(
    sections: List<HomeSection>,
    liveNow: List<Stream>,
    now: Long,
    onStreamClick: (Stream) -> Unit,
    listState: LazyListState,
    favoriteIds: Set<Long>,
    onFavoriteClick: (Stream) -> Unit,
    onCategoryJump: (Int) -> Unit,
    onClearHistory: () -> Unit,
) {
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        sections.forEach { section ->
            when (section) {
                HomeSection.CacheBanner -> item {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.CloudOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Offline — showing cached schedule (may be stale)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }

                is HomeSection.ErrorBanner -> item {
                    Text(
                        section.message,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }

                HomeSection.Chips -> item {
                    CategoryChips(
                        categories = sections.filterIsInstance<HomeSection.CategoryHeader>()
                            .map { it.category },
                        onJump = onCategoryJump,
                    )
                }

                HomeSection.RecentlyWatchedHeader -> item {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Recently watched",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onClearHistory) { Text("Clear") }
                    }
                }

                is HomeSection.RecentlyWatchedRow -> item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(section.entries, key = { it.streamId }) { entry ->
                            HistoryCard(
                                entry = entry,
                                onClick = {
                                    onStreamClick(
                                        Stream(
                                            id = entry.streamId,
                                            name = entry.name,
                                            poster = entry.poster,
                                            tag = entry.tag,
                                        ),
                                    )
                                },
                            )
                        }
                    }
                }

                HomeSection.HeroHeader -> item { SectionHeader("Live now") }

                HomeSection.HeroRow -> item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(liveNow, key = { it.id }) { stream ->
                            StreamCard(
                                stream = stream,
                                nowMillis = now,
                                onClick = { onStreamClick(stream) },
                                modifier = Modifier.width(280.dp),
                                isFavorite = stream.id in favoriteIds,
                                onFavoriteClick = { onFavoriteClick(stream) },
                            )
                        }
                    }
                }

                is HomeSection.CategoryHeader -> item(key = "cat-${section.category.id}") {
                    SectionHeader(section.category.category)
                }

                is HomeSection.CategoryGrid -> item(key = "grid-${section.category.id}") {
                    // Nested grid sized to content — no nested scrolling.
                    CategoryGrid(
                        streams = section.category.streams,
                        now = now,
                        onStreamClick = onStreamClick,
                        favoriteIds = favoriteIds,
                        onFavoriteClick = onFavoriteClick,
                    )
                }
            }
        }
    }
}

/**
 * Per-category `LazyVerticalGrid` of stream cards, pre-sized from its item
 * count so the parent LazyColumn can measure it fully (fixed-height parent
 * item, non-scrolling child — same pattern as the VOD grid).
 */
@Composable
private fun CategoryGrid(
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
private fun HistoryCard(
    entry: WatchHistoryEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.width(280.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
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
private fun CategoryChips(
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
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}

@Composable
private fun EmptyHome(error: String?, onRetry: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(error ?: "Nothing scheduled right now")
            Spacer(Modifier.height(8.dp))
            FilterChip(selected = false, onClick = onRetry, label = { Text("Retry") })
        }
    }
}
