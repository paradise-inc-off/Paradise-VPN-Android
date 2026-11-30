package su.paradisevpn.android.data

import android.content.Context

class TrialOfferPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun wasSeen(userId: Long): Boolean = prefs.getBoolean("$KEY_PREFIX$userId", false)

    fun markSeen(userId: Long) {
        prefs.edit().putBoolean("$KEY_PREFIX$userId", true).apply()
    }

    companion object {
        private const val PREFS = "paradise_trial_offer"
        private const val KEY_PREFIX = "seen_"
    }
}
