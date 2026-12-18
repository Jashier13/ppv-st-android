package st.ppvs.android.ui.player

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.ComponentName
import android.content.Intent
import android.content.res.Configuration
import android.util.Rational
import android.view.ViewGroup
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import coil3.compose.AsyncImage
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.isActive
import st.ppvs.android.domain.Countdown
import st.ppvs.android.ui.chat.ChatPanel
import st.ppvs.android.ui.chat.ChatViewModel
import st.ppvs.android.domain.Substream
import st.ppvs.android.player.EmbedSslPolicy
import st.ppvs.android.player.Media3Player
import st.ppvs.android.player.PlayerSource
import st.ppvs.android.player.PlayerSourceResolver
import st.ppvs.android.player.PpvsPlaybackService
import st.ppvs.android.player.WebViewPlayer
import st.ppvs.android.ui.components.formatViewers
import timber.log.Timber

/**
 * Stream player screen (Phase 3): fullscreen WebView playing the API-provided
 * iframe embed, with the stream info card (poster, source tag, viewer count,
 * countdown) and the site's "Change Stream" switcher over `substreams`.
 * Phase 5 adds the live chat panel (guests included — no auth gate): inline
 * under the player in portrait, in a bottom sheet in landscape.
 *
 * Player state requirements: keep-screen-on while open, back navigation walks
 * the WebView's history first then pops, and orientation is handled without
 * recreation (the activity declares `configChanges`): landscape gives the
 * player the whole screen with the info collapsed to an overlay bar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StreamPlayerScreen(
    streamId: Long,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PlayerViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val favoriteIds by viewModel.favoriteIds.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    // Ticking clock for the countdown chip.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }

    val webPlayer = remember {
        // Phase 4: attach the ad-filter engine (Edsuns via DI) — it registers
        // its JS bridges and starts intercepting this WebView's requests.
        WebViewPlayer(context).apply { setAdFilter(viewModel.adFilter) }
    }

    // Phase 8: native playback. When the resolved source is a direct HLS
    // playlist, the screen binds the background-audio session service
    // (MediaController → PpvsPlaybackService) and renders its ExoPlayer via
    // Media3Player; iframe sources keep the WebView player (fallback).
    val isNative = state.source is PlayerSource.Hls
    var controller by remember { mutableStateOf<MediaController?>(null) }
    var media3Player by remember { mutableStateOf<Media3Player?>(null) }
    LaunchedEffect(isNative) {
        if (!isNative) return@LaunchedEffect
        val token = SessionToken(context, ComponentName(context, PpvsPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener(
            {
                val connected = runCatching { future.get() }.getOrNull()
                // If the screen was disposed before the connection landed,
                // release immediately — don't leak the service binding.
                if (isActive) controller = connected else connected?.release()
            },
            ContextCompat.getMainExecutor(context),
        )
        awaitCancellation()
    }
    LaunchedEffect(controller) {
        media3Player = controller?.let { Media3Player(context, it) }
    }

    var loadFailure by remember { mutableStateOf<String?>(null) }
    var showSwitcher by remember { mutableStateOf(false) }
    var fullscreen by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState()

    // Quality selector (native HLS only): null = Auto, else the max height cap
    // applied to the service's DefaultTrackSelector. Constraints are
    // player-level, so the cap survives substream switches.
    var qualityHeight by remember { mutableStateOf<Int?>(null) }
    var showQuality by remember { mutableStateOf(false) }
    val qualityHeights by (media3Player?.qualityHeights ?: flowOf(emptyList()))
        .collectAsStateWithLifecycle(initialValue = emptyList())

    // PiP entry (manual button + MainActivity.onUserLeaveHint via the gate).
    // enterPictureInPictureMode returns false when unsupported (API 37 removed
    // pictureInPictureModeSupported); the manifest flag is the real gate.
    val activity = LocalActivity.current
    val enterPip: () -> Unit = {
        activity?.enterPictureInPictureMode(
            PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build(),
        )
    }

    // Phase 5: live chat — connects to wss://ws.television.st/chat for this stream.
    val chatViewModel: ChatViewModel = hiltViewModel()
    var showChat by remember { mutableStateOf(false) }
    LaunchedEffect(streamId) { chatViewModel.start(streamId) }

    // Kick off the detail fetch on entry. The source-load effect below only
    // fires once state.source resolves, and nothing else populates it — without
    // this the screen would sit on the null-source error state forever (and
    // Retry would re-request streamId 0).
    LaunchedEffect(streamId) { viewModel.load(streamId) }

    // Keep the screen on while the player is open.
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        webPlayer.setKeepScreenOn(true)
        onDispose {
            view.keepScreenOn = false
            webPlayer.setKeepScreenOn(false)
            webPlayer.release()
        }
    }

    // Phase 8: gate auto-PiP while native playback is on screen; tear the
    // controller down with the screen. In-app back (activity still resumed)
    // ends playback via ACTION_STOP; backgrounding/PiP keeps the service
    // running (background audio + notification).
    DisposableEffect(isNative) {
        viewModel.nativePlaybackGate.setActive(isNative)
        onDispose {
            viewModel.nativePlaybackGate.setActive(false)
            media3Player?.release()
            controller?.release()
            controller = null
            media3Player = null
            val resumed = (activity ?: context as? Activity)
                ?.let { it as? androidx.activity.ComponentActivity }
                ?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED)
            if (isNative && resumed == true) {
                context.startService(
                    Intent(context, PpvsPlaybackService::class.java)
                        .setAction(PpvsPlaybackService.ACTION_STOP),
                )
            }
        }
    }

    // Load (or reload on quality switch) whenever the resolved source changes;
    // native sources go to the service-backed Media3Player, iframe sources to
    // the WebView (SSL policy refreshed with the API-provided host first).
    LaunchedEffect(state.source, media3Player) {
        val source = state.source ?: return@LaunchedEffect
        loadFailure = null
        // QA 2026-12-18 diagnosability: the loaded source URL is the first
        // thing to check when playback fails (the embed's own hls.js error
        // gives no URL); one line per load/switch keeps that traceable.
        Timber.d("player load (${source.javaClass.simpleName}): ${source.url}")
        when (source) {
            is PlayerSource.Hls -> media3Player?.let { player ->
                player.onPlayerError = { loadFailure = it }
                player.load(source)
            }
            is PlayerSource.Iframe -> {
                webPlayer.sslPolicy = EmbedSslPolicy(knownHosts = setOfNotNull(hostOf(source.url)))
                webPlayer.onSourceFailed = { loadFailure = it }
                webPlayer.load(source)
            }
        }
    }

    // Back: WebView history first (iframe playback), then pop the screen.
    BackHandler {
        val source = state.source
        if (source is PlayerSource.Iframe && webPlayer.webView.canGoBack()) {
            webPlayer.webView.goBack()
        } else {
            onBack()
        }
    }

    Box(
        modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        when {
            state.source == null && state.loading -> Box(
                Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) { LinearProgressIndicator(Modifier.width(120.dp)) }

            state.source == null -> PlayerError(
                message = state.error,
                name = state.displayName,
                onRetry = viewModel::retry,
                onBack = onBack,
            )

            else -> PlayerArea(
                webPlayer = webPlayer,
                media3Player = media3Player,
                isNative = isNative,
                isLandscape = isLandscape,
                fullscreen = fullscreen,
                state = state,
                chatViewModel = chatViewModel,
                showChat = showChat,
                onToggleChat = { showChat = !showChat },
                onBack = onBack,
                onChangeStream = { showSwitcher = true },
                onToggleFullscreen = { fullscreen = !fullscreen },
                onEnterPip = enterPip,
                onOpenQuality = { showQuality = true },
                now = now,
                isFavorite = state.streamId in favoriteIds,
                onToggleFavorite = viewModel::toggleFavorite,
            )
        }

        // Soft-fail overlay: SSL rejected or page error — offer a retry.
        if (state.source != null && loadFailure != null) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = 0.8f))
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        loadFailure ?: "Playback failed",
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Retry",
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                loadFailure = null
                                val source = state.source
                                when {
                                    source is PlayerSource.Hls -> media3Player?.load(source)
                                    source != null -> webPlayer.load(source)
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }

    // Landscape: chat lives in a bottom sheet over the fullscreen player.
    if (showChat && isLandscape && state.source != null && !state.loading) {
        ModalBottomSheet(onDismissRequest = { showChat = false }) {
            Box(Modifier
                .fillMaxWidth()
                .height(480.dp)) {
                ChatContent(chatViewModel)
            }
        }
    }

    if (showSwitcher) {
        ChangeStreamSheet(
            substreams = state.substreams,
            currentUrl = state.source?.url,
            sheetState = sheetState,
            onPick = { substream ->
                viewModel.switchTo(substream)
                showSwitcher = false
            },
            onDismiss = { showSwitcher = false },
        )
    }

    if (showQuality) {
        QualitySheet(
            heights = qualityHeights,
            selected = qualityHeight,
            onPick = { height ->
                qualityHeight = height
                PpvsPlaybackService.active?.setMaxVideoHeight(height)
                showQuality = false
            },
            onDismiss = { showQuality = false },
        )
    }
}

/** "Video quality" popover over the adaptive ladder: Auto + each offered height. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QualitySheet(
    heights: List<Int>,
    selected: Int?,
    onPick: (Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(
            text = "Video quality",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        val options: List<Int?> = listOf<Int?>(null) + heights
        options.forEach { height ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPick(height) }
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (height == null) "Auto" else "${height}p",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                if (height == selected) {
                    Text(
                        text = "Selected",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/**
 * Playback surface + overlay controls. Native (HLS) playback renders the
 * service-backed [Media3Player]'s media3-ui view; iframe playback keeps the
 * WebView + its fullscreen-custom-view container (Phase 3/4 wiring).
 */
