package su.paradisevpn.android.data

import android.content.Context

/** User preferences for keeping the personal Paradise Backend subscription fresh. */
class SubscriptionRefreshSettings(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var refreshOnLaunch: Boolean
        get() = prefs.getBoolean(KEY_ON_LAUNCH, true)
        set(value) { prefs.edit().putBoolean(KEY_ON_LAUNCH, value).apply() }

    /** 0 disables periodic refresh. */
    var intervalHours: Long
        get() = prefs.getLong(KEY_INTERVAL_HOURS, 12L)
        set(value) {
            val normalized = value.takeIf { it in ALLOWED_INTERVALS } ?: 12L
            prefs.edit().putLong(KEY_INTERVAL_HOURS, normalized).apply()
        }

    val lastRefreshMillis: Long
        get() = prefs.getLong(KEY_LAST_REFRESH, 0L)

    fun markRefreshed(atMillis: Long = System.currentTimeMillis()) {
        prefs.edit().putLong(KEY_LAST_REFRESH, atMillis).apply()
    }

    fun resetLastRefresh() {
        prefs.edit().remove(KEY_LAST_REFRESH).apply()
    }

    companion object {
        private const val PREFS = "paradise_subscription_refresh"
        private const val KEY_ON_LAUNCH = "refresh_on_launch"
        private const val KEY_INTERVAL_HOURS = "interval_hours"
        private const val KEY_LAST_REFRESH = "last_refresh_ms"
        val ALLOWED_INTERVALS = setOf(0L, 6L, 12L, 24L)
    }
}
