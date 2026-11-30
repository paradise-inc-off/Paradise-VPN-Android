package su.paradisevpn.android.ui
import su.paradisevpn.android.ui.icons.AppIcons

import android.app.Activity
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import su.paradisevpn.android.ui.motion.ParadiseMotion
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import su.paradisevpn.android.ui.theme.ParadiseShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import su.paradisevpn.android.BuildConfig
import su.paradisevpn.android.data.AppUpdatePreferences
import su.paradisevpn.android.data.OnboardingPreferences
import su.paradisevpn.android.data.ParadiseSessionController
import su.paradisevpn.android.data.resolveVpnAccess
import su.paradisevpn.android.navigation.AppRoutingDestination
import su.paradisevpn.android.navigation.BalanceDestination
import su.paradisevpn.android.navigation.GiftsDestination
import su.paradisevpn.android.navigation.HomeDestination
import su.paradisevpn.android.navigation.MoreDestination
import su.paradisevpn.android.navigation.ServersDestination
import su.paradisevpn.android.navigation.SubscriptionDestination
import su.paradisevpn.android.ui.components.AppUpdateBottomSheet
import su.paradisevpn.android.ui.screens.BalanceScreen
import su.paradisevpn.android.ui.screens.GiftsScreen
import su.paradisevpn.android.ui.screens.TrialOfferScreen
import su.paradisevpn.android.ui.screens.OnboardingScreen
import su.paradisevpn.android.ui.screens.AccountSyncScreen
import su.paradisevpn.android.ui.screens.HomeScreen
import su.paradisevpn.android.ui.screens.LoginScreen
import su.paradisevpn.android.ui.screens.MoreScreen
import su.paradisevpn.android.ui.screens.ParadiseSplash
import su.paradisevpn.android.ui.screens.ServersScreen
import su.paradisevpn.android.ui.screens.SubscriptionScreen
import su.paradisevpn.android.ui.components.ParadiseBrand
import su.paradisevpn.android.ui.components.paradiseAction
import su.paradisevpn.android.ui.i18n.tr
import su.paradisevpn.android.util.AppUpdateInfo
import su.paradisevpn.android.util.AppUpdateManager
import su.paradisevpn.android.util.localized
import su.paradisevpn.android.vpn.ParadiseVpnRuntime
import su.paradisevpn.android.vpn.ParadiseVpnService
import su.paradisevpn.android.vpn.VpnPhase
import su.paradisevpn.android.vpn.VpnSelectionStore

private data class BottomDestination(
    val key: Any,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
)

private data class PendingVpnConnect(
    val subscriptionUrl: String,
    val profileName: String,
    val address: String?,
    val port: Int?,
    val auto: Boolean,
)

