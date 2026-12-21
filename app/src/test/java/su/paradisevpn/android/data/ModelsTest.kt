package su.paradisevpn.android.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class ModelsTest {
    @Test
    fun parsesTariffPurchaseOptions() {
        val parsed = JSONObject(
            """{"balance_kopeks":10000,"tariffs":[{"id":1,"name":"Standard","is_available":true,"traffic_limit_label":"Unlimited","device_limit":5,"servers_count":1,"periods":[{"days":30,"price_kopeks":14900}]}]}""",
        ).toPurchaseOptions()

        assertEquals(10000L, parsed.balanceKopeks)
        assertEquals("Standard", parsed.tariffs.single().name)
        assertEquals(30, parsed.tariffs.single().periods.single().days)
        assertEquals(14900L, parsed.tariffs.single().periods.single().priceKopeks)
    }
    @Test
    fun splitsExtraDevicePriceFromTheRenewalTotal() {
        val split = splitRenewalPrice(
            periodDays = 14,
            totalKopeks = 56_566,
            currentDeviceLimit = 15,
            includedDeviceLimit = 5,
        )

        assertEquals(10, split.extraDevices)
        assertEquals(46_666L, split.deviceKopeks)
        assertEquals(9_900L, split.tariffKopeks)
        assertEquals(null, split.perMonthKopeks)
    }

    @Test
    fun renewalWithoutExtraDevicesKeepsTheWholePriceOnTheTariff() {
        val split = splitRenewalPrice(
            periodDays = 30,
            totalKopeks = 11_490,
            currentDeviceLimit = 5,
            includedDeviceLimit = 5,
        )

        assertEquals(0, split.extraDevices)
        assertEquals(0L, split.deviceKopeks)
        assertEquals(11_490L, split.tariffKopeks)
    }

    @Test
    fun longerRenewalShowsMonthlyShareAndDeviceSurcharge() {
        val split = splitRenewalPrice(
            periodDays = 180,
            totalKopeks = 674_900,
            currentDeviceLimit = 15,
            includedDeviceLimit = 5,
        )

        assertEquals(10, split.extraDevices)
        assertEquals(600_000L, split.deviceKopeks)
        assertEquals(74_900L, split.tariffKopeks)
        assertEquals(112_483L, split.perMonthKopeks)
    }

    @Test
    fun displayNameRemovesLeadingCountryFlag() {
        val node = ParadiseNode(
            id = "de",
            name = "🇩🇪 Germany",
            protocol = "vless",
            address = "de.example",
            port = 443,
            transport = "xhttp",
            security = "reality",
            countryCode = "DE",
            rawConfig = "",
        )

        assertEquals("Germany", node.displayName)
        assertEquals("VLESS • XHTTP • REALITY", node.technicalSummary)
    }

    @Test
    fun splitServerLabelMovesBracketNoteBelowTheName() {
        assertEquals("Germany" to "", splitServerLabel("Germany"))
        assertEquals(
            "Netherlands" to "без рекламы + gemini",
            splitServerLabel("Netherlands [без рекламы + gemini]"),
        )
        assertEquals(
            "Netherlands" to "LTE · без рекламы",
            splitServerLabel("[LTE] Netherlands [без рекламы]"),
        )
    }

    @Test
    fun locationLabelsKeepFlagsOutOfTitlesAcrossConnectionChanges() {
        val node = ParadiseNode("a", "🇨🇿 Czech", "vless", null, null, null, null, "CZ", "")
        val locations = ServerLocations(listOf(node, node.copy(id = "b", name = "🇨🇿 Czech [video]")))
        assertEquals("Czech" to "", locations.label("a", node.name))
        assertEquals("Czech" to "video", locations.label("b"))
        assertEquals("Czech" to "video", locations.label("b", "🇨🇿 Czech [video]"))
        assertEquals("Czech" to "new", locations.label("a", "🇨🇿 Czech [new]"))
    }

    @Test
    fun renamedBalancerSuppliesAutoTitleAndNoteBeforeConnecting() {
        val profile = ParadiseXrayProfile("id", "⭐️ Fastest [live note]", """{"routing":{"balancers":[{}]}}""", emptySet())
        val locations = FeedSnapshot(emptyList(), listOf(profile), 0).locations()
        assertEquals("Fastest" to "live note", locations.label("auto"))
        assertEquals(locations.label("auto"), locations.label("auto", profile.name))
        assertEquals("Fastest" to "live note", ServerLocations().label("auto", profile.name))
        assertEquals("Auto" to "", ServerLocations().label("auto"))
    }
}
