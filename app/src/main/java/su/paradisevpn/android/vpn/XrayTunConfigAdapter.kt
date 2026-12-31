package su.paradisevpn.android.vpn

import org.json.JSONArray
import org.json.JSONObject
import su.paradisevpn.android.data.FragmentationOptions
import su.paradisevpn.android.data.LocationProbeEndpoint
import su.paradisevpn.android.data.ParadiseNode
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
            enableDomainDetection(tunInbound)
            applyDomainRouting(
                inbound = tunInbound.getString("tag"),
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

        enableDomainDetection(tunInbound)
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

    private fun enableDomainDetection(inbound: JSONObject) {
        val sniffing = inbound.optJSONObject("sniffing") ?: JSONObject()
        val overrides = sniffing.optJSONArray("destOverride") ?: JSONArray()
        for (protocol in listOf("http", "tls", "quic")) {
            if ((0 until overrides.length()).none { overrides.optString(it) == protocol }) overrides.put(protocol)
        }
        if (!sniffing.optBoolean("enabled")) sniffing.put("routeOnly", true)
        sniffing.put("enabled", true).put("metadataOnly", false).put("destOverride", overrides)
        inbound.put("sniffing", sniffing)
    }

    private fun applyDomainRouting(
        inbound: String,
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

        val selected = domains.map { it.trim().lowercase(Locale.ROOT).trimEnd('.') }
            .filter { it.isNotBlank() }.distinct()
        if (selected.isEmpty()) return
        val entries = (0 until existingRules.length()).map { existingRules.getJSONObject(it) }
        val serviceTags = (0 until outbounds.length()).map { outbounds.getJSONObject(it) }
            .filter { it.optString("protocol") in setOf("dns", "blackhole") }
            .map { it.optString("tag") }.filter(String::isNotBlank).toSet()
        val dnsTag = root.optJSONObject("dns")?.optString("tag").orEmpty()
        val (protected, routes) = entries.partition { rule ->
            val tags = rule.optJSONArray("inboundTag")
            rule.optString("outboundTag") in serviceTags ||
                (dnsTag.isNotBlank() && tags != null && (0 until tags.length()).any { tags.optString(it) == dnsTag })
        }

        // Only override the Android TUN. Internal DNS, observatory and core.Dial
        // must continue to see the provider's original outbound policy.
        fun tunRule() = JSONObject().put("type", "field").put("inboundTag", JSONArray().put(inbound))
        val rules = JSONArray()
        protected.forEach { rules.put(it) }
        val selection = tunRule().put("domain", JSONArray(selected.map { "domain:$it" }))
        if (isWhitelist) {
            // Intersect special provider routes (e.g. Gemini) with the user's list.
            // Copying the entire Google rule would also proxy unselected sites.
            for (route in routes) {
                val matchers = route.optJSONArray("domain") ?: continue
                if (route.optString("balancerTag").isBlank() || route.has("inboundTag")) continue
                val matched = intersectDomains(selected, matchers)
                if (matched.isNotEmpty()) {
                    rules.put(JSONObject(route.toString()).apply {
                        remove("ruleTag")
                        put("inboundTag", JSONArray().put(inbound))
                        put("domain", JSONArray(matched))
                    })
                }
            }
            val default = routes.lastOrNull { rule ->
                rule.optString("network") in setOf("tcp,udp", "udp,tcp") &&
                    !rule.has("inboundTag") && !rule.has("domain") && !rule.has("ip") && !rule.has("port") &&
                    !rule.has("protocol") && rule.optString("outboundTag") != directTag
            }
            val defaultBalancer = default?.optString("balancerTag")?.takeIf(String::isNotBlank)
            val defaultProxy = default?.optString("outboundTag")?.takeIf(String::isNotBlank)
            when {
                defaultBalancer != null -> selection.put("balancerTag", defaultBalancer)
                defaultProxy != null -> selection.put("outboundTag", defaultProxy)
                balancerTag != null -> selection.put("balancerTag", balancerTag)
                firstProxyTag != null -> selection.put("outboundTag", firstProxyTag)
                else -> throw SubscriptionFeedException("No proxy route in subscription profile")
            }
            rules.put(selection)
            rules.put(tunRule().put("network", "tcp,udp").put("outboundTag", directTag))
        } else {
            rules.put(selection.put("outboundTag", directTag))
        }
        routes.forEach { rules.put(it) }
        routing.put("rules", rules)
    }

    private fun intersectDomains(selected: List<String>, matchers: JSONArray): Set<String> = buildSet {
        fun String.within(parent: String) = this == parent || endsWith(".$parent")
        for (i in 0 until matchers.length()) {
            val matcher = matchers.getString(i).lowercase(Locale.ROOT)
            val domain = matcher.substringAfter(':')
            for (site in selected) {
                when (matcher.substringBefore(':')) {
                    "full" -> if (domain.within(site)) add(matcher)
                    "domain" -> when {
                        domain.within(site) -> add(matcher)
                        site.within(domain) -> add("domain:$site")
                    }
                }
            }
        }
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
            profiles.firstOrNull { it.hasBalancer }?.let { return it }
            throw SubscriptionFeedException(
                "В Xray JSON не найден профиль Auto. Проверьте виртуальный хост Auto и Xray JSON template в Paradise Backend.",
            )
        }

        return chooseManualProfile(profiles, selectedName, selectedAddress, selectedPort, ::endpoints)
    }

    private fun chooseManualProfile(
        profiles: List<ParadiseXrayProfile>,
        selectedName: String,
        selectedAddress: String?,
        selectedPort: Int?,
        endpointsFor: (ParadiseXrayProfile) -> List<Pair<String, Int?>>,
    ): ParadiseXrayProfile {
        val address = selectedAddress?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotBlank() }

        val manualProfiles = profiles.filter { !it.isAuto }
        val name = normalize(selectedName)
        fun matchingName(candidates: List<ParadiseXrayProfile>) =
            candidates.singleOrNull { name.isNotEmpty() && normalize(it.name) == name }

        if (address != null) {
            val matches = manualProfiles.filter { profile ->
                endpointsFor(profile).any { (host, port) ->
                    host == address && (selectedPort == null || port == selectedPort)
                }
            }
            matches.singleOrNull()?.let { return it }
            matchingName(matches)?.let { return it }
            if (matches.isNotEmpty()) throw SubscriptionFeedException("Ambiguous server endpoint: $selectedName")
        }
        matchingName(manualProfiles)?.let { return it }
        throw SubscriptionFeedException(
            "Paradise Backend не выдал Xray JSON для «$selectedName». Проверьте Xray JSON Response Rule/Template.",
        )
    }

    internal fun withLocationProbes(
        nodes: List<ParadiseNode>,
        profiles: List<ParadiseXrayProfile>,
        autoProfile: ParadiseXrayProfile?,
    ): List<ParadiseNode> {
        val manualProfiles = profiles.filter { it != autoProfile && !it.isAuto }
        val matches = mutableMapOf<String, List<Pair<String, Int?>>>()
        val probes = mutableMapOf<String, List<LocationProbeEndpoint>>()
        return nodes.map { node ->
            val profile = runCatching {
                chooseManualProfile(manualProfiles, node.name, node.address, node.port) {
                    matches.getOrPut(it.id) { endpoints(it) }
                }
            }.getOrNull() ?: return@map node
            node.copy(probeEndpoints = probes.getOrPut(profile.id) { readLocationProbes(profile) })
        }
    }

    private fun readLocationProbes(profile: ParadiseXrayProfile): List<LocationProbeEndpoint> {
        val config = JSONObject(profile.rawConfig)
        val outbounds = objects(config.optJSONArray("outbounds")).filter { outbound ->
            val protocol = outbound.optString("protocol").lowercase(Locale.US)
            protocol in outboundProtocols && protocol !in setOf("freedom", "block", "blackhole", "dns", "loopback")
        }
        val routing = config.optJSONObject("routing")
        val balancers = objects(routing?.optJSONArray("balancers"))
        val defaultFields = setOf("type", "ruleTag", "network", "outboundTag", "balancerTag")
        val route = objects(routing?.optJSONArray("rules")).firstOrNull { rule ->
            rule.keys().asSequence().all { it in defaultFields } &&
                rule.optString("network").replace(" ", "") in setOf("", "tcp,udp", "udp,tcp") &&
                (outbounds.any { it.optString("tag") == rule.optString("outboundTag") && rule.has("outboundTag") } ||
                    balancers.any { it.optString("tag") == rule.optString("balancerTag") && rule.has("balancerTag") })
        }
        val outboundTag = route?.optString("outboundTag").orEmpty()
        val balancerTag = route?.optString("balancerTag").orEmpty()
        val taggedOutbounds = when {
            outboundTag.isNotBlank() -> outbounds.filter { it.optString("tag") == outboundTag }.map { it to false }
            balancers.isEmpty() -> outbounds.map { it to false }
            else -> balancers.filter { balancerTag.isBlank() || balancerTag == it.optString("tag") }
                .flatMap { balancer ->
                    val selectors = balancer.optJSONArray("selector")
                    val prefixes = (0 until (selectors?.length() ?: 0))
                        .mapNotNull { selectors?.opt(it) as? String }
                    val fallback = balancer.optString("fallbackTag")
                    outbounds.mapNotNull { outbound ->
                        val tag = outbound.optString("tag")
                        when {
                            tag.isBlank() -> null
                            prefixes.any { tag.startsWith(it) } -> outbound to false
                            tag == fallback -> outbound to true
                            else -> null
                        }
                    }
                }
        }
        return taggedOutbounds.flatMap { (outbound, fallback) ->
            val settings = outbound.optJSONObject("settings") ?: return@flatMap emptyList()
            val servers = settings.optJSONArray("vnext") ?: settings.optJSONArray("servers")
            val endpoints = if (servers == null) listOf(settings) else objects(servers)
            endpoints.mapNotNull { endpoint ->
                val host = (endpoint.opt("address") as? String)?.trim().orEmpty()
                val port = endpoint.optInt("port")
                if (host.isEmpty() || port !in 1..65535) null else LocationProbeEndpoint(host, port, fallback)
            }
        }.sortedBy { it.fallback }.distinctBy { it.address.lowercase(Locale.US) to it.port }
    }

    private fun objects(array: JSONArray?): List<JSONObject> =
        (0 until (array?.length() ?: 0)).mapNotNull { array?.optJSONObject(it) }

    private fun endpoints(profile: ParadiseXrayProfile): List<Pair<String, Int?>> = buildList {
        val outbounds = JSONObject(profile.rawConfig).optJSONArray("outbounds") ?: return@buildList
        fun append(endpoint: JSONObject) {
            val host = endpoint.optString("address").trim().lowercase(Locale.US)
            if (host.isNotBlank()) add(host to endpoint.optInt("port").takeIf { it > 0 })
        }
        for (i in 0 until outbounds.length()) {
            val settings = outbounds.optJSONObject(i)?.optJSONObject("settings") ?: continue
            append(settings)
            for (key in listOf("vnext", "servers")) {
                val entries = settings.optJSONArray(key) ?: continue
                for (j in 0 until entries.length()) entries.optJSONObject(j)?.let(::append)
            }
        }
    }

    private fun normalize(value: String): String = value
        .lowercase(Locale.ROOT)
        .replace(Regex("\\[[^]]*]"), " ")
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()
        .replace(Regex("\\s+"), " ")
}