@Composable
fun ParadiseVpnApp(
    session: ParadiseSessionController,
    useAndroidAccent: Boolean,
    onAndroidAccentChange: (Boolean) -> Unit,
) {
    val state = session.state
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val onboardingPreferences = remember(context) { OnboardingPreferences(context) }
    var onboardingComplete by rememberSaveable { mutableStateOf(onboardingPreferences.completed) }

    // Paradise may expose subscription/device data correctly only on a fresh authenticated
    // bootstrap. After a *new* login we therefore recreate MainActivity exactly once.
    // The signing tokens are already persisted, so the new ParadiseSessionController calls
    // restoreSession() and loads subscription, Paradise Backend nodes and devices from scratch.
    LaunchedEffect(state.relaunchAfterLogin) {
        if (state.relaunchAfterLogin) {
            delay(650)
            (context as? Activity)?.recreate()
        }
    }

    LaunchedEffect(state.error, state.message, state.authenticated) {
        val notice = state.error ?: state.message
        if (notice != null && state.authenticated) {
            snackbarHostState.showSnackbar(notice)
            session.clearNotice()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { scaffoldPadding ->
        when {
            !onboardingComplete -> OnboardingScreen(
                onComplete = {
                    onboardingPreferences.completed = true
                    onboardingComplete = true
                },
                modifier = Modifier.padding(scaffoldPadding),
            )
            state.booting -> ParadiseSplash(Modifier.padding(scaffoldPadding))
            !state.authenticated -> LoginScreen(session, Modifier.padding(scaffoldPadding).consumeWindowInsets(scaffoldPadding))
            state.initialSync -> AccountSyncScreen(Modifier.padding(scaffoldPadding))
            state.showTrialOffer && state.trialInfo?.isAvailable == true -> TrialOfferScreen(
                trial = state.trialInfo,
                loading = state.trialLoading,
                onActivate = { scope.launch { session.activateTrial() } },
                onLater = session::dismissTrialOffer,
                modifier = Modifier.padding(scaffoldPadding),
            )
            else -> AuthenticatedParadise(
                session = session,
                useAndroidAccent = useAndroidAccent,
                onAndroidAccentChange = onAndroidAccentChange,
                onShowSnackbar = { notice -> scope.launch { snackbarHostState.showSnackbar(notice) } },
                modifier = Modifier.padding(scaffoldPadding),
                onSetAutopay = { enabled -> scope.launch { session.setAutopay(enabled) } },
                onRenameDevice = { device, name -> scope.launch { session.renameDevice(device, name) } },
                onDeleteDevice = { device -> scope.launch { session.deleteDevice(device) } },
                onActivatePromo = { code -> scope.launch { session.activatePromo(code) } },
                onTopUp = { amount, method, option ->
                    if (method.contains("star", ignoreCase = true)) {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/paradise_vpn_bot")),
                            )
                        }
                    } else {
                        scope.launch {
                            session.createTopUp(amount, method, option)?.let { url ->
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                            }
                        }
                    }
                },
                onActivateGift = { code -> scope.launch { session.activateGiftCode(code) } },
                onCreateTicket = { title, message -> scope.launch { session.createSupportTicket(title, message) } },
                onOpenTicket = { id -> scope.launch { session.openTicket(id) } },
                onCloseTicket = session::closeTicketDetail,
                onReplyTicket = { id, message -> scope.launch { session.sendTicketMessage(id, message) } },
                onRefreshNodes = { scope.launch { session.refreshNodes() } },
                onLogout = {
                    ParadiseVpnService.disconnect(context)
                    scope.launch { session.logout() }
                },
            )
        }
    }
}

