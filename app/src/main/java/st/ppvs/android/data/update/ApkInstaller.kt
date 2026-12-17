package st.ppvs.android.data.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/**
 * Downloads a release APK and hands it to the system installer.
 *
 * The file lands in the app-owned external files dir (`updates/`), which needs
 * no storage permission and is exposed to the installer through the
 * [FileProvider] declared in the manifest (authority `<package>.fileprovider`,
 * paths in `res/xml/file_paths.xml`). Installation uses
 * [Intent.ACTION_VIEW] with the package-archive MIME type — the most
 * compatible path across API 26+ (no PackageInstaller session required).
 */
@Singleton
class ApkInstaller @Inject constructor(
    @Named("github") private val client: OkHttpClient,
    @ApplicationContext private val context: Context,
) {

    /** App-owned dir for downloaded APKs; created on first use. */
    fun updatesDir(): File =
        File(context.getExternalFilesDir(null) ?: context.cacheDir, "updates")
            .apply { mkdirs() }

    /**
     * Stream [url] to a new file under [updatesDir], reporting 0..1 progress.
     * Throws on a non-2xx response or an empty body.
     */
    suspend fun download(
        url: String,
        onProgress: (Float) -> Unit = {},
    ): File = withContext(Dispatchers.IO) {
        val request = okhttp3.Request.Builder().url(url).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            val body = response.body ?: error("Empty response body")
            val total = body.contentLength()
            val dest = File(updatesDir(), "update-${System.currentTimeMillis()}.apk")
            dest.outputStream().use { out ->
                body.byteStream().use { input ->
                    val buffer = ByteArray(16 * 1024)
                    var done = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        out.write(buffer, 0, read)
                        done += read
                        if (total > 0) onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
            dest
        }
    }

    /** Fire the system installer for a downloaded APK. */
    fun install(file: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            // setDataAndType, not `type =` after the data URI: assigning the
            // type alone clears the data (lint IntentReset, QA-04).
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_ACTIVITY_NEW_TASK,
            )
        }
        context.startActivity(intent)
    }
}