package su.paradisevpn.android.vpn

import org.json.JSONArray
import org.json.JSONObject
import su.paradisevpn.android.data.FragmentationOptions
import su.paradisevpn.android.data.ParadiseXrayProfile
import su.paradisevpn.android.data.SubscriptionFeedException
import java.util.Locale

/**
 * Paradise Backend already expands `Paradise Backend.injectHosts` server-side. We keep its
 * outbounds and routing policy, replace desktop SOCKS/HTTP inbounds with Xray-core's native
 * Android TUN inbound. Provider DNS, routing and transport settings are preserved.
 */
object XrayTunConfigAdapter {

    private val profileSections = setOf("dns", "fakedns", "routing", "outbounds", "policy", "observatory", "burstObservatory")
    private val outboundProtocols = setOf(
        "vless", "vmess", "trojan", "shadowsocks", "hysteria", "hysteria2", "tuic",
        "freedom", "blackhole", "dns", "loopback", "socks", "http",
    )
    private val unsafeSettings = setOf(
        "script", "scriptfile", "certificatefile", "keyfile", "keylog", "masterkeylog",
        "pinnedpeercertificatesha256file", "dialerproxyfile",
    )
    private val endpointFields = setOf("address", "interface", "listen")
    private val sniffingFields = setOf("enabled", "destOverride", "metadataOnly", "routeOnly", "domainsExcluded")
    private val externalReference = Regex("^(?:ext(?:-domain|-ip)?|file|unix):", RegexOption.IGNORE_CASE)

    /** Resolver endpoints for Android's DNS interface, taken only from the profile. */
    fun dnsHosts(config: String): List<String> {
        val servers = JSONObject(config).optJSONObject("dns")?.optJSONArray("servers")
            ?: return emptyList()
        return (0 until servers.length()).mapNotNull { index ->
            val entry = servers.opt(index)
            val address = (if (entry is JSONObject) entry.optString("address") else entry as? String)
                ?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            if (address == "localhost" || address == "fakedns") return@mapNotNull null
            if ("://" in address) {
                runCatching { java.net.URI(address).host }.getOrNull()
            } else address
        }.distinct()
    }

    fun prepare(
        profile: ParadiseXrayProfile,
        mtu: Int = 1280,
        domainRoutingEnabled: Boolean = false,
        domainRoutingWhitelist: Boolean = false,
        domainRoutingRules: Set<String> = emptySet(),
        blockAdsAndTrackers: Boolean = false,
        fragmentation: FragmentationOptions = FragmentationOptions(),
    ): String {
        val root = runCatching { JSONObject(profile.rawConfig) }.getOrElse {
            throw SubscriptionFeedException("Paradise Backend вернул повреждённый Xray JSON")
        }

        // Paradise Backend guarantees that producer-only directives are evaluated and
        // removed before the client receives XRAY_JSON. If this key is still here,
        // starting Xray would lose the injected Auto outbounds and could silently
        // destroy the whitelist-bypass fallback logic, so fail loudly instead.
        if (root.has("injectHosts") || root.has("Paradise Backend") ||
            root.keys().asSequence().any { root.optJSONObject(it)?.has("injectHosts") == true }
        ) {
            throw SubscriptionFeedException(
                "Paradise Backend вернул исходный XRAY_JSON-шаблон вместо готового профиля. Проверьте Response Rule и назначение Xray JSON template.",
            )
        }

        validateBalancers(root)

        // Carry the client inbound's sniffing policy into the Android TUN.
        val originalInbounds = root.optJSONArray("inbounds")
        val clientInbound = (0 until (originalInbounds?.length() ?: 0))
            .mapNotNull { originalInbounds?.optJSONObject(it) }
            .firstOrNull { it.optString("protocol") in setOf("socks", "http", "mixed", "tun") }
        val sniffing = clientInbound?.optJSONObject("sniffing")

        // On Android, Xray receives an already-created TUN file descriptor from
        // VpnService. Still, Xray's JSON builder tries to auto-generate a TUN name
        // when `settings.name` is empty. That path calls Go `net.Interfaces()`, which
        // is blocked for ordinary Android apps and fails with
        // `route ip+net: netlinkrib: permission denied`.
        val tunSettings = JSONObject()
            .put("name", "paradise-tun")
            .put("mtu", mtu)
            .put("userLevel", 0)

        val tunInbound = JSONObject()
            .put("tag", clientInbound?.optString("tag")?.takeIf { it.isNotBlank() } ?: "tun-in")
            .put("port", 0)
            .put("protocol", "tun")
            .put("settings", tunSettings)
        if (sniffing != null) {
            val clientSniffing = JSONObject()
            for (field in sniffingFields) {
                if (sniffing.has(field)) clientSniffing.put(field, sniffing.get(field))
            }
            validateProfileValue(clientSniffing, depth = 0)
            tunInbound.put("sniffing", clientSniffing)
        }

        root.keys().asSequence().filterNot { it in profileSections }.toList().forEach(root::remove)
        validateProfile(root)
        root.put("inbounds", JSONArray().put(tunInbound))

        // AndroidLibXrayLite obtains Xray's stats manager after creating the core.
        // Keeping the stats feature available also lets us add live traffic later.
        root.put("stats", JSONObject())

        if (domainRoutingEnabled && domainRoutingRules.isNotEmpty()) {
            applyDomainRouting(
                root = root,
                isWhitelist = domainRoutingWhitelist,
                domains = domainRoutingRules,
            )
        }

        if (blockAdsAndTrackers) applyAdBlocking(root, tunInbound)
        if (fragmentation.enabled && fragmentation.isValid) applyFragmentation(root, fragmentation)

        return root.toString()
    }

