package su.paradisevpn.android.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

class AppUpdatePreferences(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var autoCheckUpdates: Boolean
        get() = prefs.getBoolean(KEY_AUTO_CHECK, true)
        set(value) = prefs.edit { putBoolean(KEY_AUTO_CHECK, value) }

    var lastIgnoredVersion: String?
        get() = prefs.getString(KEY_IGNORED_VERSION, null)
        set(value) = prefs.edit { putString(KEY_IGNORED_VERSION, value) }

    companion object {
        private const val PREFS_NAME = "paradise_update_prefs"
        private const val KEY_AUTO_CHECK = "auto_check_updates"
        private const val KEY_IGNORED_VERSION = "ignored_version"
    }
}
