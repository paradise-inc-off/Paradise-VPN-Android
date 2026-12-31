package su.paradisevpn.android.data

import org.json.JSONArray
import org.json.JSONObject

data class ParadiseUser(
    val id: Long,
    val telegramId: Long?,
    val username: String?,
    val firstName: String?,
    val lastName: String?,
    val email: String?,
    val emailVerified: Boolean,
    val balanceKopeks: Long,
    val balanceRubles: Double,
    val referralCode: String?,
    val language: String,
    val authType: String,
) {
    val displayName: String
        get() = listOfNotNull(firstName, lastName)
            .joinToString(" ")
            .ifBlank { username ?: email ?: "Paradise" }
}

data class AuthResponse(
    val accessToken: String,
    val refreshToken: String,
    val tokenType: String,
    val expiresIn: Long,
    val user: ParadiseUser,
)

data class TokenResponse(
    val accessToken: String,
    val refreshToken: String,
    val tokenType: String,
    val expiresIn: Long,
)


data class ParadiseRegisterResponse(
    val message: String,
    val email: String,
    val requiresVerification: Boolean,
)

data class ParadiseLegalConsent(
    val required: Boolean,
    val prechecked: Boolean,
    val documents: List<String>,
)

data class ParadiseTrialInfo(
    val isAvailable: Boolean,
    val durationDays: Int,
    val trafficLimitGb: Double,
    val deviceLimit: Int,
    val requiresPayment: Boolean,
    val priceKopeks: Long,
    val priceRubles: Double,
    val reasonUnavailable: String?,
)



data class ParadiseXrayProfile(
    val id: String,
    val name: String,
    val rawConfig: String,
    val outboundAddresses: Set<String>,
) {
    internal val hasBalancer: Boolean
        get() = runCatching {
            (JSONObject(rawConfig).optJSONObject("routing")?.optJSONArray("balancers")?.length() ?: 0) > 0
        }.getOrDefault(false)

    val isAuto: Boolean
        get() = name.contains("auto", ignoreCase = true)
}

data class LocationProbeEndpoint(val address: String, val port: Int, val fallback: Boolean = false)

data class ParadiseNode(
    val id: String,
    val name: String,
    val protocol: String,
    val address: String?,
    val port: Int?,
    val transport: String?,
    val security: String?,
    val countryCode: String?,
    val rawConfig: String,
    val probeEndpoints: List<LocationProbeEndpoint> = emptyList(),
) {
    /** Human-facing server name without a leading country flag. */
    val displayName: String
        get() = name.trim()
            .replace(Regex("^[\\x{1F1E6}-\\x{1F1FF}]{2}\\s*"), "")
            .ifBlank { name.trim() }

    val technicalSummary: String
        get() = listOfNotNull(
            protocol.takeIf { it.isNotBlank() }?.uppercase(),
            transport?.takeIf { it.isNotBlank() }?.uppercase(),
            security?.takeIf { it.isNotBlank() }?.uppercase(),
        ).distinct().joinToString(" • ").ifBlank { "Paradise" }
}

data class ServerLocations(
    val nodes: List<ParadiseNode> = emptyList(),
    val autoName: String? = null,
) {
    val manualNodes = nodes.filterNot { it.name == autoName || it.name.contains("auto", ignoreCase = true) }

    fun label(id: String, activeProfile: String? = null): Pair<String, String> {
        val selected = if (id == "auto") autoName else nodes.firstOrNull { it.id == id }?.name
        val fallback = if (id == "auto") "Auto" else "Paradise"
        val (title, note) = splitServerLabel(selected.orEmpty())
        val (activeTitle, activeNote) = splitServerLabel(activeProfile.orEmpty())
        return title.ifBlank { activeTitle.ifBlank { fallback } } to
            note.ifBlank { if (title.isBlank() || activeTitle == title) activeNote else "" }
    }
}

private val serverIconPrefix = Regex("^(?:(?:[\\x{1F1E6}-\\x{1F1FF}]{2}|[⭐🌟★☆🌐])\\uFE0F?\\s*)+")
private val serverNotePattern = Regex("\\[([^\\[\\]]+)]")

/** Server title plus the bracket note, without the brackets. */
internal fun splitServerLabel(raw: String): Pair<String, String> {
    val trimmed = raw.trim().replace(serverIconPrefix, "")
    val notes = serverNotePattern.findAll(trimmed)
        .map { it.groupValues[1].trim() }
        .filter { it.isNotEmpty() }
        .toList()
    if (notes.isEmpty()) return trimmed to ""
    val name = trimmed.replace(serverNotePattern, " ")
        .replace(Regex("\\s+"), " ")
        .trim()
        .replace(serverIconPrefix, "")
    return name to notes.joinToString(" · ")
}

