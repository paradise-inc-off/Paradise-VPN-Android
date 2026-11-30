package su.paradisevpn.android.vpn

import android.content.Context

/** Persists the user's last chosen location so the Quick Settings tile can reuse it. */
class VpnSelectionStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("paradise_vpn_selection", Context.MODE_PRIVATE)

    fun selectedServerId(): String = prefs.getString(KEY_SERVER_ID, "auto")
        ?.takeIf { it.isNotBlank() }
        ?: "auto"

    fun saveSelectedServerId(id: String) {
        prefs.edit().putString(KEY_SERVER_ID, id.ifBlank { "auto" }).apply()
    }

    companion object {
        private const val KEY_SERVER_ID = "selected_server_id"
    }
}
