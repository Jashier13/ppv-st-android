package st.ppvs.android.ui.settings

import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import st.ppvs.android.data.repo.ThemeMode

/**
 * Settings (v1 scope): color-mode preference (mirroring the site's
 * `nuxt-color-mode` behavior — dark default, light optional, system
 * respected), the Phase-4 ad-blocking controls (master toggle + "report an
 * ad" hook) and the Phase-6 extras: analytics opt-out, IPTV playlist (M3U)
 * export and the about/licenses screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    onAboutClick: () -> Unit = {},
    onAccountClick: () -> Unit = {},
    onSignInClick: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val accountUser by viewModel.accountUser.collectAsStateWithLifecycle()
    val adBlockEnabled by viewModel.adBlockEnabled.collectAsStateWithLifecycle()
    val analyticsEnabled by viewModel.analyticsEnabled.collectAsStateWithLifecycle()
    val streamRemindersEnabled by viewModel.streamRemindersEnabled.collectAsStateWithLifecycle()
    val favoriteLiveNotificationsEnabled by viewModel.favoriteLiveNotificationsEnabled
        .collectAsStateWithLifecycle()
    val iptvExport by viewModel.iptvExport.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var reportedRule by remember { mutableStateOf("") }
    var reportSent by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text("Settings") }) },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            // -- Phase 7: account ---------------------------------------------
            Text(
                "Account",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp),
            )
            val user = accountUser
            if (user != null) {
                TextButton(
                    onClick = onAccountClick,
                    modifier = Modifier.padding(start = 4.dp),
                ) {
                    Text(
                        "Signed in as ${user.username ?: "#${user.id}"}" +
                            (if (user.vip) "  ·  VIP" else ""),
                    )
                }
            } else {
                Text(
                    "Sign in for chat identity, DMs, blocks and VIP settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                TextButton(
                    onClick = onSignInClick,
                    modifier = Modifier.padding(start = 4.dp),
                ) {
                    Text("Sign in / register")
                }
            }

            Text(
                "Appearance",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp),
            )
            ThemeMode.entries.forEach { mode ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .selectable(
                            selected = themeMode == mode,
                            onClick = { viewModel.setThemeMode(mode) },
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Row {
                        RadioButton(
                            selected = themeMode == mode,
                            onClick = { viewModel.setThemeMode(mode) },
                        )
                        Text(
                            when (mode) {
                                ThemeMode.DARK -> "Dark (default)"
                                ThemeMode.LIGHT -> "Light"
                                ThemeMode.SYSTEM -> "System"
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }

            Text(
                "Ad blocking",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 16.dp, top = 24.dp, bottom = 8.dp),
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .selectable(
                        selected = adBlockEnabled,
                        onClick = { viewModel.setAdBlockEnabled(!adBlockEnabled) },
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Block ads", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Filter ad requests inside the video embed (AdGuard Base + EasyList + ppv.st list).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = adBlockEnabled,
                    onCheckedChange = { viewModel.setAdBlockEnabled(it) },
                )
            }

            Text(
                "Report an ad",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 16.dp, top = 24.dp, bottom = 8.dp),
            )
            Column(Modifier.padding(horizontal = 16.dp)) {
                val applyRule = {
                    if (reportedRule.isNotBlank()) {
                        viewModel.reportAd(reportedRule)
                        reportedRule = ""
                        reportSent = true
                    }
                }
                OutlinedTextField(
                    value = reportedRule,
                    onValueChange = {
                        reportedRule = it
                        reportSent = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Filter rule (ABP syntax)") },
                    placeholder = { Text("||ad-host.example^\$third-party") },
                    singleLine = true,
                    // Enter applies the rule, matching the "Add rule" button.
                    keyboardActions = KeyboardActions(
                        onDone = { applyRule() },
                        onGo = { applyRule() },
                    ),
                )
                Button(
                    onClick = { applyRule() },
                    modifier = Modifier.padding(top = 8.dp),
                ) {
                    Text("Add rule")
                }
                if (reportSent) {
                    Text(
                        "Rule added — it applies from the next page load.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }

            // -- Phase 6: analytics (Plausible pageviews, opt-out) ----------
            Text(
                "Analytics",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 16.dp, top = 24.dp, bottom = 8.dp),
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .selectable(
                        selected = analyticsEnabled,
                        onClick = { viewModel.setAnalyticsEnabled(!analyticsEnabled) },
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Send anonymous pageviews", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Screen views go to the site's own Plausible (no IDs, no cookies) " +
                            "so app traffic shows up next to site traffic.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = analyticsEnabled,
                    onCheckedChange = { viewModel.setAnalyticsEnabled(it) },
                )
            }

            // -- Stream-start reminders (WorkManager one-shots) --------------
            Text(
                "Stream reminders",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 16.dp, top = 24.dp, bottom = 8.dp),
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .selectable(
                        selected = streamRemindersEnabled,
                        onClick = { viewModel.setStreamRemindersEnabled(!streamRemindersEnabled) },
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Remind me before streams start", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Notifies you 15 minutes before a scheduled stream goes live. " +
                            "Tap the notification to open the stream.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = streamRemindersEnabled,
                    onCheckedChange = { viewModel.setStreamRemindersEnabled(it) },
                )
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .selectable(
                        selected = favoriteLiveNotificationsEnabled,
                        onClick = {
                            viewModel.setFavoriteLiveNotificationsEnabled(
                                !favoriteLiveNotificationsEnabled,
                            )
                        },
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Notify when a followed stream goes live", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Sends one notification per live episode of a stream you follow " +
                            "(including 24/7 feeds). Tap it to open the stream.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = favoriteLiveNotificationsEnabled,
                    onCheckedChange = { viewModel.setFavoriteLiveNotificationsEnabled(it) },
                )
            }

            // -- Phase 6: IPTV playlist export ------------------------------
            Text(
                "IPTV playlist",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 16.dp, top = 24.dp, bottom = 8.dp),
            )
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text(
                    "Generate an M3U playlist from the cached schedule for IPTV apps. " +
                        "Entries use the site's embed pages (direct playlists arrive with " +
                        "native playback).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val export = iptvExport
                Button(
                    onClick = viewModel::exportIptvPlaylist,
                    enabled = export !is SettingsViewModel.IptvExport.Exporting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                ) {
                    Text(
                        when (export) {
                            is SettingsViewModel.IptvExport.Exporting -> "Generating…"
                            else -> "Generate M3U playlist"
                        },
                    )
                }
                when (export) {
                    is SettingsViewModel.IptvExport.Ready -> {
                        Text(
                            "${export.channelCount} channels — ready to share.",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        OutlinedButton(
                            onClick = {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "ppv.st channels.m3u")
                                    putExtra(Intent.EXTRA_TEXT, export.m3u)
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(intent, "Share playlist"))
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                        ) {
                            Text("Share playlist")
                        }
                    }

                    is SettingsViewModel.IptvExport.NoCache -> Text(
                        "No cached schedule yet — open the app online once first.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 8.dp),
                    )

                    is SettingsViewModel.IptvExport.Failed -> Text(
                        export.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 8.dp),
                    )

                    else -> Unit
                }
            }

            // -- Phase 6: about & licenses -----------------------------------
            TextButton(
                onClick = onAboutClick,
                modifier = Modifier.padding(start = 4.dp, top = 24.dp),
            ) {
                Text("About & licenses")
            }
        }
    }
}