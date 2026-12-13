package st.ppvs.android.ui.vip

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * VIP settings (Phase 7 — `/settings/vip` equivalent): VIP status read from
 * `GET /api/user/vip`. The site's VIP area is mostly informational for
 * logged-in users; the app surfaces status + expiry here.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VipScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: VipViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("VIP") },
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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when {
                state.loading -> CircularProgressIndicator()

                state.error != null -> Text(
                    state.error ?: "Failed to load",
                    color = MaterialTheme.colorScheme.error,
                )

                else -> {
                    val status = state.status
                    when {
                        status == null -> Text("No VIP information available.")

                        status.active -> {
                            Text(
                                "VIP active",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            if (status.expiresAt > 0) {
                                Text(
                                    "Expires ${
                                        SimpleDateFormat("yyyy-MM-dd", Locale.US)
                                            .format(Date(status.expiresAt * 1000))
                                    }",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            } else {
                                Text(
                                    "No expiry on record.",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }

                        else -> Text(
                            "No active VIP subscription. VIP unlocks priority streams and " +
                                "extra chat perks on the site.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}