package su.paradisevpn.android.data

import android.content.Context
import su.paradisevpn.android.util.localized
import su.paradisevpn.android.util.appLocale
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext


data class ParadiseUiState(
    val booting: Boolean = true,
    val authenticated: Boolean = false,
    val loginLoading: Boolean = false,
    val registrationLoading: Boolean = false,
    val registrationPendingEmail: String? = null,
    val legalConsent: ParadiseLegalConsent? = null,
    val initialSync: Boolean = false,
    val refreshing: Boolean = false,
    val user: ParadiseUser? = null,
    val subscription: ParadiseSubscription? = null,
    val devices: DevicesResponse? = null,
    val deviceReductionInfo: ParadiseDeviceReductionInfo? = null,
    val balance: ParadiseBalance? = null,
    val paymentMethods: List<ParadisePaymentMethod> = emptyList(),
    val renewalOptions: List<ParadiseRenewalOption> = emptyList(),
    val renewalLoading: Boolean = false,
    val topUpLoading: Boolean = false,
    val referralInfo: ParadiseReferralInfo? = null,
    val giftConfig: ParadiseGiftConfig? = null,
    val tickets: TicketListResponse? = null,
    val locations: ServerLocations = ServerLocations(),
    val nodesLoading: Boolean = false,
    val nodesError: String? = null,
    val ticketDetail: ParadiseTicketDetail? = null,
    val ticketLoading: Boolean = false,
    val error: String? = null,
    val message: String? = null,
    val refreshOnLaunch: Boolean = true,
    val refreshIntervalHours: Long = 12L,
    val lastSubscriptionRefreshMillis: Long = 0L,
    val trialInfo: ParadiseTrialInfo? = null,
    val trialLoading: Boolean = false,
    val showTrialOffer: Boolean = false,
    val devicePurchaseLoading: Boolean = false,
    val purchaseOptions: ParadisePurchaseOptions? = null,
    val subscriptionPurchaseLoading: Boolean = false,
    val revokeLoading: Boolean = false,
    val giftPurchaseLoading: Boolean = false,
    val sentGifts: List<ParadiseGiftItem> = emptyList(),
    val receivedGifts: List<ParadiseGiftItem> = emptyList(),
    // Fresh sign-ins deliberately recreate MainActivity once. This mirrors a clean app
    // relaunch after Paradise has persisted the session and avoids the stale first-login
    // dashboard state some Cabinet installations expose for a short moment.
    val relaunchAfterLogin: Boolean = false,
    val forgotPasswordLoading: Boolean = false,
    val forgotPasswordSent: Boolean = false,
)

class ParadiseSessionController(context: Context) {
    private val appContext = context.applicationContext
    private val tokenStore = SecureTokenStore(appContext)
    private val api = ParadiseApi(tokenStore, appContext)
    private val subscriptionClient = BackendSubscriptionClient(appContext)
    private val refreshSettings = SubscriptionRefreshSettings(appContext)
    private val configCache = SubscriptionConfigCache(appContext)
    private val trialOfferPreferences = TrialOfferPreferences(appContext)
    private var dashboardRequest = 0L
    private var lastKnownBalanceRubles: Double? = null
    private var lastKnownDeviceHwids: Set<String>? = null

    var state by mutableStateOf(
        ParadiseUiState(
            refreshOnLaunch = refreshSettings.refreshOnLaunch,
            refreshIntervalHours = refreshSettings.intervalHours,
            lastSubscriptionRefreshMillis = refreshSettings.lastRefreshMillis,
            user = configCache.loadUser(),
            subscription = configCache.loadSubscription(),
            balance = configCache.loadBalance(),
            authenticated = tokenStore.hasSession(),
            booting = false,
        ),
    )
        private set

    fun currentDeviceHwid(): String = subscriptionClient.deviceHwid()

    suspend fun restoreSession() {
        if (!tokenStore.hasSession()) {
            state = state.copy(booting = false, authenticated = false)
            return
        }

        val cachedUser = configCache.loadUser()
        val cachedSub = configCache.loadSubscription()
        val generation = tokenStore.generation()
        val cachedLocations = withContext(Dispatchers.IO) { configCache.loadLocations() }
        if (tokenStore.generation() != generation) return
        val cachedBalance = configCache.loadBalance()

        state = state.copy(
            booting = false,
            authenticated = true,
            initialSync = false,
            user = cachedUser ?: state.user,
            subscription = cachedSub ?: state.subscription,
            locations = if (cachedLocations.nodes.isNotEmpty()) cachedLocations else state.locations,
            balance = cachedBalance ?: state.balance,
            error = null,
        )

        try {
            val user = retryResult(initialBootstrap = true) { api.getMe() }.getOrElse { throw it }
            if (tokenStore.withGeneration(generation) { configCache.saveUser(user) } == null) return
            state = state.copy(
                user = user,
                error = null,
            )
            refreshDashboard(
                forceSubscriptionRefresh = refreshSettings.refreshOnLaunch,
                initialBootstrap = true,
            )
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            if (generation != tokenStore.generation() && (!state.authenticated || tokenStore.hasSession())) return
            if (!tokenStore.hasSession()) {
                configCache.clear()
                refreshSettings.resetLastRefresh()
                state = ParadiseUiState(
                    booting = false,
                    authenticated = false,
                    error = t("Сессия истекла. Войдите снова.", "Session expired. Sign in again."),
                    refreshOnLaunch = refreshSettings.refreshOnLaunch,
                    refreshIntervalHours = refreshSettings.intervalHours,
                    lastSubscriptionRefreshMillis = 0L,
                )
            } else {
                // Do not destroy a valid local session just because Cabinet is temporarily
                // unreachable or restricted by whitelists. The user can use cached profiles to connect.
                state = state.copy(
                    booting = false,
                    authenticated = true,
                    initialSync = false,
                    refreshing = false,
                    nodesLoading = false,
                )
            }
        }
    }

