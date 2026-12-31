package su.paradisevpn.android.data

import android.content.Context

class SecureTokenStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val cipher = KeystoreAesGcm(KEY_ALIAS)

    init {
        synchronized(LOCK) {
            if (prefs.contains(KEY_FALLBACK_ACCESS) || prefs.contains(KEY_FALLBACK_REFRESH)) {
                prefs.edit().remove(KEY_FALLBACK_ACCESS).remove(KEY_FALLBACK_REFRESH).apply()
            }
        }
    }

    fun generation(): Long = synchronized(LOCK) { generation }

    fun <T> withGeneration(expected: Long, action: () -> T): T? = synchronized(LOCK) {
        if (generation == expected) action() else null
    }

    fun save(expected: Long, accessToken: String, refreshToken: String, isRefresh: Boolean = false): Boolean =
        withGeneration(expected) {
            memAccess = accessToken
            memRefresh = refreshToken

            val encryptedAccess = runCatching { cipher.encrypt(accessToken) }.getOrNull()
            val encryptedRefresh = runCatching { cipher.encrypt(refreshToken) }.getOrNull()

            if (encryptedAccess != null && encryptedRefresh != null) {
                prefs.edit().putString(KEY_ACCESS, encryptedAccess).putString(KEY_REFRESH, encryptedRefresh).commit()
            } else if (!isRefresh) {
                // A failed new login must not leave the previous account stored.
                // During renewal, preserve the last encrypted copy of the same session.
                prefs.edit().remove(KEY_ACCESS).remove(KEY_REFRESH).commit()
            }
            true
        } ?: false

    fun accessToken(): String? = synchronized(LOCK) {
        memAccess?.takeIf { it.isNotBlank() } ?: decryptStored(KEY_ACCESS)?.also { memAccess = it }
    }

    fun refreshToken(): String? = synchronized(LOCK) {
        memRefresh?.takeIf { it.isNotBlank() } ?: decryptStored(KEY_REFRESH)?.also { memRefresh = it }
    }

    fun hasSession(): Boolean = synchronized(LOCK) {
        !accessToken().isNullOrBlank() || !refreshToken().isNullOrBlank()
    }

    fun clear() {
        synchronized(LOCK) {
            generation++
            memAccess = null
            memRefresh = null
            prefs.edit().clear().apply()
        }
    }

    fun endSession(clearSessionData: () -> Unit): String? = synchronized(LOCK) {
        val refresh = refreshToken()
        clear()
        clearSessionData()
        refresh
    }

    private fun decryptStored(key: String): String? {
        val encrypted = prefs.getString(key, null) ?: return null
        return runCatching { cipher.decrypt(encrypted) }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    companion object {
        private val LOCK = Any()
        private var generation = 0L
        @Volatile private var memAccess: String? = null
        @Volatile private var memRefresh: String? = null

        private const val PREFS_NAME = "paradise_secure_session"
        private const val KEY_ACCESS = "access"
        private const val KEY_REFRESH = "refresh"
        private const val KEY_FALLBACK_ACCESS = "fb_acc"
        private const val KEY_FALLBACK_REFRESH = "fb_ref"
        private const val KEY_ALIAS = "paradise_session_key"
    }
}
