package st.ppvs.android.ui.about

import android.content.Intent
import androidx.core.net.toUri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import st.ppvs.android.ui.update.UpdateViewModel

/**
 * About & licenses screen (Phase 6). Lists the third-party components with
 * their licenses — notably the Edsuns/AdblockAndroid ad-filter (LGPL-2.1) and
 * the EasyList / AdGuard filter lists (attribution below).
 */
private data class LicenseEntry(val name: String, val license: String, val note: String? = null)

private val licenses = listOf(
    LicenseEntry(
        "Edsuns/AdblockAndroid (ad-filter, adblock-client)",
        "LGPL-2.1",
        "Ad-blocking engine. Source: github.com/Edsuns/AdblockAndroid",
    ),
    LicenseEntry(
        "EasyList",
        "CC BY-SA 3.0 (unported) / GPL",
        "Filter list. Source: easylist.to",
    ),
    LicenseEntry(
        "AdGuard Base filter list",
        "Filter list (GitHub)",
        "Source: github.com/AdguardTeam/AdGuardSDNSFilter",
    ),
    LicenseEntry("OkHttp / Okio", "Apache-2.0"),
    LicenseEntry("Retrofit", "Apache-2.0"),
    LicenseEntry("kotlinx.serialization / kotlinx.coroutines", "Apache-2.0"),
    LicenseEntry("Jetpack Compose + Material 3", "Apache-2.0"),
    LicenseEntry("AndroidX (Room, DataStore, Navigation, WorkManager, Media3, SplashScreen, Custom Tabs)", "Apache-2.0"),
    LicenseEntry("Hilt (Dagger)", "Apache-2.0"),
    LicenseEntry("Coil", "Apache-2.0"),
    LicenseEntry("BlurHash (woltapp port)", "MIT"),
    LicenseEntry("Firebase Crashlytics", "Apache-2.0"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val version = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull() ?: "0.1.0"

    // In-app updates: detect + install newer builds from GitHub Releases.
    val updateViewModel: UpdateViewModel = hiltViewModel()
    val updateState by updateViewModel.state.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("About") },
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
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Umbral Theater", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Version $version — unofficial Android client for ppv.st, reimagined " +
                    "as a Vice City neon theater. The app is a client only: it renders " +
                    "the site's public API; no content is hosted or distributed by the app.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = {
                runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, "https://ppv.st".toUri()),
                    )
                }
            }) {
                Icon(Icons.Filled.OpenInNew, contentDescription = null)
                Text("Open ppv.st")
            }

            Text("Privacy", style = MaterialTheme.typography.titleMedium)
            Text(
                "Anonymous crash reports — device model, Android version and stack " +
                    "traces — are sent to Firebase Crashlytics. The analytics toggle in " +
                    "Settings turns crash reporting off as well.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // App update — detect + apply newer builds released on GitHub.
            Text("App update", style = MaterialTheme.typography.titleMedium)
            when (val s = updateState) {
                UpdateViewModel.State.UpToDate -> Text(
                    "You're running the latest version.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                is UpdateViewModel.State.Available -> Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        "Version ${s.info.latestVersion} is available on GitHub.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Button(onClick = updateViewModel::install) { Text("Download & install") }
                }
                is UpdateViewModel.State.Downloading -> Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    LinearProgressIndicator(
                        progress = { s.progress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "Downloading… ${(s.progress * 100).toInt()}%",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                UpdateViewModel.State.Installing -> Text(
                    "Opening installer…",
                    style = MaterialTheme.typography.bodySmall,
                )
                is UpdateViewModel.State.Error -> Text(
                    s.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                else -> {}
            }
            OutlinedButton(onClick = updateViewModel::check) {
                Text("Check for updates")
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            Text("Licenses", style = MaterialTheme.typography.titleMedium)
            Text(
                "This app bundles or links the following third-party components:",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            licenses.forEach { entry ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                ) {
                    Row {
                        Text(
                            entry.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            entry.license,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    entry.note?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                "Full license texts: each library's repository links its LICENSE file. " +
                    "Filter lists keep their own terms at their source repositories.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}