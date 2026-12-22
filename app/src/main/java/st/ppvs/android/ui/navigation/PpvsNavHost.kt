package st.ppvs.android.ui.navigation

import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import st.ppvs.android.ui.about.AboutScreen
import st.ppvs.android.ui.account.AccountScreen
import st.ppvs.android.ui.auth.AuthMode
import st.ppvs.android.ui.auth.AuthScreen
import st.ppvs.android.ui.blocks.BlocksScreen
import st.ppvs.android.ui.home.HomeScreen
import st.ppvs.android.ui.messages.MessagesScreen
import st.ppvs.android.ui.multiview.MultiviewScreen
import st.ppvs.android.ui.player.StreamPlayerScreen
import st.ppvs.android.ui.request.RequestScreen
import st.ppvs.android.ui.settings.SettingsScreen
import st.ppvs.android.ui.streams.StreamsScreen
import st.ppvs.android.ui.update.UpdatePrompt
import st.ppvs.android.ui.vip.VipScreen
import st.ppvs.android.ui.vod.VodPlayerScreen
import st.ppvs.android.ui.vod.VodScreen
import st.ppvs.android.ui.theme.ViceCity

/** Routes for the single-activity navigation shell. Player fills in Phase 3. */
object Routes {
    const val HOME = "home"
    const val STREAMS = "streams"
    const val VOD = "vod"
    const val SETTINGS = "settings"
    const val PLAYER = "player/{streamId}"
    const val VOD_PLAYER = "vod-player/{vodId}"
    const val MULTIVIEW = "multiview"
    const val REQUEST = "request"
    const val ABOUT = "about"

    // Phase 7 — auth & account
    const val AUTH = "auth/{mode}"
    const val ACCOUNT = "account"
    const val MESSAGES = "messages/{userId}"
    const val BLOCKS = "blocks"
    const val VIP = "vip"

    fun player(streamId: String) = "player/$streamId"
    fun vodPlayer(vodId: Long) = "vod-player/$vodId"
    fun auth(mode: AuthMode) = "auth/${mode.name.lowercase()}"
    fun messages(userId: Long) = "messages/$userId"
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

    // Stream-reminder notification tap (MainActivity stashes the stream id):
    // open that stream's player, then clear the hand-off.
    val pendingReminderStreamId by PendingStreamNavigation.streamId.collectAsStateWithLifecycle()
    LaunchedEffect(pendingReminderStreamId) {
        pendingReminderStreamId?.let { streamId ->
            navController.navigate(Routes.player(streamId.toString()))
            PendingStreamNavigation.consume()
        }
    }

    Scaffold(
        // QA-02: this shell Scaffold has no topBar, so material3's Scaffold
        // pads its content by the raw top inset (Scaffold.kt: `top =
        // insets.calculateTopPadding()` when the topBar slot is empty) — on
        // top of every screen's TopAppBar consuming the status bar itself.
        // That double padding left a dead band above the header on every tab.
        // Zero the shell's insets: each screen owns the status bar via its
        // TopAppBar, and the NavigationBar owns the bottom inset.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                // Vice City: violet bar, pink pill indicator, cyan selected
                // icon — reads neon against the dark background.
                NavigationBar(
                    containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow,
                    contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                ) {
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
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = ViceCity.NeonCyan,
                                selectedTextColor = androidx.compose.material3.MaterialTheme.colorScheme.primary,
                                unselectedIconColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                                indicatorColor = androidx.compose.material3.MaterialTheme.colorScheme.primaryContainer,
                            ),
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
            composable(Routes.VOD) {
                VodScreen(
                    onVodClick = { vod ->
                        navController.navigate(Routes.vodPlayer(vod.id))
                    },
                )
            }
            composable(
                route = Routes.VOD_PLAYER,
                arguments = listOf(navArgument("vodId") { type = NavType.LongType }),
            ) { entry ->
                val vodId = entry.arguments?.getLong("vodId") ?: 0L
                VodPlayerScreen(
                    vodId = vodId,
                    onBack = { navController.popBackStack() },
                    onOpenVod = { id -> navController.navigate(Routes.vodPlayer(id)) },
                )
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    onAboutClick = { navController.navigate(Routes.ABOUT) },
                    onAccountClick = { navController.navigate(Routes.ACCOUNT) },
                    onSignInClick = { navController.navigate(Routes.auth(AuthMode.LOGIN)) },
                )
            }
            composable(
                route = Routes.AUTH,
                arguments = listOf(navArgument("mode") { type = NavType.StringType }),
            ) { entry ->
                val mode = AuthMode.entries.firstOrNull {
                    it.name.equals(entry.arguments?.getString("mode"), ignoreCase = true)
                } ?: AuthMode.LOGIN
                AuthScreen(
                    mode = mode,
                    onBack = { navController.popBackStack() },
                    onSignedIn = { navController.popBackStack() },
                )
            }
            composable(Routes.ACCOUNT) {
                AccountScreen(
                    onBack = { navController.popBackStack() },
                    onMessagesClick = { userId ->
                        navController.navigate(Routes.messages(userId))
                    },
                    onBlocksClick = { navController.navigate(Routes.BLOCKS) },
                    onVipClick = { navController.navigate(Routes.VIP) },
                )
            }
            composable(
                route = Routes.MESSAGES,
                arguments = listOf(navArgument("userId") { type = NavType.LongType }),
            ) { entry ->
                MessagesScreen(
                    userId = entry.arguments?.getLong("userId") ?: 0L,
                    onBack = { navController.popBackStack() },
                )
            }
            composable(Routes.BLOCKS) {
                BlocksScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.VIP) {
                VipScreen(onBack = { navController.popBackStack() })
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

        // Startup auto-check: one GitHub release check per launch; shows a
        // dialog offering to install when a newer build exists (silent otherwise).
        UpdatePrompt()
    }
}