data class ServerInfo(
    val uuid: String,
    val name: String,
    val countryCode: String?,
)

data class ParadiseSubscription(
    val id: Long,
    val status: String,
    val isTrial: Boolean,
    val endDate: String,
    val daysLeft: Int,
    val hoursLeft: Int,
    val minutesLeft: Int,
    val timeLeftDisplay: String,
    val trafficLimitGb: Double,
    val trafficUsedGb: Double,
    val trafficUsedPercent: Double,
    val deviceLimit: Int,
    val servers: List<ServerInfo>,
    val autopayEnabled: Boolean,
    val autopayDaysBefore: Int,
    val subscriptionUrl: String?,
    val hideSubscriptionLink: Boolean,
    val isActive: Boolean,
    val isExpired: Boolean,
    val isLimited: Boolean,
    val tariffId: Long?,
    val tariffName: String?,
)

data class SubscriptionStatus(
    val hasSubscription: Boolean,
    val subscription: ParadiseSubscription?,
)

data class ParadiseDevice(
    val hwid: String,
    val platform: String,
    val deviceModel: String,
    val createdAt: String?,
    val localName: String?,
)

data class DevicesResponse(
    val devices: List<ParadiseDevice>,
    val total: Int,
    val deviceLimit: Int,
)

data class ParadiseDeviceReductionInfo(
    val currentLimit: Int,
    val minimumLimit: Int,
    val canReduce: Boolean,
)

data class ParadiseBalance(
    val balanceKopeks: Long,
    val balanceRubles: Double,
)

data class ParadiseTariffPeriod(
    val days: Int,
    val priceKopeks: Long,
)

data class ParadiseTariffOption(
    val id: Long,
    val name: String,
    val description: String,
    val trafficLabel: String,
    val deviceLimit: Int,
    val serversCount: Int,
    val isHighlighted: Boolean,
    val periods: List<ParadiseTariffPeriod>,
)

data class ParadisePurchaseOptions(
    val tariffs: List<ParadiseTariffOption>,
    val balanceKopeks: Long,
)


data class ParadiseRenewalOption(
    val periodDays: Int,
    val priceKopeks: Long,
    val priceRubles: Double,
    val discountPercent: Double,
    val originalPriceKopeks: Long?,
)

/** Tariff price and the extra-device surcharge inside one renewal total. */
internal data class RenewalPriceSplit(
    val extraDevices: Int,
    val tariffKopeks: Long,
    val deviceKopeks: Long,
    val perMonthKopeks: Long?,
)

/** Whole months used to bill extra devices. Periods under a month stay as days. */
internal fun renewalBillingMonths(periodDays: Int): Int = when {
    periodDays <= 31 -> 1
    periodDays <= 62 -> 2
    periodDays <= 92 -> 3
    periodDays <= 183 -> 6
    else -> 12
}

/**
 * 100 ₽ per extra device per 30 days. A month or longer is billed as whole months,
 * the same way the Windows client explains the renewal total.
 */
internal fun renewalDeviceSurchargeKopeks(periodDays: Int, extraDevices: Int): Long {
    if (extraDevices <= 0 || periodDays <= 0) return 0L
    val dayUnits = if (periodDays < 28) periodDays else renewalBillingMonths(periodDays) * 30
    return extraDevices * 10_000L * dayUnits / 30
}

internal fun splitRenewalPrice(
    periodDays: Int,
    totalKopeks: Long,
    currentDeviceLimit: Int,
    includedDeviceLimit: Int,
): RenewalPriceSplit {
    val total = totalKopeks.coerceAtLeast(0L)
    val extra = (currentDeviceLimit - includedDeviceLimit).coerceAtLeast(0)
    val deviceKopeks = renewalDeviceSurchargeKopeks(periodDays, extra).coerceAtMost(total)
    val split = extra > 0 && deviceKopeks > 0L
    val months = renewalBillingMonths(periodDays)
    return RenewalPriceSplit(
        extraDevices = if (split) extra else 0,
        tariffKopeks = if (split) total - deviceKopeks else total,
        deviceKopeks = if (split) deviceKopeks else 0L,
        perMonthKopeks = if (months > 1 && total > 0L) total / months else null,
    )
}

data class ParadiseRenewalResult(
    val message: String,
    val newEndDate: String,
    val amountPaidKopeks: Long,
)

data class ParadiseDevicePrice(
    val devices: Int,
    val priceKopeks: Long,
    val priceRubles: Double,
    val pricePerDeviceKopeks: Long?,
    val pricePerDeviceRubles: Double?,
    val daysRemaining: Int?,
)

data class ParadiseDevicePurchaseResult(
    val message: String,
    val newDeviceLimit: Int,
    val amountPaidKopeks: Long?,
)


