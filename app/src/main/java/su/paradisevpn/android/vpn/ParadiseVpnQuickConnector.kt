package su.paradisevpn.android.vpn

import android.content.Context
import su.paradisevpn.android.R
import su.paradisevpn.android.data.ParadiseApi
import su.paradisevpn.android.data.BackendSubscriptionClient
import su.paradisevpn.android.data.SecureTokenStore
import su.paradisevpn.android.data.SubscriptionConfigCache
import su.paradisevpn.android.data.resolveVpnAccess
import su.paradisevpn.android.data.VpnAccessBlockReason
import su.paradisevpn.android.util.localized
import su.paradisevpn.android.util.localizedString

/** Shared connector used by the Quick Settings tile and the one-time permission activity. */
object ParadiseVpnQuickConnector {
    suspend fun connectLastSelection(context: Context): Result<String> = runCatching {
        val appContext = context.applicationContext
        val tokenStore = SecureTokenStore(appContext)
        check(tokenStore.hasSession()) { localizedString(appContext, R.string.quick_login_required) }

        val cache = SubscriptionConfigCache(appContext)
        val api = ParadiseApi(tokenStore, appContext)
        val client = BackendSubscriptionClient(appContext)
        val subscription = api.getSubscription().subscription
        val devices = subscription?.let { api.getDevices(it.id) }
        val access = resolveVpnAccess(subscription, devices, client.deviceHwid())
        if (!access.allowed) {
            cache.clearVpnAccess()
            val message = when (access.reason) {
                VpnAccessBlockReason.NO_SUBSCRIPTION -> localizedString(appContext, R.string.quick_no_subscription)
                VpnAccessBlockReason.EXPIRED -> localized(appContext, "Подписка истекла", "Subscription expired")
                VpnAccessBlockReason.INACTIVE -> localized(appContext, "Подписка неактивна", "Subscription inactive")
                VpnAccessBlockReason.DEVICE_LIMIT -> localized(appContext, "Достигнут лимит устройств", "Device limit reached")
                null -> localizedString(appContext, R.string.quick_no_subscription)
            }
            error(message)
        }
        val subscriptionUrl = subscription?.subscriptionUrl?.takeIf { it.isNotBlank() }
            ?: error(localizedString(appContext, R.string.quick_subscription_url_missing))
        cache.subscriptionUrl = subscriptionUrl
        cache.saveSubscription(subscription)

        val selectedId = VpnSelectionStore(appContext).selectedServerId()
        val isAuto = selectedId == "auto"
        val node = if (isAuto) {
            null
        } else {
            val cachedNodes = cache.loadNodes()
            val nodes = if (cachedNodes.isNotEmpty()) cachedNodes else {
                runCatching { client.loadNodes(subscriptionUrl).also(cache::saveNodes) }
                    .getOrDefault(emptyList())
            }
            nodes.firstOrNull { it.id == selectedId }
        }

        if (!isAuto && node == null) {
            VpnSelectionStore(appContext).saveSelectedServerId("auto")
        }

        val effectiveAuto = isAuto || node == null
        val profileName = if (effectiveAuto) "Auto" else node!!.displayName
        ParadiseVpnService.connect(
            context = appContext,
            subscriptionUrl = subscriptionUrl,
            profileName = profileName,
            address = node?.address,
            port = node?.port,
            auto = effectiveAuto,
        )
        profileName
    }
}
