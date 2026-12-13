package st.ppvs.android.data.auth

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import st.ppvs.android.domain.AuthUser
import javax.inject.Inject
import javax.inject.Singleton

private val Context.authDataStore by preferencesDataStore(name = "ppvs_auth")

/**
 * Session storage (Phase 7). The site keeps the session string in
 * `localStorage["session"]`; the app keeps the equivalent in DataStore,
 * encrypted with an AES-GCM key that lives in the Android Keystore
 * (non-exportable, hardware-backed where available) — the
 * "Keystore/EncryptedSharedPreferences" item of the task list, with the
 * Keystore doing the crypto and DataStore the storage (security-crypto's
 * EncryptedSharedPreferences is deprecated upstream).
 *
 * Holds the in-memory mirror the rest of the app reads: [session] for the
 * `Auth` header (via [currentSession], synchronous for the interceptor) and
 * [user] for the authenticated UI. [initialize] runs once at startup and
 * decrypts whatever was persisted; a key that no longer decrypts (keystore
 * reset, restore from another device) logs the session out.
 */
@Singleton
class SessionStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json,
    private val cipher: SessionCipher,
) {

    private val sessionKey = stringPreferencesKey("session")
    private val userKey = stringPreferencesKey("user")

    private val _session = MutableStateFlow<String?>(null)
    val session: StateFlow<String?> = _session.asStateFlow()

    private val _user = MutableStateFlow<AuthUser?>(null)
    val user: StateFlow<AuthUser?> = _user.asStateFlow()

    /** True once [initialize] has run (even if it found nothing). */
    @Volatile
    var initialized: Boolean = false
        private set

    /** Startup: decrypt the persisted session/user, if any. */
    suspend fun initialize() {
        if (initialized) return
        val prefs = context.authDataStore.data.first()
        val encrypted = prefs[sessionKey]
        if (encrypted != null) {
            runCatching { cipher.decrypt(encrypted) }.getOrNull()?.let { _session.value = it }
        }
        prefs[userKey]?.let { raw ->
            runCatching { json.decodeFromString<AuthUser>(raw) }.getOrNull()
                ?.let { _user.value = it }
        }
        // A session without a decryptable body is useless; drop it.
        if (_session.value == null && encrypted != null) clear()
        initialized = true
    }

    /** Synchronous read for [AuthInterceptor] (OkHttp threads). */
    fun currentSession(): String? = _session.value

    /** Persist a fresh login (session + user state). */
    suspend fun save(session: String, user: AuthUser?) {
        _session.value = session
        _user.value = user
        context.authDataStore.edit { prefs ->
            prefs[sessionKey] = cipher.encrypt(session)
            if (user != null) prefs[userKey] = json.encodeToString(AuthUser.serializer(), user)
            else prefs.remove(userKey)
        }
    }

    /** Refresh the cached user record (session unchanged). */
    suspend fun updateUser(user: AuthUser) {
        _user.value = user
        context.authDataStore.edit { prefs ->
            prefs[userKey] = json.encodeToString(AuthUser.serializer(), user)
        }
    }

    /** Log out: drop the in-memory + persisted session. */
    suspend fun clear() {
        _session.value = null
        _user.value = null
        context.authDataStore.edit { prefs ->
            prefs.remove(sessionKey)
            prefs.remove(userKey)
        }
    }

}