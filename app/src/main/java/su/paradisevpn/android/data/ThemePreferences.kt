package su.paradisevpn.android.data

import android.content.Context

class ThemePreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("paradise_theme", Context.MODE_PRIVATE)

    var useAndroidAccent: Boolean
        get() = prefs.getBoolean("dynamic_color", false)
        set(value) {
            prefs.edit().putBoolean("dynamic_color", value).apply()
        }
}
