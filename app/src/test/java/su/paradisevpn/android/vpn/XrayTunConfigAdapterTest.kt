package su.paradisevpn.android.vpn

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import su.paradisevpn.android.data.ParadiseXrayProfile
import su.paradisevpn.android.data.SubscriptionFeedException

class XrayTunConfigAdapterTest {
    @Test
    fun providerCannotEnableControlServicesOrOverrideLocalLogging() {
        val source = JSONObject(MANUAL_SOURCE)
            .put("api", JSONObject().put("tag", "control"))
            .put("log", JSONObject().put("access", "/tmp/access.log"))
            .put("reverse", JSONObject())
        val prepared = JSONObject(XrayTunConfigAdapter.prepare(profile("manual", source)))
        assertFalse(prepared.has("api"))
        assertFalse(prepared.has("log"))
        assertFalse(prepared.has("reverse"))
        assertTrue(prepared.has("burstObservatory"))
    }

    @Test
    fun rejectsInsecureTransportAndExternalRoutingAssets() {
        for (extra in listOf(
            """"streamSettings":{"tlsSettings":{"allowInsecure":true}}""",
            """"streamSettings":{"tlsSettings":{"certificates":[{"keyFile":"/tmp/key"}]}}""",
        )) {
            val source = JSONObject("""{"outbounds":[{"protocol":"vless",$extra}]}""")
            assertThrows(SubscriptionFeedException::class.java) {
                XrayTunConfigAdapter.prepare(profile("manual", source))
            }
        }
        val source = JSONObject("""{"routing":{"rules":[{"domain":["ext:other.dat:example"]}]}}""")
        assertThrows(SubscriptionFeedException::class.java) {
            XrayTunConfigAdapter.prepare(profile("manual", source))
        }
    }

    @Test
    fun androidDnsComesFromProfileStringsAndObjectsWithoutFallback() {
        val config = """{"dns":{"servers":["https://192.0.2.1/dns-query",{"address":"https://192.0.2.2/dns-query"},"192.0.2.3","https://resolver.example/dns-query"]}}"""
        assertEquals(listOf("192.0.2.1", "192.0.2.2", "192.0.2.3", "resolver.example"), XrayTunConfigAdapter.dnsHosts(config))
        assertTrue(XrayTunConfigAdapter.dnsHosts("{}").isEmpty())
        assertTrue(XrayTunConfigAdapter.dnsHosts("""{"dns":{"servers":["localhost","fakedns"]}}""").isEmpty())
    }

    @Test
    fun preservesTaggedIpv4DnsAndDnsOutboundRules() {
        val source = JSONObject("""{
          "inbounds":[{"protocol":"socks","tag":"socks-in"}],
          "dns":{"tag":"dns_q","servers":["https://1.1.1.1/dns-query","https://1.0.0.1/dns-query"],"queryStrategy":"UseIPv4"},
          "routing":{"rules":[
            {"type":"field","inboundTag":["dns_q"],"outboundTag":"proxy"},
            {"port":"53","type":"field","network":"tcp,udp","outboundTag":"dns-out"}
          ]},
          "outbounds":[{"tag":"dns-out","protocol":"dns","settings":{}},{"tag":"proxy","protocol":"vless"}]
        }""")
        val result = JSONObject(XrayTunConfigAdapter.prepare(profile("Germany", source)))
        for (key in listOf("dns", "routing", "outbounds")) {
            assertEquals(source.get(key).toString(), result.get(key).toString())
        }
        assertEquals("socks-in", result.getJSONArray("inbounds").getJSONObject(0).getString("tag"))
    }

    @Test
    fun keepsClientInboundTagAndItsRoutingRule() {
        val source = JSONObject("""{"inbounds":[{"tag":"socks-in","protocol":"socks"}],"routing":{"rules":[{"type":"field","inboundTag":["socks-in"],"outboundTag":"proxy"}]}}""")
        val prepared = JSONObject(XrayTunConfigAdapter.prepare(profile("Germany", source)))
        assertEquals("socks-in", prepared.getJSONArray("inbounds").getJSONObject(0).getString("tag"))
        assertEquals(source.getJSONObject("routing").toString(), prepared.getJSONObject("routing").toString())
    }