data class ParadisePaymentOption(
    val id: String,
    val name: String,
    val description: String?,
)

data class ParadisePaymentMethod(
    val id: String,
    val name: String,
    val description: String?,
    val minAmountKopeks: Long,
    val maxAmountKopeks: Long,
    val isAvailable: Boolean,
    val options: List<ParadisePaymentOption> = emptyList(),
    val quickAmountsKopeks: List<Long> = emptyList(),
    val openUrlDirect: Boolean = false,
)

data class ParadiseTopUp(
    val paymentId: String,
    val paymentUrl: String,
    val amountKopeks: Long,
    val amountRubles: Double,
    val status: String,
    val expiresAt: String?,
)

data class ParadiseReferralInfo(
    val referralCode: String,
    val referralLink: String,
    val botReferralLink: String?,
    val totalReferrals: Int,
    val activeReferrals: Int,
    val totalEarningsRubles: Double,
    val commissionPercent: Double,
    val availableBalanceRubles: Double,
)

data class ParadiseGiftPeriodOption(
    val days: Int,
    val priceKopeks: Long,
    val priceLabel: String,
    val originalPriceKopeks: Long? = null,
    val discountPercent: Double? = null,
)

data class ParadiseGiftTariff(
    val id: Long,
    val name: String,
    val description: String?,
    val trafficLimitGb: Int,
    val deviceLimit: Int,
    val periods: List<ParadiseGiftPeriodOption> = emptyList(),
)

data class ParadiseGiftConfig(
    val enabled: Boolean,
    val tariffs: List<ParadiseGiftTariff> = emptyList(),
    val paymentMethods: List<ParadisePaymentMethod> = emptyList(),
    val tariffCount: Int = 0,
    val paymentMethodCount: Int = 0,
    val balanceKopeks: Long = 0L,
    val currencySymbol: String = "₽",
    val promoGroupName: String? = null,
    val activeDiscountPercent: Double? = null,
)

data class ParadiseGiftPurchaseResult(
    val status: String,
    val purchaseToken: String,
    val paymentUrl: String? = null,
    val warning: String? = null,
)

data class ParadiseGiftItem(
    val token: String,
    val tariffName: String?,
    val periodDays: Int,
    val deviceLimit: Int = 1,
    val status: String,
    val recipientOrSender: String? = null,
    val message: String? = null,
    val activatedByUsername: String? = null,
    val createdAt: String? = null,
    val isReceived: Boolean = false,
)

data class ParadiseTicket(
    val id: Long,
    val title: String,
    val status: String,
    val priority: String,
    val createdAt: String,
    val updatedAt: String,
    val messagesCount: Int,
)



data class ParadiseTicketMessage(
    val id: Long,
    val messageText: String,
    val isFromAdmin: Boolean,
    val createdAt: String,
)

data class ParadiseTicketDetail(
    val id: Long,
    val title: String,
    val status: String,
    val priority: String,
    val createdAt: String,
    val updatedAt: String,
    val isReplyBlocked: Boolean,
    val messages: List<ParadiseTicketMessage>,
)

data class TicketListResponse(
    val items: List<ParadiseTicket>,
    val total: Int,
    val page: Int,
    val pages: Int,
)

data class TelegramDeepLink(
    val token: String,
    val botUsername: String,
    val expiresIn: Long,
) {
    val url: String get() = "https://t.me/$botUsername?start=webauth_$token"
}

sealed interface DeepLinkPollResult {
    data object Pending : DeepLinkPollResult
    data object Expired : DeepLinkPollResult
    data class Success(val auth: AuthResponse) : DeepLinkPollResult
}

internal fun JSONObject.toParadiseUser(): ParadiseUser = ParadiseUser(
    id = optLong("id"),
    telegramId = longOrNull("telegram_id"),
    username = stringOrNull("username"),
    firstName = stringOrNull("first_name"),
    lastName = stringOrNull("last_name"),
    email = stringOrNull("email"),
    emailVerified = optBoolean("email_verified"),
    balanceKopeks = optLong("balance_kopeks"),
    balanceRubles = optDouble("balance_rubles", optLong("balance_kopeks") / 100.0),
    referralCode = stringOrNull("referral_code"),
    language = optString("language", "ru"),
    authType = optString("auth_type", "email"),
)

internal fun JSONObject.toAuthResponse(): AuthResponse {
    val userObj = optJSONObject("user") ?: this
    return AuthResponse(
        accessToken = optString("access_token", optString("token", "")),
        refreshToken = optString("refresh_token", ""),
        tokenType = optString("token_type", "bearer"),
        expiresIn = optLong("expires_in", 900),
        user = userObj.toParadiseUser(),
    )
}

