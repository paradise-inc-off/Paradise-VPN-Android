package su.paradisevpn.android.ui.screens
import su.paradisevpn.android.ui.icons.AppIcons

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.width
import su.paradisevpn.android.ui.theme.ParadiseShape
import su.paradisevpn.android.ui.theme.ParadisePageInset
import su.paradisevpn.android.ui.theme.ParadiseSectionGap
import su.paradisevpn.android.ui.theme.LocalParadiseStatus
import su.paradisevpn.android.ui.motion.ParadiseMotion
import su.paradisevpn.android.ui.components.ParadiseButton
import su.paradisevpn.android.ui.components.ParadiseOutlinedButton
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedCard as Card
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import su.paradisevpn.android.data.ParadiseUiState
import su.paradisevpn.android.data.VpnAccessState
import su.paradisevpn.android.ui.description
import su.paradisevpn.android.ui.title
import su.paradisevpn.android.ui.components.MetricPill
import su.paradisevpn.android.ui.components.ParadiseBottomSpacer
import su.paradisevpn.android.ui.components.ParadiseBrand
import su.paradisevpn.android.ui.components.ParadiseLogoMark
import su.paradisevpn.android.ui.components.paradiseAction
import su.paradisevpn.android.ui.components.paradisePrimaryColors
import su.paradisevpn.android.ui.i18n.tr
import su.paradisevpn.android.vpn.ParadiseVpnStatus
import su.paradisevpn.android.vpn.VpnPhase

@Composable
private fun ConnectionLogo(phase: VpnPhase) {
    val connecting = phase == VpnPhase.CONNECTING
    val connected = phase == VpnPhase.CONNECTED
    val fullSize = 104.dp
    val size by animateDpAsState(
        targetValue = if (connecting) fullSize * 0.75f else fullSize,
        animationSpec = if (connected) spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
            else ParadiseMotion.enterSpec(),
        label = "connectionLogoSize",
    )
    val tint by animateColorAsState(
        targetValue = when {
            connecting -> LocalParadiseStatus.current.warning
            connected -> MaterialTheme.colorScheme.primary
            else -> LocalContentColor.current
        },
        animationSpec = ParadiseMotion.enterSpec(),
        label = "connectionLogoTint",
    )
    // Keep the status text in place while the logo changes size.
    Box(Modifier.size(fullSize), contentAlignment = Alignment.Center) {
        ParadiseLogoMark(modifier = Modifier.size(size), tint = tint)
    }
}

