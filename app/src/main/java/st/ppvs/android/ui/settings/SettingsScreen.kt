package st.ppvs.android.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import st.ppvs.android.data.repo.ThemeMode

/**
 * Settings (v1 scope): color-mode preference (mirroring the site's
 * `nuxt-color-mode` behavior — dark default, light optional, system
 * respected) plus the Phase-4 ad-blocking controls: master toggle and the
 * "report an ad" custom-rule hook.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val adBlockEnabled by viewModel.adBlockEnabled.collectAsStateWithLifecycle()
    var reportedRule by remember { mutableStateOf("") }
    var reportSent by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text("Settings") }) },
    ) { padding ->
        Column(Modifier.padding(padding)) {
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
                )
                Button(
                    onClick = {
                        viewModel.reportAd(reportedRule)
                        reportedRule = ""
                        reportSent = true
                    },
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
        }
    }
}