internal fun JSONObject.toTokenResponse(fallbackRefreshToken: String): TokenResponse {
    val tokens = optJSONObject("data") ?: this
    return TokenResponse(
        accessToken = tokens.stringOrNull("access_token") ?: tokens.stringOrNull("token").orEmpty(),
        refreshToken = tokens.stringOrNull("refresh_token") ?: fallbackRefreshToken,
        tokenType = tokens.optString("token_type", "bearer"),
        expiresIn = tokens.optLong("expires_in", 900),
    )
}

internal fun isSessionRefreshRejection(status: Int, body: String): Boolean {
    if (status != 401 && status != 403) return false
    val error = runCatching { JSONObject(body) }.getOrNull() ?: return false
    val details = error.optJSONObject("detail") ?: error
    val code = (details.stringOrNull("code") ?: error.stringOrNull("error"))?.lowercase()
    if (code in setOf("invalid_grant", "invalid_token", "invalid_refresh_token", "refresh_token_expired", "refresh_token_revoked")) {
        return true
    }

    val message = (details.stringOrNull("message") ?: details.stringOrNull("detail")
        ?: error.stringOrNull("detail") ?: error.stringOrNull("message") ?: error.stringOrNull("error"))
        .orEmpty().lowercase()
    val describesToken = "token" in message || "токен" in message
    return describesToken && listOf("invalid", "expired", "revoked", "not found", "blacklisted", "истек", "истёк", "недейств", "отозва")
        .any { it in message }
}


internal fun JSONObject.toRegisterResponse(): ParadiseRegisterResponse = ParadiseRegisterResponse(
    message = optString("message", ""),
    email = optString("email", ""),
    requiresVerification = optBoolean("requires_verification", true),
)

internal fun JSONObject.toLegalConsent(): ParadiseLegalConsent {
    val raw = optJSONArray("documents")
    val documents = buildList {
        if (raw != null) {
            for (index in 0 until raw.length()) {
                raw.optString(index).takeIf { it.isNotBlank() }?.let(::add)
            }
        }
    }
    return ParadiseLegalConsent(
        required = optBoolean("required", false),
        prechecked = optBoolean("prechecked", false),
        documents = documents,
    )
}

internal fun JSONObject.toTrialInfo(): ParadiseTrialInfo = ParadiseTrialInfo(
    isAvailable = optBoolean("is_available", false),
    durationDays = optInt("duration_days", 0),
    trafficLimitGb = optDouble("traffic_limit_gb", 0.0),
    deviceLimit = optInt("device_limit", 0),
    requiresPayment = optBoolean("requires_payment", false),
    priceKopeks = optLong("price_kopeks", 0L),
    priceRubles = optDouble("price_rubles", optLong("price_kopeks", 0L) / 100.0),
    reasonUnavailable = stringOrNull("reason_unavailable"),
)

internal fun JSONObject.toSubscriptionStatus(): SubscriptionStatus {
    val has = optBoolean("has_subscription", false)
    val raw = optJSONObject("subscription")
    return SubscriptionStatus(has, raw?.toParadiseSubscription())
}

internal fun JSONObject.toParadiseSubscription(): ParadiseSubscription = ParadiseSubscription(
    id = optLong("id"),
    status = optString("status", "unknown"),
    isTrial = optBoolean("is_trial"),
    endDate = optString("end_date", ""),
    daysLeft = optInt("days_left"),
    hoursLeft = optInt("hours_left"),
    minutesLeft = optInt("minutes_left"),
    timeLeftDisplay = optString("time_left_display", ""),
    trafficLimitGb = optDouble("traffic_limit_gb", 0.0),
    trafficUsedGb = optDouble("traffic_used_gb", 0.0),
    trafficUsedPercent = optDouble("traffic_used_percent", 0.0),
    deviceLimit = optInt("device_limit"),
    servers = optJSONArray("servers").toServerList(),
    autopayEnabled = optBoolean("autopay_enabled"),
    autopayDaysBefore = optInt("autopay_days_before", 3),
    subscriptionUrl = stringOrNull("subscription_url"),
    hideSubscriptionLink = optBoolean("hide_subscription_link"),
    isActive = optBoolean("is_active"),
    isExpired = optBoolean("is_expired"),
    isLimited = optBoolean("is_limited"),
    tariffId = longOrNull("tariff_id"),
    tariffName = stringOrNull("tariff_name"),
)

private fun JSONArray?.toServerList(): List<ServerInfo> {
    if (this == null) return emptyList()
    return buildList {
        for (index in 0 until length()) {
            val item = optJSONObject(index) ?: continue
            add(
                ServerInfo(
                    uuid = item.optString("uuid"),
                    name = item.optString("name", "Локация"),
                    countryCode = item.stringOrNull("country_code"),
                )
            )
        }
    }
}