@Composable
private fun AuthenticatedParadise(
    session: ParadiseSessionController,
    useAndroidAccent: Boolean,
    onAndroidAccentChange: (Boolean) -> Unit,
    onShowSnackbar: (String) -> Unit,
    onSetAutopay: (Boolean) -> Unit,
    onRenameDevice: (su.paradisevpn.android.data.ParadiseDevice, String) -> Unit,
    onDeleteDevice: (su.paradisevpn.android.data.ParadiseDevice) -> Unit,
    onActivatePromo: (String) -> Unit,
    onTopUp: (Long, String, String?) -> Unit,
    onActivateGift: (String) -> Unit,
    onCreateTicket: (String, String) -> Unit,
    onOpenTicket: (Long) -> Unit,
    onCloseTicket: () -> Unit,
    onReplyTicket: (Long, String) -> Unit,
    onRefreshNodes: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state = session.state
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val backStack: SnapshotStateList<Any> = remember { mutableStateListOf(HomeDestination) }
    val selectionStore = remember(context) { VpnSelectionStore(context) }
    var selectedServerId by rememberSaveable { mutableStateOf(selectionStore.selectedServerId()) }
    val vpnStatus by ParadiseVpnRuntime.state.collectAsState()
    var pendingVpnConnect by remember { mutableStateOf<PendingVpnConnect?>(null) }
    var pendingNotificationPermissionRequest by remember { mutableStateOf<PendingVpnConnect?>(null) }
    var requestAfterNotificationPermission by remember { mutableStateOf<PendingVpnConnect?>(null) }
    val vpnPermissionDenied = tr("Android не разрешил создать VPN-подключение", "Android did not allow the VPN connection")

    val defaultErrorMsg = tr("Проверьте подключение и попробуйте ещё раз", "Check your connection and try again")

    val updatePrefs = remember(context) { AppUpdatePreferences(context) }
    var availableUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var updateChecking by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (updatePrefs.autoCheckUpdates) {
            val update = AppUpdateManager.checkLatestRelease(BuildConfig.VERSION_NAME)
            if (update != null && update.isNewer && update.versionName != updatePrefs.lastIgnoredVersion) {
                availableUpdate = update
            }
        }
    }

    val triggerManualUpdateCheck: () -> Unit = {
        scope.launch {
            updateChecking = true
            val update = AppUpdateManager.checkLatestRelease(BuildConfig.VERSION_NAME)
            updateChecking = false
            if (update != null && update.isNewer) {
                availableUpdate = update
            } else {
                onShowSnackbar(
                    localized(context, "У вас установлена последняя версия Paradise VPN (${BuildConfig.VERSION_NAME})", "You have the latest version of Paradise VPN (${BuildConfig.VERSION_NAME})")
                )
            }
        }
    }
    
    // The XRAY_JSON fetch done during connection updates the same Paradise HWID
    // record. Pull the Cabinet device list once more after a successful start so
    // the current phone appears immediately without a manual refresh.
    LaunchedEffect(vpnStatus.phase, vpnStatus.error) {
        if (vpnStatus.phase == VpnPhase.CONNECTED) {
            session.refreshDevices()
        } else if (vpnStatus.phase == VpnPhase.ERROR) {
            onShowSnackbar(vpnStatus.error ?: defaultErrorMsg)
        }
    }

    // Haptic feedback — п.8: виброотклик при смене состояния VPN.
    LaunchedEffect(vpnStatus.phase) {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }
        if (vibrator?.hasVibrator() == true && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            when (vpnStatus.phase) {
                VpnPhase.CONNECTED ->
                    vibrator.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE))
                VpnPhase.DISCONNECTED ->
                    vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 30, 60, 30), -1))
                VpnPhase.ERROR ->
                    vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 80, 40, 80), -1))
                else -> Unit
            }
        }
    }

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val request = pendingVpnConnect
        pendingVpnConnect = null
        if (result.resultCode == Activity.RESULT_OK && request != null) {
            ParadiseVpnService.connect(
                context = context,
                subscriptionUrl = request.subscriptionUrl,
                profileName = request.profileName,
                address = request.address,
                port = request.port,
                auto = request.auto,
            )
        } else {
            ParadiseVpnRuntime.permissionDenied(vpnPermissionDenied)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        // A denied notification permission does not prevent VpnService from running;
        // Android still exposes the foreground service in Task Manager.
        requestAfterNotificationPermission = pendingNotificationPermissionRequest
        pendingNotificationPermissionRequest = null
    }

    LaunchedEffect(requestAfterNotificationPermission) {
        val request = requestAfterNotificationPermission ?: return@LaunchedEffect
        requestAfterNotificationPermission = null
        val permissionIntent = VpnService.prepare(context)
        if (permissionIntent == null) {
            ParadiseVpnService.connect(
                context = context,
                subscriptionUrl = request.subscriptionUrl,
                profileName = request.profileName,
                address = request.address,
                port = request.port,
                auto = request.auto,
            )
        } else {
            pendingVpnConnect = request
            vpnPermissionLauncher.launch(permissionIntent)
        }
    }

    val destinations = listOf(
        BottomDestination(HomeDestination, tr("Главная", "Home"), AppIcons.Home, AppIcons.HomeSelected),
        BottomDestination(ServersDestination, tr("Локации", "Locations"), AppIcons.Public, AppIcons.PublicSelected),
        BottomDestination(SubscriptionDestination, tr("Подписка", "Plan"), AppIcons.WorkspacePremium, AppIcons.WorkspacePremiumSelected),
        BottomDestination(BalanceDestination, tr("Баланс", "Balance"), AppIcons.AccountBalanceWallet, AppIcons.AccountBalanceWalletSelected),
        BottomDestination(MoreDestination, tr("Ещё", "More"), AppIcons.MoreHoriz, AppIcons.MoreHorizSelected),
    )
    val selected = backStack.lastOrNull() ?: HomeDestination

    fun openRoot(key: Any) {
        if (backStack.lastOrNull() != key) {
            backStack.clear()
            backStack.add(HomeDestination)
            if (key != HomeDestination) {
                backStack.add(key)
            }
        }
    }

    fun openFromMore(key: Any) {
        if (backStack.lastOrNull() == key) return
        backStack.clear()
        backStack.add(MoreDestination)
        backStack.add(key)
    }

    val vpnAccess = resolveVpnAccess(
        subscription = state.subscription,
        devices = state.devices,
        currentHwid = session.currentDeviceHwid(),
        nodeError = state.nodesError,
    )

    LaunchedEffect(vpnAccess.allowed) {
        if (!vpnAccess.allowed && vpnStatus.phase != VpnPhase.DISCONNECTED) {
            ParadiseVpnService.disconnect(context)
        }
    }

    fun startSelectedVpn() {
        if (!vpnAccess.allowed) {
            onShowSnackbar(vpnAccess.description())
            openRoot(SubscriptionDestination)
            return
        }
        val subscriptionUrl = state.subscription?.subscriptionUrl?.takeIf { it.isNotBlank() }
        if (subscriptionUrl == null) {
            ParadiseVpnRuntime.error(tr("Ссылка подписки пока недоступна", "Subscription link is not available yet"))
            return
        }

        val currentNodes = state.subscriptionNodes
        val selectedNode = currentNodes.firstOrNull { it.id == selectedServerId }
        if (selectedServerId != "auto" && selectedNode == null) {
            if (currentNodes.isNotEmpty()) {
                selectedServerId = "auto"
            } else {
                ParadiseVpnRuntime.error(tr("Выбранная локация больше не найдена. Обновите список серверов.", "The selected location is no longer available. Refresh the server list."))
                return
            }
        }

        val request = PendingVpnConnect(
            subscriptionUrl = subscriptionUrl,
            profileName = if (selectedServerId == "auto") "Auto" else selectedNode?.displayName ?: "Paradise",
            address = selectedNode?.address,
            port = selectedNode?.port,
            auto = selectedServerId == "auto",
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingNotificationPermissionRequest = request
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            requestAfterNotificationPermission = request
        }
    }

    fun toggleVpn() {
        when (vpnStatus.phase) {
            VpnPhase.CONNECTED, VpnPhase.CONNECTING -> ParadiseVpnService.disconnect(context)
            VpnPhase.DISCONNECTING -> Unit
            VpnPhase.ERROR -> {
                ParadiseVpnRuntime.clearError()
                startSelectedVpn()
            }
            VpnPhase.DISCONNECTED -> startSelectedVpn()
        }
    }

    val paradiseEntries = entryProvider {
        entry<HomeDestination> {
            ScreenContainer {
                HomeScreen(
                    vpnStatus = vpnStatus,
                    selectedServerId = selectedServerId,
                    state = state,
                    nodes = state.subscriptionNodes,
                    access = vpnAccess,
                    onToggleConnection = ::toggleVpn,
                    onOpenServers = { openRoot(ServersDestination) },
                    onOpenSubscription = { openRoot(SubscriptionDestination) },
                )
            }
        }
        entry<ServersDestination> {
            ScreenContainer {
                ServersScreen(
                    selectedId = selectedServerId,
                    nodes = state.subscriptionNodes,
                    loading = state.nodesLoading || state.refreshing,
                    error = state.nodesError,
                    access = vpnAccess,
                    onOpenSubscription = { openRoot(SubscriptionDestination) },
                    onRefresh = onRefreshNodes,
                    onServerSelected = { id ->
                        val wasConnected = vpnStatus.phase == VpnPhase.CONNECTED
                        val previousServerId = selectedServerId
                        selectedServerId = id
                        selectionStore.saveSelectedServerId(id)
                        // Seamless Switch (п.6): если VPN подключён, переключаем
                        // на новый сервер без фазы DISCONNECTED.
                        if (wasConnected && id != previousServerId) {
                            val serverName = if (id == "auto") "Auto"
                            else state.subscriptionNodes.firstOrNull { it.id == id }?.displayName ?: "Auto"
                            onShowSnackbar(
                                su.paradisevpn.android.ui.i18n.tr(
                                    "Переключаемся на $serverName…",
                                    "Switching to $serverName…",
                                )
                            )
                            startSelectedVpn()
                        }
                    },
                )
            }
        }
        entry<SubscriptionDestination> {
            ScreenContainer {
                SubscriptionScreen(
                    subscription = state.subscription,
                    devices = state.devices,
                    deviceReductionInfo = state.deviceReductionInfo,
                    balance = state.balance,
                    purchaseOptions = state.purchaseOptions,
                    subscriptionPurchaseLoading = state.subscriptionPurchaseLoading,
                    renewalOptions = state.renewalOptions,
                    renewalLoading = state.renewalLoading,
                    devicePurchaseLoading = state.devicePurchaseLoading,
                    revokeLoading = state.revokeLoading,
                    locationCount = state.subscriptionNodes.count { !it.name.contains("auto", ignoreCase = true) },
                    onRefreshRenewalOptions = { scope.launch { session.refreshRenewalOptions() } },
                    onRenewSubscription = { days -> scope.launch { session.renewSubscription(days) } },
                    onOpenBalance = { openRoot(BalanceDestination) },
                    onPurchaseTariff = { tariffId, days -> scope.launch { session.purchaseTariff(tariffId, days) } },
                    onAutopayChange = onSetAutopay,
                    onRenameDevice = onRenameDevice,
                    onDeleteDevice = onDeleteDevice,
                    onGetDevicePrice = { count -> session.getDevicePrice(count) },
                    onPurchaseDevices = { count -> scope.launch { session.purchaseDevices(count) } },
                    onReduceDevices = { limit -> scope.launch { session.reduceDevices(limit) } },
                    onRevokeSubscription = { scope.launch { session.revokeSubscription() } },
                )
            }
        }
        entry<BalanceDestination> {
            ScreenContainer {
                BalanceScreen(
                    balance = state.balance,
                    paymentMethods = state.paymentMethods,
                    topUpLoading = state.topUpLoading,
                    onActivatePromo = onActivatePromo,
                    onTopUp = onTopUp,
                )
            }
        }
        entry<MoreDestination> {
            ScreenContainer {
                MoreScreen(
                    state = state,
                    useAndroidAccent = useAndroidAccent,
                    onAndroidAccentChange = onAndroidAccentChange,
                    onActivateGift = onActivateGift,
                    onCreateTicket = onCreateTicket,
                    onOpenTicket = onOpenTicket,
                    onCloseTicket = onCloseTicket,
                    onReplyTicket = onReplyTicket,
                    onShowSnackbar = onShowSnackbar,
                    onRequestPasswordReset = { email -> scope.launch { session.requestPasswordReset(email) } },
                    onClearPasswordReset = session::clearPasswordReset,
                    onRefreshOnLaunchChange = session::setRefreshOnLaunch,
                    onRefreshIntervalChange = session::setRefreshIntervalHours,
                    onRefreshNow = { scope.launch { session.refreshSubscriptionConfigNow() } },
                    onActivateTrial = { scope.launch { session.activateTrial() } },
                    onLogout = onLogout,
                    onOpenAppRouting = { openFromMore(AppRoutingDestination) },
                    onOpenDomainRouting = { openFromMore(su.paradisevpn.android.navigation.DomainRoutingDestination) },
                    onOpenGifts = { openFromMore(GiftsDestination) },
                    onCheckUpdates = triggerManualUpdateCheck,
                )
            }
        }
        entry<GiftsDestination> {
            ScreenContainer {
                GiftsScreen(
                    giftConfig = state.giftConfig,
                    sentGifts = state.sentGifts,
                    receivedGifts = state.receivedGifts,
                    loading = state.giftPurchaseLoading,
                    onRefresh = {
                        scope.launch {
                            session.loadGiftConfig()
                            session.loadSentGifts()
                            session.loadReceivedGifts()
                        }
                    },
                    onPurchaseGift = { tariffId, periodDays, method, option ->
                        session.purchaseGift(tariffId, periodDays, method, option)
                    },
                    onActivateGift = { code ->
                        session.activateGift(code)
                    },
                    onBack = { if (backStack.isNotEmpty()) backStack.removeAt(backStack.lastIndex) },
                )
            }
        }
        entry<AppRoutingDestination> {
            ScreenContainer {
                su.paradisevpn.android.ui.screens.AppRoutingScreen(
                    onNavigateBack = { if (backStack.isNotEmpty()) backStack.removeAt(backStack.lastIndex) }
                )
            }
        }
        entry<su.paradisevpn.android.navigation.DomainRoutingDestination> {
            ScreenContainer {
                su.paradisevpn.android.ui.screens.DomainRoutingScreen(
                    onNavigateBack = { if (backStack.isNotEmpty()) backStack.removeAt(backStack.lastIndex) }
                )
            }
        }
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp
        val fontScale = LocalDensity.current.fontScale
        val showBottomLabels = maxWidth >= 360.dp && fontScale < 1.25f
        val showRailLabels = maxHeight >= 620.dp && fontScale < 1.25f

        var navVisible by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { navVisible = true }

        Row(Modifier.fillMaxSize()) {
            if (useNavigationRail) {
                ParadiseNavigationRail(
                    destinations = destinations,
                    selected = selected,
                    onSelected = ::openRoot,
                    showLabels = showRailLabels,
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.TopCenter,
            ) {
                NavDisplay(
                    modifier = Modifier
                        .widthIn(max = 900.dp)
                        .fillMaxSize(),
                    backStack = backStack,
                    entryProvider = paradiseEntries,
                    transitionSpec = {
                        (fadeIn(ParadiseMotion.enterSpec()) +
                            slideInVertically(ParadiseMotion.enterOffset()) { 12 })
                            .togetherWith(fadeOut(ParadiseMotion.exitSpec()))
                    },
                    popTransitionSpec = {
                        fadeIn(ParadiseMotion.enterSpec()).togetherWith(
                            fadeOut(ParadiseMotion.exitSpec()) + slideOutVertically(ParadiseMotion.exitOffset()) { 12 },
                        )
                    },
                    predictivePopTransitionSpec = {
                        fadeIn(ParadiseMotion.enterSpec()).togetherWith(
                            fadeOut(ParadiseMotion.exitSpec()) + slideOutVertically(ParadiseMotion.exitOffset()) { 12 },
                        )
                    },
                )
            }
        }

        if (!useNavigationRail) {
            AnimatedVisibility(
                visible = navVisible,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = fadeIn(ParadiseMotion.enterSpec()),
            ) {
                FloatingParadiseBar(
                destinations = destinations,
                selected = selected,
                onSelected = ::openRoot,
                showLabels = showBottomLabels,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                )
            }
        }
    }

    availableUpdate?.let { update ->
        AppUpdateBottomSheet(
            updateInfo = update,
            onDismiss = { availableUpdate = null },
            onIgnoreVersion = { ignored ->
                updatePrefs.lastIgnoredVersion = ignored
                availableUpdate = null
            },
        )
    }
}