@Composable
private fun PlayerArea(
    webPlayer: WebViewPlayer,
    media3Player: Media3Player?,
    isNative: Boolean,
    isLandscape: Boolean,
    fullscreen: Boolean,
    state: PlayerUiState,
    chatViewModel: ChatViewModel,
    showChat: Boolean,
    onToggleChat: () -> Unit,
    onBack: () -> Unit,
    onChangeStream: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onEnterPip: () -> Unit,
    onOpenQuality: () -> Unit,
    now: Long,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
) {
    // Fullscreen (or landscape) gives the player the whole screen; portrait
    // otherwise keeps the 16:9 player above the info card / chat.
    val fillScreen = isLandscape || fullscreen
    val playerModifier = if (fillScreen) {
        Modifier.fillMaxSize()
    } else {
        Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
    }

    Column(Modifier.fillMaxSize()) {
        Box(modifier = playerModifier) {
        if (isNative && media3Player != null) {
            // Phase 8: native HLS playback (service-backed ExoPlayer).
            AndroidView(
                factory = { media3Player.playerView },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            AndroidView(
                factory = { webPlayer.webView },
                update = { webView: WebView ->
                    webView.layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                },
                modifier = Modifier.fillMaxSize(),
            )
            // Embed HTML5 fullscreen (Clappr) renders into this container.
            AndroidView(
                factory = { webPlayer.customViewContainer },
                modifier = Modifier.fillMaxSize(),
            )
            if (isNative) {
                // Service binding still connecting — brief black surface.
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    LinearProgressIndicator(Modifier.width(120.dp))
                }
            }
        }

        // Top overlay: back button + title + PiP (native) + Change Stream.
        // statusBarsPadding: the activity is edge-to-edge, and without it the
        // whole bar sat under the status bar — the icons were unclickable
        // (taps hit the status bar window; QA: "chat icon no-op") and the bar
        // overlapped the clock/battery glyphs.
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .statusBarsPadding()
                .background(Color.Black.copy(alpha = 0.45f))
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White,
                )
            }
            Text(
                text = state.displayName.orEmpty(),
                color = Color.White,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier.testTag("player-favorite-toggle"),
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = if (isFavorite) "Unfollow stream" else "Follow stream",
                    tint = if (isFavorite) Color(0xFFE5484D) else Color.White,
                )
            }
            if (isNative) {
                IconButton(onClick = onEnterPip) {
                    Icon(
                        Icons.Filled.PictureInPictureAlt,
                        contentDescription = "Picture-in-picture",
                        tint = Color.White,
                    )
                }
                IconButton(
                    onClick = onOpenQuality,
                    modifier = Modifier.testTag("player-quality-toggle"),
                ) {
                    Icon(
                        Icons.Filled.HighQuality,
                        contentDescription = "Video quality",
                        tint = Color.White,
                    )
                }
            }
            IconButton(onClick = onToggleChat) {
                Icon(
                    Icons.Filled.Chat,
                    contentDescription = if (showChat) "Hide chat" else "Show chat",
                    tint = if (showChat) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        Color.White
                    },
                )
            }
            if (state.substreams.isNotEmpty()) {
                IconButton(onClick = onChangeStream) {
                    Icon(
                        Icons.Filled.SwapHoriz,
                        contentDescription = "Change Stream",
                        tint = Color.White,
                    )
                }
            }
            IconButton(onClick = onToggleFullscreen) {
                Icon(
                    if (fullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                    contentDescription = if (fullscreen) "Exit fullscreen" else "Fullscreen",
                    tint = Color.White,
                )
            }
        }

        // Landscape: info collapses to a bottom overlay bar.
        if (isLandscape) {
            InfoBar(
                state = state,
                now = now,
                onChangeStream = onChangeStream,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
            )
        }
        }

        // Portrait: chat panel under the player when toggled, else the info card.
        // Fullscreen hides both so the player owns the whole screen.
        if (!isLandscape && !fullscreen) {
            if (showChat) {
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    ChatContent(chatViewModel)
                }
            } else {
                InfoCard(
                    state = state,
                    now = now,
                    onChangeStream = onChangeStream,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** Shared chat panel binding (portrait inline / landscape sheet). */
@Composable
private fun ChatContent(chatViewModel: ChatViewModel) {
    val chatState by chatViewModel.uiState.collectAsStateWithLifecycle()
    ChatPanel(
        state = chatState,
        onJoin = chatViewModel::join,
        onSend = chatViewModel::send,
        onVote = { pollId, optionId -> chatViewModel.vote(pollId, optionId) },
        onDismissWarning = chatViewModel::dismissWarning,
    )
}

/** Poster card, source tag, viewer count, countdown — the site's stream card, native. */
@Composable
private fun InfoCard(
    state: PlayerUiState,
    now: Long,
    onChangeStream: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surface)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (state.poster != null) {
            AsyncImage(
                model = state.poster,
                contentDescription = state.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(width = 96.dp, height = 54.dp)
                    .clip(RoundedCornerShape(8.dp)),
            )
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = state.displayName.orEmpty(),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            InfoChips(state = state, now = now)
        }
        if (state.substreams.isNotEmpty()) {
            IconButton(onClick = onChangeStream) {
                Icon(Icons.Filled.SwapHoriz, contentDescription = "Change Stream")
            }
        }
    }
}

