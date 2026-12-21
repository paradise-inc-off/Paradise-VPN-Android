package su.paradisevpn.android.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.graphics.drawable.Icon
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Base64
import android.util.Log
import go.Seq
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import libv2ray.CoreCallbackHandler
import libv2ray.CoreController
import libv2ray.Libv2ray
import su.paradisevpn.android.MainActivity
import su.paradisevpn.android.R
import su.paradisevpn.android.data.SecureTokenStore
import su.paradisevpn.android.data.BackendSubscriptionClient
import su.paradisevpn.android.data.SubscriptionConfigCache
import su.paradisevpn.android.util.localizedString
import su.paradisevpn.android.util.appLocale
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * Real Android VPN service backed by Xray-core's native TUN inbound.
 *
 * The app itself is excluded from the VPN interface. Xray-core runs in this same
 * process/UID, so its uplink sockets and Paradise API/subscription traffic keep using
 * the underlying network and cannot loop back into the TUN interface.
 */
class ParadiseVpnService : VpnService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val subscriptionClient by lazy { BackendSubscriptionClient(applicationContext) }
    private val configCache by lazy { SubscriptionConfigCache(applicationContext) }
    private val connectionStore by lazy { VpnConnectionStore(applicationContext) }
    private val statsStore by lazy { su.paradisevpn.android.data.VpnStatsStore(applicationContext) }
    private val connectivityManager by lazy { getSystemService(ConnectivityManager::class.java) }

    @Volatile
    private var coreController: CoreController? = null

    @Volatile
    private var vpnInterface: ParcelFileDescriptor? = null

    // Commands and status publication are confined to Main. Each job owns the
    // native resources until its finally block completes, even after cancellation.
    private var connectJob: Job? = null
    private var reconnectJob: Job? = null
    @Volatile private var activeProfileName: String? = null
    @Volatile private var sessionConnectedStartTime: Long = 0L

    @Volatile
    private var activeRequest: VpnConnectionRequest? = null

    private val networkLock = Any()
    private var underlyingNetwork: Network? = null
    @Volatile private var tunBoundNetwork: Network? = null
    @Volatile private var appliedUnderlying: List<Network>? = null
    private var networkCallbackRegistered = false

    // Tracks physical networks only. The default-network callback follows the VPN
    // itself once the tunnel is up, so a Wi-Fi or mobile radio turned on afterwards
    // never becomes the uplink and the new network stays without internet.
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = onPhysicalNetworkChanged()

        override fun onLost(network: Network) = onPhysicalNetworkChanged()

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) =
            onPhysicalNetworkChanged()

        override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) =
            onPhysicalNetworkChanged()
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        // Go mobile assets (geoip.dat/geosite.dat embedded in the AAR) require an
        // Android application context before Xray-core tries to open them.
        Seq.setContext(applicationContext)
        registerUnderlyingNetworkCallback()
        serviceScope.launch {
            SubscriptionConfigCache.changes.collect {
                val request = activeRequest ?: return@collect
                val binding = withContext(Dispatchers.IO) { configCache.binding() }
                if (activeRequest === request && binding?.key != request.feedKey) requestDisconnect()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_DISCONNECT) {
            requestDisconnect()
            return START_NOT_STICKY
        }

        val request = when (intent?.action) {
            ACTION_CONNECT -> requestFrom(intent)?.also(connectionStore::save)
            else -> connectionStore.load()
        }
        if (request == null) {
            cancelCommands()
            connectionStore.clear()
            ParadiseVpnRuntime.error(str(R.string.vpn_missing_parameters))
            ParadiseVpnTileService.requestUpdate(this)
            stopSelf()
            return START_NOT_STICKY
        }

        startForeground(NOTIFICATION_ID, buildNotification(request.displayName, connecting = true))
        connect(request, reconnecting = intent?.action != ACTION_CONNECT)
        return START_STICKY
    }

    private fun cancelCommands() {
        activeRequest = null
        reconnectJob?.cancel()
        reconnectJob = null
        connectJob?.cancel()
    }

    private fun connect(request: VpnConnectionRequest, reconnecting: Boolean = false) {
        cancelCommands()
        activeRequest = request
        connectJob = serviceScope.launch {
            var attempt = 0
            while (isActive) {
                showConnecting(request.displayName, reconnecting || attempt > 0)
                try {
                    ownership.run(release = {
                        withContext(Dispatchers.IO) { cleanupTunnel() }
                    }) {
                        withContext(Dispatchers.IO) {
                            runTunnel(request) { attempt = 0 }
                        }
                    }
                    return@launch
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    // A blocking native call may fail after a newer command cancelled us.
                    ensureActive()
                    if (activeRequest !== request) return@launch
                    logConnectionFailure(error)
                    if (attempt < MAX_RECONNECT_ATTEMPTS && isTransient(error) && connectionStore.load() == request) {
                        showConnecting(request.displayName, true)
                        val pause = RECONNECT_BASE_DELAY_MS * (1L shl attempt)
                        attempt++
                        delay(pause)
                    } else {
                        reconnectJob?.cancel()
                        activeRequest = null
                        connectionStore.clear()
                        ParadiseVpnRuntime.error(readableVpnError(error), request.displayName)
                        ParadiseVpnTileService.requestUpdate(this@ParadiseVpnService)
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                        return@launch
                    }
                }
            }
        }
    }

    private fun showConnecting(profile: String, reconnecting: Boolean, detail: String? = null) {
        ParadiseVpnRuntime.connecting(profile, reconnecting, detail)
        ParadiseVpnTileService.requestUpdate(this)
        updateNotification(profile, connecting = true)
    }

    private suspend fun runTunnel(request: VpnConnectionRequest, onVerified: () -> Unit) {
        val tokenStore = SecureTokenStore(applicationContext)
        val sessionGeneration = tokenStore.generation()
        fun requireBinding() = configCache.binding()?.takeIf {
            it.key == request.feedKey && it.url == request.subscriptionUrl &&
                tokenStore.generation() == sessionGeneration && tokenStore.hasSession()
        } ?: error(str(R.string.quick_no_subscription))

        val binding = requireBinding()
        // With a valid snapshot the TUN can stay up while waiting for an uplink.
        if (listPhysicalNetworks().isEmpty() && configCache.snapshot(binding) == null) {
            withContext(Dispatchers.Main.immediate) {
                showConnecting(request.displayName, false, str(R.string.vpn_no_network))
            }
            while (listPhysicalNetworks().isEmpty()) delay(1_000)
            requireBinding()
            withContext(Dispatchers.Main.immediate) { showConnecting(request.displayName, true) }
        }
        val profiles = configCache.refresh(binding, subscriptionClient, forConnection = true).profiles
        currentCoroutineContext().ensureActive()
        requireBinding()
        val profile = XrayTunConfigAdapter.chooseProfile(
            profiles = profiles,
            auto = request.auto,
            selectedName = request.displayName,
            selectedAddress = request.address,
            selectedPort = request.port,
        )
        activeProfileName = profile.name
        debugLog("Selected ${if (request.auto) "Auto" else "manual"} route: ${profile.name}")

        val domainRoutingPrefs = su.paradisevpn.android.data.DomainRoutingPreferences(applicationContext)
        val finalConfig = XrayTunConfigAdapter.prepare(
            profile = profile,
            mtu = MTU,
            domainRoutingEnabled = domainRoutingPrefs.isEnabled,
            domainRoutingWhitelist = domainRoutingPrefs.isWhitelist,
            domainRoutingRules = domainRoutingPrefs.selectedDomains,
            blockAdsAndTrackers = domainRoutingPrefs.blockAdsAndTrackers,
            fragmentation = su.paradisevpn.android.data.FragmentationPreferences(applicationContext).options,
        )
        currentCoroutineContext().ensureActive()
        val tun = establishTun(profile.name, finalConfig)
            ?: throw IllegalStateException(str(R.string.vpn_tun_failed))
        vpnInterface = tun

        val hwid = subscriptionClient.deviceHwid()
        val xrayAssetDir = try {
            XrayGeoAssets.ensureInstalled(this@ParadiseVpnService)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (assetError: Throwable) {
            if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
                Log.e(TAG, "Xray geodata install failed", assetError)
            }
            throw IllegalStateException(str(R.string.vpn_geo_assets_failed), assetError)
        }
        currentCoroutineContext().ensureActive()
        Libv2ray.initCoreEnv(xrayAssetDir.absolutePath, xudpBaseKey(hwid))

        val callback = object : CoreCallbackHandler {
            override fun startup(): Long {
                debugLog("Xray core startup callback")
                return 0L
            }

            override fun shutdown(): Long {
                debugLog("Xray core shutdown callback")
                return 0L
            }

            override fun onEmitStatus(code: Long, status: String?): Long {
                debugLog("Xray[$code]: ${status.orEmpty().take(MAX_DEBUG_STATUS_LENGTH)}")
                return 0L
            }
        }

        val controller = Libv2ray.newCoreController(callback)
        coreController = controller
        requireBinding()
        currentCoroutineContext().ensureActive()
        controller.startLoop(finalConfig, tun.fd)
        watchTunnel(request, controller, profile.name, onVerified)
    }

    private fun onPhysicalNetworkChanged() {
        serviceScope.launch { applyPhysicalNetworkChange() }
    }

    private fun applyPhysicalNetworkChange() {
        if (activeRequest == null) return
        val networks = listPhysicalNetworks()
        val previous = synchronized(networkLock) { underlyingNetwork }
        val preferred = preferredPhysicalNetwork(networks, previous)
        synchronized(networkLock) {
            underlyingNetwork = preferred
        }
        val request = activeRequest
        if (preferred != previous && vpnInterface != null && request != null) {
            runCatching { connectivityManager.bindProcessToNetwork(preferred) }
            if (preferred == null) {
                reconnectJob?.cancel()
                reconnectJob = null
                tunBoundNetwork = null
                finishSession()
                showConnecting(activeProfileName ?: request.displayName, true, str(R.string.vpn_no_network))
            }
        }
        publishUnderlyingNetworks(orderedNetworks(networks, preferred))
        if (preferred != null && preferred != previous) {
            debugLog("Underlying network changed")
            scheduleNetworkRebuild(preferred)
        }
    }

    private fun publishUnderlyingNetworks(ordered: Array<Network>) {
        if (vpnInterface == null) return
        val next = ordered.toList()
        if (appliedUnderlying == next) return
        appliedUnderlying = next
        runCatching {
            setUnderlyingNetworks(if (next.isEmpty()) emptyArray() else ordered)
        }
    }

    private fun scheduleNetworkRebuild(preferred: Network) {
        if (vpnInterface == null || preferred == tunBoundNetwork) return
        val request = activeRequest ?: return
        reconnectJob?.cancel()
        reconnectJob = serviceScope.launch {
            delay(NETWORK_SETTLE_DELAY_MS)
            if (activeRequest === request && vpnInterface != null &&
                synchronized(networkLock) { underlyingNetwork == preferred } && connectionStore.load() == request
            ) connect(request, reconnecting = true)
        }
    }

    private fun registerUnderlyingNetworkCallback() {
        if (networkCallbackRegistered) return
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()
        runCatching {
            connectivityManager.registerNetworkCallback(request, networkCallback)
            networkCallbackRegistered = true
        }.onFailure { Log.w(TAG, "Could not monitor underlying network") }
    }

    private data class PhysicalNetwork(
        val network: Network,
        val capabilities: NetworkCapabilities,
    )

    private fun listPhysicalNetworks(): List<PhysicalNetwork> = runCatching {
        connectivityManager.allNetworks.mapNotNull { network ->
            val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return@mapNotNull null
            if (!capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return@mapNotNull null
            if (!capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)) return@mapNotNull null
            if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return@mapNotNull null
            PhysicalNetwork(network, capabilities)
        }
    }.getOrDefault(emptyList())

    /**
     * Prefer a validated network so a working mobile link is not dropped the instant
     * Wi-Fi associates. A radio that just turned on is still selected when nothing
     * else is validated, otherwise its validation probes stay inside the old tunnel.
     */
    private fun preferredPhysicalNetwork(networks: List<PhysicalNetwork>, current: Network?): Network? {
        if (networks.isEmpty()) return null
        val alive = networks.filter { network ->
            Build.VERSION.SDK_INT < Build.VERSION_CODES.P ||
                network.capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED)
        }.ifEmpty { networks }
        val validated = alive.filter {
            it.capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }
        val ranked = (validated.ifEmpty { alive })
            .sortedByDescending { transportPreference(it.capabilities) }
        val bestScore = transportPreference(ranked.first().capabilities)
        val best = ranked.filter { transportPreference(it.capabilities) == bestScore }
        return best.firstOrNull { it.network == current }?.network ?: best.first().network
    }

    private fun transportPreference(capabilities: NetworkCapabilities): Int = when {
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> 3
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> 2
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> 1
        else -> 0
    }

    private fun orderedNetworks(networks: List<PhysicalNetwork>, preferred: Network?): Array<Network> {
        val ids = networks.map { it.network }
        if (ids.isEmpty()) return emptyArray()
        if (preferred == null) return ids.sortedBy { it.toString() }.toTypedArray()
        val rest = ids.filter { it != preferred }.sortedBy { it.toString() }
        return (listOf(preferred) + rest).toTypedArray()
    }

    private fun establishTun(profileName: String, config: String): ParcelFileDescriptor? {
        val builder = Builder()
            .setSession("Paradise VPN · $profileName")
            .setMtu(MTU)
            // IPv4 only. An IPv6 default route together with a rule that drops ::/0
            // never answers those sockets, so after a while every page waits on IPv6
            // until the tunnel is created again.
            .addAddress("10.13.37.2", 30)
            .addRoute("0.0.0.0", 0)
            .setBlocking(true)

        // Do not permit apps to bypass the active tunnel. Blocking while the service
        // is stopped is controlled by Android's Always-on VPN / lockdown settings.
        // IPv6 stays unconfigured, so Android blocks it for apps routed into this VPN.

        // Android needs IP addresses here; Xray retains the original DNS transport
        // and routing (including DoH and DNS-out interception) in its JSON.
        val physical = listPhysicalNetworks()
        val preferred = preferredPhysicalNetwork(physical, synchronized(networkLock) { underlyingNetwork })
        synchronized(networkLock) { underlyingNetwork = preferred }
        tunBoundNetwork = preferred
        if (preferred != null) {
            runCatching { connectivityManager.bindProcessToNetwork(preferred) }
        }
        val network = preferred
        val dnsAddresses = XrayTunConfigAdapter.dnsHosts(config).flatMap { host ->
            runCatching {
                (network?.getAllByName(host) ?: java.net.InetAddress.getAllByName(host))
                    .filterIsInstance<java.net.Inet4Address>()
            }.getOrDefault(emptyList())
        }.distinct()
        check(dnsAddresses.isNotEmpty()) {
            localizedString(this, R.string.vpn_profile_dns_unavailable)
        }
        dnsAddresses.forEach { builder.addDnsServer(it) }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setMetered(false)
        }
        // Every live physical network stays under the tunnel. Pinning only the network
        // that was up at connect time leaves a Wi-Fi or mobile radio turned on later
        // with no route, so Android reports that network as down.
        val ordered = orderedNetworks(physical, preferred)
        if (ordered.isNotEmpty()) {
            builder.setUnderlyingNetworks(ordered)
        }
        val routingPrefs = su.paradisevpn.android.data.AppRoutingPreferences(applicationContext)
        val isEnabled = routingPrefs.isEnabled
        val isWhitelist = routingPrefs.isWhitelist
        val selectedApps = routingPrefs.selectedApps

        if (isEnabled && isWhitelist && selectedApps.isNotEmpty()) {
            for (pkg in selectedApps) {
                if (pkg != packageName) {
                    runCatching { builder.addAllowedApplication(pkg) }
                        .onFailure { Log.w(TAG, "Could not add allowed application $pkg", it) }
                }
            }
            // In whitelist mode, unselected apps (including our own) are implicitly bypassed.
        } else {
            // Critical for an in-process VPN core: Xray's own sockets must bypass the
            // TUN, otherwise the core would try to proxy its own proxy connections.
            runCatching { builder.addDisallowedApplication(packageName) }
                .onFailure { Log.w(TAG, "Could not exclude Paradise app from VPN", it) }
            
            if (isEnabled && !isWhitelist) {
                for (pkg in selectedApps) {
                    runCatching { builder.addDisallowedApplication(pkg) }
                        .onFailure { Log.w(TAG, "Could not add disallowed application $pkg", it) }
                }
            }
        }

        return builder.establish()
    }

    private suspend fun watchTunnel(
        request: VpnConnectionRequest,
        controller: CoreController,
        profile: String,
        onVerified: () -> Unit,
    ) {
        var failures = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            check(configCache.binding()?.key == request.feedKey) { str(R.string.quick_no_subscription) }
            val network = withContext(Dispatchers.Main.immediate) {
                applyPhysicalNetworkChange()
                val current = synchronized(networkLock) { underlyingNetwork }
                if (current == null && ParadiseVpnRuntime.state.value.detail == null) {
                    showConnecting(profile, true, str(R.string.vpn_no_network))
                }
                current
            }
            if (network == null || network != tunBoundNetwork) {
                if (network != null) withContext(Dispatchers.Main.immediate) {
                    if (reconnectJob?.isActive != true) scheduleNetworkRebuild(network)
                }
                failures = 0
                delay(1_000)
                continue
            }
            if (!controller.isRunning) throw TunnelHealthException()
            val latency = probeRoute { url -> runInterruptible { measureTunnelDelay(controller, url) } }
            currentCoroutineContext().ensureActive()
            check(configCache.binding()?.key == request.feedKey) { str(R.string.quick_no_subscription) }
            withContext(Dispatchers.Main.immediate) {
                applyPhysicalNetworkChange()
                if (network != synchronized(networkLock) { underlyingNetwork } || activeRequest !== request) {
                    failures = 0
                    return@withContext
                }
                if (latency != null && controller.isRunning) {
                    failures = 0
                    if (sessionConnectedStartTime == 0L) {
                        onVerified()
                        sessionConnectedStartTime = System.currentTimeMillis()
                        TrafficStatsCollector.start()
                        ParadiseVpnRuntime.connected(profile, latency)
                        ParadiseVpnTileService.requestUpdate(this@ParadiseVpnService)
                        updateNotification(profile, connecting = false)
                    }
                } else {
                    finishSession()
                    showConnecting(profile, true, str(R.string.vpn_no_route))
                    if (++failures >= HEALTH_FAILURES_BEFORE_RESTART) throw TunnelHealthException()
                }
            }
            delay(if (latency == null || sessionConnectedStartTime == 0L) 2_000L else HEALTH_INTERVAL_MS)
        }
    }

    private fun measureTunnelDelay(controller: CoreController, url: String): Long {
        val task = FutureTask {
            runCatching { controller.measureDelay(url) }.getOrDefault(-1L)
        }
        val thread = Thread(task, "paradise-health")
        thread.isDaemon = true
        thread.start()
        return try {
            val delayMs = task.get(HEALTH_PROBE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            if (delayMs >= 0L) delayMs else -1L
        } catch (interrupted: InterruptedException) {
            task.cancel(true)
            throw interrupted
        } catch (_: TimeoutException) {
            task.cancel(true)
            -1L
        } catch (_: Exception) {
            task.cancel(true)
            -1L
        }
    }

    private fun requestDisconnect() {
        cancelCommands()
        connectionStore.clear()
        ParadiseVpnRuntime.disconnecting()
        ParadiseVpnTileService.requestUpdate(this)
        connectJob = serviceScope.launch {
            ownership.awaitRelease()
            ensureActive()
            ParadiseVpnRuntime.disconnected()
            ParadiseVpnTileService.requestUpdate(this@ParadiseVpnService)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    @Synchronized
    private fun finishSession() {
        if (sessionConnectedStartTime == 0L) return
        // Stop traffic polling and capture session bytes before resetting the timer.
        TrafficStatsCollector.stop()
        val sessionUpload = TrafficStatsCollector.sessionTxBytes
        val sessionDownload = TrafficStatsCollector.sessionRxBytes

        val duration = System.currentTimeMillis() - sessionConnectedStartTime
        sessionConnectedStartTime = 0L
        if (duration >= 1000L) {
            statsStore.recordSession(
                durationMillis = duration,
                serverName = activeProfileName.orEmpty(),
                uploadBytes = sessionUpload,
                downloadBytes = sessionDownload,
            )
        }
    }

    private fun cleanupTunnel() {
        runCatching { finishSession() }.onFailure { Log.w(TAG, "Failed to record session", it) }
        runCatching { coreController?.stopLoop() }
            .onFailure { Log.w(TAG, "Xray stop failed", it) }
        coreController = null

        runCatching { vpnInterface?.close() }
            .onFailure { Log.w(TAG, "TUN close failed", it) }
        vpnInterface = null
        appliedUnderlying = null
        activeProfileName = null

        tunBoundNetwork = null
        runCatching { connectivityManager.bindProcessToNetwork(null) }
    }

    override fun onRevoke() {
        // VpnService may deliver revocation on a binder thread.
        serviceScope.launch { requestDisconnect() }
    }

    override fun onDestroy() {
        cancelCommands()
        if (networkCallbackRegistered) {
            runCatching { connectivityManager.unregisterNetworkCallback(networkCallback) }
            networkCallbackRegistered = false
        }
        // Keep the last useful error visible in Compose after a failed start.
        // For normal shutdown/revoke, reflect the real disconnected state.
        if (ParadiseVpnRuntime.state.value.phase != VpnPhase.ERROR) {
            ParadiseVpnRuntime.disconnected()
        }
        ParadiseVpnTileService.requestUpdate(this)
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                NOTIFICATION_CHANNEL,
                str(R.string.vpn_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = str(R.string.vpn_channel_description)
                setShowBadge(false)
            },
        )
    }

    private fun buildNotification(profileName: String, connecting: Boolean): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val disconnectIntent = PendingIntent.getService(
            this,
            11,
            Intent(this, ParadiseVpnService::class.java).setAction(ACTION_DISCONNECT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, NOTIFICATION_CHANNEL)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        return builder
            .setSmallIcon(R.drawable.ic_paradise_tile)
            .setContentTitle(if (connecting) str(R.string.vpn_notification_connecting) else str(R.string.vpn_notification_connected))
            .setContentText(if (connecting) ParadiseVpnRuntime.state.value.detail ?: profileName else profileName)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, R.drawable.ic_paradise_tile),
                    str(R.string.vpn_notification_disconnect),
                    disconnectIntent,
                ).build(),
            )
            .build()
    }

    private fun updateNotification(profileName: String, connecting: Boolean) {
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, buildNotification(profileName, connecting))
    }

    private fun readableVpnError(error: Throwable): String {
        val raw = error.message.orEmpty()
        val lower = raw.lowercase()
        return when {
            error is TunnelHealthException -> str(R.string.vpn_health_check_failed)
            "geoip.dat" in lower || "geosite.dat" in lower || "routing databases" in lower || "базы маршрутизации" in lower ->
                str(R.string.vpn_geo_assets_failed)
            "limit" in lower && "device" in lower -> str(R.string.vpn_device_limit)
            "xray json" in lower || "xray_json" in lower || "исходный xray_json" in lower ->
                str(R.string.vpn_xray_json_failed)
            "auto-профиль" in lower || "injected outbound" in lower || "injecthost" in lower ||
                "response rule" in lower || "xray json template" in lower ||
                "config error" in lower || "failed to parse json config" in lower ||
                "failed to build routing configuration" in lower ->
                str(R.string.vpn_xray_config_failed)
            "startup failed" in lower -> str(R.string.vpn_xray_start_failed)
            raw == str(R.string.vpn_tun_failed) -> raw
            raw.isNotBlank() && !looksLikeCoreTrace(raw) -> {
                val russian = appLocale(this).language.equals("ru", ignoreCase = true)
                val hasCyrillic = raw.any { it in '\u0400'..'\u04FF' }
                if ((russian && hasCyrillic) || (!russian && !hasCyrillic)) raw
                else str(R.string.vpn_generic_error)
            }
            else -> str(R.string.vpn_generic_error)
        }
    }

    private fun looksLikeCoreTrace(raw: String): Boolean {
        val lower = raw.lowercase()
        return listOf("infra/conf", "common/geodata", "failed to build", "failed to parse", "stat /data/user").any(lower::contains)
    }

    private fun str(resId: Int, vararg args: Any): String =
        localizedString(this, resId, *args)

    private fun isTransient(error: Throwable): Boolean {
        if (error is TunnelHealthException) return true
        val chain = generateSequence(error) { it.cause }
        if (chain.any { it is IOException }) return true
        val lower = error.message.orEmpty().lowercase()
        return listOf("timeout", "timed out", "network is unreachable", "no route to host", "connection reset")
            .any(lower::contains)
    }

    private fun debugLog(message: String) {
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) Log.d(TAG, message)
    }

    private fun logConnectionFailure(error: Throwable) {
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            Log.e(TAG, "VPN connection failed", error)
        } else {
            Log.e(TAG, "VPN connection failed (${error.javaClass.simpleName})")
        }
    }

    private fun xudpBaseKey(hwid: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(hwid.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    private fun requestFrom(intent: Intent): VpnConnectionRequest? {
        val subscriptionUrl = intent.getStringExtra(EXTRA_SUBSCRIPTION_URL)
            ?.takeIf { it.startsWith("https://", ignoreCase = true) }
            ?: return null
        val displayName = intent.getStringExtra(EXTRA_PROFILE_NAME)?.takeIf { it.isNotBlank() } ?: "Auto"
        return VpnConnectionRequest(
            subscriptionUrl = subscriptionUrl,
            feedKey = intent.getStringExtra(EXTRA_FEED_KEY) ?: return null,
            displayName = displayName,
            address = intent.getStringExtra(EXTRA_ADDRESS),
            port = intent.getIntExtra(EXTRA_PORT, -1).takeIf { it > 0 },
            auto = intent.getBooleanExtra(EXTRA_AUTO, false),
        )
    }

    private class TunnelHealthException(cause: Throwable? = null) :
        IOException("Xray outbound health check failed", cause)

    companion object {
        private const val TAG = "ParadiseVpnService"
        private const val MTU = 1280
        private const val NOTIFICATION_ID = 711
        private const val NOTIFICATION_CHANNEL = "paradise_vpn_connection"
        private val ownership = TunnelOwnership()
        private const val MAX_RECONNECT_ATTEMPTS = 3
        private const val RECONNECT_BASE_DELAY_MS = 2_000L
        private const val NETWORK_SETTLE_DELAY_MS = 1_500L
        private const val HEALTH_INTERVAL_MS = 20_000L
        private const val HEALTH_PROBE_TIMEOUT_MS = 8_000L
        private const val HEALTH_FAILURES_BEFORE_RESTART = 2
        private const val MAX_DEBUG_STATUS_LENGTH = 500

        private const val ACTION_CONNECT = "su.paradisevpn.android.action.CONNECT"
        private const val ACTION_DISCONNECT = "su.paradisevpn.android.action.DISCONNECT"
        private const val EXTRA_FEED_KEY = "feed_key"
        private const val EXTRA_SUBSCRIPTION_URL = "subscription_url"
        private const val EXTRA_PROFILE_NAME = "profile_name"
        private const val EXTRA_ADDRESS = "address"
        private const val EXTRA_PORT = "port"
        private const val EXTRA_AUTO = "auto"

        fun connect(
            context: Context,
            subscriptionUrl: String,
            profileName: String,
            address: String?,
            port: Int?,
            auto: Boolean,
        ) {
            val binding = SubscriptionConfigCache(context).binding()
            if (binding == null || binding.url != subscriptionUrl) {
                ParadiseVpnRuntime.error(localizedString(context, R.string.quick_no_subscription))
                return
            }
            val intent = Intent(context, ParadiseVpnService::class.java)
                .setAction(ACTION_CONNECT)
                .putExtra(EXTRA_FEED_KEY, binding.key)
                .putExtra(EXTRA_SUBSCRIPTION_URL, subscriptionUrl)
                .putExtra(EXTRA_PROFILE_NAME, profileName)
                .putExtra(EXTRA_ADDRESS, address)
                .putExtra(EXTRA_PORT, port ?: -1)
                .putExtra(EXTRA_AUTO, auto)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun disconnect(context: Context) {
            val intent = Intent(context, ParadiseVpnService::class.java).setAction(ACTION_DISCONNECT)
            context.startService(intent)
        }
    }
}
