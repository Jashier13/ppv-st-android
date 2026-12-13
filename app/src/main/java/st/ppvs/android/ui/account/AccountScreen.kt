package st.ppvs.android.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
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
 * Account hub (Phase 7): identity card (username, email, VIP/admin badges)
 * and entries to the authenticated features — DMs, blocks, VIP settings —
 * plus logout. Mirrors the site's `/user/{id}` + settings area.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(
    onBack: () -> Unit,
    onMessagesClick: (Long) -> Unit,
    onBlocksClick: () -> Unit,
    onVipClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AccountViewModel = hiltViewModel(),
) {
    val user by viewModel.user.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Account") },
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
            val u = user
            if (u == null) {
                Text("Not signed in.")
                OutlinedButton(onClick = viewModel::refresh) { Text("Retry") }
                return@Column
            }

            Text(
                u.username ?: "#${u.id}",
                style = androidx.compose.material3.MaterialTheme.typography.headlineSmall,
            )
            u.email?.let { Text(it, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (u.vip) {
                    AssistBadge("VIP")
                    if (u.vipExpires > 0) {
                        Text(
                            "expires ${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(u.vipExpires * 1000))}",
                            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                if (u.admin) AssistBadge("Admin")
                if (u.moderator) AssistBadge("Mod")
            }

            OutlinedButton(
                onClick = { onMessagesClick(u.id) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Direct messages") }
            OutlinedButton(
                onClick = onBlocksClick,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Blocked users (${u.ignoredUsers.size})") }
            OutlinedButton(
                onClick = onVipClick,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("VIP settings") }

            OutlinedButton(
                onClick = { viewModel.logout(onDone = onBack) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Log out") }
        }
    }
}

@Composable
private fun AssistBadge(label: String) {
    androidx.compose.material3.Surface(
        color = androidx.compose.material3.MaterialTheme.colorScheme.primary,
        shape = androidx.compose.material3.MaterialTheme.shapes.small,
    ) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 2.dp)) {
            Text(
                label,
                style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                color = androidx.compose.material3.MaterialTheme.colorScheme.onPrimary,
            )
        }
    }
}