@Composable
private fun ScreenContainer(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier
            .fillMaxSize()
            .clip(ParadiseShape),
        color = MaterialTheme.colorScheme.background,
        shape = ParadiseShape,
    ) {
        content()
    }
}

@Composable
private fun ParadiseNavigationRail(
    destinations: List<BottomDestination>,
    selected: Any,
    onSelected: (Any) -> Unit,
    showLabels: Boolean,
) {
    NavigationRail(
        modifier = Modifier
            .fillMaxHeight()
            .width(if (showLabels) 112.dp else 72.dp)
            .systemBarsPadding(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        header = if (showLabels) {
            {
                ParadiseBrand(
                    compact = true,
                    modifier = Modifier.padding(top = 8.dp, bottom = 18.dp),
                )
            }
        } else {
            null
        },
    ) {
        destinations.forEach { destination ->
            NavigationRailItem(
                selected = selected == destination.key,
                onClick = { onSelected(destination.key) },
                icon = {
                    Icon(
                        imageVector = if (selected == destination.key) destination.selectedIcon else destination.icon,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                    )
                },
                label = if (showLabels) {
                    {
                        Text(
                            text = destination.label,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                        )
                    }
                } else {
                    null
                },
                alwaysShowLabel = showLabels,
            )
        }
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun FloatingParadiseBar(
    destinations: List<BottomDestination>,
    selected: Any,
    onSelected: (Any) -> Unit,
    showLabels: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer, ParadiseShape)
            .border(1.dp, MaterialTheme.colorScheme.outline, ParadiseShape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (showLabels) 70.dp else 60.dp)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            destinations.forEach { destination ->
                val isSelected = selected == destination.key
                val content by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(160, easing = FastOutSlowInEasing),
                    label = "navContent",
                )
                val indicator by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.82f) else Color.Transparent,
                    animationSpec = tween(160, easing = FastOutSlowInEasing),
                    label = "navIndicator",
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(if (showLabels) 58.dp else 48.dp)
                        .clip(ParadiseShape)
                        .paradiseAction(
                            label = destination.label,
                            action = { onSelected(destination.key) },
                            semanticRole = Role.Tab,
                            isSelected = isSelected,
                            statusDescription = if (isSelected) tr("Выбрано", "Selected") else null,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Surface(
                            modifier = Modifier
                                .width(40.dp)
                                .height(32.dp),
                            shape = ParadiseShape,
                            color = indicator,
                            contentColor = content,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = destination.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                        }
                        if (showLabels) {
                            Text(
                                text = destination.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = content,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}
