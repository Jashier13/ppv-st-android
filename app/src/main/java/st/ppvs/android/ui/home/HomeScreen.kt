package st.ppvs.android.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import st.ppvs.android.data.db.WatchHistoryEntity
import st.ppvs.android.domain.FollowingPlanner
import st.ppvs.android.domain.Stream
import st.ppvs.android.domain.StreamCategory
import st.ppvs.android.domain.UpcomingPlanner
import st.ppvs.android.ui.streams.StreamsViewModel
import st.ppvs.android.ui.theme.ViceCity
/** One row of the home LazyColumn; categories carry their API id for jump chips. */
internal sealed interface HomeSection {
    data object CacheBanner : HomeSection
    data class ErrorBanner(val message: String) : HomeSection
    data object Chips : HomeSection
    data object FollowingHeader : HomeSection
    data class FollowingRow(val streams: List<Stream>) : HomeSection
    data object StartingSoonHeader : HomeSection
    data class StartingSoonRow(val streams: List<Stream>) : HomeSection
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
    // Following: favorited streams joined to the schedule, live first.
    val following = remember(schedule, state.favoriteIds, now) {
        schedule?.categories?.let {
            FollowingPlanner.plan(state.favoriteIds, it, now)
        }.orEmpty()
    }
    // Starting soon: schedule entries starting within 24h (soonest first).
    val startingSoon = remember(schedule, now) {
        schedule?.categories?.let { UpcomingPlanner.plan(it, now) }.orEmpty()
    }
    val sections = remember(schedule, state.error, liveNow, following, startingSoon, state.recentlyWatched) {
        buildList {
            if (schedule?.fromCache == true) add(HomeSection.CacheBanner)
            state.error?.let { add(HomeSection.ErrorBanner(it)) }
            add(HomeSection.Chips)
            if (following.isNotEmpty()) {
                add(HomeSection.FollowingHeader)
                add(HomeSection.FollowingRow(following))
            }
            if (startingSoon.isNotEmpty()) {
                add(HomeSection.StartingSoonHeader)
                add(HomeSection.StartingSoonRow(startingSoon))
            }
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
                title = {
                    // Vice City wordmark: sunset gradient over ExtraBold type.
                    Text(
                        "Umbral Theater",
                        style = MaterialTheme.typography.titleLarge.copy(
                            brush = ViceCity.SunsetBrush,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold,
                        ),
                    )
                },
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
