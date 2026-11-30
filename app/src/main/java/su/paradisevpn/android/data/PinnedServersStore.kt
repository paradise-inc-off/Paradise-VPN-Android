package su.paradisevpn.android.data

import android.content.Context

/**
 * Persists the set of server IDs that the user has pinned ("favourited").
 * Pinned servers appear at the top of the location list, below the Auto entry.
 */
class PinnedServersStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun pinnedIds(): Set<String> =
        prefs.getStringSet(KEY_PINNED, emptySet()) ?: emptySet()

    fun isPinned(serverId: String): Boolean = serverId in pinnedIds()

    fun pin(serverId: String) {
        val current = pinnedIds().toMutableSet()
        current.add(serverId)
        prefs.edit().putStringSet(KEY_PINNED, current).apply()
    }

    fun unpin(serverId: String) {
        val current = pinnedIds().toMutableSet()
        current.remove(serverId)
        prefs.edit().putStringSet(KEY_PINNED, current).apply()
    }

    fun toggle(serverId: String) {
        if (isPinned(serverId)) unpin(serverId) else pin(serverId)
    }

    companion object {
        private const val PREFS_NAME = "paradise_pinned_servers"
        private const val KEY_PINNED = "pinned_server_ids"
    }
}
