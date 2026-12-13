package st.ppvs.android.ui.blocks

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** Block list (Phase 7 — `/user/blocks` equivalent) with unblock action. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlocksScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BlocksViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Blocked users") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when {
                state.loading && state.blocks.isEmpty() ->
                    CircularProgressIndicator(Modifier.padding(16.dp))

                state.error != null && state.blocks.isEmpty() -> Text(
                    state.error ?: "Failed to load",
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.error,
                )

                state.blocks.isEmpty() -> Text(
                    "No blocked users.",
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(state.blocks, key = { it.id }) { blocked ->
                        ListItem(
                            headlineContent = {
                                Text(blocked.username ?: "user #${blocked.id}")
                            },
                            trailingContent = {
                                TextButton(onClick = { viewModel.unblock(blocked.id) }) {
                                    Text("Unblock")
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}