    @Test
    fun siteRoutingReusesProviderDirectTagInBothModes() {
        for (whitelist in listOf(false, true)) {
            val source = JSONObject("""{"outbounds":[{"tag":"bypass","protocol":"freedom"},{"tag":"proxy","protocol":"vless"}]}""")
            val result = JSONObject(XrayTunConfigAdapter.prepare(profile("Germany", source),
                domainRoutingEnabled = true, domainRoutingWhitelist = whitelist,
                domainRoutingRules = setOf("example.org")))
            val rules = result.getJSONObject("routing").getJSONArray("rules")
            assertEquals("bypass", rules.getJSONObject(if (whitelist) 1 else 0).getString("outboundTag"))
            assertEquals(2, result.getJSONArray("outbounds").length())
        }
    }

    @Test
    fun siteRoutingDoesNotUseOrOverwriteProxyNamedDirect() {
        val source = JSONObject("""{"outbounds":[{"tag":"direct","protocol":"vless"},{"tag":"paradise-direct-1","protocol":"blackhole"}]}""")
        val result = JSONObject(XrayTunConfigAdapter.prepare(profile("Germany", source),
            domainRoutingEnabled = true, domainRoutingRules = setOf("example.org")))
        val tag = result.getJSONObject("routing").getJSONArray("rules").getJSONObject(0).getString("outboundTag")
        assertEquals("paradise-direct-2", tag)
        assertEquals("vless", result.getJSONArray("outbounds").getJSONObject(0).getString("protocol"))
        assertEquals("freedom", result.getJSONArray("outbounds").getJSONObject(2).getString("protocol"))
    }

    @Test
    fun autoAcceptsProviderStrategyWithoutRewritingIt() {
        val source = JSONObject(MANUAL_SOURCE)
        source.getJSONObject("routing").getJSONArray("balancers").getJSONObject(0)
            .put("strategy", JSONObject().put("type", "random"))
        val result = JSONObject(XrayTunConfigAdapter.prepare(profile("Auto", source)))
        assertEquals(source.getJSONObject("routing").toString(), result.getJSONObject("routing").toString())
    }

    @Test
    fun manualLocationMayHaveItsOwnBalancer() {
        val germany = profile("Germany", JSONObject(MANUAL_SOURCE))
        val selected = XrayTunConfigAdapter.chooseProfile(
            listOf(profile("Auto", JSONObject(MANUAL_SOURCE)), germany), false,
            "Germany", "de.example", 443,
        )
        assertEquals(germany, selected)
    }

    @Test
    fun prepareReplacesDesktopInboundsAndPreservesRouting() {
        val source = JSONObject()
            .put("inbounds", org.json.JSONArray().put(JSONObject().put("protocol", "socks")))
            .put("outbounds", org.json.JSONArray().put(JSONObject().put("tag", "proxy").put("protocol", "vless")))
            .put("routing", JSONObject().put("domainStrategy", "AsIs"))
        val prepared = JSONObject(XrayTunConfigAdapter.prepare(profile("Germany", source)))

        val inbound = prepared.getJSONArray("inbounds").getJSONObject(0)
        assertEquals(1, prepared.getJSONArray("inbounds").length())
        assertEquals("tun", inbound.getString("protocol"))
        assertEquals("paradise-tun", inbound.getJSONObject("settings").getString("name"))
        assertEquals("AsIs", prepared.getJSONObject("routing").getString("domainStrategy"))
        assertTrue(prepared.has("stats"))
        assertEquals(1280, inbound.getJSONObject("settings").getInt("mtu"))
        assertFalse(inbound.has("sniffing"))
        assertFalse(prepared.getJSONObject("routing").has("rules"))
        assertFalse(prepared.has("burstObservatory"))
    }

