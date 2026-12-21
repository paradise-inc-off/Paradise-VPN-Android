package su.paradisevpn.android.data

import java.time.Instant
import java.time.OffsetDateTime

internal fun subscriptionEnded(endDate: String, now: Instant = Instant.now()): Boolean =
    runCatching { !OffsetDateTime.parse(endDate).toInstant().isAfter(now) }.getOrDefault(false)

enum class VpnAccessBlockReason {
    NO_SUBSCRIPTION,
    EXPIRED,
    INACTIVE,
    DEVICE_LIMIT,
}

data class VpnAccessState(
    val allowed: Boolean,
    val reason: VpnAccessBlockReason? = null,
) {
    companion object {
        val Allowed = VpnAccessState(allowed = true)
    }
}

/**
 * A full device quota blocks only a new device. A device already registered in
 * Cabinet can keep using its own slot even when the quota is exactly full.
 */
fun resolveVpnAccess(
    subscription: ParadiseSubscription?,
    devices: DevicesResponse?,
    currentHwid: String,
    nodeError: String? = null,
): VpnAccessState {
    if (subscription == null) {
        return VpnAccessState(false, VpnAccessBlockReason.NO_SUBSCRIPTION)
    }
    if (subscription.isExpired || subscriptionEnded(subscription.endDate) || subscription.status.equals("expired", ignoreCase = true)) {
        return VpnAccessState(false, VpnAccessBlockReason.EXPIRED)
    }
    if (!subscription.isActive) {
        return VpnAccessState(false, VpnAccessBlockReason.INACTIVE)
    }

    val backendReportedLimit = nodeError.orEmpty().let { error ->
        error.contains("device", ignoreCase = true) && error.contains("limit", ignoreCase = true) ||
            error.contains("устройств", ignoreCase = true) && error.contains("лимит", ignoreCase = true)
    }
    val currentDeviceRegistered = devices?.devices?.any { it.hwid == currentHwid } == true
    val quotaFullForNewDevice = devices != null &&
        devices.deviceLimit > 0 &&
        devices.total >= devices.deviceLimit &&
        !currentDeviceRegistered
    if (backendReportedLimit || quotaFullForNewDevice) {
        return VpnAccessState(false, VpnAccessBlockReason.DEVICE_LIMIT)
    }

    return VpnAccessState.Allowed
}