internal fun JSONObject.toDevicesResponse(): DevicesResponse {
    val raw = optJSONArray("devices")
    val devices = buildList {
        if (raw != null) {
            for (index in 0 until raw.length()) {
                val item = raw.optJSONObject(index) ?: continue
                add(
                    ParadiseDevice(
                        hwid = item.optString("hwid"),
                        platform = item.optString("platform", "Android"),
                        deviceModel = item.optString("device_model", "Устройство"),
                        createdAt = item.stringOrNull("created_at"),
                        localName = item.stringOrNull("local_name"),
                    )
                )
            }
        }
    }
    return DevicesResponse(
        devices = devices,
        total = optInt("total", devices.size),
        deviceLimit = optInt("device_limit"),
    )
}

internal fun JSONObject.toDeviceReductionInfo(): ParadiseDeviceReductionInfo {
    val current = optInt("current_device_limit", optInt("device_limit"))
    val minimum = optInt(
        "min_device_limit",
        optInt("minimum_device_limit", optInt("base_device_limit", (current - 1).coerceAtLeast(1))),
    )
    return ParadiseDeviceReductionInfo(
        currentLimit = current,
        minimumLimit = minimum.coerceAtLeast(1),
        canReduce = optBoolean("can_reduce", current > minimum),
    )
}

internal fun JSONObject.toBalance(): ParadiseBalance = ParadiseBalance(
    balanceKopeks = optLong("balance_kopeks"),
    balanceRubles = optDouble("balance_rubles", optLong("balance_kopeks") / 100.0),
)

internal fun JSONObject.toPurchaseOptions(): ParadisePurchaseOptions {
    val tariffsArray = optJSONArray("tariffs")
    val tariffs = buildList {
        if (tariffsArray != null) for (index in 0 until tariffsArray.length()) {
            val item = tariffsArray.optJSONObject(index) ?: continue
            if (!item.optBoolean("is_available", true)) continue
            val periodsArray = item.optJSONArray("periods")
            val periods = buildList {
                if (periodsArray != null) for (periodIndex in 0 until periodsArray.length()) {
                    val period = periodsArray.optJSONObject(periodIndex) ?: continue
                    val days = period.optInt("days")
                    val price = period.optLong("price_kopeks")
                    if (days > 0 && price >= 0) add(ParadiseTariffPeriod(days, price))
                }
            }
            if (periods.isEmpty()) continue
            add(
                ParadiseTariffOption(
                    id = item.optLong("id"),
                    name = item.optString("name", "Paradise"),
                    description = item.optString("description", ""),
                    trafficLabel = item.optString("traffic_limit_label", "")
                        .replace("♾️", "")
                        .trim(),
                    deviceLimit = item.optInt("device_limit"),
                    serversCount = item.optInt("servers_count"),
                    isHighlighted = item.optBoolean("is_highlighted", false),
                    periods = periods,
                ),
            )
        }
    }
    return ParadisePurchaseOptions(
        tariffs = tariffs,
        balanceKopeks = optLong("balance_kopeks"),
    )
}

internal fun JSONArray.toRenewalOptions(): List<ParadiseRenewalOption> = buildList {
    for (index in 0 until length()) {
        val item = optJSONObject(index) ?: continue
        val periodDays = item.optInt("period_days")
        val priceKopeks = item.optLong("price_kopeks")
        if (periodDays <= 0 || priceKopeks < 0) continue
        add(
            ParadiseRenewalOption(
                periodDays = periodDays,
                priceKopeks = priceKopeks,
                priceRubles = item.optDouble("price_rubles", priceKopeks / 100.0),
                discountPercent = item.optDouble("discount_percent", 0.0),
                originalPriceKopeks = item.longOrNull("original_price_kopeks"),
            ),
        )
    }
}

internal fun JSONObject.toRenewalResult(): ParadiseRenewalResult = ParadiseRenewalResult(
    message = optString("message", "Подписка продлена"),
    newEndDate = optString("new_end_date", ""),
    amountPaidKopeks = optLong("amount_paid_kopeks"),
)

internal fun JSONObject.stringOrNull(key: String): String? =
    if (!has(key) || isNull(key)) null else optString(key).takeIf { it.isNotBlank() && it != "null" }

internal fun JSONObject.longOrNull(key: String): Long? =
    if (!has(key) || isNull(key)) null else runCatching { getLong(key) }.getOrNull()

internal fun JSONObject.doubleOrNull(key: String): Double? =
    if (!has(key) || isNull(key)) null else runCatching { getDouble(key) }.getOrNull()

internal fun JSONObject.intOrNull(key: String): Int? =
    if (!has(key) || isNull(key)) null else runCatching { getInt(key) }.getOrNull()

