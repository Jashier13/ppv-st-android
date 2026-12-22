package st.ppvs.android.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import java.util.Locale
import st.ppvs.android.domain.Countdown
import st.ppvs.android.domain.Stream
import st.ppvs.android.ui.theme.ViceCity
import st.ppvs.android.ui.util.BlurHash

/** Parses the API's `colors` entries (`#rrggbb`); ignores malformed values. */
fun parseAccentColors(colors: List<String>): List<Color> = colors.mapNotNull { hex ->
    runCatching {
        val value = hex.removePrefix("#").toLong(16)
        val rgb = if (hex.length == 8) value else value or 0x01000000L
        Color(rgb)
    }.getOrNull()
}

/**
 * Stream card for the home/streams grids: poster with BlurHash placeholder,
 * dominant-color accent gradient, title, tag/league label, viewer-count dot,
 * and either a countdown chip (`D days, HH:MM:SS`) or a 24/7 badge.
 *
 * When [onFavoriteClick] is provided, a heart toggle sits over the poster's
 * top-right corner ([isFavorite] fills it); both default to null/false so
 * existing callers are unaffected.
 */
@Composable
fun StreamCard(
    stream: Stream,
    nowMillis: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isFavorite: Boolean = false,
    onFavoriteClick: (() -> Unit)? = null,
) {
    val accent = parseAccentColors(stream.colors).firstOrNull()
        ?: stream.blurhash?.let { hash ->
            BlurHash.decode(hash)?.let { grid -> BlurHash.average(grid.flatten()) }
        }
        ?: MaterialTheme.colorScheme.surfaceVariant

    Surface(
        onClick = onClick,
        // Stable hook for the E2E smoke test (launch → open stream → chat).
        modifier = modifier.testTag("stream-card"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp,
        border = androidx.compose.foundation.BorderStroke(
            1.dp, MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Column {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                    .background(accent),
            ) {
                // BlurHash placeholder grid behind the poster while it loads.
                val blurGrid = remember(stream.blurhash) {
                    stream.blurhash?.let { BlurHash.decode(it, width = 4, height = 4) }
                }
                if (blurGrid != null) {
                    Canvas(Modifier.fillMaxSize()) {
                        val cellW = size.width / blurGrid[0].size
                        val cellH = size.height / blurGrid.size
                        blurGrid.forEachIndexed { gy, row ->
                            row.forEachIndexed { gx, color ->
                                drawRect(
                                    color = color,
                                    topLeft = Offset(gx * cellW, gy * cellH),
                                    size = Size(cellW, cellH),
                                )
                            }
                        }
                    }
                }
                if (stream.poster != null) {
                    AsyncImage(
                        model = stream.poster,
                        contentDescription = stream.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                // Bottom scrim keeps overlay chips legible over any poster.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)),
                            ),
                        ),
                )
                stream.tag?.let { tag ->
                    Text(
                        text = tag,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.Black.copy(alpha = 0.6f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                CountdownOrLiveBadge(
                    stream = stream,
                    nowMillis = nowMillis,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp),
                )
                if (onFavoriteClick != null) {
                    IconButton(
                        onClick = onFavoriteClick,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .testTag("favorite-toggle"),
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = if (isFavorite) "Unfollow stream" else "Follow stream",
                            tint = if (isFavorite) ViceCity.NeonPink else Color.White,
                        )
                    }
                }
            }
            Column(Modifier.padding(10.dp)) {
                Text(
                    text = stream.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    stream.viewers?.let { viewers ->
                        // Eye icon + count: an explicit viewer count. A bare
                        // number after the live dot read as a channel number.
                        Icon(
                            Icons.Filled.RemoveRedEye,
                            contentDescription = "${formatViewers(viewers)} watching",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = formatViewers(viewers),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    stream.sourceTag?.let { source ->
                        Text(
                            text = source,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** `D days, HH:MM:SS` countdown chip, or a "24/7" badge for always-live streams. */
@Composable
fun CountdownOrLiveBadge(
    stream: Stream,
    nowMillis: Long,
    modifier: Modifier = Modifier,
) {
    val countdown = Countdown.format(stream.startsAt, nowMillis)
    val text = when {
        countdown != null -> countdown
        stream.alwaysLive -> "24/7"
        else -> "LIVE"
    }
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Medium,
        color = Color.White,
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(
                if (countdown == null) ViceCity.NeonPink else Color.Black.copy(alpha = 0.7f),
            )
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** Compact viewer count: 1500 → "1.5k", 2_400_000 → "2.4M". */
fun formatViewers(viewers: Long): String = when {
    // Locale.US: the k/M suffixes are locale-independent; a comma decimal
    // separator would read as "1,5M" (lint DefaultLocale, QA-04).
    viewers >= 1_000_000 -> String.format(Locale.US, "%.1fM", viewers / 1_000_000.0)
    viewers >= 1_000 -> String.format(Locale.US, "%.1fk", viewers / 1_000.0)
    else -> viewers.toString()
}