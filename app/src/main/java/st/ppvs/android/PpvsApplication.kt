package st.ppvs.android

import android.app.Application
import android.content.Context
import androidx.work.Configuration
import androidx.work.WorkManager
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dagger.hilt.android.HiltAndroidApp
import io.github.edsuns.adfilter.AdFilter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import st.ppvs.android.adblock.AdFilterSeeder
import st.ppvs.android.adblock.EdsunsAdFilterEngine
import st.ppvs.android.data.analytics.AnalyticsReporter
import st.ppvs.android.data.repo.AuthRepository
import st.ppvs.android.data.repo.SettingsRepository
import timber.log.Timber
import javax.inject.Inject

/**
 * Single application class. Hilt entry point; Phase 4 initialises the
 * Edsuns AdFilter engine here: create the library singleton, seed the
 * filter subscriptions + bundled ppv.st custom list, and apply the
 * persisted ad-block preference (default: on).
 */
@HiltAndroidApp
class PpvsApplication : Application() {

    @Inject lateinit var adFilterEngine: EdsunsAdFilterEngine
    @Inject lateinit var settingsRepository: SettingsRepository

    @Inject lateinit var analyticsReporter: AnalyticsReporter

    @Inject lateinit var authRepository: AuthRepository

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        // The Edsuns engine builds its FilterViewModel on create, which calls
        // WorkManager.getInstance. Hilt injects this Application's fields in
        // Hilt_PpvsApplication.onCreate — BEFORE PpvsApplication.onCreate runs —
        // so initialise WorkManager here (earliest hook). On device the manifest's
        // WorkManagerInitializer provider already ran; double init is swallowed.
        runCatching {
            // NB: pass `this`, not `base` — WorkManagerImpl.initialize calls
            // context.getApplicationContext(), which is null on the raw base
            // context at attach time (NPE). Application.getApplicationContext()
            // returns the just-attached base.
            WorkManager.initialize(
                this,
                Configuration.Builder().setMinimumLoggingLevel(android.util.Log.ERROR).build(),
            )
        }
    }

    override fun onCreate() {
        super.onCreate()
        // Logging: Timber with a debug tree (replaces android.util.Log calls;
        // lint LogNotTimber, QA-04). Release builds plant nothing → silent.
        Timber.plant(Timber.DebugTree())
        // Idempotent: the DI module calls the same create().
        AdFilter.create(this)
        AdFilterSeeder.seed(this, adFilterEngine)
        applicationScope.launch {
            adFilterEngine.setEnabled(settingsRepository.adBlockEnabled.first())
        }
        // Phase 6 analytics: gate the Plausible reporter on the persisted
        // preference (default: on) — same pattern as the ad-block switch.
        // Crashlytics collection follows the same opt-out (the About screen
        // discloses it). runCatching: unit tests without a Firebase app must
        // not fail on the static singleton.
        applicationScope.launch {
            val enabled = settingsRepository.analyticsEnabled.first()
            analyticsReporter.setEnabled(enabled)
            runCatching {
                FirebaseCrashlytics.getInstance().setCrashlyticsCollectionEnabled(enabled)
            }
        }
        // Phase 7 auth: decrypt the persisted session at startup so the
        // `Auth` header (and chat identity) are live before the first screen.
        applicationScope.launch {
            authRepository.initialize()
        }
    }
}