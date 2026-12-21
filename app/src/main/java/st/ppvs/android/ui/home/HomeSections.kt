package st.ppvs.android.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import st.ppvs.android.domain.Stream
import st.ppvs.android.ui.components.StreamCard

@Composable
internal fun HomeContent(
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

                HomeSection.FollowingHeader -> item { SectionHeader("Following") }

                is HomeSection.FollowingRow -> item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(section.streams, key = { it.id }) { stream ->
                            StreamCard(
                                stream = stream,
                                nowMillis = now,
                                onClick = { onStreamClick(stream) },
                                modifier = Modifier.width(280.dp),
                                isFavorite = true,
                                onFavoriteClick = { onFavoriteClick(stream) },
                            )
                        }
                    }
                }

                HomeSection.StartingSoonHeader -> item { SectionHeader("Starting soon") }

                is HomeSection.StartingSoonRow -> item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(section.streams, key = { it.id }) { stream ->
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