internal fun JSONObject.toDevicePrice(requestedDevices: Int = 1): ParadiseDevicePrice {
    val explicitKopeks = longOrNull("price_kopeks")
        ?: longOrNull("amount_kopeks")
        ?: longOrNull("cost_kopeks")
        ?: longOrNull("total_price_kopeks")
        ?: longOrNull("total_kopeks")

    val explicitRubles = doubleOrNull("price_rubles")
        ?: doubleOrNull("amount_rubles")
        ?: doubleOrNull("cost_rubles")
        ?: doubleOrNull("total_price_rubles")
        ?: doubleOrNull("price")
        ?: doubleOrNull("cost")
        ?: doubleOrNull("amount")
        ?: doubleOrNull("total_price")
        ?: doubleOrNull("final_price")

    val perDeviceRubles = doubleOrNull("price_per_device_rubles")
        ?: doubleOrNull("price_per_device")
        ?: doubleOrNull("per_device_price")
        ?: doubleOrNull("price_per_slot")
        ?: doubleOrNull("slot_price")
    val perDeviceKopeks = longOrNull("price_per_device_kopeks")
        ?: longOrNull("slot_price_kopeks")
        ?: perDeviceRubles?.let { (it * 100).toLong() }

    val daysRemaining = intOrNull("days_remaining")
        ?: intOrNull("days")
        ?: intOrNull("period_days")
        ?: intOrNull("days_left")

    val finalKopeks = when {
        explicitKopeks != null && explicitKopeks > 0L -> explicitKopeks
        explicitRubles != null && explicitRubles > 0.0 -> (explicitRubles * 100).toLong()
        perDeviceKopeks != null && perDeviceKopeks > 0L -> perDeviceKopeks * requestedDevices
        else -> 0L
    }
    val finalRubles = when {
        explicitRubles != null && explicitRubles > 0.0 -> explicitRubles
        finalKopeks > 0L -> finalKopeks / 100.0
        else -> 0.0
    }

    val finalPerDeviceKopeks = perDeviceKopeks ?: (if (requestedDevices > 0) finalKopeks / requestedDevices else finalKopeks)
    val finalPerDeviceRubles = perDeviceRubles ?: (if (requestedDevices > 0) finalRubles / requestedDevices else finalRubles)

    return ParadiseDevicePrice(
        devices = intOrNull("devices") ?: requestedDevices,
        priceKopeks = finalKopeks,
        priceRubles = finalRubles,
        pricePerDeviceKopeks = finalPerDeviceKopeks,
        pricePerDeviceRubles = finalPerDeviceRubles,
        daysRemaining = daysRemaining,
    )
}

internal fun JSONObject.toDevicePurchaseResult(fallbackLimit: Int = 0): ParadiseDevicePurchaseResult =
    ParadiseDevicePurchaseResult(
        message = optString("message", "Слоты устройств успешно добавлены"),
        newDeviceLimit = optInt("device_limit", optInt("new_device_limit", fallbackLimit)),
        amountPaidKopeks = if (has("amount_paid_kopeks")) optLong("amount_paid_kopeks") else null,
    )


private fun JSONObject.firstText(vararg keys: String): String? =
    keys.firstNotNullOfOrNull { stringOrNull(it) }

private fun paymentMethodFallbackName(id: String): String = when {
    id.isBlank() -> "Оплата"
    id.contains("yookassa", ignoreCase = true) || id.contains("yoo", ignoreCase = true) -> "ЮKassa"
    id.contains("platega", ignoreCase = true) -> "Platega"
    id.contains("cryptobot", ignoreCase = true) || id.contains("crypto", ignoreCase = true) -> "Crypto"
    id.contains("star", ignoreCase = true) -> "Telegram Stars"
    id.contains("sbp", ignoreCase = true) -> "СБП"
    id.contains("card", ignoreCase = true) -> "Карта"
    else -> id.replace('_', ' ').replaceFirstChar { char ->
        if (char.isLowerCase()) char.titlecase() else char.toString()
    }
}

private fun JSONArray.toPaymentOptions(): List<ParadisePaymentOption> = buildList {
    for (optionIndex in 0 until length()) {
        val option = optJSONObject(optionIndex) ?: continue
        val optionId = option.firstText("id", "method_id", "code").orEmpty()
        val optionName = option.firstText("display_name", "name", "title", "label")
            ?: paymentMethodFallbackName(optionId)
        add(
            ParadisePaymentOption(
                id = optionId,
                name = optionName,
                description = option.stringOrNull("description"),
            )
        )
    }
}

