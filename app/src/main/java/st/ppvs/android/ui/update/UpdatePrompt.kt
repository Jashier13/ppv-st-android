package st.ppvs.android.ui.update

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * Startup auto-check: fires one [UpdateViewModel.check] per app launch and,
 * when a newer GitHub release is found, offers a dialog to download + install
 * it. Silent when up to date or on a network error (the About screen exposes
 * the manual control + error text). Hosted from [st.ppvs.android.ui.navigation.PpvsNavHost].
 */
@Composable
fun UpdatePrompt(viewModel: UpdateViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.check() }

    val available = state as? UpdateViewModel.State.Available ?: return
    AlertDialog(
        onDismissRequest = { /* keep the prompt until acted on or dismissed below */ },
        title = { Text("Update available") },
        text = {
            Text("Version ${available.info.latestVersion} is on GitHub. Download and install it now?")
        },
        confirmButton = {
            TextButton(onClick = viewModel::install) { Text("Install") }
        },
        dismissButton = {
            TextButton(onClick = { /* leave prompt; About screen can re-check */ }) { Text("Later") }
        },
    )
}