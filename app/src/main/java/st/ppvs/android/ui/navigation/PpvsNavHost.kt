package st.ppvs.android.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavType
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import st.ppvs.android.ui.about.AboutScreen
import st.ppvs.android.ui.home.HomeScreen
import st.ppvs.android.ui.multiview.MultiviewScreen
import st.ppvs.android.ui.player.StreamPlayerScreen
import st.ppvs.android.ui.request.RequestScreen
import st.ppvs.android.ui.settings.SettingsScreen
import st.ppvs.android.ui.streams.StreamsScreen
import st.ppvs.android.ui.vod.VodScreen

/** Routes for the single-activity navigation shell. Player fills in Phase 3. */
object Routes {
    const val HOME = "home"
    const val STREAMS = "streams"
    const val VOD = "vod"
    const val SETTINGS = "settings"
    const val PLAYER = "player/{streamId}"
    const val MULTIVIEW = "multiview"
    const val REQUEST = "request"
    const val ABOUT = "about"

    fun player(streamId: String) = "player/$streamId"
}

private val bottomTabs = listOf(
    Routes.HOME to "Home",
    Routes.STREAMS to "Streams",
    Routes.VOD to "VOD",
    Routes.SETTINGS to "Settings",
)

/**
 * Navigation shell: bottom-tabbed Home/Streams/VOD/Settings plus detail
 * routes that hide the bar (player, multiview, request).
 */
@Composable
fun PpvsNavHost() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = currentRoute in bottomTabs.map { it.first }

    // Phase 6 analytics: one pageview per destination (gated by the Settings
    // toggle inside PlausibleAnalytics; fire-and-forget, never blocks UI).
    val navTracker: NavTrackerViewModel = hiltViewModel()
    LaunchedEffect(currentRoute) {
        currentRoute?.let(navTracker::track)
    }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    bottomTabs.forEach { (route, label) ->
                        NavigationBarItem(
                            selected = currentRoute == route,
                            onClick = {
                                navController.navigate(route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    when (route) {
                                        Routes.HOME -> Icons.Filled.Home
                                        Routes.STREAMS -> Icons.Filled.List
                                        Routes.VOD -> Icons.Filled.Movie
                                        else -> Icons.Filled.Settings
                                    },
                                    contentDescription = label,
                                )
                            },
                            label = { Text(label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(padding),
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    onStreamClick = { stream ->
                        navController.navigate(Routes.player(stream.id.toString()))
                    },
                    onStreamsClick = {
                        navController.navigate(Routes.STREAMS)
                    },
                    onMultiviewClick = { navController.navigate(Routes.MULTIVIEW) },
                    onRequestClick = { navController.navigate(Routes.REQUEST) },
                )
            }
            composable(Routes.STREAMS) {
                StreamsScreen(
                    onStreamClick = { stream ->
                        navController.navigate(Routes.player(stream.id.toString()))
                    },
                )
            }
            composable(Routes.VOD) { VodScreen() }
            composable(Routes.SETTINGS) {
                SettingsScreen(onAboutClick = { navController.navigate(Routes.ABOUT) })
            }
            composable(
                route = Routes.PLAYER,
                arguments = listOf(navArgument("streamId") { type = NavType.StringType }),
            ) { entry ->
                val streamId = entry.arguments?.getString("streamId")?.toLongOrNull() ?: 0L
                StreamPlayerScreen(
                    streamId = streamId,
                    onBack = { navController.popBackStack() },
                )
            }
            composable(Routes.MULTIVIEW) {
                MultiviewScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.REQUEST) {
                RequestScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.ABOUT) {
                AboutScreen(onBack = { navController.popBackStack() })
            }
        }
    }
}