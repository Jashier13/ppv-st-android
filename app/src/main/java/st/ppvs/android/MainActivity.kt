package st.ppvs.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dagger.hilt.android.AndroidEntryPoint
import st.ppvs.android.ui.navigation.PpvsNavHost
import st.ppvs.android.ui.theme.PpvsTheme

/**
 * Single-activity Compose navigation shell (Phase 0).
 * All screens live inside [PpvsNavHost].
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            PpvsTheme {
                PpvsNavHost()
            }
        }
    }
}