    private fun validateProfile(root: JSONObject) {
        val outbounds = root.optJSONArray("outbounds")
        if (outbounds != null) {
            for (index in 0 until outbounds.length()) {
                val protocol = outbounds.optJSONObject(index)?.optString("protocol")
                if (protocol !in outboundProtocols) unsafeProfile()
            }
        }
        validateProfileValue(root, depth = 0)
    }

    private fun validateProfileValue(value: Any?, depth: Int) {
        if (depth > 32) unsafeProfile()
        when (value) {
            is JSONObject -> for (key in value.keys()) {
                val normalized = key.lowercase(Locale.ROOT)
                val child = value.opt(key)
                if (normalized in unsafeSettings ||
                    normalized == "allowinsecure" && child != false
                ) unsafeProfile()
                if (normalized in endpointFields && child is String &&
                    (child.startsWith('/') || child.startsWith('@'))
                ) unsafeProfile()
                validateProfileValue(child, depth + 1)
            }
            is JSONArray -> for (index in 0 until value.length()) {
                validateProfileValue(value.opt(index), depth + 1)
            }
            is String -> if (externalReference.containsMatchIn(value.trimStart())) unsafeProfile()
        }
    }

    private fun unsafeProfile(): Nothing =
        throw SubscriptionFeedException("Профиль Xray содержит неподдерживаемые или небезопасные настройки")

    private fun applyFragmentation(root: JSONObject, options: FragmentationOptions) {
        val outbounds = root.optJSONArray("outbounds") ?: return
        val protocols = setOf("vless", "vmess", "trojan", "shadowsocks")
        val transports = setOf("", "tcp", "raw", "ws", "websocket", "httpupgrade", "xhttp", "splithttp")
        for (index in 0 until outbounds.length()) {
            val outbound = outbounds.optJSONObject(index) ?: continue
            val stream = outbound.optJSONObject("streamSettings") ?: continue
            if (outbound.optString("protocol") !in protocols || stream.optString("network") !in transports ||
                stream.optString("security") !in setOf("tls", "reality")
            ) continue

            val mask = stream.optJSONObject("finalmask") ?: JSONObject()
            if (stream.has("finalmask") && !stream.isNull("finalmask") && stream.optJSONObject("finalmask") == null) continue
            // The profile may depend on how its own TCP masks are ordered.
            if (mask.has("tcp") && !mask.isNull("tcp") && mask.optJSONArray("tcp")?.length() != 0) continue
            val settings = JSONObject()
                .put("packets", options.packets)
                .put("lengths", JSONArray().put(options.length.trim()))
                .put("delays", JSONArray().put(options.interval.trim()))
            mask.put("tcp", JSONArray().put(JSONObject().put("type", "fragment").put("settings", settings)))
            stream.put("finalmask", mask)
        }
    }