@Composable
fun HomeScreen(
    vpnStatus: ParadiseVpnStatus,
    selectedServerId: String,
    state: ParadiseUiState,
    access: VpnAccessState,
    onToggleConnection: () -> Unit,
    onOpenServers: () -> Unit,
    onOpenSubscription: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val accessBlocked = !access.allowed
    val connected = access.allowed && vpnStatus.phase == VpnPhase.CONNECTED
    val disconnecting = access.allowed && vpnStatus.phase == VpnPhase.DISCONNECTING
    val selectedServer = state.locations.nodes.firstOrNull { it.id == selectedServerId }
    val (selectedName, selectedNote) = remember(state.locations, selectedServerId, connected, vpnStatus.profileName) {
        state.locations.label(selectedServerId, vpnStatus.profileName.takeIf { connected })
    }
    val selectedFlag = countryFlag(selectedServer?.countryCode)
    val statusLabel = if (accessBlocked) access.title() else when (vpnStatus.phase) {
        VpnPhase.CONNECTED -> tr("Подключено", "Connected")
        VpnPhase.CONNECTING -> if (vpnStatus.reconnecting) tr("Переподключение", "Reconnecting") else tr("Подключение", "Connecting")
        VpnPhase.DISCONNECTING -> tr("Отключение", "Disconnecting")
        VpnPhase.ERROR -> tr("Ошибка подключения", "Connection error")
        VpnPhase.DISCONNECTED -> tr("Отключено", "Disconnected")
    }
    val actionLabel = if (accessBlocked) tr("Открыть подписку", "Open subscription") else when (vpnStatus.phase) {
        VpnPhase.CONNECTED -> tr("Отключить VPN", "Disconnect VPN")
        VpnPhase.CONNECTING -> tr("Отменить подключение", "Cancel connection")
        VpnPhase.DISCONNECTING -> tr("VPN отключается", "VPN is disconnecting")
        VpnPhase.ERROR -> tr("Повторить подключение", "Retry connection")
        VpnPhase.DISCONNECTED -> tr("Подключить VPN", "Connect VPN")
    }

    val statsStore = remember(context) { su.paradisevpn.android.data.VpnStatsStore(context) }
    var currentDurationMillis by remember(connected, vpnStatus.connectedAtMillis) {
        mutableStateOf(
            if (connected && vpnStatus.connectedAtMillis != null) {
                System.currentTimeMillis() - vpnStatus.connectedAtMillis
            } else 0L
        )
    }

    LaunchedEffect(connected, vpnStatus.connectedAtMillis) {
        if (connected && vpnStatus.connectedAtMillis != null) {
            while (true) {
                currentDurationMillis = (System.currentTimeMillis() - vpnStatus.connectedAtMillis).coerceAtLeast(0L)
                delay(1000L)
            }
        } else {
            currentDurationMillis = 0L
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = ParadisePageInset, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ParadiseBrand(modifier = Modifier.align(Alignment.Start))
        Spacer(Modifier.height(20.dp))
        SubscriptionMiniCard(
            state = state,
            onOpenSubscription = onOpenSubscription,
        )
        Spacer(Modifier.height(ParadiseSectionGap))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = ParadiseShape,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(ParadiseSectionGap)) {
                val statusPhase = vpnStatus.phase.takeIf { access.allowed }
                val colors = LocalParadiseStatus.current
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    when (statusPhase) {
                        null -> Icon(AppIcons.Lock, contentDescription = null, tint = colors.warning)
                        VpnPhase.ERROR -> Icon(AppIcons.ErrorOutline, contentDescription = null, tint = colors.error)
                        else -> ConnectionLogo(statusPhase)
                    }
                    AnimatedContent(
                        targetState = statusPhase,
                        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                        transitionSpec = { fadeIn(ParadiseMotion.enterSpec()) togetherWith fadeOut(ParadiseMotion.exitSpec()) },
                        label = "connectionStatus",
                    ) { phase ->
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                when (phase) {
                                    null -> access.title()
                                    VpnPhase.CONNECTED -> tr("Подключено", "Connected")
                                    VpnPhase.CONNECTING -> if (vpnStatus.reconnecting) {
                                        tr("Переподключение", "Reconnecting")
                                    } else tr("Подключение", "Connecting")
                                    VpnPhase.DISCONNECTING -> tr("Отключение", "Disconnecting")
                                    VpnPhase.ERROR -> tr("Ошибка подключения", "Connection error")
                                    VpnPhase.DISCONNECTED -> tr("Отключено", "Disconnected")
                                },
                                style = MaterialTheme.typography.displaySmall,
                                textAlign = TextAlign.Center,
                            )
                            val detail = when (phase) {
                                null -> access.description()
                                VpnPhase.CONNECTING -> vpnStatus.detail ?: tr("Проверяем сервер и запускаем туннель", "Checking the server and starting the tunnel")
                                VpnPhase.ERROR -> vpnStatus.error ?: tr("Проверьте сеть и попробуйте ещё раз", "Check your network and try again")
                                else -> null
                            }
                            if (detail != null) {
                                Text(
                                    detail,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (phase == VpnPhase.ERROR) colors.error else colors.warning,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
                if (access.allowed) Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .paradiseAction(
                            label = tr("Выбрать локацию: $selectedName", "Choose location: $selectedName"),
                            action = onOpenServers,
                        ),
                    shape = ParadiseShape,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            modifier = Modifier.size(46.dp),
                            shape = ParadiseShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (selectedServerId == "auto") {
                                    Icon(
                                        imageVector = AppIcons.Stars,
                                        contentDescription = null,
                                        modifier = Modifier.size(22.dp),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                } else {
                                    Text(selectedFlag, style = MaterialTheme.typography.titleMedium)
                                }
                            }
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 14.dp),
                        ) {
                            Text(tr("Локация", "Location"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                selectedName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            if (selectedNote.isNotBlank()) {
                                Text(
                                    selectedNote,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Icon(AppIcons.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                ParadiseButton(
                    onClick = if (accessBlocked) onOpenSubscription else onToggleConnection,
                    enabled = !disconnecting,
                    border = null,
                    colors = if (connected) {
                        ButtonDefaults.buttonColors()
                    } else {
                        paradisePrimaryColors()
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).semantics {
                        stateDescription = statusLabel
                    },
                ) {
                    Icon(
                        if (accessBlocked) AppIcons.WorkspacePremium else AppIcons.PowerSettingsNew,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(actionLabel)
                }
            }
        }
        Spacer(Modifier.height(ParadiseSectionGap))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val routingPrefs = remember(context) { su.paradisevpn.android.data.AppRoutingPreferences(context) }
                val domainRoutingPrefs = remember(context) { su.paradisevpn.android.data.DomainRoutingPreferences(context) }

                if (connected) {
                    MetricPill(
                        AppIcons.HourglassTop,
                        "${tr("Сессия", "Session")}: ${su.paradisevpn.android.data.VpnStatsStore.formatLiveTimer(currentDurationMillis)}"
                    )
                } else if (statsStore.totalConnectedMillis > 0L) {
                    MetricPill(
                        AppIcons.Bolt,
                        "${tr("В сети", "Online")}: ${su.paradisevpn.android.data.VpnStatsStore.formatDuration(statsStore.totalConnectedMillis, su.paradisevpn.android.ui.i18n.isRussian())}"
                    )
                }
                
                if (routingPrefs.isEnabled && routingPrefs.selectedApps.isNotEmpty()) {
                    MetricPill(
                        AppIcons.Security,
                        if (routingPrefs.isWhitelist) tr("Приложения: ${routingPrefs.selectedApps.size}", "Apps: ${routingPrefs.selectedApps.size}")
                        else tr("Исключено приложений: ${routingPrefs.selectedApps.size}", "Excluded apps: ${routingPrefs.selectedApps.size}")
                    )
                }

                if (domainRoutingPrefs.isEnabled && domainRoutingPrefs.selectedDomains.isNotEmpty()) {
                    MetricPill(
                        AppIcons.Public,
                        if (domainRoutingPrefs.isWhitelist) tr("Сайты: ${domainRoutingPrefs.selectedDomains.size}", "Sites: ${domainRoutingPrefs.selectedDomains.size}")
                        else tr("Исключено сайтов: ${domainRoutingPrefs.selectedDomains.size}", "Excluded sites: ${domainRoutingPrefs.selectedDomains.size}")
                    )
                }
            }
        }

        ParadiseBottomSpacer()
    }
}

@Composable
private fun SubscriptionMiniCard(
    state: ParadiseUiState,
    onOpenSubscription: () -> Unit,
) {
    val subscription = state.subscription
    val devices = state.devices
    val isActive = subscription?.isActive == true
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessLow)),
        shape = ParadiseShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.WorkspacePremium, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp),
                ) {
                    Text(
                        tr("Подписка", "Subscription"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        if (subscription == null) tr("Нет активной подписки", "No active subscription") else remainingText(subscription.timeLeftDisplay, subscription.daysLeft),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (isActive) {
                    Text(
                        tr("Активна", "Active"),
                        style = MaterialTheme.typography.labelMedium,
                        color = LocalParadiseStatus.current.success,
                    )
                }
            }
            Spacer(Modifier.height(ParadiseSectionGap))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    AppIcons.Devices,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                val used = devices?.total ?: 0
                val limit = devices?.deviceLimit ?: subscription?.deviceLimit
                Text(
                    if (limit == null) tr("Нет устройств", "No devices")
                    else tr("$used / $limit устройств", "$used / $limit devices"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(ParadiseSectionGap))
            ParadiseOutlinedButton(onClick = onOpenSubscription, modifier = Modifier.fillMaxWidth()) {
                Text(tr("Открыть подписку", "Open subscription"))
            }
        }
    }
}

@Composable
internal fun remainingText(timeLeftDisplay: String, daysLeft: Int): String {
    val raw = timeLeftDisplay.trim()
    val compact = Regex("(?:(\\d+)d)?\\s*(?:(\\d+)h)?\\s*(?:(\\d+)m)?", RegexOption.IGNORE_CASE)
        .matchEntire(raw)
    if (compact != null) {
        val days = compact.groupValues.getOrNull(1)?.toIntOrNull()
        val hours = compact.groupValues.getOrNull(2)?.toIntOrNull()
        val minutes = compact.groupValues.getOrNull(3)?.toIntOrNull()
        val ru = buildList {
            days?.let { add("$it дн.") }
            hours?.let { add("$it ч.") }
            minutes?.let { add("$it мин.") }
        }.joinToString(" ")
        val en = buildList {
            days?.let { add("${it}d") }
            hours?.let { add("${it}h") }
            minutes?.let { add("${it}m") }
        }.joinToString(" ")
        if (ru.isNotBlank()) return tr(ru, en)
    }
    return if (daysLeft >= 0) {
        tr("Активна ещё $daysLeft дн.", "Active for $daysLeft more days")
    } else {
        raw.ifBlank { tr("Активна", "Active") }
    }
}

internal fun countryFlag(countryCode: String?): String {
    val code = countryCode?.trim()?.uppercase()?.takeIf { it.length == 2 } ?: return "🌐"
    return code.map { char -> String(Character.toChars(0x1F1E6 + (char.code - 'A'.code))) }.joinToString("")
}
