package st.ppvs.android.data.auth

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

private val Context.oauthDataStore by preferencesDataStore(name = "ppvs_oauth")

/**
 * The OAuth "pending login" record — the app's equivalent of the site's
 * localStorage pending-login blob (`{n, h, p, ts, to, ru}`). Holds the
 * CSRF nonce + provider + start timestamp between launching the provider's
 * Custom Tab and the callback landing; [validate] enforces the same rules
 * the site's callback page enforces (nonce match, 10-minute expiry).
 */
@Singleton
class PendingOAuth @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    /** Injectable clock for tests (expiry window is 10 minutes). */
    var now: () -> Long = System::currentTimeMillis

    data class Pending(
        val nonce: String,
        val provider: String,
        val startedAt: Long,
    )

    suspend fun begin(provider: String): String {
        val nonce = ByteArray(16).also { SecureRandom().nextBytes(it) }
            .joinToString("") { "%02x".format(it) }
        val startedAt = now()
        context.oauthDataStore.edit { prefs ->
            prefs[nonceKey] = nonce
            prefs[providerKey] = provider
            prefs[startedAtKey] = startedAt
        }
        return nonce
    }

    /** Provider id of the in-flight login, if any. */
    suspend fun currentProvider(): String? =
        context.oauthDataStore.data.first()[providerKey]

    /** Null when nothing is pending, the nonce mismatched, or it expired. */
    suspend fun validate(nonce: String, provider: String): Boolean {
        val prefs = context.oauthDataStore.data.first()
        val expected = prefs[nonceKey] ?: return false
        val pendingProvider = prefs[providerKey] ?: return false
        val startedAt = prefs[startedAtKey] ?: 0L
        if (expected != nonce || pendingProvider != provider) return false
        if (now() - startedAt > MAX_AGE_MS) return false
        clear()
        return true
    }

    suspend fun clear() {
        context.oauthDataStore.edit { prefs ->
            prefs.remove(nonceKey)
            prefs.remove(providerKey)
            prefs.remove(startedAtKey)
        }
    }

    companion object {
        /** Same expiry the site's callback page enforces (6e5 ms). */
        const val MAX_AGE_MS = 600_000L
        private val nonceKey = stringPreferencesKey("nonce")
        private val providerKey = stringPreferencesKey("provider")
        private val startedAtKey = longPreferencesKey("started_at")
    }
}