package st.ppvs.android.data.update

import dagger.hilt.android.qualifiers.ApplicationContext
import st.ppvs.android.di.UpdateModule
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Detects app updates from GitHub Releases. Fetches the latest release, picks
 * its .apk asset, and compares the release tag against the installed
 * versionName. Pure decision logic lives in [decide] so it is unit-testable
 * without a network or a PackageManager.
 */
@Singleton
class UpdateRepository @Inject constructor(
    private val api: GitHubReleaseApi,
    @ApplicationContext private val context: android.content.Context,
) {

    /** Installed versionName, or "0" if it cannot be read (never throws). */
    fun installedVersion(): String = runCatching {
        context.packageManager
            .getPackageInfo(context.packageName, 0)
            .versionName ?: "0"
    }.getOrDefault("0")

    suspend fun check(): UpdateCheck = runCatching {
        val release = api.latest(UpdateModule.OWNER, UpdateModule.REPO)
        decide(release, installedVersion())
    }.getOrElse { UpdateCheck.Error(it.message ?: "Network error") }

    companion object {

        /**
         * Decide whether [release] is an update over [currentVersion].
         * Requires a downloadable .apk asset; a release without one is not
         * updatable from in-app.
         */
        fun decide(release: GitHubRelease, currentVersion: String): UpdateCheck {
            if (release.draft) return UpdateCheck.NoApkAsset
            val apk = release.assets.firstOrNull {
                it.name.endsWith(".apk", ignoreCase = true) &&
                    it.browserDownloadUrl.isNotBlank()
            } ?: return UpdateCheck.NoApkAsset

            val latest = VersionCompare.normalize(release.tagName)
            if (VersionCompare.compare(latest, currentVersion) <= 0) {
                return UpdateCheck.UpToDate
            }
            return UpdateCheck.Available(
                UpdateInfo(
                    latestVersion = latest,
                    releaseName = release.name?.takeIf { it.isNotBlank() } ?: latest,
                    downloadUrl = apk.browserDownloadUrl,
                    assetName = apk.name,
                    releaseNotes = release.body ?: "",
                ),
            )
        }
    }
}