internal fun JSONArray.toPaymentMethods(): List<ParadisePaymentMethod> = buildList {
    for (index in 0 until length()) {
        val item = optJSONObject(index) ?: continue
        val optionsRaw = item.optJSONArray("options") ?: item.optJSONArray("sub_options")
        val options = optionsRaw?.toPaymentOptions().orEmpty()
        val quickRaw = item.optJSONArray("quick_amounts")
        val quickAmounts = buildList {
            if (quickRaw != null) {
                for (amountIndex in 0 until quickRaw.length()) {
                    val amount = quickRaw.optLong(amountIndex)
                    if (amount > 0) add(amount)
                }
            }
        }
        val methodId = item.firstText("id", "method_id").orEmpty()
        val explicitName = item.firstText("display_name", "title", "label")
        val legacyName = item.stringOrNull("name")
            ?.takeUnless { it.equals("Оплата", ignoreCase = true) || it.equals("Payment", ignoreCase = true) }
        add(
            ParadisePaymentMethod(
                id = methodId,
                name = explicitName ?: legacyName ?: paymentMethodFallbackName(methodId),
                description = item.stringOrNull("description"),
                minAmountKopeks = item.optLong("min_amount_kopeks"),
                maxAmountKopeks = item.optLong("max_amount_kopeks"),
                isAvailable = item.optBoolean("is_available", true),
                options = options,
                quickAmountsKopeks = quickAmounts,
                openUrlDirect = item.optBoolean("open_url_direct", false),
            )
        )
    }
}

internal fun JSONObject.toTopUp(): ParadiseTopUp = ParadiseTopUp(
    paymentId = optString("payment_id"),
    paymentUrl = optString("payment_url"),
    amountKopeks = optLong("amount_kopeks"),
    amountRubles = optDouble("amount_rubles", optLong("amount_kopeks") / 100.0),
    status = optString("status", "created"),
    expiresAt = stringOrNull("expires_at"),
)

internal fun JSONObject.toReferralInfo(): ParadiseReferralInfo = ParadiseReferralInfo(
    referralCode = optString("referral_code"),
    referralLink = optString("referral_link"),
    botReferralLink = stringOrNull("bot_referral_link"),
    totalReferrals = optInt("total_referrals"),
    activeReferrals = optInt("active_referrals"),
    totalEarningsRubles = optDouble("total_earnings_rubles", optLong("total_earnings_kopeks") / 100.0),
    commissionPercent = optDouble("commission_percent"),
    availableBalanceRubles = optDouble("available_balance_rubles", optLong("available_balance_kopeks") / 100.0),
)

internal fun JSONObject.toGiftConfig(): ParadiseGiftConfig {
    val tariffsRaw = optJSONArray("tariffs")
    val tariffs = buildList {
        if (tariffsRaw != null) {
            for (i in 0 until tariffsRaw.length()) {
                val tObj = tariffsRaw.optJSONObject(i) ?: continue
                val periodsRaw = tObj.optJSONArray("periods")
                val periods = buildList {
                    if (periodsRaw != null) {
                        for (j in 0 until periodsRaw.length()) {
                            val pObj = periodsRaw.optJSONObject(j) ?: continue
                            val days = pObj.intOrNull("days") ?: pObj.intOrNull("period_days") ?: pObj.intOrNull("period") ?: 30
                            val priceKopeks = pObj.longOrNull("price_kopeks")
                                ?: pObj.doubleOrNull("price_rubles")?.times(100)?.toLong()
                                ?: pObj.doubleOrNull("price")?.times(100)?.toLong()
                                ?: pObj.longOrNull("amount_kopeks")
                                ?: 0L
                            val origKopeks = pObj.longOrNull("original_price_kopeks")
                                ?: pObj.doubleOrNull("original_price_rubles")?.times(100)?.toLong()
                                ?: pObj.doubleOrNull("original_price")?.times(100)?.toLong()
                            add(
                                ParadiseGiftPeriodOption(
                                    days = days,
                                    priceKopeks = priceKopeks,
                                    priceLabel = pObj.optString("price_label", "${priceKopeks / 100} ₽"),
                                    originalPriceKopeks = origKopeks,
                                    discountPercent = if (pObj.has("discount_percent")) pObj.optDouble("discount_percent") else null,
                                )
                            )
                        }
                    }
                }
                val tariffId = tObj.longOrNull("id") ?: tObj.longOrNull("tariff_id") ?: tObj.longOrNull("plan_id") ?: (i + 1L)
                add(
                    ParadiseGiftTariff(
                        id = tariffId,
                        name = tObj.optString("name", "Тариф"),
                        description = tObj.stringOrNull("description"),
                        trafficLimitGb = tObj.optInt("traffic_limit_gb"),
                        deviceLimit = tObj.optInt("device_limit", 1),
                        periods = periods,
                    )
                )
            }
        }
    }

    val methodsRaw = optJSONArray("payment_methods")
    val paymentMethods = methodsRaw?.toPaymentMethods() ?: emptyList()
    val balanceKopeks = optLong("balance_kopeks", optLong("balance", (doubleOrNull("balance_rubles") ?: doubleOrNull("balance") ?: 0.0).times(100).toLong()))

    return ParadiseGiftConfig(
        enabled = optBoolean("is_enabled", optBoolean("enabled", true)),
        tariffs = tariffs,
        paymentMethods = paymentMethods,
        tariffCount = tariffs.size,
        paymentMethodCount = paymentMethods.size,
        balanceKopeks = balanceKopeks,
        currencySymbol = optString("currency_symbol", "₽"),
        promoGroupName = stringOrNull("promo_group_name") ?: stringOrNull("group_name"),
        activeDiscountPercent = if (has("active_discount_percent") && !isNull("active_discount_percent")) {
            optDouble("active_discount_percent")
        } else null,
    )
}

