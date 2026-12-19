package st.ppvs.android.ui.vod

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.isActive
import st.ppvs.android.player.EmbedSslPolicy
import st.ppvs.android.player.Media3Player
import st.ppvs.android.player.PlayerSource
import st.ppvs.android.player.PpvsPlaybackService
import st.ppvs.android.player.WebViewPlayer
import st.ppvs.android.ui.player.QualitySheet
import timber.log.Timber

/**
 * VOD player: `/api/vods/{id}` detail → [PlayerSource] via
 * [st.ppvs.android.player.PlayerSourceResolver] (`playlist` → native HLS,
 * `iframe` → WebView). Mirrors [st.ppvs.android.ui.player.StreamPlayerScreen]'s
 * native/iframe split (MediaController → PpvsPlaybackService, quality sheet,
 * PiP, keep-screen-on, load-failure overlay) minus chat, favorites and the
 * substream switcher — VODs have none of those.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun VodPlayerScreen(
    vodId: Long,
    onBack: () -> Unit,
    onOpenVod: (Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: VodPlayerViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    val webPlayer = remember {
        WebViewPlayer(context).apply { setAdFilter(viewModel.adFilter) }
    }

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
    var fullscreen by remember { mutableStateOf(false) }
    var showQuality by remember { mutableStateOf(false) }
    val qualityHeights by (media3Player?.qualityHeights ?: flowOf(emptyList()))
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val activity = LocalActivity.current
    val enterPip: () -> Unit = {
        activity?.enterPictureInPictureMode(
            PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build(),
        )
    }

    LaunchedEffect(vodId) { viewModel.load(vodId) }

    DisposableEffect(Unit) {
        view.keepScreenOn = true
        webPlayer.setKeepScreenOn(true)
        onDispose {
            view.keepScreenOn = false
            webPlayer.setKeepScreenOn(false)
            webPlayer.release()
        }
    }

    DisposableEffect(isNative) {
        viewModel.nativePlaybackGate.setActive(isNative)
        onDispose {
            viewModel.nativePlaybackGate.setActive(false)
            media3Player?.release()
            controller?.release()
            controller = null
            media3Player = null
            val resumed = (activity ?: context as? android.app.Activity)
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

    LaunchedEffect(state.source, media3Player) {
        val source = state.source ?: return@LaunchedEffect
        loadFailure = null
        Timber.d("vod player load (${source.javaClass.simpleName}): ${source.url}")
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
            .background(Color.Black)
            .testTag("vod-player"),
    ) {
        when {
            state.source == null && state.loading -> Box(
                Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) { LinearProgressIndicator(Modifier.width(120.dp)) }

            state.source == null -> VodPlayerError(
                message = state.error,
                name = state.detail?.name,
                onRetry = viewModel::retry,
                onBack = onBack,
            )

            else -> Column(Modifier.fillMaxSize()) {
                val fillScreen = isLandscape || fullscreen
                val playerModifier = if (fillScreen) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                }
                Box(playerModifier) {
                    val player = media3Player
                    if (isNative && player != null) {
                        AndroidView(
                            factory = { player.playerView },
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
                        AndroidView(
                            factory = { webPlayer.customViewContainer },
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (isNative) {
                            Box(
                                Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) { LinearProgressIndicator(Modifier.width(120.dp)) }
                        }
                    }

                    VodTopOverlay(
                        displayName = state.detail?.name,
                        isNative = isNative,
                        fullscreen = fullscreen,
                        onBack = onBack,
                        onEnterPip = enterPip,
                        onOpenQuality = { showQuality = true },
                        onToggleFullscreen = { fullscreen = !fullscreen },
                    )
                }

                if (!isLandscape && !fullscreen) {
                    VodInfo(
                        detail = state.detail,
                        onOpenVod = onOpenVod,
                        recommendedId = viewModel::recommendedId,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                    )
                }
            }
        }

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

    if (showQuality) {
        QualitySheet(
            heights = qualityHeights,
            selected = null,
            onPick = { height ->
                PpvsPlaybackService.active?.setMaxVideoHeight(height)
                showQuality = false
            },
            onDismiss = { showQuality = false },
        )
    }
}

@Composable
private fun VodTopOverlay(
    displayName: String?,
    isNative: Boolean,
    fullscreen: Boolean,
    onBack: () -> Unit,
    onEnterPip: () -> Unit,
    onOpenQuality: () -> Unit,
    onToggleFullscreen: () -> Unit,
) {
    Row(
        modifier = Modifier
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
            text = displayName.orEmpty(),
            color = Color.White,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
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
                modifier = Modifier.testTag("vod-player-quality-toggle"),
            ) {
                Icon(
                    Icons.Filled.HighQuality,
                    contentDescription = "Video quality",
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
}

@Composable
private fun VodInfo(
    detail: st.ppvs.android.domain.VodDetail?,
    onOpenVod: (Long) -> Unit,
    recommendedId: (String?) -> Long?,
    modifier: Modifier = Modifier,
) {
    if (detail == null) return
    Column(
        modifier
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            detail.name,
            style = MaterialTheme.typography.titleMedium,
        )
        if (detail.tag != null) {
            Text(
                detail.tag,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Text(
            "${detail.views} views",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!detail.description.isNullOrBlank()) {
            Text(
                detail.description,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (detail.recommendedVods.isNotEmpty()) {
            Text(
                "Recommended",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = 8.dp),
            )
            detail.recommendedVods.forEach { rec ->
                val id = recommendedId(rec.uriName)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .then(
                            if (id != null) {
                                Modifier.clickable { onOpenVod(id) }
                            } else {
                                Modifier
                            },
                        )
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (rec.poster != null) {
                        AsyncImage(
                            model = rec.poster,
                            contentDescription = rec.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(96.dp)
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(8.dp)),
                        )
                    }
                    Column {
                        Text(
                            rec.name,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 2,
                        )
                        Text(
                            "${rec.views} views",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VodPlayerError(
    message: String?,
    name: String?,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = name ?: "VOD",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = message ?: "Could not load this VOD",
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
                        .testTag("vod-player-retry")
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

private fun hostOf(url: String): String? = runCatching { java.net.URI(url).host }.getOrNull()