    private fun applyAdBlocking(root: JSONObject, tunInbound: JSONObject) {
        val outbounds = root.optJSONArray("outbounds") ?: return
        val outboundEntries = (0 until outbounds.length()).mapNotNull(outbounds::optJSONObject)
        val routing = root.optJSONObject("routing") ?: JSONObject()
        val balancers = routing.optJSONArray("balancers") ?: JSONArray()
        val selectors = buildSet {
            for (index in 0 until balancers.length()) {
                val entries = balancers.optJSONObject(index)?.optJSONArray("selector") ?: continue
                for (entry in 0 until entries.length()) add(entries.getString(entry))
            }
        }
        // Xray matches balancer selectors by prefix. Keep the local block out of provider groups.
        val usedTags = outboundEntries.map { it.optString("tag") }.toSet()
        val tag = sequenceOf("paradise-ad-block", "local-ad-block", "_paradise-ad-block")
            .firstOrNull { candidate -> candidate !in usedTags && selectors.none(candidate::startsWith) }
        val blockTag = if (tag != null) {
            outbounds.put(JSONObject().put("tag", tag).put("protocol", "blackhole"))
            tag
        } else {
            // A catch-all selector cannot exclude a newly added outbound.
            outboundEntries.firstOrNull {
                it.optString("protocol") == "blackhole" && it.optString("tag").isNotBlank()
            }?.getString("tag") ?: return
        }

        val sniffing = tunInbound.optJSONObject("sniffing") ?: JSONObject()
        if (!sniffing.optBoolean("enabled")) {
            sniffing.put("enabled", true)
                .put("destOverride", JSONArray(listOf("http", "tls", "quic")))
                .put("metadataOnly", false)
                .put("routeOnly", true)
            tunInbound.put("sniffing", sniffing)
        }

        root.put("routing", routing)
        val existingRules = routing.optJSONArray("rules") ?: JSONArray()
        val rules = JSONArray().put(
            JSONObject()
                .put("type", "field")
                .put("inboundTag", JSONArray().put(tunInbound.getString("tag")))
                .put("domain", JSONArray().put("geosite:category-ads-all"))
                .put("outboundTag", blockTag),
        )
        for (index in 0 until existingRules.length()) rules.put(existingRules.get(index))
        routing.put("rules", rules)
    }

    private fun applyDomainRouting(
        root: JSONObject,
        isWhitelist: Boolean,
        domains: Set<String>,
    ) {
        val outbounds = root.optJSONArray("outbounds") ?: JSONArray().also { root.put("outbounds", it) }
        var directTag: String? = null
        val usedTags = mutableSetOf<String>()
        var firstProxyTag: String? = null
        for (i in 0 until outbounds.length()) {
            val ob = outbounds.optJSONObject(i) ?: continue
            val tag = ob.optString("tag")
            usedTags.add(tag)
            val protocol = ob.optString("protocol").lowercase(Locale.ROOT)
            if (protocol == "freedom") {
                if (directTag == null && tag.isNotBlank()) directTag = tag
            } else if (firstProxyTag == null && protocol !in setOf("blackhole", "dns", "loopback") && tag.isNotBlank()) {
                firstProxyTag = tag
            }
        }
        if (directTag == null) {
            var candidate = "direct"
            var suffix = 1
            while (candidate in usedTags) candidate = "paradise-direct-${suffix++}"
            directTag = candidate
            outbounds.put(JSONObject().put("protocol", "freedom").put("tag", directTag))
        }

        val routing = root.optJSONObject("routing") ?: JSONObject().also { root.put("routing", it) }
        val existingRules = routing.optJSONArray("rules") ?: JSONArray()
        val balancers = routing.optJSONArray("balancers")
        val balancerTag = balancers?.optJSONObject(0)?.optString("tag")?.takeIf { it.isNotBlank() }

        val domainArray = JSONArray()
        for (domain in domains) {
            val cleaned = domain.trim().lowercase(Locale.ROOT).trimEnd('.')
            if (cleaned.isNotBlank()) {
                domainArray.put("domain:$cleaned")
            }
        }

        val newRules = JSONArray()
        if (isWhitelist) {
            val proxyRule = JSONObject()
                .put("type", "field")
                .put("domain", domainArray)
            if (balancerTag != null) {
                proxyRule.put("balancerTag", balancerTag)
            } else if (firstProxyTag != null) {
                proxyRule.put("outboundTag", firstProxyTag)
            }
            newRules.put(proxyRule)

            newRules.put(
                JSONObject()
                    .put("type", "field")
                    .put("network", "tcp,udp")
                    .put("outboundTag", directTag),
            )
        } else {
            val bypassRule = JSONObject()
                .put("type", "field")
                .put("domain", domainArray)
                .put("outboundTag", directTag)
            newRules.put(bypassRule)

            for (i in 0 until existingRules.length()) {
                newRules.put(existingRules.get(i))
            }
        }
        routing.put("rules", newRules)
    }