    @Test
    fun adBlockingPreservesProviderRoutingAndUsesAnUnusedTag() {
        for ((name, fixture) in listOf("Germany" to MANUAL_SOURCE, "Auto" to STALL_SOURCE)) {
            val source = JSONObject(fixture)
            source.getJSONArray("outbounds").put(
                JSONObject().put("tag", "paradise-ad-block").put("protocol", "blackhole"),
            )
            if (name == "Auto") {
                source.getJSONObject("routing").getJSONArray("balancers").getJSONObject(0)
                    .getJSONArray("selector").put("paradise-")
            }
            val profile = profile(name, source)
            val baseline = JSONObject(XrayTunConfigAdapter.prepare(profile))
            val filtered = JSONObject(XrayTunConfigAdapter.prepare(profile, blockAdsAndTrackers = true))
            val inbound = filtered.getJSONArray("inbounds").getJSONObject(0)
            assertFalse(baseline.getJSONArray("inbounds").getJSONObject(0).has("sniffing"))
            assertTrue(inbound.getJSONObject("sniffing").getBoolean("routeOnly"))

            val routing = filtered.getJSONObject("routing")
            val originalRouting = baseline.getJSONObject("routing")
            val rules = routing.getJSONArray("rules")
            val block = rules.getJSONObject(0)
            assertEquals("geosite:category-ads-all", block.getJSONArray("domain").getString(0))
            assertEquals(inbound.getString("tag"), block.getJSONArray("inboundTag").getString(0))
            assertEquals("local-ad-block", block.getString("outboundTag"))
            val outbounds = filtered.getJSONArray("outbounds")
            assertEquals("blackhole", outbounds.getJSONObject(outbounds.length() - 1).getString("protocol"))

            val originalRules = originalRouting.optJSONArray("rules")
            assertEquals(1 + (originalRules?.length() ?: 0), rules.length())
            for (index in 0 until (originalRules?.length() ?: 0)) {
                assertEquals(originalRules!!.getJSONObject(index).toString(), rules.getJSONObject(index + 1).toString())
            }
            assertEquals(originalRouting.optJSONArray("balancers")?.toString(), routing.optJSONArray("balancers")?.toString())
            assertEquals(baseline.optJSONObject("dns")?.toString(), filtered.optJSONObject("dns")?.toString())
        }
    }

    @Test
    fun prepareKeepsBackendProbeUrl() {
        val source = JSONObject(MANUAL_SOURCE)
        source.getJSONObject("burstObservatory").put(
            "pingConfig",
            JSONObject()
                .put("destination", "https://example.com/generate_204")
                .put("interval", "1h")
                .put("sampling", 10)
                .put("connectivity", "https://example.com/up"),
        )
        val ping = JSONObject(XrayTunConfigAdapter.prepare(profile("Auto", source)))
            .getJSONObject("burstObservatory")
            .getJSONObject("pingConfig")
        assertEquals("https://example.com/generate_204", ping.getString("destination"))
        assertEquals("1h", ping.getString("interval"))
        assertEquals(10, ping.getInt("sampling"))
        assertEquals("https://example.com/up", ping.getString("connectivity"))
    }

    @Test
    fun prepareKeepsAutoProfileWhenBalancerSelectorFallsBack() {
        val source = JSONObject()
            .put(
                "outbounds",
                org.json.JSONArray()
                    .put(JSONObject().put("tag", "proxy").put("protocol", "vless"))
                    .put(JSONObject().put("tag", "proxy-1").put("protocol", "vless"))
                    .put(JSONObject().put("tag", "whitelist").put("protocol", "vless")),
            )
            .put(
                "routing",
                JSONObject().put(
                    "balancers",
                    org.json.JSONArray()
                        .put(balancer("proxy", "whitelist"))
                        .put(balancer("proxy-6", "whitelist")),
                ),
            )

        val prepared = JSONObject(XrayTunConfigAdapter.prepare(profile("Auto", source)))

        assertEquals("tun", prepared.getJSONArray("inbounds").getJSONObject(0).getString("protocol"))
        assertEquals(2, prepared.getJSONObject("routing").getJSONArray("balancers").length())
    }

