package st.ppvs.android.ui.player

import app.cash.turbine.test
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import st.ppvs.android.adblock.NoOpAdFilter
import st.ppvs.android.data.repo.FavoritesRepository
import st.ppvs.android.data.repo.Schedule
import st.ppvs.android.data.repo.StreamsRepository
import st.ppvs.android.data.repo.WatchHistoryRepository
import st.ppvs.android.domain.Stream
import st.ppvs.android.domain.StreamCategory
import st.ppvs.android.domain.StreamDetail
import st.ppvs.android.domain.StreamSource
import st.ppvs.android.domain.Substream
import st.ppvs.android.player.NativePlaybackGate
import st.ppvs.android.player.PlayerSource
import java.io.IOException

/**
 * PlayerViewModel: detail → source resolution, cached-schedule fallback when
 * the detail call fails, and quality/substream switching.
 */
class PlayerViewModelTest {

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private val detail = StreamDetail(
        id = 18172L,
        name = "NFL Network",
        sources = listOf(
            StreamSource(
                name = "External Player Frame",
                isDefault = true,
                type = "iframe",
                data = "https://embed.example/embed/main",
            ),
        ),
        substreams = listOf(
            Substream(id = 2, name = "SD feed", sourceTag = "SD", iframe = "https://embed.example/embed/sd"),
        ),
        startTimestamp = 0,
        viewers = 19,
    )

    private val cachedSchedule = Schedule(
        categories = listOf(
            StreamCategory(
                category = "American Football",
                id = 26,
                streams = listOf(
                    Stream(
                        id = 18172L,
                        name = "NFL Network",
                        iframe = "https://cached.example/embed/nfl",
                        alwaysLive = true,
                    ),
                ),
            ),
        ),
        fetchedAt = 0,
        fromCache = true,
    )

    @Test
    fun `detail success resolves the default iframe source`() = runTest {
        val repository = mockk<StreamsRepository>()
        coEvery { repository.detail(18172L) } returns Result.success(detail)
        val watchHistory = mockk<WatchHistoryRepository>(relaxed = true)
        val viewModel = PlayerViewModel(
            repository,
            NoOpAdFilter,
            NativePlaybackGate(),
            mockFavorites(),
            watchHistory,
        )

        viewModel.uiState.test {
            assertEquals(PlayerUiState(), awaitItem()) // initial
            viewModel.load(18172L)
            assertTrue(awaitItem().loading)
            val final = awaitItem()
            assertNull(final.error)
            assertEquals(detail, final.detail)
            assertEquals("https://embed.example/embed/main", final.source?.url)
            assertTrue(final.source is PlayerSource.Iframe)
            assertEquals(1, final.substreams.size)
        }
        // A successful load records the stream as watched.
        io.mockk.coVerify {
            watchHistory.record(match { it.id == 18172L && it.name == "NFL Network" })
        }
    }

    @Test
    fun `detail failure falls back to the cached schedule entry`() = runTest {
        val repository = mockk<StreamsRepository>()
        coEvery { repository.detail(18172L) } returns Result.failure(IOException("boom"))
        coEvery { repository.cachedOnce() } returns cachedSchedule
        val watchHistory = mockk<WatchHistoryRepository>(relaxed = true)
        val viewModel = PlayerViewModel(
            repository,
            NoOpAdFilter,
            NativePlaybackGate(),
            mockFavorites(),
            watchHistory,
        )

        viewModel.uiState.test {
            awaitItem() // initial
            viewModel.load(18172L)
            awaitItem() // loading
            val final = awaitItem()
            assertEquals("boom", final.error)
            assertNull(final.detail)
            assertEquals(18172L, final.fallback?.id)
            assertEquals("https://cached.example/embed/nfl", final.source?.url)
        }
        // The cached-schedule fallback still counts as watching.
        io.mockk.coVerify {
            watchHistory.record(match { it.id == 18172L })
        }
    }