    suspend fun loginEmail(email: String, password: String) {
        val normalizedEmail = email.trim()
        if (normalizedEmail.isBlank() || password.isBlank()) {
            state = state.copy(error = t("Введите email и пароль", "Enter your email and password"))
            return
        }
        if (!normalizedEmail.matches(Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$"))) {
            state = state.copy(error = t("Введите корректный email", "Enter a valid email"))
            return
        }
        state = state.copy(loginLoading = true, error = null, message = null)
        try {
            val auth = api.loginEmail(normalizedEmail, password)
            state = state.copy(
                booting = false,
                authenticated = true,
                loginLoading = false,
                initialSync = true,
                user = auth.user,
                error = null,
                message = null,
                relaunchAfterLogin = true,
            )
            // Do not bootstrap the dashboard in the same Activity instance that performed
            // authentication. ParadiseVpnApp recreates the Activity once; the new instance
            // then runs restoreSession() from a clean controller, exactly like a manual
            // close/open but without making the user do it.
        } catch (error: Exception) {
            state = state.copy(
                loginLoading = false,
                error = readableError(error),
            )
        }
    }

    suspend fun requestPasswordReset(email: String) {
        val normalizedEmail = email.trim()
        if (normalizedEmail.isBlank()) {
            state = state.copy(error = t("Введите email", "Enter your email"))
            return
        }
        state = state.copy(forgotPasswordLoading = true, error = null)
        try {
            api.requestPasswordReset(normalizedEmail)
            state = state.copy(
                forgotPasswordLoading = false,
                forgotPasswordSent = true,
                error = null,
            )
        } catch (error: Exception) {
            state = state.copy(
                forgotPasswordLoading = false,
                error = t(
                    "Не удалось отправить письмо. Проверьте интернет.",
                    "Could not send the email. Check your connection.",
                ),
            )
        }
    }

    fun clearPasswordReset() {
        state = state.copy(forgotPasswordSent = false, error = null)
    }

    suspend fun loadLegalConsent() {
        if (state.legalConsent != null) return
        val language = if (appLocale(appContext).language.equals("ru", ignoreCase = true)) "ru" else "en"
        val consent = runCatching { api.getLegalConsent(language) }.getOrNull()
            ?: ParadiseLegalConsent(required = false, prechecked = false, documents = emptyList())
        state = state.copy(legalConsent = consent)
    }

    suspend fun registerEmail(
        firstName: String,
        email: String,
        password: String,
        confirmPassword: String,
        acceptedLegal: Boolean,
    ): Boolean {
        if (email.isBlank() || password.isBlank()) {
            state = state.copy(error = t("Введите email и пароль", "Enter email and password"))
            return false
        }
        if (password.length < 8) {
            state = state.copy(error = t("Пароль должен содержать минимум 8 символов", "Password must contain at least 8 characters"))
            return false
        }
        if (password != confirmPassword) {
            state = state.copy(error = t("Пароли не совпадают", "Passwords do not match"))
            return false
        }

        loadLegalConsent()
        val consent = state.legalConsent
        if (consent?.required == true && !acceptedLegal) {
            state = state.copy(error = t("Примите условия использования и политику конфиденциальности", "Accept the terms and privacy policy"))
            return false
        }

        state = state.copy(registrationLoading = true, error = null, message = null)
        return try {
            val language = if (appLocale(appContext).language.equals("ru", ignoreCase = true)) "ru" else "en"
            val result = api.registerEmailStandalone(
                email = email,
                password = password,
                firstName = firstName,
                language = language,
                acceptedLegalDocuments = if (acceptedLegal) consent?.documents.orEmpty() else emptyList(),
            )
            state = state.copy(
                registrationLoading = false,
                registrationPendingEmail = if (result.requiresVerification) result.email.ifBlank { email.trim() } else null,
                message = if (result.requiresVerification) {
                    t("Мы отправили письмо для подтверждения email.", "We sent an email verification message.")
                } else {
                    result.message.ifBlank { t("Аккаунт создан. Теперь войдите.", "Account created. You can sign in now.") }
                },
                error = null,
            )
            true
        } catch (error: Exception) {
            state = state.copy(registrationLoading = false, error = readableError(error), message = null)
            false
        }
    }

    fun clearRegistrationPending() {
        state = state.copy(registrationPendingEmail = null, error = null, message = null)
    }

    private var telegramLoginGeneration: Long? = null

    suspend fun requestTelegramLogin(): TelegramDeepLink? {
        state = state.copy(loginLoading = true, error = null, message = t("Откройте Paradise VPN Bot и подтвердите вход", "Open Paradise VPN Bot and confirm sign-in"))
        return try {
            val generation = tokenStore.generation()
            api.requestDeepLink().takeIf { generation == tokenStore.generation() }
                ?.also { telegramLoginGeneration = generation }
        } catch (error: Exception) {
            state = state.copy(loginLoading = false, error = readableError(error), message = null)
            null
        }
    }

    suspend fun pollTelegramLogin(token: String): DeepLinkPollResult {
        val generation = telegramLoginGeneration ?: return DeepLinkPollResult.Expired
        if (generation != tokenStore.generation()) return DeepLinkPollResult.Expired
        return try {
            val result = api.pollDeepLink(token, generation)
            if (generation != tokenStore.generation()) return DeepLinkPollResult.Expired
            when (result) {
                DeepLinkPollResult.Pending -> result
                DeepLinkPollResult.Expired -> {
                    state = state.copy(loginLoading = false, error = t("Ссылка для входа истекла", "The sign-in link has expired"), message = null)
                    result
                }
                is DeepLinkPollResult.Success -> {
                    state = state.copy(
                        booting = false,
                        authenticated = true,
                        loginLoading = false,
                        initialSync = true,
                        user = result.auth.user,
                        error = null,
                        message = null,
                        relaunchAfterLogin = true,
                    )
                    // Telegram sign-in uses the same one-time clean Activity bootstrap as
                    // email sign-in. The persisted tokens are restored by the new controller.
                    result
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            // A single failed poll (e.g. the OS briefly suspending background
            // network access while the user is away confirming in the Telegram
            // app) should not cancel the whole sign-in attempt — the caller
            // keeps polling until the deep link's own expiry deadline.
            DeepLinkPollResult.Pending
        }
    }

    suspend fun refreshDashboard(forceSubscriptionRefresh: Boolean = false, initialBootstrap: Boolean = false) {
        if (!state.authenticated) return
        val generation = tokenStore.generation()
        val requestId = ++dashboardRequest
        val initialRevision = SubscriptionConfigCache.changes.value
        state = state.copy(refreshing = true)

        try {
            val user = retryResult(initialBootstrap) { api.getMe() }.getOrElse { throw it }
            val subscriptionStatus = getSubscriptionWithRetry(initialBootstrap)
            val subscription = subscriptionStatus?.subscription
            val purchaseOptions = if (subscription == null) {
                runCatching { api.getPurchaseOptions() }.getOrNull()
            } else null

            val devices = if (subscription != null) {
                getDevicesWithRetry(subscription.id, initialBootstrap)
            } else null
            val deviceReductionInfo = if (subscription != null) {
                runCatching { api.getDeviceReductionInfo(subscription.id) }.getOrNull()
            } else null
            val access = resolveVpnAccess(
                subscription = subscription,
                devices = devices,
                currentHwid = currentDeviceHwid(),
            )

            // Never let an inactive account fall back to an old URL or node cache.
            val subscriptionUrl = subscription
                ?.takeIf { access.allowed }
                ?.subscriptionUrl
                ?.takeIf { it.isNotBlank() }
            if (generation != tokenStore.generation()) return
            if (requestId != dashboardRequest) return
            if (initialRevision != SubscriptionConfigCache.changes.value) {
                state = state.copy(refreshing = false, initialSync = false)
                return
            }
            val binding = if (subscription != null && subscriptionUrl != null) {
                configCache.bind(user.id, subscription)
            } else {
                configCache.clearVpnAccess()
                null
            }
            val cachedLocations = withContext(Dispatchers.IO) {
                binding?.let { configCache.snapshot(it)?.locations() } ?: ServerLocations()
            }
            if (generation != tokenStore.generation() || requestId != dashboardRequest) return
            val shouldRefreshSubscription = forceSubscriptionRefresh || cachedLocations.nodes.isEmpty()
            val nodesResult = binding?.takeIf { shouldRefreshSubscription }?.let {
                retryResult(initialBootstrap) { configCache.refresh(it, subscriptionClient).locations() }
            }
            if (generation != tokenStore.generation() || requestId != dashboardRequest) return
            val denied = nodesResult?.exceptionOrNull() is FeedAccessDenied
            val nodesError = nodesResult?.exceptionOrNull()?.let(::readableNodeError)
            val fetchedLocations = nodesResult?.getOrNull()
            val finalAccess = resolveVpnAccess(
                subscription = subscription,
                devices = devices,
                currentHwid = currentDeviceHwid(),
                nodeError = nodesError,
            )
            val locations = if (finalAccess.allowed && !denied) fetchedLocations ?: cachedLocations else ServerLocations()
            val expectedBinding = if (denied) null else binding
            if (configCache.binding() != expectedBinding) {
                state = state.copy(refreshing = false, initialSync = false, locations = ServerLocations())
                return
            }
            val visibleSubscription = if (denied) subscription?.copy(subscriptionUrl = null) else subscription
            state = state.copy(
                subscription = visibleSubscription, devices = devices,
                locations = locations, nodesError = nodesError, nodesLoading = false,
            )

            val balance = runCatching { api.getBalance() }.getOrNull()
            val paymentMethods = runCatching { api.getPaymentMethods() }.getOrNull()
            val renewalOptions = if (subscription != null) {
                runCatching { api.getRenewalOptions(subscription.id) }.getOrNull()
            } else emptyList()
            val referralInfo = runCatching { api.getReferralInfo() }.getOrNull()
            val giftConfig = runCatching { api.getGiftConfig() }.getOrNull()
            val tickets = runCatching { api.getTickets() }.getOrNull()
            val trialInfo = runCatching { api.getTrialInfo() }.getOrNull()
            if (generation != tokenStore.generation() || requestId != dashboardRequest) return
            if (configCache.binding() != expectedBinding) {
                state = state.copy(refreshing = false, initialSync = false, locations = ServerLocations())
                return
            }
            val effectiveBalance = balance ?: ParadiseBalance(user.balanceKopeks, user.balanceRubles)
            val currentBalanceRubles = effectiveBalance.balanceRubles
            val prevBalance = lastKnownBalanceRubles
            if (prevBalance != null && currentBalanceRubles > prevBalance) {
                val diff = currentBalanceRubles - prevBalance
                su.paradisevpn.android.util.ParadiseNotificationHelper.notifyBalanceTopUp(
                    context = appContext,
                    addedRubles = diff,
                    newBalanceRubles = currentBalanceRubles,
                )
            }
            lastKnownBalanceRubles = currentBalanceRubles

            if (subscription != null) {
                val daysLeft = subscription.daysLeft
                when {
                    subscription.isExpired || !subscription.isActive -> {
                        su.paradisevpn.android.util.ParadiseNotificationHelper.notifySubscriptionExpired(
                            context = appContext,
                            tariffName = subscription.tariffName,
                        )
                    }
                    subscription.isTrial && daysLeft in 1..3 -> {
                        su.paradisevpn.android.util.ParadiseNotificationHelper.notifyTrialExpiring(
                            context = appContext,
                            daysLeft = daysLeft,
                        )
                    }
                    !subscription.isTrial && daysLeft in 1..7 -> {
                        su.paradisevpn.android.util.ParadiseNotificationHelper.notifySubscriptionExpiring(
                            context = appContext,
                            daysLeft = daysLeft,
                            tariffName = subscription.tariffName,
                        )
                    }
                }
            }

            configCache.saveUser(user)
            configCache.saveBalance(effectiveBalance)

            checkDeviceChanges(devices)

            state = state.copy(
                booting = false,
                initialSync = false,
                refreshing = false,
                user = user,
                subscription = visibleSubscription,
                devices = devices,
                deviceReductionInfo = deviceReductionInfo,
                balance = effectiveBalance,
                purchaseOptions = purchaseOptions,
                subscriptionPurchaseLoading = false,
                paymentMethods = paymentMethods ?: state.paymentMethods,
                renewalOptions = renewalOptions ?: state.renewalOptions,
                renewalLoading = false,
                topUpLoading = false,
                referralInfo = referralInfo ?: state.referralInfo,
                giftConfig = giftConfig ?: state.giftConfig,
                tickets = tickets ?: state.tickets,
                locations = locations,
                nodesLoading = false,
                nodesError = nodesError,
                refreshOnLaunch = refreshSettings.refreshOnLaunch,
                refreshIntervalHours = refreshSettings.intervalHours,
                lastSubscriptionRefreshMillis = refreshSettings.lastRefreshMillis,
                trialInfo = trialInfo ?: state.trialInfo,
                showTrialOffer = subscription == null &&
                    (trialInfo?.isAvailable == true) &&
                    (state.showTrialOffer || (initialBootstrap && !trialOfferPreferences.wasSeen(user.id))),
                error = null,
            )
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            if (requestId != dashboardRequest) return
            if (generation != tokenStore.generation() && (!state.authenticated || tokenStore.hasSession())) return
            if (!tokenStore.hasSession()) {
                configCache.clear()
                refreshSettings.resetLastRefresh()
                state = ParadiseUiState(
                    booting = false,
                    authenticated = false,
                    error = t("Сессия истекла. Войдите снова.", "Session expired. Sign in again."),
                    refreshOnLaunch = refreshSettings.refreshOnLaunch,
                    refreshIntervalHours = refreshSettings.intervalHours,
                    lastSubscriptionRefreshMillis = 0L,
                )
            } else {
                state = state.copy(
                    booting = false,
                    authenticated = true,
                    initialSync = false,
                    refreshing = false,
                    nodesLoading = false,
                    error = if (state.locations.nodes.isEmpty()) readableError(error) else null,
                )
            }
        }
    }

    private fun checkDeviceChanges(devices: DevicesResponse?) {
        if (devices == null) return
        val currentHwids = devices.devices.map { it.hwid }.toSet()
        val prevHwids = lastKnownDeviceHwids
        if (prevHwids != null) {
            val added = devices.devices.filter { it.hwid !in prevHwids }
            for (d in added) {
                su.paradisevpn.android.util.ParadiseNotificationHelper.notifyDeviceAdded(
                    context = appContext,
                    deviceName = d.localName ?: d.deviceModel,
                    totalDevices = devices.total,
                    deviceLimit = devices.deviceLimit,
                )
            }
        }
        lastKnownDeviceHwids = currentHwids
    }

    /**
     * Refresh only the Paradise Backend/Paradise HWID device list.
     * Called after Xray has started because the XRAY_JSON subscription request itself
     * also touches the device record using the same stable x-hwid.
     */
    suspend fun refreshDevices() {
        val subscription = state.subscription ?: return
        val devices = runCatching { api.getDevices(subscription.id) }.getOrNull() ?: return
        checkDeviceChanges(devices)
        state = state.copy(devices = devices)
    }

    suspend fun refreshNodes() {
        val binding = configCache.binding()
        if (binding == null || binding.url != state.subscription?.subscriptionUrl) {
            refreshDashboard(forceSubscriptionRefresh = true)
            return
        }
        val generation = tokenStore.generation()
        val access = resolveVpnAccess(
            subscription = state.subscription,
            devices = state.devices,
            currentHwid = currentDeviceHwid(),
            nodeError = state.nodesError,
        )
        if (!access.allowed) {
            configCache.clearVpnAccess()
            state = state.copy(locations = ServerLocations(), nodesError = null, nodesLoading = false)
            return
        }
        state = state.copy(nodesLoading = true, nodesError = null)
        try {
            val locations = configCache.refresh(binding, subscriptionClient).locations()
            if (generation != tokenStore.generation()) return
            if (configCache.binding() != binding) {
                state = state.copy(nodesLoading = false)
                return
            }
            state = state.copy(
                locations = locations,
                nodesLoading = false,
                nodesError = null,
                lastSubscriptionRefreshMillis = refreshSettings.lastRefreshMillis,
            )
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            if (generation == tokenStore.generation() && (configCache.binding() == binding ||
                    error is FeedAccessDenied && configCache.binding() == null)) {
                state = state.copy(
                    nodesLoading = false, nodesError = readableNodeError(error),
                    locations = if (error is FeedAccessDenied) ServerLocations() else state.locations,
                    subscription = if (error is FeedAccessDenied) state.subscription?.copy(subscriptionUrl = null) else state.subscription,
                )
            }
        }
    }

    fun dismissTrialOffer() {
        state.user?.id?.let(trialOfferPreferences::markSeen)
        state = state.copy(showTrialOffer = false)
    }

    suspend fun activateTrial(): Boolean {
        val trial = state.trialInfo ?: return false
        if (!trial.isAvailable) return false
        state = state.copy(trialLoading = true, error = null, message = null)
        return try {
            api.activateTrial()
            state.user?.id?.let(trialOfferPreferences::markSeen)
            state = state.copy(
                trialLoading = false,
                showTrialOffer = false,
                message = t("Пробный период активирован", "Trial activated"),
            )
            refreshDashboard(forceSubscriptionRefresh = true, initialBootstrap = true)
            true
        } catch (error: Exception) {
            state = state.copy(trialLoading = false, error = readableError(error), message = null)
            false
        }
    }

    suspend fun refreshRenewalOptions() {
        val subscription = state.subscription ?: return
        state = state.copy(renewalLoading = true)
        try {
            val options = api.getRenewalOptions(subscription.id)
            state = state.copy(renewalOptions = options, renewalLoading = false, error = null)
        } catch (error: Exception) {
            state = state.copy(renewalLoading = false, error = readableError(error), message = null)
        }
    }

    suspend fun renewSubscription(periodDays: Int): Boolean {
        val subscription = state.subscription ?: return false
        if (periodDays <= 0) return false
        state = state.copy(renewalLoading = true, error = null, message = null)
        return try {
            api.renewSubscription(periodDays, subscription)
            state = state.copy(
                renewalLoading = false,
                message = t("Подписка продлена", "Subscription renewed"),
                error = null,
            )
            refreshDashboard()
            true
        } catch (error: Exception) {
            state = state.copy(renewalLoading = false, error = readableError(error), message = null)
            false
        }
    }

    suspend fun setAutopay(enabled: Boolean) {
        val subscription = state.subscription ?: return
        try {
            val (value, days) = api.updateAutopay(
                enabled = enabled,
                daysBefore = subscription.autopayDaysBefore.takeIf { it > 0 } ?: 3,
                subscriptionId = subscription.id,
            )
            state = state.copy(
                subscription = subscription.copy(
                    autopayEnabled = value,
                    autopayDaysBefore = days,
                ),
                error = null,
            )
        } catch (error: Exception) {
            state = state.copy(error = readableError(error))
        }
    }

    suspend fun renameDevice(device: ParadiseDevice, name: String) {
        val subscription = state.subscription ?: return
        try {
            val localName = api.renameDevice(device.hwid, name, subscription.id)
            val devices = state.devices
            state = state.copy(
                devices = devices?.copy(
                    devices = devices.devices.map { current ->
                        if (current.hwid == device.hwid) current.copy(localName = localName) else current
                    },
                ),
                message = if (localName.isNullOrBlank()) t("Имя устройства сброшено", "Device name reset") else t("Устройство переименовано", "Device renamed"),
                error = null,
            )
        } catch (error: Exception) {
            state = state.copy(error = readableError(error), message = null)
        }
    }

    suspend fun deleteDevice(device: ParadiseDevice) {
        val subscription = state.subscription ?: return
        try {
            api.deleteDevice(device.hwid, subscription.id)
            val devices = state.devices
            val updated = devices?.devices?.filterNot { it.hwid == device.hwid }.orEmpty()
            lastKnownDeviceHwids = updated.map { it.hwid }.toSet()
            su.paradisevpn.android.util.ParadiseNotificationHelper.notifyDeviceRemoved(
                context = appContext,
                deviceName = device.localName ?: device.deviceModel,
                totalDevices = updated.size,
                deviceLimit = devices?.deviceLimit ?: subscription.deviceLimit,
            )
            state = state.copy(
                devices = devices?.copy(
                    devices = updated,
                    total = updated.size,
                ),
                message = t("Устройство отключено", "Device disconnected"),
                error = null,
            )
        } catch (error: Exception) {
            state = state.copy(error = readableError(error), message = null)
        }
    }

    suspend fun getDevicePrice(devicesCount: Int = 1): ParadiseDevicePrice? {
        val subscription = state.subscription ?: return null
        return runCatching {
            api.getDevicePrice(devicesCount, subscription.id)
        }.getOrNull()
    }

    suspend fun purchaseDevices(devicesCount: Int = 1): Boolean {
        val subscription = state.subscription ?: return false
        if (devicesCount <= 0) return false
        state = state.copy(devicePurchaseLoading = true, error = null, message = null)
        return try {
            val result = api.purchaseDevices(devicesCount, subscription.id)
            val newLimit = if (result.newDeviceLimit > 0) {
                result.newDeviceLimit
            } else {
                (state.devices?.deviceLimit ?: subscription.deviceLimit) + devicesCount
            }
            su.paradisevpn.android.util.ParadiseNotificationHelper.notifyDeviceSlotsPurchased(
                context = appContext,
                addedCount = devicesCount,
                newLimit = newLimit,
            )
            state = state.copy(
                devicePurchaseLoading = false,
                message = t("Дополнительные слоты устройств добавлены", "Device slots added"),
                error = null,
            )
            refreshDashboard()
            true
        } catch (error: Exception) {
            state = state.copy(devicePurchaseLoading = false, error = readableError(error), message = null)
            false
        }
    }

    suspend fun reduceDevices(newDeviceLimit: Int): Boolean {
        val subscription = state.subscription ?: return false
        if (state.devicePurchaseLoading) return false
        state = state.copy(devicePurchaseLoading = true, error = null, message = null)
        return try {
            val message = api.reduceDevices(newDeviceLimit, subscription.id)
            state = state.copy(devicePurchaseLoading = false, message = message)
            refreshDashboard(forceSubscriptionRefresh = false)
            true
        } catch (error: Exception) {
            state = state.copy(devicePurchaseLoading = false, error = readableError(error))
            false
        }
    }

    suspend fun purchaseTariff(tariffId: Long, periodDays: Int): Boolean {
        if (state.subscriptionPurchaseLoading) return false
        state = state.copy(subscriptionPurchaseLoading = true, error = null, message = null)
        return try {
            val message = api.purchaseTariff(tariffId, periodDays)
            state = state.copy(subscriptionPurchaseLoading = false, message = message)
            refreshDashboard(forceSubscriptionRefresh = true, initialBootstrap = true)
            true
        } catch (error: Exception) {
            state = state.copy(subscriptionPurchaseLoading = false, error = readableError(error))
            false
        }
    }

    suspend fun revokeSubscription(): Boolean {
        val subscription = state.subscription ?: return false
        state = state.copy(revokeLoading = true, error = null, message = null)
        return try {
            api.revokeSubscription(subscription.id)
            dashboardRequest++
            configCache.clearVpnAccess()
            state = state.copy(subscription = subscription.copy(subscriptionUrl = null), locations = ServerLocations())
            refreshSettings.resetLastRefresh()
            state = state.copy(
                revokeLoading = false,
                message = t("Подписка перевыпущена. Устройства отключены.", "Subscription reissued. Devices disconnected."),
                error = null,
            )
            refreshDashboard()
            true
        } catch (error: Exception) {
            state = state.copy(revokeLoading = false, error = readableError(error), message = null)
            false
        }
    }

    suspend fun loadGiftConfig(): ParadiseGiftConfig? {
        return runCatching {
            val config = api.getGiftConfig()
            state = state.copy(giftConfig = config)
            config
        }.getOrNull()
    }

    suspend fun loadSentGifts(): List<ParadiseGiftItem> {
        return runCatching {
            val items = api.getSentGifts()
            state = state.copy(sentGifts = items)
            items
        }.getOrElse { emptyList() }
    }

    suspend fun loadReceivedGifts(): List<ParadiseGiftItem> {
        return runCatching {
            val items = api.getReceivedGifts()
            state = state.copy(receivedGifts = items)
            items
        }.getOrElse { emptyList() }
    }

    suspend fun purchaseGift(
        tariffId: Long,
        periodDays: Int,
        paymentMethod: String,
        paymentOption: String? = null,
    ): ParadiseGiftPurchaseResult? {
        state = state.copy(giftPurchaseLoading = true, error = null, message = null)
        return try {
            val result = api.purchaseGift(tariffId, periodDays, paymentMethod, paymentOption)
            state = state.copy(
                giftPurchaseLoading = false,
                message = t("Подарок успешно создан!", "Gift created successfully!"),
                error = null,
            )
            refreshDashboard()
            loadSentGifts()
            result
        } catch (error: Exception) {
            state = state.copy(giftPurchaseLoading = false, error = readableError(error), message = null)
            null
        }
    }

    suspend fun activateGift(code: String): Boolean {
        if (code.isBlank()) return false
        return try {
            val msg = api.activateGift(code)
            state = state.copy(message = msg, error = null)
            refreshDashboard()
            loadReceivedGifts()
            true
        } catch (error: Exception) {
            state = state.copy(error = readableError(error), message = null)
            false
        }
    }

    suspend fun activatePromo(code: String) {
        if (code.isBlank()) return
        try {
            api.activatePromo(code, state.subscription?.id)
            state = state.copy(message = t("Промокод активирован", "Promo code activated"), error = null)
            refreshDashboard()
        } catch (error: Exception) {
            state = state.copy(error = readableError(error), message = null)
        }
    }

    suspend fun createTopUp(
        amountKopeks: Long,
        paymentMethod: String,
        paymentOption: String? = null,
    ): String? {
        if (amountKopeks <= 0 || paymentMethod.isBlank()) return null
        state = state.copy(topUpLoading = true, error = null, message = null)
        return try {
            val payment = api.createTopUp(amountKopeks, paymentMethod, paymentOption)
            state = state.copy(
                topUpLoading = false,
                message = t("Платёж создан. Открываю оплату…", "Payment created. Opening checkout…"),
                error = null,
            )
            payment.paymentUrl.takeIf { it.isNotBlank() }
        } catch (error: Exception) {
            state = state.copy(topUpLoading = false, error = readableError(error), message = null)
            null
        }
    }

    suspend fun activateGiftCode(code: String) {
        if (code.isBlank()) return
        try {
            val message = api.activateGiftCode(code)
            state = state.copy(message = message, error = null)
            refreshDashboard()
        } catch (error: Exception) {
            state = state.copy(error = readableError(error), message = null)
        }
    }

    suspend fun createSupportTicket(title: String, message: String) {
        if (title.isBlank() || message.isBlank()) {
            state = state.copy(error = t("Введите тему и сообщение", "Enter a subject and message"))
            return
        }
        try {
            val ticket = api.createTicket(title, message)
            val current = state.tickets
            state = state.copy(
                tickets = TicketListResponse(
                    items = listOf(ticket) + current?.items.orEmpty(),
                    total = (current?.total ?: 0) + 1,
                    page = 1,
                    pages = current?.pages ?: 1,
                ),
                message = t("Обращение создано", "Ticket created"),
                error = null,
            )
        } catch (error: Exception) {
            state = state.copy(error = readableError(error), message = null)
        }
    }

    suspend fun openTicket(ticketId: Long) {
        state = state.copy(ticketLoading = true, ticketDetail = null)
        try {
            val detail = api.getTicket(ticketId)
            state = state.copy(ticketLoading = false, ticketDetail = detail, error = null)
        } catch (error: Exception) {
            state = state.copy(ticketLoading = false, error = readableError(error))
        }
    }

    suspend fun sendTicketMessage(ticketId: Long, message: String) {
        if (message.isBlank()) return
        try {
            val sent = api.addTicketMessage(ticketId, message)
            val detail = state.ticketDetail
            val updatedDetail = if (detail?.id == ticketId) {
                detail.copy(messages = detail.messages + sent)
            } else detail
            val ticketList = state.tickets
            val updatedItems = ticketList?.items?.map { ticket ->
                if (ticket.id == ticketId) ticket.copy(
                    messagesCount = ticket.messagesCount + 1,
                    updatedAt = sent.createdAt.ifBlank { ticket.updatedAt },
                ) else ticket
            }
            state = state.copy(
                ticketDetail = updatedDetail,
                tickets = if (ticketList != null && updatedItems != null) ticketList.copy(items = updatedItems) else ticketList,
                message = t("Сообщение отправлено", "Message sent"),
                error = null,
            )
        } catch (error: Exception) {
            state = state.copy(error = readableError(error), message = null)
        }
    }

    fun closeTicketDetail() {
        state = state.copy(ticketDetail = null, ticketLoading = false)
    }

    suspend fun logout() {
        val refresh = tokenStore.endSession {
            configCache.clear()
            refreshSettings.resetLastRefresh()
        }
        telegramLoginGeneration = null
        lastKnownBalanceRubles = null
        lastKnownDeviceHwids = null
        state = ParadiseUiState(
            booting = false,
            refreshOnLaunch = refreshSettings.refreshOnLaunch,
            refreshIntervalHours = refreshSettings.intervalHours,
            lastSubscriptionRefreshMillis = 0L,
        )
        api.revokeSession(refresh)
    }

    fun clearNotice() {
        state = state.copy(error = null, message = null)
    }

    fun cancelLogin(message: String) {
        state = state.copy(loginLoading = false, error = message, message = null)
    }

    fun setRefreshOnLaunch(enabled: Boolean) {
        refreshSettings.refreshOnLaunch = enabled
        state = state.copy(refreshOnLaunch = enabled)
    }

    fun setRefreshIntervalHours(hours: Long) {
        refreshSettings.intervalHours = hours
        SubscriptionRefreshScheduler.applySettings(appContext, refreshSettings.intervalHours)
        state = state.copy(refreshIntervalHours = refreshSettings.intervalHours)
    }

    suspend fun refreshSubscriptionConfigNow() {
        refreshNodes()
    }

    private suspend fun getSubscriptionWithRetry(initialBootstrap: Boolean): SubscriptionStatus? {
        // Paradise/Paradise Backend can be eventually consistent immediately after a fresh login:
        // auth succeeds first, while subscription_url / HWID data may appear a few seconds later.
        // Keep the dedicated sync screen visible during that small window instead of rendering
        // a false "no subscription" state that only fixes itself after an app restart.
        val delays = if (initialBootstrap) {
            listOf(0L, 450L, 800L, 1_200L, 1_800L, 2_600L, 3_600L)
        } else {
            listOf(0L)
        }
        var lastFailure: Throwable? = null
        var lastStatus: SubscriptionStatus? = null

        for ((index, waitMs) in delays.withIndex()) {
            if (waitMs > 0L) delay(waitMs)
            val result = runCatching { api.getSubscription() }
            val status = result.getOrNull()

            if (status != null) {
                lastStatus = status
                val subscription = status.subscription

                if (status.hasSubscription && subscription != null) {
                    // A subscription row can become visible before Paradise Backend has published
                    // the personal feed URL. Wait for the URL during the first bootstrap.
                    val feedReady = !subscription.subscriptionUrl.isNullOrBlank()
                    if (!initialBootstrap || feedReady || index == delays.lastIndex) return status
                    continue
                }

                if (!initialBootstrap) return status

                // A brand-new account legitimately has no subscription and normally has an
                // available trial. Checking that after the first couple of passes lets new
                // users reach the trial screen quickly, while existing paid users get a longer
                // consistency window for their subscription to appear.
                if (index >= 2) {
                    val trial = runCatching { api.getTrialInfo() }.getOrNull()
                    if (trial?.isAvailable == true) return status
                }

                if (index == delays.lastIndex) return status
            } else {
                lastFailure = result.exceptionOrNull()
                if (!initialBootstrap || index == delays.lastIndex) break
            }
        }

        if (lastStatus != null) return lastStatus
        if (lastFailure is Exception) throw lastFailure
        return null
    }

    private suspend fun getDevicesWithRetry(
        subscriptionId: Long,
        initialBootstrap: Boolean,
    ): DevicesResponse? {
        val waits = if (initialBootstrap) listOf(0L, 450L, 900L, 1_500L, 2_400L) else listOf(0L)
        var last: DevicesResponse? = null
        for ((index, waitMs) in waits.withIndex()) {
            if (waitMs > 0L) delay(waitMs)
            val response = runCatching { api.getDevices(subscriptionId) }.getOrNull() ?: continue
            last = response
            // The subscription feed request registers/touches the stable x-hwid.
            // Give Paradise/Paradise Backend a short consistency window before showing 0 devices.
            if (!initialBootstrap || response.total > 0 || index == waits.lastIndex) return response
        }
        return last
    }

    private suspend fun <T> retryResult(
        initialBootstrap: Boolean,
        block: suspend () -> T,
    ): Result<T> {
        val waits = if (initialBootstrap) listOf(0L, 450L, 900L, 1_500L, 2_400L, 3_500L) else listOf(0L)
        var last: Result<T>? = null
        for (waitMs in waits) {
            if (waitMs > 0L) delay(waitMs)
            val attempt = runCatching { block() }
            last = attempt
            val failure = attempt.exceptionOrNull()
            if (failure is CancellationException) throw failure
            if (attempt.isSuccess || failure is FeedAccessDenied) return attempt
        }
        return last ?: runCatching { block() }
    }

    private fun readableError(error: Exception): String {
        if (error is ApiException) {
            val raw = error.message.orEmpty()
            val lower = raw.lowercase()
            return when {
                "promo" in lower && ("not found" in lower || "not_found" in lower) ->
                    t("Промокод не найден. Проверьте код и попробуйте ещё раз.", "Promo code not found. Check the code and try again.")
                "promo" in lower && ("expired" in lower || "ист" in lower) ->
                    t("Срок действия промокода истёк.", "This promo code has expired.")
                "already" in lower && "promo" in lower ->
                    t("Этот промокод уже был использован.", "This promo code has already been used.")
                "проверьте введённые данные" in lower || "check the entered data" in lower ->
                    t("Проверьте введённые данные", "Check the entered data")
                "неверные данные" in lower || "сессия истекла" in lower || "session expired" in lower ->
                    t("Неверные данные или сессия истекла", "Invalid credentials or the session has expired")
                "доступ запрещ" in lower || "forbidden" in lower ->
                    t("Доступ запрещён", "Access denied")
                "не найден" in lower || "not found" in lower ->
                    t("Запрошенные данные не найдены", "Requested data was not found")
                "уже выполн" in lower || "already completed" in lower ->
                    t("Действие уже выполнено", "This action has already been completed")
                "email" in lower && ("already" in lower || "exists" in lower) ->
                    t("Аккаунт с таким email уже существует.", "An account with this email already exists.")
                "trial" in lower && ("already" in lower || "used" in lower) ->
                    t("Пробный период уже был использован.", "The trial period has already been used.")
                "trial" in lower && ("unavailable" in lower || "disabled" in lower) ->
                    t("Пробный период сейчас недоступен.", "The trial period is currently unavailable.")
                "ошибка сервера" in lower || "server error" in lower ->
                    t("Ошибка сервера Paradise", "Paradise server error")
                raw.isNotBlank() -> raw
                else -> t("Ошибка Paradise Cabinet", "Paradise Cabinet error")
            }
        }
        return t(
            "Не удалось связаться с Paradise. Проверьте интернет и кабинет.",
            "Could not reach Paradise. Check your internet connection and Cabinet.",
        )
    }

    private fun readableNodeError(error: Throwable): String = when (error) {
        is SubscriptionFeedException -> error.message ?: t("Не удалось загрузить локации", "Could not load locations")
        else -> t("Не удалось загрузить серверы из подписки", "Could not load servers from the subscription")
    }

    private fun t(ru: String, en: String): String = localized(appContext, ru, en)
}
