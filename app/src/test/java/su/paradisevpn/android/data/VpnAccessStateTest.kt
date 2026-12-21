package su.paradisevpn.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VpnAccessStateTest {
    private fun subscription(active: Boolean = true, expired: Boolean = false) = ParadiseSubscription(
        id = 1,
        status = if (expired) "expired" else "active",
        isTrial = false,
        endDate = "",
        daysLeft = 1,
        hoursLeft = 0,
        minutesLeft = 0,
        timeLeftDisplay = "",
        trafficLimitGb = 0.0,
        trafficUsedGb = 0.0,
        trafficUsedPercent = 0.0,
        deviceLimit = 1,
        servers = emptyList(),
        autopayEnabled = false,
        autopayDaysBefore = 3,
        subscriptionUrl = "https://example.test/sub",
        hideSubscriptionLink = false,
        isActive = active,
        isExpired = expired,
        isLimited = false,
        tariffId = 1,
        tariffName = "Base",
    )

    @Test fun noSubscriptionIsBlocked() {
        assertEquals(
            VpnAccessBlockReason.NO_SUBSCRIPTION,
            resolveVpnAccess(null, null, "phone").reason,
        )
    }

    @Test fun expiredSubscriptionIsBlocked() {
        assertEquals(
            VpnAccessBlockReason.EXPIRED,
            resolveVpnAccess(subscription(expired = true), null, "phone").reason,
        )
    }

    @Test fun fullQuotaAllowsAlreadyRegisteredDevice() {
        val devices = DevicesResponse(listOf(ParadiseDevice("phone", "Android", "Pixel", null, null)), 1, 1)
        assertTrue(resolveVpnAccess(subscription(), devices, "phone").allowed)
    }

    @Test fun fullQuotaBlocksNewDevice() {
        val devices = DevicesResponse(listOf(ParadiseDevice("other", "Android", "Pixel", null, null)), 1, 1)
        assertEquals(
            VpnAccessBlockReason.DEVICE_LIMIT,
            resolveVpnAccess(subscription(), devices, "phone").reason,
        )
    }

    @Test fun expiredCachedTimestampOverridesOldActiveFlag() {
        val stale = subscription().copy(endDate = "2020-01-01T00:00:00+03:00")
        org.junit.Assert.assertEquals(VpnAccessBlockReason.EXPIRED, resolveVpnAccess(stale, null, "local").reason)
    }
}
