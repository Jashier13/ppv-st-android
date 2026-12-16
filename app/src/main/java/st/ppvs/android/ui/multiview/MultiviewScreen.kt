package st.ppvs.android.ui.multiview

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import st.ppvs.android.adblock.AdFilterEngine
import st.ppvs.android.domain.Stream
import st.ppvs.android.player.EmbedSslPolicy
import st.ppvs.android.player.PlayerSourceResolver
import st.ppvs.android.player.WebViewPlayer

/**
 * Multiview screen (Phase 6 — the site's `/multiview` equivalent): two
 * independent WebView panes, each playing one stream's API-provided embed.
 * Side-by-side in landscape, stacked in portrait. Panes pre-fill with the
 * first two playable streams of the cached schedule; either pane can be
 * swapped from a picker sheet or cleared.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MultiviewScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MultiviewViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    var pickerSlot by remember { mutableStateOf<MultiviewSlot?>(null) }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Multiview") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color.Black),
        ) {
            if (state.loading && state.playableStreams.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    LinearProgressIndicator(Modifier.fillMaxWidth(0.5f))
                }
                return@Column
            }
            if (state.slot(MultiviewSlot.A) == null && state.slot(MultiviewSlot.B) == null &&
                state.playableStreams.isEmpty()
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "No cached schedule yet — open the app online once first.",
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                return@Column
            }

            // Weighted by the parent Row/Column scope (panes split the screen).
            val panes: @Composable () -> Unit = {
                MultiviewPane(
                    slot = MultiviewSlot.A,
                    stream = state.slot(MultiviewSlot.A),
                    adFilter = viewModel.adFilter,
                    onSelect = { pickerSlot = MultiviewSlot.A },
                    onClear = { viewModel.clear(MultiviewSlot.A) },
                    modifier = Modifier.weight(1f),
                )
                MultiviewPane(
                    slot = MultiviewSlot.B,
                    stream = state.slot(MultiviewSlot.B),
                    adFilter = viewModel.adFilter,
                    onSelect = { pickerSlot = MultiviewSlot.B },
                    onClear = { viewModel.clear(MultiviewSlot.B) },
                    modifier = Modifier.weight(1f),
                )
            }

            if (isLandscape) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    panes()
                }
            } else {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    panes()
                }
            }
        }
    }

    // Stream picker over playable schedule entries.
    val slot = pickerSlot
    if (slot != null) {
        ModalBottomSheet(onDismissRequest = { pickerSlot = null }) {
            Text(
                "Choose a stream",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            LazyColumn(Modifier.fillMaxWidth().height(420.dp)) {
                items(state.playableStreams, key = { it.id }) { stream ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.select(slot, stream)
                                pickerSlot = null
                            }
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                stream.name.ifBlank { "ppv.st ${stream.id}" },
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            stream.categoryName?.takeIf { it.isNotBlank() }?.let {
                                Text(
                                    it,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/**
 * One pane: empty → "choose stream" placeholder; filled → the WebView playing
 * the stream's embed, with an overlay title bar (clear / swap controls).
 */
@Composable
private fun MultiviewPane(
    slot: MultiviewSlot,
    stream: Stream?,
    adFilter: AdFilterEngine,
    onSelect: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val player = remember {
        WebViewPlayer(context).apply { setAdFilter(adFilter) }
    }
    val source = stream?.let { PlayerSourceResolver.resolve(it) }
    var failure by remember { mutableStateOf<String?>(null) }
    var autoRetried by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { player.release() }
    }

    // (Re)load whenever the pane's stream changes; refresh the SSL policy
    // with the API-provided host first (same contract as StreamPlayerScreen).
    LaunchedEffect(source) {
        val current = source ?: return@LaunchedEffect
        player.sslPolicy = EmbedSslPolicy(knownHosts = setOfNotNull(hostOf(current.url)))
        player.onSourceFailed = { failure = it }
        failure = null
        autoRetried = false
        player.load(current)
    }

    // Transient first-play failures (observed post-offline: a stale HLS
    // manifest load error) self-heal with one automatic retry before the
    // manual Retry panel is ever shown.
    LaunchedEffect(failure) {
        val current = source ?: return@LaunchedEffect
        if (failure != null && !autoRetried) {
            autoRetried = true
            kotlinx.coroutines.delay(1_500)
            failure = null
            player.load(current)
        }
    }

    Box(
        modifier
            .fillMaxWidth()
            .background(Color.Black),
    ) {
        if (stream == null || source == null) {
            Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    Icons.Filled.GridView,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.6f),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Pane ${if (slot == MultiviewSlot.A) "1" else "2"}",
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "Choose a stream",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clickable(onClick = onSelect)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        } else {
            AndroidView(
                factory = { player.webView },
                update = { webView: android.webkit.WebView ->
                    webView.layoutParams = android.view.ViewGroup.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                },
                modifier = Modifier.fillMaxSize(),
            )
            // Overlay title bar: stream name + clear.
            Row(
                Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stream.name.ifBlank { "ppv.st ${stream.id}" },
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onClear) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "Clear pane",
                        tint = Color.White,
                    )
                }
            }
            // Soft-fail overlay: SSL rejected or page error — offer a retry.
            val failed = failure
            if (failed != null) {
                Column(
                    Modifier
                        .align(Alignment.Center)
                        .background(Color.Black.copy(alpha = 0.8f))
                        .padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(failed, color = Color.White, style = MaterialTheme.typography.bodySmall)
                    Text(
                        "Retry",
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clickable {
                                failure = null
                                player.load(source)
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

/** Host of a source URL for the SSL policy; null when unparseable. */
private fun hostOf(url: String): String? = runCatching { java.net.URI(url).host }.getOrNull()