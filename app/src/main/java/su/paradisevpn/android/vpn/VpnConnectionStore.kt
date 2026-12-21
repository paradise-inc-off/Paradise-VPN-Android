package su.paradisevpn.android.vpn

import android.content.Context
import org.json.JSONObject
import su.paradisevpn.android.data.KeystoreAesGcm

internal data class VpnConnectionRequest(
    val subscriptionUrl: String,
    val feedKey: String,
    val displayName: String,
    val address: String?,
    val port: Int?,
    val auto: Boolean,
)

/** Persists the user's desired connection so a sticky VpnService can recover safely. */
internal class VpnConnectionStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val cipher = KeystoreAesGcm(KEY_ALIAS)

    fun save(request: VpnConnectionRequest) {
        val json = JSONObject()
            .put("subscription_url", request.subscriptionUrl)
            .put("feed_key", request.feedKey)
            .put("display_name", request.displayName)
            .put("address", request.address ?: JSONObject.NULL)
            .put("port", request.port ?: JSONObject.NULL)
            .put("auto", request.auto)
        prefs.edit().putString(KEY_REQUEST, cipher.encrypt(json.toString())).commit()
    }

    fun load(): VpnConnectionRequest? {
        val encrypted = prefs.getString(KEY_REQUEST, null) ?: return null
        return runCatching {
            val json = JSONObject(cipher.decrypt(encrypted))
            VpnConnectionRequest(
                feedKey = json.getString("feed_key"),
                subscriptionUrl = json.getString("subscription_url")
                    .takeIf { it.startsWith("https://", ignoreCase = true) }
                    ?: error("Invalid subscription URL"),
                displayName = json.optString("display_name").ifBlank { "Auto" },
                address = json.optString("address").takeIf { json.has("address") && !json.isNull("address") && it.isNotBlank() },
                port = json.optInt("port").takeIf { json.has("port") && !json.isNull("port") && it > 0 },
                auto = json.optBoolean("auto"),
            )
        }.onFailure { clear() }.getOrNull()
    }

    fun clear() {
        prefs.edit().remove(KEY_REQUEST).commit()
    }

    private companion object {
        const val PREFS = "paradise_vpn_connection"
        const val KEY_REQUEST = "desired_connection"
        const val KEY_ALIAS = "paradise_vpn_connection_key"
    }
}
