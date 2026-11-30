package su.paradisevpn.android.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Small local cache used by the UI, background refresh and VPN service. */
class SubscriptionConfigCache(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val cacheDir = File(appContext.filesDir, "subscription_cache").apply { mkdirs() }
    private val cipher = KeystoreAesGcm(CACHE_KEY_ALIAS)

    var subscriptionUrl: String?
        get() {
            prefs.getString(KEY_URL_ENCRYPTED, null)?.let { encrypted ->
                return runCatching { cipher.decrypt(encrypted) }
                    .onFailure { clear() }
                    .getOrNull()
            }
            return prefs.getString(KEY_URL_LEGACY, null)?.also { legacy ->
                runCatching { subscriptionUrl = legacy }
            }
        }
        set(value) {
            val editor = prefs.edit().remove(KEY_URL_LEGACY)
            if (value == null) editor.remove(KEY_URL_ENCRYPTED)
            else editor.putString(KEY_URL_ENCRYPTED, cipher.encrypt(value))
            editor.apply()
        }

    fun saveNodes(nodes: List<ParadiseNode>) {
        val array = JSONArray()
        nodes.forEach { node ->
            array.put(JSONObject().apply {
                put("id", node.id)
                put("name", node.name)
                put("protocol", node.protocol)
                put("address", node.address ?: JSONObject.NULL)
                put("port", node.port ?: JSONObject.NULL)
                put("transport", node.transport ?: JSONObject.NULL)
                put("security", node.security ?: JSONObject.NULL)
                put("country", node.countryCode ?: JSONObject.NULL)
                put("raw", node.rawConfig)
            })
        }
        secureWrite(File(cacheDir, NODES_FILE), array.toString())
    }

    fun loadNodes(): List<ParadiseNode> = runCatching {
        val file = File(cacheDir, NODES_FILE)
        if (!file.isFile) return emptyList()
        val raw = secureRead(file) ?: return emptyList()
        val wasLegacy = !raw.encrypted
        val array = JSONArray(raw.text)
        val nodes = buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                add(
                    ParadiseNode(
                        id = item.optString("id"),
                        name = item.optString("name"),
                        protocol = item.optString("protocol"),
                        address = item.optNullableString("address"),
                        port = item.optInt("port").takeIf { item.has("port") && !item.isNull("port") },
                        transport = item.optNullableString("transport"),
                        security = item.optNullableString("security"),
                        countryCode = item.optNullableString("country"),
                        rawConfig = item.optString("raw"),
                    ),
                )
            }
        }
        if (wasLegacy) runCatching { saveNodes(nodes) }
        nodes
    }.getOrDefault(emptyList())

    fun saveProfiles(profiles: List<ParadiseXrayProfile>) {
        val array = JSONArray()
        profiles.forEach { profile ->
            array.put(JSONObject().apply {
                put("id", profile.id)
                put("name", profile.name)
                put("raw", profile.rawConfig)
                put("addresses", JSONArray(profile.outboundAddresses.toList()))
            })
        }
        secureWrite(File(cacheDir, PROFILES_FILE), array.toString())
    }

    fun loadProfiles(): List<ParadiseXrayProfile> = runCatching {
        val file = File(cacheDir, PROFILES_FILE)
        if (!file.isFile) return emptyList()
        val raw = secureRead(file) ?: return emptyList()
        val wasLegacy = !raw.encrypted
        val array = JSONArray(raw.text)
        val profiles = buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val addresses = item.optJSONArray("addresses")
                add(
                    ParadiseXrayProfile(
                        id = item.optString("id"),
                        name = item.optString("name"),
                        rawConfig = item.optString("raw"),
                        outboundAddresses = buildSet {
                            if (addresses != null) for (j in 0 until addresses.length()) {
                                addresses.optString(j).takeIf { it.isNotBlank() }?.let(::add)
                            }
                        },
                    ),
                )
            }
        }
        if (wasLegacy) runCatching { saveProfiles(profiles) }
        profiles
    }.getOrDefault(emptyList())

    fun saveUser(user: ParadiseUser) {
        val json = JSONObject().apply {
            put("id", user.id)
            put("telegramId", user.telegramId ?: JSONObject.NULL)
            put("username", user.username ?: JSONObject.NULL)
            put("firstName", user.firstName ?: JSONObject.NULL)
            put("lastName", user.lastName ?: JSONObject.NULL)
            put("email", user.email ?: JSONObject.NULL)
            put("emailVerified", user.emailVerified)
            put("balanceKopeks", user.balanceKopeks)
            put("balanceRubles", user.balanceRubles)
            put("referralCode", user.referralCode ?: JSONObject.NULL)
            put("language", user.language)
            put("authType", user.authType)
        }
        secureWrite(File(cacheDir, USER_FILE), json.toString())
    }

    fun loadUser(): ParadiseUser? = runCatching {
        val file = File(cacheDir, USER_FILE)
        if (!file.isFile) return null
        val raw = secureRead(file) ?: return null
        val json = JSONObject(raw.text)
        ParadiseUser(
            id = json.getLong("id"),
            telegramId = if (json.has("telegramId") && !json.isNull("telegramId")) json.getLong("telegramId") else null,
            username = json.optNullableString("username"),
            firstName = json.optNullableString("firstName"),
            lastName = json.optNullableString("lastName"),
            email = json.optNullableString("email"),
            emailVerified = json.optBoolean("emailVerified", false),
            balanceKopeks = json.optLong("balanceKopeks", 0L),
            balanceRubles = json.optDouble("balanceRubles", 0.0),
            referralCode = json.optNullableString("referralCode"),
            language = json.optString("language", "ru"),
            authType = json.optString("authType", "email"),
        )
    }.getOrNull()

    fun saveSubscription(subscription: ParadiseSubscription) {
        val json = JSONObject().apply {
            put("id", subscription.id)
            put("status", subscription.status)
            put("isTrial", subscription.isTrial)
            put("endDate", subscription.endDate)
            put("daysLeft", subscription.daysLeft)
            put("hoursLeft", subscription.hoursLeft)
            put("minutesLeft", subscription.minutesLeft)
            put("timeLeftDisplay", subscription.timeLeftDisplay)
            put("trafficLimitGb", subscription.trafficLimitGb)
            put("trafficUsedGb", subscription.trafficUsedGb)
            put("trafficUsedPercent", subscription.trafficUsedPercent)
            put("deviceLimit", subscription.deviceLimit)
            put("autopayEnabled", subscription.autopayEnabled)
            put("autopayDaysBefore", subscription.autopayDaysBefore)
            put("subscriptionUrl", subscription.subscriptionUrl ?: JSONObject.NULL)
            put("hideSubscriptionLink", subscription.hideSubscriptionLink)
            put("isActive", subscription.isActive)
            put("isExpired", subscription.isExpired)
            put("isLimited", subscription.isLimited)
            put("tariffId", subscription.tariffId ?: JSONObject.NULL)
            put("tariffName", subscription.tariffName ?: JSONObject.NULL)
        }
        secureWrite(File(cacheDir, SUBSCRIPTION_FILE), json.toString())
    }

    fun loadSubscription(): ParadiseSubscription? = runCatching {
        val file = File(cacheDir, SUBSCRIPTION_FILE)
        if (!file.isFile) return null
        val raw = secureRead(file) ?: return null
        val json = JSONObject(raw.text)
        ParadiseSubscription(
            id = json.getLong("id"),
            status = json.optString("status", "active"),
            isTrial = json.optBoolean("isTrial", false),
            endDate = json.optString("endDate", ""),
            daysLeft = json.optInt("daysLeft", 0),
            hoursLeft = json.optInt("hoursLeft", 0),
            minutesLeft = json.optInt("minutesLeft", 0),
            timeLeftDisplay = json.optString("timeLeftDisplay", ""),
            trafficLimitGb = json.optDouble("trafficLimitGb", 0.0),
            trafficUsedGb = json.optDouble("trafficUsedGb", 0.0),
            trafficUsedPercent = json.optDouble("trafficUsedPercent", 0.0),
            deviceLimit = json.optInt("deviceLimit", 1),
            servers = emptyList(),
            autopayEnabled = json.optBoolean("autopayEnabled", false),
            autopayDaysBefore = json.optInt("autopayDaysBefore", 1),
            subscriptionUrl = json.optNullableString("subscriptionUrl"),
            hideSubscriptionLink = json.optBoolean("hideSubscriptionLink", false),
            isActive = json.optBoolean("isActive", true),
            isExpired = json.optBoolean("isExpired", false),
            isLimited = json.optBoolean("isLimited", false),
            tariffId = if (json.has("tariffId") && !json.isNull("tariffId")) json.getLong("tariffId") else null,
            tariffName = json.optNullableString("tariffName"),
        )
    }.getOrNull()

    fun saveBalance(balance: ParadiseBalance) {
        val json = JSONObject().apply {
            put("balanceKopeks", balance.balanceKopeks)
            put("balanceRubles", balance.balanceRubles)
        }
        secureWrite(File(cacheDir, BALANCE_FILE), json.toString())
    }

    fun loadBalance(): ParadiseBalance? = runCatching {
        val file = File(cacheDir, BALANCE_FILE)
        if (!file.isFile) return null
        val raw = secureRead(file) ?: return null
        val json = JSONObject(raw.text)
        ParadiseBalance(
            balanceKopeks = json.optLong("balanceKopeks", 0L),
            balanceRubles = json.optDouble("balanceRubles", 0.0),
        )
    }.getOrNull()

    fun clear() {
        prefs.edit().remove(KEY_URL_LEGACY).remove(KEY_URL_ENCRYPTED).apply()
        File(cacheDir, NODES_FILE).delete()
        File(cacheDir, PROFILES_FILE).delete()
        File(cacheDir, USER_FILE).delete()
        File(cacheDir, SUBSCRIPTION_FILE).delete()
        File(cacheDir, BALANCE_FILE).delete()
    }

    /** Remove every credential/config that could start VPN, while preserving account UI data. */
    fun clearVpnAccess() {
        prefs.edit().remove(KEY_URL_LEGACY).remove(KEY_URL_ENCRYPTED).apply()
        File(cacheDir, NODES_FILE).delete()
        File(cacheDir, PROFILES_FILE).delete()
        File(cacheDir, SUBSCRIPTION_FILE).delete()
    }

    private fun secureWrite(target: File, text: String) {
        atomicWrite(target, ENCRYPTED_PREFIX + cipher.encrypt(text))
    }

    private fun secureRead(target: File): SecureText? {
        val stored = runCatching { target.readText() }.getOrNull() ?: return null
        if (!stored.startsWith(ENCRYPTED_PREFIX)) return SecureText(stored, encrypted = false)
        return runCatching {
            SecureText(cipher.decrypt(stored.removePrefix(ENCRYPTED_PREFIX)), encrypted = true)
        }.onFailure { target.delete() }.getOrNull()
    }

    private fun atomicWrite(target: File, text: String) {
        target.parentFile?.mkdirs()
        val temp = File(target.parentFile, "${target.name}.tmp")
        temp.writeText(text)
        if (target.exists()) target.delete()
        if (!temp.renameTo(target)) {
            target.writeText(text)
            temp.delete()
        }
    }

    private fun JSONObject.optNullableString(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

    private data class SecureText(val text: String, val encrypted: Boolean)

    companion object {
        private const val PREFS = "paradise_subscription_cache"
        private const val KEY_URL_LEGACY = "subscription_url"
        private const val KEY_URL_ENCRYPTED = "subscription_url_encrypted"
        private const val CACHE_KEY_ALIAS = "paradise_subscription_cache_key"
        private const val ENCRYPTED_PREFIX = "PARADISE_ENCRYPTED_V1\n"
        private const val NODES_FILE = "nodes.json"
        private const val PROFILES_FILE = "xray_profiles.json"
        private const val USER_FILE = "user.json"
        private const val SUBSCRIPTION_FILE = "subscription.json"
        private const val BALANCE_FILE = "balance.json"
    }
}
