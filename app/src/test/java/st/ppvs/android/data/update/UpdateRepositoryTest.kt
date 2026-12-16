package st.ppvs.android.data.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import retrofit2.Retrofit

/**
 * Update detection: [UpdateRepository.decide] maps a GitHub release + installed
 * version to UpToDate/Available/NoApkAsset, and [UpdateRepository.check] wires
 * the Retrofit call + version read end to end against a MockWebServer.
 */
class UpdateRepositoryTest {

    private val json = Json { ignoreUnknownKeys = true }

    private fun repoReturning(installed: String, api: GitHubReleaseApi): UpdateRepository {
        val pm = mockk<PackageManager>()
        every { pm.getPackageInfo(any<String>(), any<Int>()) } returns
            PackageInfo().apply { versionName = installed }
        val ctx = mockk<Context>()
        every { ctx.packageManager } returns pm
        every { ctx.packageName } returns "st.ppvs.android"
        return UpdateRepository(api, ctx)
    }

    private fun release(tag: String, assets: List<GitHubAsset> = listOf(GitHubAsset("app.apk", "https://x/app.apk"))) =
        GitHubRelease(tagName = tag, assets = assets)

    // --- decide(): pure logic ---------------------------------------------

    @Test
    fun `newer tag with apk is Available`() {
        val result = UpdateRepository.decide(release("v1.0.1"), "1.0.0")
        assertTrue(result is UpdateCheck.Available)
        assertEquals("1.0.1", (result as UpdateCheck.Available).info.latestVersion)
        assertEquals("https://x/app.apk", result.info.downloadUrl)
    }

    @Test
    fun `same version is UpToDate`() {
        assertEquals(UpdateCheck.UpToDate, UpdateRepository.decide(release("v1.0.0"), "1.0.0"))
    }

    @Test
    fun `older tag is UpToDate`() {
        assertEquals(UpdateCheck.UpToDate, UpdateRepository.decide(release("v0.9.0"), "1.0.0"))
    }

    @Test
    fun `release without apk asset is NoApkAsset`() {
        assertEquals(
            UpdateCheck.NoApkAsset,
            UpdateRepository.decide(release("v1.0.1", assets = listOf(GitHubAsset("src.zip", "https://x/src.zip"))), "1.0.0"),
        )
    }

    @Test
    fun `draft release is NoApkAsset`() {
        assertEquals(
            UpdateCheck.NoApkAsset,
            UpdateRepository.decide(release("v1.0.1").copy(draft = true), "1.0.0"),
        )
    }

    // --- check(): network + version read ----------------------------------

    @Test
    fun `check parses a newer release as Available`() = runTest {
        val server = MockWebServer().apply {
            enqueue(
                MockResponse.Builder()
                    .body(
                        """{"tag_name":"v1.0.1","name":"1.0.1","assets":[{"name":"app.apk","browser_download_url":"https://x/app.apk"}]}""",
                    )
                    .build(),
            )
            start()
        }
        try {
            val api = Retrofit.Builder()
                .baseUrl(server.url("/"))
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(GitHubReleaseApi::class.java)
            val result = repoReturning("1.0.0", api).check()
            assertTrue(result is UpdateCheck.Available)
            assertEquals("1.0.1", (result as UpdateCheck.Available).info.latestVersion)
        } finally {
            server.close()
        }
    }

    @Test
    fun `check maps an http failure to Error`() = runTest {
        val server = MockWebServer().apply {
            enqueue(MockResponse.Builder().code(500).body("boom").build())
            start()
        }
        try {
            val api = Retrofit.Builder()
                .baseUrl(server.url("/"))
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(GitHubReleaseApi::class.java)
            assertTrue(repoReturning("1.0.0", api).check() is UpdateCheck.Error)
        } finally {
            server.close()
        }
    }
}