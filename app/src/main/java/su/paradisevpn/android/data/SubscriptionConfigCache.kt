package su.paradisevpn.android.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import android.util.AtomicFile
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import su.paradisevpn.android.vpn.XrayTunConfigAdapter

internal data class FeedBinding(val accountId: Long, val subscriptionId: Long, val url: String, val key: String) {
    fun matches(account: Long, subscription: Long, link: String) =
        accountId == account && subscriptionId == subscription && url == link
}

internal data class FeedSnapshot(
    val nodes: List<ParadiseNode>,
    val profiles: List<ParadiseXrayProfile>,
    val fetchedAt: Long,
) {
    fun locations(): ServerLocations {
        val auto = profiles.firstOrNull { it.isAuto } ?: profiles.firstOrNull { it.hasBalancer }
        val name = auto?.name?.takeIf { it.isNotBlank() }
            ?: nodes.firstOrNull { it.name.contains("auto", ignoreCase = true) }?.name
        return ServerLocations(XrayTunConfigAdapter.withLocationProbes(nodes, profiles, auto), name)
    }
}

/** Small local cache used by the UI, background refresh and VPN service. */
class SubscriptionConfigCache(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val cacheDir = File(appContext.filesDir, "subscription_cache").apply { mkdirs() }
    private val cipher = KeystoreAesGcm(CACHE_KEY_ALIAS)

    // A new key invalidates every previous file, worker and persisted VPN request,
    // including the case where a subscription is reissued at the same URL.
    internal fun binding(): FeedBinding? = synchronized(lock) {
        runCatching {
            val file = File(cacheDir, SUBSCRIPTION_FILE)
            val record = secureRead(file)?.takeIf { it.encrypted } ?: return null
            val json = JSONObject(record.text)
            if (subscriptionEnded(json.optString("endDate"))) return null
            FeedBinding(json.getLong("accountId"), json.getLong("id"),
                json.getString("subscriptionUrl"), json.getString("feedKey"))
        }.getOrNull()
    }

    internal fun bind(accountId: Long, subscription: ParadiseSubscription): FeedBinding = synchronized(lock) {
        require(subscription.isActive && !subscription.isExpired && !subscriptionEnded(subscription.endDate))
        val url = requireNotNull(subscription.subscriptionUrl?.takeIf { it.isNotBlank() })
        val previous = binding()
        val binding = previous?.takeIf { it.matches(accountId, subscription.id, url) }
            ?: FeedBinding(accountId, subscription.id, url, UUID.randomUUID().toString())
        if (previous != binding) clearVpnAccess()
        saveSubscription(subscription, binding)
        binding
    }

    internal fun updateIfCurrent(
        previous: FeedBinding,
        accountId: Long,
        subscription: ParadiseSubscription?,
    ): FeedBinding? = synchronized(lock) {
        if (previous != binding()) return null
        if (subscription == null || subscription.subscriptionUrl.isNullOrBlank()) {
            clearVpnAccess()
            return null
        }
        bind(accountId, subscription)
    }

    fun loadLocations(): ServerLocations = binding()?.let { snapshot(it)?.locations() } ?: ServerLocations()

    internal fun snapshot(expected: FeedBinding): FeedSnapshot? = synchronized(lock) {
        if (expected != binding()) return null
        runCatching {
            val data = secureRead(File(cacheDir, SNAPSHOT_FILE))?.takeIf { it.encrypted } ?: return null
            val json = JSONObject(data.text)
            if (json.getString("feedKey") != expected.key) return null
            FeedSnapshot(decodeNodes(json.getJSONArray("nodes")),
                decodeProfiles(json.getJSONArray("profiles")), json.getLong("fetchedAt"))
        }.getOrNull()
    }

    private fun publish(expected: FeedBinding, snapshot: FeedSnapshot) = synchronized(lock) {
        check(expected == binding()) { "Subscription changed while refreshing" }
        val record = JSONObject().put("feedKey", expected.key)
            .put("fetchedAt", snapshot.fetchedAt)
            .put("nodes", encodeNodes(snapshot.nodes))
            .put("profiles", encodeProfiles(snapshot.profiles))
        secureWrite(File(cacheDir, SNAPSHOT_FILE), record.toString())
        SubscriptionRefreshSettings(appContext).markRefreshed(snapshot.fetchedAt)
    }

    // One writer across the dashboard, worker, tile and service. No cache lock during HTTP.
    internal suspend fun refresh(
        expected: FeedBinding,
        client: BackendSubscriptionClient,
        forConnection: Boolean = false,
    ): FeedSnapshot = withContext(Dispatchers.IO) {
        refreshMutex.withLock {
            check(binding() == expected) { "Subscription changed" }
            val cached = if (forConnection) snapshot(expected) else null
            val settings = SubscriptionRefreshSettings(appContext)
            val age = System.currentTimeMillis() - (cached?.fetchedAt ?: 0L)
            val ttl = (settings.intervalHours.takeIf { it > 0 } ?: 12L) * 3_600_000L
            if (cached != null && cached.profiles.isNotEmpty() && age in 0..ttl) return@withLock cached
            try {
                val nodes = client.loadNodes(expected.url)
                val profiles = client.loadXrayProfiles(expected.url)
                currentCoroutineContext().ensureActive()
                FeedSnapshot(nodes, profiles, System.currentTimeMillis()).also { publish(expected, it) }
            } catch (error: Exception) {
                if (error is FeedAccessDenied) {
                    synchronized(lock) { if (expected == binding()) clearVpnAccess() }
                }
                if (cached != null && cached.profiles.isNotEmpty() && expected == binding() &&
                    canUseStaleFeed(error, age)) cached else throw error
            }
        }
    }

    private fun encodeNodes(nodes: List<ParadiseNode>): JSONArray {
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
        return array
    }

    private fun decodeNodes(array: JSONArray): List<ParadiseNode> {
        return buildList {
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
    }

    private fun encodeProfiles(profiles: List<ParadiseXrayProfile>): JSONArray {
        val array = JSONArray()
        profiles.forEach { profile ->
            array.put(JSONObject().apply {
                put("id", profile.id)
                put("name", profile.name)
                put("raw", profile.rawConfig)
                put("addresses", JSONArray(profile.outboundAddresses.toList()))
            })
        }
        return array
    }

    private fun decodeProfiles(array: JSONArray): List<ParadiseXrayProfile> {
        return buildList {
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
    }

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

    private fun saveSubscription(subscription: ParadiseSubscription, binding: FeedBinding) {
        val json = JSONObject().apply {
            put("accountId", binding.accountId)
            put("feedKey", binding.key)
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

    fun clear() = synchronized(lock) {
        clearVpnAccess()
        File(cacheDir, USER_FILE).delete()
        File(cacheDir, BALANCE_FILE).delete()
        Unit
    }

    fun clearVpnAccess() = synchronized(lock) {
        AtomicFile(File(cacheDir, SUBSCRIPTION_FILE)).delete()
        AtomicFile(File(cacheDir, SNAPSHOT_FILE)).delete()
        prefs.edit().remove(KEY_URL_LEGACY).remove(KEY_URL_ENCRYPTED).apply()
        File(cacheDir, NODES_FILE).delete()
        File(cacheDir, PROFILES_FILE).delete()
        SubscriptionRefreshSettings(appContext).resetLastRefresh()
        revisions.value++
    }

    private fun secureWrite(target: File, text: String) = synchronized(lock) {
        val encrypted = ENCRYPTED_PREFIX + cipher.encrypt(text)
        val file = AtomicFile(target)
        val output = file.startWrite()
        try {
            output.write(encrypted.toByteArray())
            file.finishWrite(output)
        } catch (error: Throwable) {
            file.failWrite(output)
            throw error
        }
    }

    private fun secureRead(target: File): SecureText? = synchronized(lock) {
        val stored = runCatching { AtomicFile(target).readFully().decodeToString() }.getOrNull() ?: return null
        if (!stored.startsWith(ENCRYPTED_PREFIX)) return SecureText(stored, encrypted = false)
        runCatching {
            SecureText(cipher.decrypt(stored.removePrefix(ENCRYPTED_PREFIX)), encrypted = true)
        }.getOrNull()
    }

    private fun JSONObject.optNullableString(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

    private data class SecureText(val text: String, val encrypted: Boolean)

    companion object {
        private val lock = Any()
        private val refreshMutex = Mutex()
        private val revisions = MutableStateFlow(0L)
        internal val changes = revisions.asStateFlow()
        private const val SNAPSHOT_FILE = "feed.json"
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
