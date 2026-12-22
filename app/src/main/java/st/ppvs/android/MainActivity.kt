package st.ppvs.android

import android.Manifest
import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import st.ppvs.android.data.repo.AuthRepository
import st.ppvs.android.data.repo.StreamsRepository
import st.ppvs.android.data.repo.OAuthCallbackParams
import st.ppvs.android.data.repo.ThemeMode
import st.ppvs.android.player.NativePlaybackGate
import st.ppvs.android.ui.navigation.PendingStreamNavigation
import st.ppvs.android.ui.navigation.PpvsNavHost
import st.ppvs.android.ui.theme.UmbralTheme
import timber.log.Timber
import javax.inject.Inject

/**
 * Single-activity Compose navigation shell (Phase 0/2).
 * All screens live inside [PpvsNavHost]; theme mode comes from the persisted
 * dark/light/system preference (DataStore, mirrors `nuxt-color-mode`).
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var settingsRepository: st.ppvs.android.data.repo.SettingsRepository

    @Inject lateinit var authRepository: AuthRepository

    /** Deep links: resolves `ppv.st/live/<uri_name>` URLs to stream ids. */
    @Inject lateinit var streamsRepository: StreamsRepository

    /** Phase 8: true while native (Media3) playback is on screen. */
    @Inject lateinit var nativePlaybackGate: NativePlaybackGate

    /** Phase 8: background-audio notification permission (API 33+). */
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Phase 6: system-faithful splash (androidx core-splashscreen). The
        // manifest theme is Theme.Umbral.Splash; this hands over to the real
        // theme (postSplashScreenTheme) once the first composition is ready.
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        handleOAuthCallback(intent)
        handleStreamReminderIntent(intent)
        handleDeepLink(intent)
        setContent {
            // Phase 8: the playback service posts a media notification; ask
            // for the notification permission once (API 33+). Playback works
            // without it — the notification is the background-audio control
            // surface. Requested after the first composition so the dialog
            // never covers the initial frame (and so the compose test
            // hierarchy registers before the dialog steals visibility).
            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED
                ) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            val themeMode = settingsRepository.themeMode
                .collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM).value
            UmbralTheme(themeMode = themeMode) {
                PpvsNavHost()
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOAuthCallback(intent)
        handleStreamReminderIntent(intent)
        handleDeepLink(intent)
    }

    /**
     * Stream deep link (`https://ppv.st/live/<uri_name>`): parse the slug,
     * resolve it against the cached (then live) schedule and hand the id to
     * [PendingStreamNavigation] so the nav host opens the player — on cold
     * start and on `singleTop` re-delivery alike. Unknown slugs are logged
     * and ignored (the user stays in the browser); OAuth URLs never reach
     * here — [handleOAuthCallback] claims them first.
     */
    private fun handleDeepLink(intent: android.content.Intent) {
        val slug = intent.data?.toString()?.let(st.ppvs.android.domain.DeepLinkParser::parse)
            ?: return
        CoroutineScope(Dispatchers.IO + SupervisorJob()).launch {
            val streamId = streamsRepository.findIdByUriName(slug)
            if (streamId != null) {
                PendingStreamNavigation.request(streamId)
            } else {
                Timber.w("Deep link %s resolved to no stream", slug)
            }
        }
    }

    /**
     * Stream-reminder notification tap: the worker's PendingIntent carries
     * [EXTRA_STREAM_ID]; hand it to [PendingStreamNavigation] so the nav
     * host (which owns the NavController) opens that stream's player — on
     * cold start and on `singleTop` re-delivery alike.
     */
    private fun handleStreamReminderIntent(intent: android.content.Intent) {
        val streamId = intent.getLongExtra(EXTRA_STREAM_ID, 0L)
        if (streamId > 0L) PendingStreamNavigation.request(streamId)
    }

    /**
     * Phase 8 PiP: home button while native playback is active drops the
     * player into a PiP window instead of a plain background stop (the
     * session service keeps audio running either way; PiP keeps video).
     * `enterPictureInPictureMode` returns false when unsupported — the
     * manifest's `supportsPictureInPicture` is the real gate (API 37 removed
     * `pictureInPictureModeSupported`).
     */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (nativePlaybackGate.active) {
            enterPictureInPictureMode(pipParams())
        }
    }

    /**
     * PiP params per the API 31+ best-practices lint (PictureInPictureIssue,
     * QA-04): auto-enter while native playback is on screen, plus a
     * source-rect hint. The hint is the whole window — the player surface
     * lives inside the compose tree; the rect only seeds the transition.
     */
    private fun pipParams(): PictureInPictureParams {
        val rect = Rect().also { window.decorView.getGlobalVisibleRect(it) }
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .setSourceRectHint(rect)
        // setAutoEnterEnabled is API 31+ (lint NewApi); min is 26.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(nativePlaybackGate.active)
        }
        return builder.build()
    }

    /**
     * Phase 7 OAuth: the provider redirects to the site's callback
     * (`https://oauth.ppvservices.st/auth/callback`, declared as an App Link
     * in the manifest, with `ppvs://auth/callback` as custom-scheme fallback).
     * Landing here completes the exchange; the session flows into the UI via
     * [AuthRepository]'s state, so no navigation is needed.
     */
    private fun handleOAuthCallback(intent: android.content.Intent) {
        val data = intent.data ?: return
        if (AuthRepository.parseCallback(data) is OAuthCallbackParams.Malformed) {
            return
        }
        CoroutineScope(Dispatchers.Main.immediate + SupervisorJob()).launch {
            runCatching { authRepository.completeOAuth(data) }
                .onFailure { Timber.w(it, "OAuth callback failed") }
        }
    }

    companion object {
        /** Extra on the reminder notification's PendingIntent (see StreamReminderWorker). */
        const val EXTRA_STREAM_ID = "st.ppvs.android.extra.STREAM_ID"
    }
}