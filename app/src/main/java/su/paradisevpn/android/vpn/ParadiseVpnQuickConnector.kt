package su.paradisevpn.android.vpn

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
        val generation = tokenStore.generation()
        val revision = SubscriptionConfigCache.changes.value
        val user = api.getMe()
        val subscription = api.getSubscription().subscription
        val devices = subscription?.let { api.getDevices(it.id) }
        val access = resolveVpnAccess(subscription, devices, client.deviceHwid())
        check(generation == tokenStore.generation() && revision == SubscriptionConfigCache.changes.value) {
            localizedString(appContext, R.string.quick_login_required)
        }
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
            ?: run {
                cache.clearVpnAccess()
                error(localizedString(appContext, R.string.quick_subscription_url_missing))
            }
        val binding = cache.bind(user.id, subscription)

        val selectedId = VpnSelectionStore(appContext).selectedServerId()
        val isAuto = selectedId == "auto"
        val node = if (isAuto) {
            null
        } else {
            val cachedNodes = withContext(Dispatchers.IO) { cache.snapshot(binding)?.nodes.orEmpty() }
            val nodes = cachedNodes.ifEmpty { cache.refresh(binding, client).nodes }
            nodes.firstOrNull { it.id == selectedId }
        }

        check(generation == tokenStore.generation() && cache.binding() == binding) {
            localizedString(appContext, R.string.quick_login_required)
        }
        if (!isAuto && node == null) {
            VpnSelectionStore(appContext).saveSelectedServerId("auto")
        }

        val effectiveAuto = isAuto || node == null
        val profileName = node?.displayName ?: "Auto"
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