    fun usesBalancer(config: String): Boolean = balancers(JSONObject(config))?.length()?.let { it > 0 } == true

    private fun balancers(root: JSONObject): JSONArray? =
        root.optJSONObject("routing")?.optJSONArray("balancers")

    private fun validateBalancers(root: JSONObject) {
        val balancers = balancers(root) ?: return
        val outbounds = root.optJSONArray("outbounds")
            ?: throw SubscriptionFeedException("Профиль с балансировкой не содержит выходов.")
        val tags = (0 until outbounds.length()).mapNotNull { index ->
            outbounds.optJSONObject(index)?.optString("tag")?.takeIf { it.isNotBlank() }
        }.toSet()

        for (index in 0 until balancers.length()) {
            val balancer = balancers.optJSONObject(index) ?: continue
            val fallback = balancer.optString("fallbackTag")
            if (fallback.isNotEmpty()) {
                if (fallback !in tags) {
                    throw SubscriptionFeedException("В профиле отсутствует резервный выход «$fallback».")
                }
                continue
            }
            val selectors = balancer.optJSONArray("selector") ?: continue
            val matches = (0 until selectors.length()).any { entry ->
                val prefix = selectors.opt(entry) as? String
                prefix != null && tags.any { it.startsWith(prefix) }
            }
            if (!matches) {
                throw SubscriptionFeedException("Ни один селектор балансировщика не совпадает с выходом профиля.")
            }
        }
    }

    fun chooseProfile(
        profiles: List<ParadiseXrayProfile>,
        auto: Boolean,
        selectedName: String,
        selectedAddress: String?,
        selectedPort: Int?,
    ): ParadiseXrayProfile {
        if (profiles.isEmpty()) {
            throw SubscriptionFeedException("Paradise Backend не вернул ни одного Xray JSON профиля")
        }

        if (auto) {
            profiles.firstOrNull { it.isAuto }?.let { return it }
            profiles.firstOrNull { normalize(it.name) == "auto" }?.let { return it }
            // Some Paradise Backend templates do not expose a human-readable profile name.
            // A profile with a balancer is still the Auto profile.
            profiles.firstOrNull(::containsBalancer)?.let { return it }
            throw SubscriptionFeedException(
                "В Xray JSON не найден профиль Auto. Проверьте виртуальный хост Auto и Xray JSON template в Paradise Backend.",
            )
        }

        val address = selectedAddress?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotBlank() }

        val manualProfiles = profiles.filter { !it.isAuto }
        manualProfiles.firstOrNull { normalize(it.name) == normalize(selectedName) }
            ?.let { return it }
        if (address != null) {
            manualProfiles.firstOrNull { profile ->
                val outbounds = JSONObject(profile.rawConfig).optJSONArray("outbounds")
                (0 until (outbounds?.length() ?: 0)).any { index ->
                    val endpoint = outbounds?.optJSONObject(index)?.let(::outboundEndpoint)
                    endpoint != null && endpoint.first == address &&
                        (selectedPort == null || endpoint.second == selectedPort)
                }
            }?.let { return it }
        }
        manualProfiles.firstOrNull { normalize(it.name) == normalize(selectedName) }
            ?.let { return it }

        throw SubscriptionFeedException(
            "Paradise Backend не выдал Xray JSON для «$selectedName». Проверьте Xray JSON Response Rule/Template.",
        )
    }

    private fun containsBalancer(profile: ParadiseXrayProfile): Boolean = runCatching {
        val root = JSONObject(profile.rawConfig)
        (root.optJSONObject("routing")?.optJSONArray("balancers")?.length() ?: 0) > 0
    }.getOrDefault(false)

    private fun outboundEndpoint(outbound: JSONObject): Pair<String, Int?>? {
        val settings = outbound.optJSONObject("settings") ?: return null
        val vnext = settings.optJSONArray("vnext")?.optJSONObject(0)
        val server = settings.optJSONArray("servers")?.optJSONObject(0)
        val address = vnext?.optString("address")?.takeIf { it.isNotBlank() }
            ?: server?.optString("address")?.takeIf { it.isNotBlank() }
            ?: return null
        val port = vnext?.optInt("port")?.takeIf { it > 0 }
            ?: server?.optInt("port")?.takeIf { it > 0 }
        return address.lowercase(Locale.US) to port
    }


    private fun normalize(value: String): String = value
        .lowercase(Locale.ROOT)
        .replace(Regex("\\[[^]]*]"), " ")
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()
        .replace(Regex("\\s+"), " ")
}
