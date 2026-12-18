package st.ppvs.android.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import st.ppvs.android.domain.Substream
import st.ppvs.android.player.PlayerSourceResolver

/** "Video quality" popover over the adaptive ladder: Auto + each offered height. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QualitySheet(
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

/** "Change Stream" popover over `substreams` (HD/SD variants), per the site's switcher. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChangeStreamSheet(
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