    @Test
    fun prepareRejectsAutoProfileWithoutFallbackOutbound() {
        val source = JSONObject()
            .put("outbounds", org.json.JSONArray().put(JSONObject().put("tag", "proxy").put("protocol", "vless")))
            .put(
                "routing",
                JSONObject().put(
                    "balancers",
                    org.json.JSONArray().put(balancer("proxy-6", "whitelist")),
                ),
            )

        val error = assertThrows(SubscriptionFeedException::class.java) {
            XrayTunConfigAdapter.prepare(profile("Auto", source))
        }
        assertTrue(error.message.orEmpty().contains("whitelist"))
    }

    @Test
    fun prepareRejectsAutoProfileWhenFallbackTagIsMissing() {
        val source = JSONObject()
            .put("outbounds", org.json.JSONArray().put(JSONObject().put("tag", "proxy").put("protocol", "vless")))
            .put(
                "routing",
                JSONObject().put(
                    "balancers",
                    org.json.JSONArray().put(balancer("proxy", "whitelist")),
                ),
            )

        val error = assertThrows(SubscriptionFeedException::class.java) {
            XrayTunConfigAdapter.prepare(profile("Auto", source))
        }
        assertTrue(error.message.orEmpty().contains("whitelist"))
    }

    @Test
    fun acceptsMultipleSelectorsWhenOneMatchesInAnUnnamedBalancerProfile() {
        val source = JSONObject()
            .put("outbounds", org.json.JSONArray().put(JSONObject().put("tag", "primary-1").put("protocol", "vless")))
            .put("routing", JSONObject().put("balancers", org.json.JSONArray().put(
                JSONObject().put("tag", "egress").put("selector", org.json.JSONArray(listOf("absent", "primary"))),
            )))

        val config = XrayTunConfigAdapter.prepare(profile("Manual", source))

        assertTrue(XrayTunConfigAdapter.usesBalancer(config))
        assertEquals(source.getJSONObject("routing").toString(), JSONObject(config).getJSONObject("routing").toString())
        assertFalse(XrayTunConfigAdapter.usesBalancer("{}"))
    }

    @Test
    fun prepareRejectsUnexpandedProviderTemplate() {
        val source = JSONObject().put("provider", JSONObject().put("injectHosts", org.json.JSONArray()))
        assertThrows(SubscriptionFeedException::class.java) {
            XrayTunConfigAdapter.prepare(profile("Germany", source))
        }
    }

    @Test
    fun chooseAutoCanDetectBalancerWhenRemarkIsGeneric() {
        val selected = XrayTunConfigAdapter.chooseProfile(
            profiles = listOf(profile("Paradise", JSONObject(MANUAL_SOURCE))),
            auto = true,
            selectedName = "Auto",
            selectedAddress = null,
            selectedPort = null,
        )
        assertEquals("Paradise", selected.name)
    }

    @Test
    fun preparePreservesProviderConfigurationExceptAndroidInboundsAndStats() {
        for (name in listOf("Auto", "Sweden")) {
            val source = JSONObject(STALL_SOURCE)
            source.put("policy", JSONObject("""{"levels":{"0":{"handshake":17}}}"""))
            val prepared = JSONObject(XrayTunConfigAdapter.prepare(profile(name, source)))
            prepared.remove("inbounds")
            prepared.remove("stats")
            assertEquals(source.toString(), prepared.toString())
        }
    }

    @Test
    fun manualSelectionDoesNotRewriteAutoProfile() {
        assertThrows(SubscriptionFeedException::class.java) {
            XrayTunConfigAdapter.chooseProfile(
                listOf(profile("Auto", JSONObject(MANUAL_SOURCE))), false,
                "Germany", "de.example", 443,
            )
        }
        val original = profile("Germany", JSONObject(STALL_SOURCE).also {
            it.getJSONObject("routing").remove("balancers")
        })
        val selected = XrayTunConfigAdapter.chooseProfile(
            listOf(original), false, "Germany", "de.example", 443,
        )
        assertEquals(original.rawConfig, selected.rawConfig)
    }

    private fun balancer(selector: String, fallback: String) = JSONObject()
        .put("selector", org.json.JSONArray().put(selector))
        .put("fallbackTag", fallback)
        .put("strategy", JSONObject().put("type", "leastLoad"))