internal fun JSONObject.toGiftPurchaseResult(): ParadiseGiftPurchaseResult =
    ParadiseGiftPurchaseResult(
        status = optString("status", "success"),
        purchaseToken = optString("purchase_token", optString("token", optString("gift_token", optString("code", optString("gift_code", ""))))),
        paymentUrl = stringOrNull("payment_url") ?: stringOrNull("url") ?: stringOrNull("redirect_url"),
        warning = stringOrNull("warning") ?: stringOrNull("message"),
    )

internal fun JSONArray.toSentGiftItems(): List<ParadiseGiftItem> = buildList {
    for (i in 0 until length()) {
        val obj = optJSONObject(i) ?: continue
        add(
            ParadiseGiftItem(
                token = obj.optString("token"),
                tariffName = obj.stringOrNull("tariff_name"),
                periodDays = obj.optInt("period_days"),
                deviceLimit = obj.optInt("device_limit", 1),
                status = obj.optString("status", "pending"),
                recipientOrSender = obj.stringOrNull("gift_recipient_value"),
                message = obj.stringOrNull("gift_message"),
                activatedByUsername = obj.stringOrNull("activated_by_username"),
                createdAt = obj.stringOrNull("created_at"),
                isReceived = false,
            )
        )
    }
}

internal fun JSONArray.toReceivedGiftItems(): List<ParadiseGiftItem> = buildList {
    for (i in 0 until length()) {
        val obj = optJSONObject(i) ?: continue
        add(
            ParadiseGiftItem(
                token = obj.optString("token"),
                tariffName = obj.stringOrNull("tariff_name"),
                periodDays = obj.optInt("period_days"),
                deviceLimit = obj.optInt("device_limit", 1),
                status = obj.optString("status", "pending"),
                recipientOrSender = obj.stringOrNull("sender_display"),
                message = obj.stringOrNull("gift_message"),
                createdAt = obj.stringOrNull("created_at"),
                isReceived = true,
            )
        )
    }
}

private fun JSONObject.toParadiseTicket(): ParadiseTicket = ParadiseTicket(
    id = optLong("id"),
    title = optString("title", "Обращение"),
    status = optString("status", "unknown"),
    priority = optString("priority", "normal"),
    createdAt = optString("created_at", ""),
    updatedAt = optString("updated_at", ""),
    messagesCount = optInt("messages_count", optJSONArray("messages")?.length() ?: 0),
)

internal fun JSONObject.toTicketListResponse(): TicketListResponse {
    val raw = optJSONArray("items")
    val items = buildList {
        if (raw != null) {
            for (index in 0 until raw.length()) {
                raw.optJSONObject(index)?.let { add(it.toParadiseTicket()) }
            }
        }
    }
    return TicketListResponse(
        items = items,
        total = optInt("total", items.size),
        page = optInt("page", 1),
        pages = optInt("pages", 1),
    )
}

internal fun JSONObject.toParadiseTicketDirect(): ParadiseTicket = toParadiseTicket()

internal fun JSONObject.toParadiseTicketMessage(): ParadiseTicketMessage = ParadiseTicketMessage(
    id = optLong("id"),
    messageText = optString("message_text", optString("message", "")),
    isFromAdmin = optBoolean("is_from_admin", false),
    createdAt = optString("created_at", ""),
)

internal fun JSONObject.toParadiseTicketDetail(): ParadiseTicketDetail {
    val rawMessages = optJSONArray("messages")
    val messages = buildList {
        if (rawMessages != null) {
            for (index in 0 until rawMessages.length()) {
                rawMessages.optJSONObject(index)?.let { add(it.toParadiseTicketMessage()) }
            }
        }
    }
    return ParadiseTicketDetail(
        id = optLong("id"),
        title = optString("title", "Обращение"),
        status = optString("status", "unknown"),
        priority = optString("priority", "normal"),
        createdAt = optString("created_at", ""),
        updatedAt = optString("updated_at", ""),
        isReplyBlocked = optBoolean("is_reply_blocked", false),
        messages = messages,
    )
}

