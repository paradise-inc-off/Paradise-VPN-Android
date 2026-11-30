package su.paradisevpn.android.data

import android.content.Context
import android.content.SharedPreferences

class AppRoutingPreferences(context: Context) {
    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var isWhitelist: Boolean
        get() = prefs.getBoolean(KEY_IS_WHITELIST, false)
        set(value) {
            prefs.edit().putBoolean(KEY_IS_WHITELIST, value).apply()
        }

    var selectedApps: Set<String>
        get() = prefs.getStringSet(KEY_SELECTED_APPS, emptySet()) ?: emptySet()
        set(value) {
            prefs.edit().putStringSet(KEY_SELECTED_APPS, value).apply()
        }

    var isEnabled: Boolean
        get() = prefs.getBoolean(KEY_IS_ENABLED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_IS_ENABLED, value).apply()
        }

    companion object {
        private const val PREFS = "paradise_app_routing"
        private const val KEY_IS_WHITELIST = "is_whitelist"
        private const val KEY_SELECTED_APPS = "selected_apps"
        private const val KEY_IS_ENABLED = "is_enabled"
    }
}
