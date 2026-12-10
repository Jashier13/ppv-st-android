package st.ppvs.android

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

/**
 * Single application class. Hilt entry point; Phase 4 will initialise
 * the Edsuns AdFilter engine here.
 */
@HiltAndroidApp
class PpvsApplication : Application()