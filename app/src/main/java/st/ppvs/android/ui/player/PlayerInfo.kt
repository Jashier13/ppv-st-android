package st.ppvs.android.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import st.ppvs.android.domain.Countdown
import st.ppvs.android.ui.components.formatViewers
import st.ppvs.android.ui.theme.ViceCity

/** Poster card, source tag, viewer count, countdown — the site's stream card, native. */
@Composable
internal fun InfoCard(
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
internal fun InfoBar(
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
                    if (countdown == null) ViceCity.NeonPink else Color.Black.copy(alpha = 0.7f),
                )
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}