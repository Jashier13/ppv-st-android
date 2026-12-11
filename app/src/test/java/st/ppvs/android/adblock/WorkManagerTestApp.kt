package st.ppvs.android.adblock

import android.app.Application
import android.util.Log
import androidx.work.Configuration
import androidx.work.WorkManager

/**
 * Robolectric application for the Phase-4 ad-filter tests (task: "Robolectric
 * unit tests for interception wiring").
 *
 * Why not the real [st.ppvs.android.PpvsApplication]: Robolectric instantiates
 * the manifest's application class, whose Hilt-generated `onCreate` eagerly
 * injects the AdFilter engine — and the Edsuns `FilterViewModel` calls
 * `WorkManager.getInstance` at construction. WorkManager's own initializer is
 * a content provider, and providers only run *after* `Application.onCreate`,
 * so under Robolectric that injection would throw "WorkManager is not
 * initialized" and take the whole test environment down with it (cascading
 * "ApplicationSharedMemory already initialized" into every later Robolectric
 * test in the JVM).
 *
 * This app skips Hilt entirely and initialises WorkManager in `onCreate`, so
 * the Edsuns engine can be constructed by hand inside the tests.
 *
 * NB: `onCreate`, not `attachBaseContext` (the hook [st.ppvs.android
 * .PpvsApplication] uses on device): Robolectric's application attach shim
 * leaves `Application.getApplicationContext()` null during attach, so
 * `WorkManagerImpl.initialize` NPEs there. By `onCreate` the context is fully
 * attached. The "already initialized" tolerance is needed because Robolectric
 * reuses the test classloader across test methods — WorkManager's static
 * instance survives, and only the first environment may initialise it.
 * (work-runtime 2.4.0 has no `WorkManager.isInitialized()`.)
 */
class WorkManagerTestApp : Application() {
    override fun onCreate() {
        super.onCreate()
        try {
            WorkManager.initialize(
                this,
                Configuration.Builder().setMinimumLoggingLevel(Log.ERROR).build(),
            )
        } catch (e: IllegalStateException) {
            if (!e.message.orEmpty().contains("already initialized")) throw e
        }
    }
}