/** Landscape variant: same facts in a translucent bottom bar over the video. */
@Composable
private fun InfoBar(
    state: PlayerUiState,
    now: Long,
    onChangeStream: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.55f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = state.displayName.orEmpty(),
            color = Color.White,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        InfoChips(state = state, now = now, onSurface = Color.White)
        if (state.substreams.isNotEmpty()) {
            IconButton(onClick = onChangeStream) {
                Icon(
                    Icons.Filled.SwapHoriz,
                    contentDescription = "Change Stream",
                    tint = Color.White,
                )
            }
        }
    }
}

@Composable
private fun InfoChips(
    state: PlayerUiState,
    now: Long,
    onSurface: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        state.sourceTag?.let { source ->
            Text(
                text = source,
                style = MaterialTheme.typography.labelMedium,
                color = onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                // Shrink this first so the live badge never gets squeezed
                // into a two-line wrap (QA repro: "24/\n7" in the info card).
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        state.viewers?.let { viewers ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.RemoveRedEye,
                    contentDescription = "${formatViewers(viewers)} watching",
                    tint = onSurface,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = formatViewers(viewers),
                    style = MaterialTheme.typography.labelMedium,
                    color = onSurface,
                )
            }
        }
        val countdown = Countdown.format(state.startsAt, now)
        val badge = when {
            countdown != null -> countdown
            state.alwaysLive -> "24/7"
            else -> "LIVE"
        }
        Text(
            text = badge,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = Color.White,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(
                    if (countdown == null) Color(0xFFE5484D) else Color.Black.copy(alpha = 0.7f),
                )
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

/** "Change Stream" popover over `substreams` (HD/SD variants), per the site's switcher. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChangeStreamSheet(
    substreams: List<Substream>,
    currentUrl: String?,
    sheetState: SheetState,
    onPick: (Substream) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Text(
            text = "Change Stream",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        substreams.forEach { substream ->
            val label = substream.sourceTag ?: substream.name.ifBlank { "Source" }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPick(substream) }
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = substream.name.ifBlank { label },
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    if (substream.sourceTag != null && substream.name.isNotBlank()) {
                        Text(
                            text = substream.sourceTag,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (PlayerSourceResolver.resolve(substream)?.url == currentUrl) {
                    Text(
                        text = "Playing",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** Detail fetch failed and no cached fallback: full-screen error with retry. */
@Composable
private fun PlayerError(
    message: String?,
    name: String?,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = name ?: "Stream",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = message ?: "Could not load this stream",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Retry",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onRetry)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
                Text(
                    "Go back",
                    color = Color.White,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onBack)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}

/** Host of a source URL for the SSL policy; null when unparseable. */
private fun hostOf(url: String): String? = runCatching { java.net.URI(url).host }.getOrNull()