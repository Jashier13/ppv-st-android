package st.ppvs.android.data.repo

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import st.ppvs.android.domain.EmoteEntry
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/**
 * The site's 7TV emote table (`https://ppv.st/assets/7tv.json`, 225 entries
 * on 2026-12-19) — the source of truth for `:Name:` tokens in chat text
 * (see [st.ppvs.android.domain.ChatTextParser]). Fetched once per process
 * over the plain client (the failover interceptor retargets to api hosts,
 * which don't serve `/assets/`); published as name → emote id. A failed
 * fetch leaves the table empty and chat renders tokens as plain text.
 */
@Singleton
class EmotesRepository @Inject constructor(
    @Named("plain") private val client: OkHttpClient,
    private val json: Json,
) {

    private val _emotes = MutableStateFlow<Map<String, String>>(emptyMap())
    val emotes: StateFlow<Map<String, String>> = _emotes.asStateFlow()

    @Volatile
    private var loaded = false

    suspend fun load() {
        if (loaded) return
        loaded = true
        val body = withContext(Dispatchers.IO) {
            runCatching {
                client.newCall(
                    okhttp3.Request.Builder().url(URL).build(),
                ).execute().use { response ->
                    if (!response.isSuccessful) error("7tv.json HTTP ${response.code}")
                    response.body?.string()
                }
            }.getOrNull()
        } ?: return
        val entries = runCatching {
            json.decodeFromString<List<EmoteEntry>>(body)
        }.getOrNull() ?: return
        _emotes.value = entries.associate { it.name to it.id }
        Timber.d("Emotes loaded: %d", _emotes.value.size)
    }

    companion object {
        private const val URL = "https://ppv.st/assets/7tv.json"
    }
}
