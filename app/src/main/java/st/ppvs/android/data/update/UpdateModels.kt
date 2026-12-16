package st.ppvs.android.data.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// ---------------------------------------------------------------------------
// GitHub Releases API DTOs (GET /repos/{owner}/{repo}/releases/latest)
// Tolerant: the API is unversioned and adds fields over time, so every field
// has a default and unknown keys are ignored (AppModule's Json config).
// ---------------------------------------------------------------------------

@Serializable
data class GitHubRelease(
    @SerialName("tag_name") val tagName: String = "",
    /** Human title; falls back to the tag when null. */
    val name: String? = null,
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubAsset> = emptyList(),
)

@Serializable
data class GitHubAsset(
    val name: String = "",
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
    val size: Long = 0,
)

// ---------------------------------------------------------------------------
// Domain result of a check.
// ---------------------------------------------------------------------------

/** A newer release than the installed one, ready to download + install. */
data class UpdateInfo(
    /** Normalized latest version (tag without the leading "v"). */
    val latestVersion: String,
    /** Release title (or tag) shown to the user. */
    val releaseName: String,
    /** Direct APK asset URL. */
    val downloadUrl: String,
    val assetName: String,
    val releaseNotes: String,
)

sealed interface UpdateCheck {
    /** Installed version is >= the latest release. */
    data object UpToDate : UpdateCheck

    /** A newer release with a downloadable APK exists. */
    data class Available(val info: UpdateInfo) : UpdateCheck

    /** The latest release exists but ships no .apk asset. */
    data object NoApkAsset : UpdateCheck

    /** Network / parse failure — surfaced, never fatal. */
    data class Error(val message: String) : UpdateCheck
}

/**
 * Semver-ish version comparator for GitHub tags vs the installed versionName.
 * Strips a leading "v"/"V", splits on ".", compares numeric components as ints
 * and anything else lexically, padding missing components with "0". Returns >0
 * when [a] is newer than [b], 0 when equal, <0 when older.
 */
object VersionCompare {

    fun normalize(version: String): String =
        version.trim().removePrefix("v").removePrefix("V")

    fun compare(a: String, b: String): Int {
        val pa = normalize(a).split('.')
        val pb = normalize(b).split('.')
        val n = maxOf(pa.size, pb.size)
        for (i in 0 until n) {
            val sa = pa.getOrNull(i) ?: "0"
            val sb = pb.getOrNull(i) ?: "0"
            val ia = sa.toIntOrNull()
            val ib = sb.toIntOrNull()
            val c = if (ia != null && ib != null) ia.compareTo(ib) else sa.compareTo(sb)
            if (c != 0) return c
        }
        return 0
    }
}