    @Test
    fun `detail failure without cache leaves an error and no source`() = runTest {
        val repository = mockk<StreamsRepository>()
        coEvery { repository.detail(18172L) } returns Result.failure(IOException("boom"))
        coEvery { repository.cachedOnce() } returns null
        val viewModel = PlayerViewModel(
            repository,
            NoOpAdFilter,
            NativePlaybackGate(),
            mockFavorites(),
            mockk(relaxed = true),
        )

        viewModel.uiState.test {
            awaitItem() // initial
            viewModel.load(18172L)
            awaitItem() // loading
            val final = awaitItem()
            assertEquals("boom", final.error)
            assertNull(final.fallback)
            assertNull(final.source)
        }
    }

    @Test
    fun `switchTo replaces the source with the substream's`() = runTest {
        val repository = mockk<StreamsRepository>()
        coEvery { repository.detail(18172L) } returns Result.success(detail)
        val viewModel = PlayerViewModel(
            repository,
            NoOpAdFilter,
            NativePlaybackGate(),
            mockFavorites(),
            mockk(relaxed = true),
        )

        viewModel.uiState.test {
            awaitItem() // initial
            viewModel.load(18172L)
            awaitItem() // loading
            awaitItem() // final (default source)
            viewModel.switchTo(detail.substreams[0])
            val switched = awaitItem()
            assertEquals("https://embed.example/embed/sd", switched.source?.url)
            assertNull(switched.error)
            // retry() reloads the same stream id
            viewModel.retry()
            awaitItem() // loading
            assertEquals("https://embed.example/embed/main", awaitItem().source?.url)
        }
    }

    @Test
    fun `detail with an m3u8 source resolves to native HLS playback`() = runTest {
        val repository = mockk<StreamsRepository>()
        coEvery { repository.detail(18172L) } returns Result.success(
            detail.copy(
                sources = listOf(
                    StreamSource(
                        name = "HD playlist",
                        isDefault = true,
                        type = "m3u8",
                        data = "https://cdn.example/nfl/index.m3u8",
                    ),
                ),
            ),
        )
        val viewModel = PlayerViewModel(
            repository,
            NoOpAdFilter,
            NativePlaybackGate(),
            mockFavorites(),
            mockk(relaxed = true),
        )

        viewModel.uiState.test {
            awaitItem() // initial
            viewModel.load(18172L)
            awaitItem() // loading
            val final = awaitItem()
            assertTrue(final.source is PlayerSource.Hls)
            assertEquals("https://cdn.example/nfl/index.m3u8", final.source?.url)
        }
    }

    @Test
    fun `toggleFavorite follows and unfollows the loaded stream`() = runTest {
        val repository = mockk<StreamsRepository>()
        coEvery { repository.detail(18172L) } returns Result.success(detail)
        val favorites = mockk<FavoritesRepository>(relaxed = true)
        every { favorites.observeIds() } returns flowOf(emptySet())
        val viewModel = PlayerViewModel(
            repository, NoOpAdFilter, NativePlaybackGate(), favorites, mockk(relaxed = true),
        )

        viewModel.load(18172L)
        // Not followed yet → heart outline; toggling follows with a snapshot.
        assertEquals(false, 18172L in viewModel.favoriteIds.value)
        viewModel.toggleFavorite()
        io.mockk.coVerify {
            favorites.toggle(
                match { it.id == 18172L && it.name == "NFL Network" },
            )
        }
        // Toggling again unfollows (repository decides; VM just delegates).
        viewModel.toggleFavorite()
        io.mockk.coVerify(exactly = 2) { favorites.toggle(any<Stream>()) }
    }

    /** Favorites mock whose id flow stays empty unless a test overrides it. */
    private fun mockFavorites(): FavoritesRepository =
        mockk<FavoritesRepository>(relaxed = true)
            .also { every { it.observeIds() } returns flowOf(emptySet()) }
}