    @Test
    fun fragmentationChangesOnlyEligibleTransportSettings() {
        val source = JSONObject("""{
            "routing":{"balancers":[{"tag":"auto-egress","selector":["edge"],"fallbackTag":"reserve"}]},
            "outbounds":[
                {"tag":"edge","protocol":"vless","streamSettings":{"network":"raw","security":"reality"}},
                {"tag":"reserve","protocol":"vless","streamSettings":{"network":"tcp","security":"tls","finalmask":{"tcp":[{"type":"fragment","settings":{"length":"3-5"}}]}}},
                {"tag":"direct","protocol":"freedom"}
            ]
        }""")
        val enabled = su.paradisevpn.android.data.FragmentationOptions(enabled = true)
        val prepared = JSONObject(XrayTunConfigAdapter.prepare(profile("Sample", source), fragmentation = enabled))
        val outbounds = prepared.getJSONArray("outbounds")
        val original = source.getJSONArray("outbounds")
        val fragment = outbounds.getJSONObject(0).getJSONObject("streamSettings")
            .getJSONObject("finalmask").getJSONArray("tcp").getJSONObject(0)
        assertEquals("fragment", fragment.getString("type"))
        assertEquals("tlshello", fragment.getJSONObject("settings").getString("packets"))
        assertEquals("100-200", fragment.getJSONObject("settings").getJSONArray("lengths").getString(0))
        assertEquals(original.getJSONObject(1).toString(), outbounds.getJSONObject(1).toString())
        assertEquals(original.getJSONObject(2).toString(), outbounds.getJSONObject(2).toString())
        assertEquals(source.getJSONObject("routing").toString(), prepared.getJSONObject("routing").toString())
        val disabled = JSONObject(XrayTunConfigAdapter.prepare(profile("Sample", source)))
        assertEquals(original.toString(), disabled.getJSONArray("outbounds").toString())
        assertFalse(enabled.copy(length = "0-10").isValid)
        assertFalse(enabled.copy(interval = "20-10").isValid)
    }

    private fun profile(
        name: String,
        json: JSONObject,
        addresses: Set<String> = emptySet(),
    ) = ParadiseXrayProfile(
        id = name.lowercase(),
        name = name,
        rawConfig = json.toString(),
        outboundAddresses = addresses,
    )

    private companion object {
        val STALL_SOURCE = """
            {
              "dns": {
                "tag": "dns_q",
                "queryStrategy": "UseIP",
                "servers": ["https://1.1.1.1/dns-query"]
              },
              "outbounds": [
                {"tag":"direct","protocol":"freedom"},
                {"tag":"proxy","protocol":"vless","settings":{"vnext":[{"address":"de.example","port":443}]}},
                {"tag":"whitelist","protocol":"vless","settings":{"vnext":[{"address":"fi.example","port":443}]}},
                {"tag":"block","protocol":"blackhole"}
              ],
              "routing": {
                "rules": [
                  {"type":"field","inboundTag":["dns_q"],"balancerTag":"Balancer"},
                  {"type":"field","port":"53","network":"tcp,udp","outboundTag":"dns-out"},
                  {"type":"field","ip":["::/0"],"outboundTag":"block"},
                  {"type":"field","network":"tcp,udp","balancerTag":"Balancer"}
                ],
                "balancers": [{
                  "tag": "Balancer",
                  "selector": ["proxy"],
                  "fallbackTag": "whitelist",
                  "strategy": {"type":"leastLoad","settings":{"expected":2,"maxRTT":"4s","tolerance":0.2}}
                }]
              }
            }
        """.trimIndent()

        val MANUAL_SOURCE = """
            {
              "outbounds": [
                {"tag":"direct","protocol":"freedom"},
                {"tag":"germany","protocol":"vless","settings":{"vnext":[{"address":"de.example","port":443}]}},
                {"tag":"finland","protocol":"vless","settings":{"vnext":[{"address":"fi.example","port":443}]}}
              ],
              "routing": {
                "rules": [{"type":"field","outboundTag":"direct"}],
                "balancers": [{"tag":"Balancer","selector":["germany","finland"],"strategy":{"type":"leastLoad"}}]
              },
              "burstObservatory": {"subjectSelector":["germany","finland"]}
            }
        """.trimIndent()
    }
}
