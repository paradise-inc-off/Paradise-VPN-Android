package su.paradisevpn.android.vpn

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import su.paradisevpn.android.data.SubscriptionFeedException
import org.junit.Test
import su.paradisevpn.android.data.ParadiseXrayProfile

class RoutingRegressionTest {
    private fun profile(id: String, host: String) = ParadiseXrayProfile(
        id, "Berlin", """
        {
          "dns":{"servers":["1.1.1.1"]},
          "outbounds":[
            {"protocol":"vless","tag":"proxy","settings":{"vnext":[{"address":"$host","port":443}]}},
            {"protocol":"freedom","tag":"direct"},
            {"protocol":"dns","tag":"dns-out"}
          ],
          "routing":{"rules":[{"type":"field","network":"udp,tcp","port":"53","outboundTag":"dns-out"}]}
        }
        """.trimIndent(), setOf(host)
    )

    @Test fun exactEndpointWinsWhenLabelsMatch() {
        val profiles = listOf(profile("a", "a.example"), profile("b", "b.example"))
        val chosen = XrayTunConfigAdapter.chooseProfile(profiles, false, "Berlin", "b.example", 443)
        assertEquals("b", chosen.id)
    }

    private fun prepared() = JSONObject(XrayTunConfigAdapter.prepare(
        profile("a", "a.example"), domainRoutingEnabled = true, domainRoutingWhitelist = true,
        domainRoutingRules = setOf("example.org")
    ))

    @Test fun providerDnsIsHandledBeforeDefaultDirectRoute() {
        val rules = prepared().getJSONObject("routing").getJSONArray("rules")
        val tags = (0 until rules.length()).map { rules.getJSONObject(it).optString("outboundTag") }
        val dns = tags.indexOf("dns-out")
        assertTrue("Rule order: $tags", dns >= 0 && (tags.indexOf("direct") == -1 || dns < tags.indexOf("direct")))
    }

    @Test fun domainRulesCanIdentifyTlsHostWhenTunReceivesAnIp() {
        val tun = prepared().getJSONArray("inbounds").getJSONObject(0)
        val sniffing = tun.optJSONObject("sniffing")
        assertTrue("Expected TLS detection on TUN without FakeDNS", sniffing?.optBoolean("enabled") == true &&
            sniffing.optJSONArray("destOverride")?.toString()?.contains("\"tls\"") == true)
    }

    @Test fun ambiguousNameWithoutMatchingEndpointIsRejected() {
        val profiles = listOf(profile("a", "a.example"), profile("b", "b.example"))
        assertThrows(SubscriptionFeedException::class.java) {
            XrayTunConfigAdapter.chooseProfile(profiles, false, "Berlin", "other.example", 443)
        }
    }

    @Test fun collidingNamesUsePortAndAllServerEntries() {
        val primary = profile("one", "test.example").copy(name = "Berlin [1]")
        val secondary = profile("two", "other.example").let {
            it.copy(name = "Berlin [2]", rawConfig = it.rawConfig.replace(
                """"port":443""", """"port":443},{"address":"test.example","port":8443"""
            ))
        }
        assertEquals("two", XrayTunConfigAdapter.chooseProfile(
            listOf(primary, secondary), false, "Berlin", "test.example", 8443
        ).id)
    }

