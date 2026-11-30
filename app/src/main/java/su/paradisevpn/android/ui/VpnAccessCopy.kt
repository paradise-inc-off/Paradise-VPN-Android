package su.paradisevpn.android.ui

import su.paradisevpn.android.data.VpnAccessBlockReason
import su.paradisevpn.android.data.VpnAccessState
import su.paradisevpn.android.ui.i18n.tr

fun VpnAccessState.title(): String = when (reason) {
    VpnAccessBlockReason.NO_SUBSCRIPTION -> tr("Нужна подписка", "Subscription required")
    VpnAccessBlockReason.EXPIRED -> tr("Подписка истекла", "Subscription expired")
    VpnAccessBlockReason.INACTIVE -> tr("Подписка неактивна", "Subscription inactive")
    VpnAccessBlockReason.DEVICE_LIMIT -> tr("Лимит устройств", "Device limit reached")
    null -> tr("Можно подключаться", "Ready to connect")
}

fun VpnAccessState.description(): String = when (reason) {
    VpnAccessBlockReason.NO_SUBSCRIPTION -> tr("Купите подписку, чтобы подключить VPN", "Buy a subscription to connect VPN")
    VpnAccessBlockReason.EXPIRED -> tr("Продлите подписку, чтобы вернуть доступ", "Renew your subscription to restore access")
    VpnAccessBlockReason.INACTIVE -> tr("Активируйте или продлите подписку", "Activate or renew your subscription")
    VpnAccessBlockReason.DEVICE_LIMIT -> tr("Отключите старое устройство или увеличьте лимит", "Disconnect an old device or increase the limit")
    null -> tr("Всё готово", "Everything is ready")
}
