package su.paradisevpn.android.data

import android.content.Context

class OnboardingPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var completed: Boolean
        get() = prefs.getBoolean(KEY_COMPLETED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_COMPLETED, value).apply()
        }

    companion object {
        private const val PREFS = "paradise_onboarding"
        private const val KEY_COMPLETED = "completed"
    }
}