    private fun auto(whitelist: Boolean): JSONObject {
        val raw = """
            {
              "dns":{"tag":"dns_q","servers":["https://1.1.1.2/dns-query"]},
              "inbounds":[{"protocol":"socks","tag":"socks","sniffing":{
                "enabled":true,"routeOnly":false,"destOverride":["tls","http","quic"]}}],
              "outbounds":[{"protocol":"freedom","tag":"direct"},{"protocol":"dns","tag":"dns-out"},
                {"protocol":"blackhole","tag":"block"},{"protocol":"vless","tag":"gemini-1"},
                {"protocol":"vless","tag":"proxy-1"}],
              "routing":{"domainStrategy":"AsIs","balancers":[
                {"tag":"GeminiBalancer","selector":["gemini"]},{"tag":"Balancer","selector":["proxy"]}],
                "rules":[
                  {"type":"field","inboundTag":["dns_q"],"balancerTag":"Balancer"},
                  {"type":"field","network":"tcp,udp","port":"53","outboundTag":"dns-out"},
                  {"type":"field","ip":["::/0"],"outboundTag":"block"},
                  {"type":"field","protocol":["bittorrent"],"outboundTag":"block"},
                  {"type":"field","domain":["full:gemini.google.com","domain:google.com","domain:gstatic.com"],
                   "balancerTag":"GeminiBalancer","ruleTag":"Google"},
                  {"type":"field","domain":["domain:ru"],"outboundTag":"direct"},
                  {"type":"field","network":"tcp,udp","balancerTag":"Balancer"}
                ]}
            }"""
        return JSONObject(XrayTunConfigAdapter.prepare(
            ParadiseXrayProfile("auto", "Auto", raw, emptySet()),
            domainRoutingEnabled = true, domainRoutingWhitelist = whitelist,
            domainRoutingRules = setOf("gemini.google.com", "example.org")
        ))
    }

    @Test fun autoPreservesDnsAndBlocksInBothModes() {
        for (whitelist in listOf(true, false)) {
            val root = auto(whitelist)
            val rules = root.getJSONObject("routing").getJSONArray("rules")
            assertEquals("dns_q", rules.getJSONObject(0).getJSONArray("inboundTag").getString(0))
            assertEquals("Balancer", rules.getJSONObject(0).getString("balancerTag"))
            assertEquals("dns-out", rules.getJSONObject(1).getString("outboundTag"))
            assertEquals("block", rules.getJSONObject(2).getString("outboundTag"))
            assertEquals("block", rules.getJSONObject(3).getString("outboundTag"))
            assertEquals("Balancer", rules.getJSONObject(rules.length() - 1).getString("balancerTag"))
            assertEquals(false, root.getJSONArray("inbounds").getJSONObject(0).getJSONObject("sniffing").getBoolean("routeOnly"))
            if (!whitelist) assertEquals("direct", rules.getJSONObject(4).getString("outboundTag"))
        }
    }

    @Test fun autoRestrictsSpecialBalancerToSelectedDomainsAndKeepsCoreRoute() {
        val rules = auto(true).getJSONObject("routing").getJSONArray("rules")
        val special = rules.getJSONObject(4)
        assertEquals("GeminiBalancer", special.getString("balancerTag"))
        val domains = special.getJSONArray("domain")
        assertTrue((0 until domains.length()).all { domains.getString(it).substringAfter(':') == "gemini.google.com" })
        assertEquals("Balancer", rules.getJSONObject(5).getString("balancerTag"))
        assertEquals("direct", rules.getJSONObject(6).getString("outboundTag"))
        for (i in 4..6) assertEquals("socks", rules.getJSONObject(i).getJSONArray("inboundTag").getString(0))
        assertEquals("Google", rules.getJSONObject(7).getString("ruleTag"))
    }

    @Test fun incompleteSniffingIsExtendedWithoutLosingExclusions() {
        val source = profile("one","test.example")
        val raw = JSONObject(source.rawConfig).put("inbounds", org.json.JSONArray("""
            [{"protocol":"socks","sniffing":{"enabled":true,"metadataOnly":true,
             "domainsExcluded":["excluded.example"],"destOverride":["fakedns","tls"]}}]
        """))
        val prepared = XrayTunConfigAdapter.prepare(source.copy(rawConfig = raw.toString()),
            domainRoutingEnabled = true, domainRoutingRules = setOf("test.example"))
        val sniff = JSONObject(prepared).getJSONArray("inbounds").getJSONObject(0).getJSONObject("sniffing")
        assertEquals("excluded.example", sniff.getJSONArray("domainsExcluded").getString(0))
        assertEquals(false, sniff.getBoolean("metadataOnly"))
        assertEquals(4, sniff.getJSONArray("destOverride").length())
    }
}
