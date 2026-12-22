package st.ppvs.android.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Player top overlay: back + title + follow + (native: PiP, quality) + chat
 * + (substreams: change stream) + fullscreen.
 *
 * statusBarsPadding: the activity is edge-to-edge, and without it the whole
 * bar sat under the status bar — the icons were unclickable (taps hit the
 * status bar window; QA: "chat icon no-op") and the bar overlapped the
 * clock/battery glyphs.
 */
@Composable
internal fun PlayerTopOverlay(
    displayName: String?,
    isFavorite: Boolean,
    isNative: Boolean,
    showChat: Boolean,
    hasSubstreams: Boolean,
    fullscreen: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onEnterPip: () -> Unit,
    onOpenQuality: () -> Unit,
    onToggleChat: () -> Unit,
    onChangeStream: () -> Unit,
    onShare: (() -> Unit)?,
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
        IconButton(
            onClick = onToggleFavorite,
            modifier = Modifier.testTag("player-favorite-toggle"),
        ) {
            Icon(
                imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                contentDescription = if (isFavorite) "Unfollow stream" else "Follow stream",
                tint = if (isFavorite) st.ppvs.android.ui.theme.ViceCity.NeonPink else Color.White,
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
        if (hasSubstreams) {
            IconButton(onClick = onChangeStream) {
                Icon(
                    Icons.Filled.SwapHoriz,
                    contentDescription = "Change Stream",
                    tint = Color.White,
                )
            }
        }
        if (onShare != null) {
            IconButton(
                onClick = onShare,
                modifier = Modifier.testTag("player-share-toggle"),
            ) {
                Icon(
                    Icons.Filled.Share,
                    contentDescription = "Share stream",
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