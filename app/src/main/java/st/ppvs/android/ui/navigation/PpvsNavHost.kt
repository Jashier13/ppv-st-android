package st.ppvs.android.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController

/** Routes for the single-activity navigation shell. Screens are filled in per phase. */
object Routes {
    const val HOME = "home"
    const val STREAMS = "streams"
    const val VOD = "vod"
    const val SETTINGS = "settings"
    const val PLAYER = "player/{streamId}"
    const val MULTIVIEW = "multiview"
    const val REQUEST = "request"

    fun player(streamId: String) = "player/$streamId"
}

/**
 * Navigation shell. Placeholder screens until Phases 2–6 land.
 */
@Composable
fun PpvsNavHost() {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = Routes.HOME) {
        composable(Routes.HOME) { Placeholder("Home") }
        composable(Routes.STREAMS) { Placeholder("Streams") }
        composable(Routes.VOD) { Placeholder("VOD") }
        composable(Routes.SETTINGS) { Placeholder("Settings") }
        composable(Routes.PLAYER) { Placeholder("Player") }
        composable(Routes.MULTIVIEW) { Placeholder("Multiview") }
        composable(Routes.REQUEST) { Placeholder("Request") }
    }
}

@Composable
private fun Placeholder(name: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(name, style = MaterialTheme.typography.headlineMedium)
    }
}