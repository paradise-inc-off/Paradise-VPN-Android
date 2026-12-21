package su.paradisevpn.android.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import su.paradisevpn.android.util.appLocale
import su.paradisevpn.android.util.localized
import su.paradisevpn.android.util.readBoundedUtf8

class ApiException(
    val statusCode: Int,
    override val message: String,
) : Exception(message)

class ParadiseApi(
    private val tokenStore: SecureTokenStore,
    context: Context,
    private val baseUrl: String = DEFAULT_BASE_URL,
) {
    private val appContext = context.applicationContext

    private fun t(ru: String, en: String): String = localized(appContext, ru, en)
    suspend fun loginEmail(email: String, password: String): AuthResponse = withContext(Dispatchers.IO) {
        val generation = tokenStore.generation()
        val response = execute(
            method = "POST",
            path = "/cabinet/auth/email/login",
            body = JSONObject().put("email", email.trim()).put("password", password),
        )
        ensureSuccess(response)
        parseObject(response.body).toAuthResponse().also {
            if (!tokenStore.save(generation, it.accessToken, it.refreshToken)) throw sessionExpired()
        }
    }

    /**
     * Request a password reset email from the cabinet API.
     * Backend always returns 200 to prevent email enumeration.
     */
    suspend fun requestPasswordReset(email: String) = withContext(Dispatchers.IO) {
        val response = execute(
            method = "POST",
            path = "/cabinet/auth/password/forgot",
            body = JSONObject().put("email", email.trim()),
        )
        // Backend returns 200 even if email not found (anti-enumeration)
        if (response.code !in 200..299) {
            // Fallback: try alternate endpoint name
            val fallback = execute(
                method = "POST",
                path = "/cabinet/auth/email/password/forgot",
                body = JSONObject().put("email", email.trim()),
            )
            if (fallback.code !in 200..299) ensureSuccess(fallback)
        }
    }


    suspend fun getLegalConsent(language: String): ParadiseLegalConsent = withContext(Dispatchers.IO) {
        val safeLanguage = java.net.URLEncoder.encode(language.ifBlank { "ru" }, "UTF-8")
        val response = execute("GET", "/cabinet/info/legal-consent?language=$safeLanguage")
        ensureSuccess(response)
        parseObject(response.body).toLegalConsent()
    }

    suspend fun registerEmailStandalone(
        email: String,
        password: String,
        firstName: String?,
        language: String,
        acceptedLegalDocuments: List<String>,
    ): ParadiseRegisterResponse = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("email", email.trim())
            .put("password", password)
            .put("language", language.ifBlank { "ru" })
        firstName?.trim()?.takeIf { it.isNotBlank() }?.let { body.put("first_name", it) }
        if (acceptedLegalDocuments.isNotEmpty()) {
            body.put("accepted_legal_documents", JSONArray(acceptedLegalDocuments))
        }

        val response = execute(
            method = "POST",
            path = "/cabinet/auth/email/register/standalone",
            body = body,
        )
        ensureSuccess(response)
        parseObject(response.body).toRegisterResponse()
    }

    suspend fun requestDeepLink(): TelegramDeepLink = withContext(Dispatchers.IO) {
        val response = execute("POST", "/cabinet/auth/deeplink/request")
        ensureSuccess(response)
        val json = parseObject(response.body)
        TelegramDeepLink(
            token = json.getString("token"),
            botUsername = json.getString("bot_username").removePrefix("@"),
            expiresIn = json.optLong("expires_in", 300),
        )
    }

    suspend fun pollDeepLink(token: String, generation: Long): DeepLinkPollResult = withContext(Dispatchers.IO) {
        if (generation != tokenStore.generation()) return@withContext DeepLinkPollResult.Expired
        val response = execute(
            method = "POST",
            path = "/cabinet/auth/deeplink/poll",
            body = JSONObject().put("token", token),
        )
        when (response.code) {
            202 -> DeepLinkPollResult.Pending
            410 -> DeepLinkPollResult.Expired
            in 200..299 -> {
                val auth = parseObject(response.body).toAuthResponse()
                if (!tokenStore.save(generation, auth.accessToken, auth.refreshToken)) throw sessionExpired()
                DeepLinkPollResult.Success(auth)
            }
            else -> throw apiError(response)
        }
    }

    suspend fun getMe(): ParadiseUser = withContext(Dispatchers.IO) {
        val response = authenticatedRequest("GET", "/cabinet/auth/me")
        parseObject(response.body).let { json ->
            // Some backend versions return { user: {...} }, others return User directly.
            (json.optJSONObject("user") ?: json).toParadiseUser()
        }
    }

    suspend fun getSubscription(): SubscriptionStatus = withContext(Dispatchers.IO) {
        authenticatedRequest("GET", "/cabinet/subscription")
            .let { parseObject(it.body).toSubscriptionStatus() }
    }

    suspend fun getPurchaseOptions(): ParadisePurchaseOptions = withContext(Dispatchers.IO) {
        authenticatedRequest("GET", "/cabinet/subscription/purchase-options")
            .let { parseObject(it.body).toPurchaseOptions() }
    }

    suspend fun purchaseTariff(
        tariffId: Long,
        periodDays: Int,
    ): String = withContext(Dispatchers.IO) {
        val response = authenticatedRequest(
            "POST",
            "/cabinet/subscription/purchase-tariff",
            JSONObject()
                .put("tariff_id", tariffId)
                .put("period_days", periodDays),
        )
        parseObject(response.body).optString("message")
            .ifBlank { t("Подписка активирована", "Subscription activated") }
    }


    suspend fun getTrialInfo(): ParadiseTrialInfo = withContext(Dispatchers.IO) {
        authenticatedRequest("GET", "/cabinet/subscription/trial")
            .let { parseObject(it.body).toTrialInfo() }
    }

    suspend fun activateTrial(): ParadiseSubscription = withContext(Dispatchers.IO) {
        authenticatedRequest(
            "POST",
            "/cabinet/subscription/trial",
            JSONObject(),
        ).let { parseObject(it.body).toParadiseSubscription() }
    }

    suspend fun getDevices(subscriptionId: Long? = null): DevicesResponse = withContext(Dispatchers.IO) {
        val path = withSubscriptionId("/cabinet/subscription/devices", subscriptionId)
        authenticatedRequest("GET", path)
            .let { parseObject(it.body).toDevicesResponse() }
    }

    suspend fun getDeviceReductionInfo(subscriptionId: Long? = null): ParadiseDeviceReductionInfo = withContext(Dispatchers.IO) {
        val path = withSubscriptionId("/cabinet/subscription/devices/reduction-info", subscriptionId)
        authenticatedRequest("GET", path)
            .let { parseObject(it.body).toDeviceReductionInfo() }
    }

    suspend fun getBalance(): ParadiseBalance = withContext(Dispatchers.IO) {
        authenticatedRequest("GET", "/cabinet/balance")
            .let { parseObject(it.body).toBalance() }
    }

    suspend fun getRenewalOptions(subscriptionId: Long? = null): List<ParadiseRenewalOption> = withContext(Dispatchers.IO) {
        val path = withSubscriptionId("/cabinet/subscription/renewal-options", subscriptionId)
        authenticatedRequest("GET", path)
            .let { parseArray(it.body).toRenewalOptions() }
    }

    suspend fun renewSubscription(
        periodDays: Int,
        subscription: ParadiseSubscription,
    ): ParadiseRenewalResult = withContext(Dispatchers.IO) {
        require(periodDays > 0) { t("Период продления должен быть больше нуля", "Renewal period must be greater than zero") }
        val endDate = runCatching { java.time.OffsetDateTime.parse(subscription.endDate).toInstant() }.getOrNull()
        require(subscription.id > 0 && endDate != null) {
            t("Обновите данные подписки перед продлением.", "Refresh subscription details before renewing.")
        }
        val endMicros = endDate.epochSecond * 1_000_000 + endDate.nano / 1_000
        val key = "paradise:renewal:${subscription.id}:$periodDays:$endMicros"
        val hash = java.security.MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        hash[6] = ((hash[6].toInt() and 0x0F) or 0x80).toByte()
        hash[8] = ((hash[8].toInt() and 0x3F) or 0x80).toByte()
        val uuid = java.nio.ByteBuffer.wrap(hash)
        val operationId = java.util.UUID(uuid.long, uuid.long)
        val path = withSubscriptionId("/cabinet/subscription/renew", subscription.id)
        authenticatedRequest(
            "POST",
            path,
            JSONObject()
                .put("period_days", periodDays)
                .put("operation_id", operationId.toString())
                .put("expected_end_date", subscription.endDate),
        ).let { parseObject(it.body).toRenewalResult() }
    }

    suspend fun renameDevice(
        hwid: String,
        name: String?,
        subscriptionId: Long? = null,
    ): String? = withContext(Dispatchers.IO) {
        val encodedHwid = java.net.URLEncoder.encode(hwid, "UTF-8").replace("+", "%20")
        val path = withSubscriptionId("/cabinet/subscription/devices/$encodedHwid/name", subscriptionId)
        val body = JSONObject().put("name", name?.trim()?.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
        authenticatedRequest("PATCH", path, body)
            .let { parseObject(it.body).stringOrNull("local_name") }
    }

    suspend fun deleteDevice(
        hwid: String,
        subscriptionId: Long? = null,
    ): String = withContext(Dispatchers.IO) {
        val encodedHwid = java.net.URLEncoder.encode(hwid, "UTF-8").replace("+", "%20")
        val path = withSubscriptionId("/cabinet/subscription/devices/$encodedHwid", subscriptionId)
        val json = authenticatedRequest("DELETE", path).let { parseObject(it.body) }
        json.optString("message").ifBlank { t("Устройство отключено", "Device disconnected") }
    }

    suspend fun getDevicePrice(
        devices: Int = 1,
        subscriptionId: Long? = null,
    ): ParadiseDevicePrice = withContext(Dispatchers.IO) {
        val safeCount = devices.coerceIn(1, 100)
        val query = if (subscriptionId != null) {
            "?devices=$safeCount&subscription_id=$subscriptionId"
        } else {
            "?devices=$safeCount"
        }
        val response = authenticatedRequest("GET", "/cabinet/subscription/devices/price$query")
        parseObject(response.body).toDevicePrice(safeCount)
    }

    suspend fun purchaseDevices(
        devices: Int = 1,
        subscriptionId: Long? = null,
    ): ParadiseDevicePurchaseResult = withContext(Dispatchers.IO) {
        val safeCount = devices.coerceIn(1, 100)
        val path = withSubscriptionId("/cabinet/subscription/devices/purchase", subscriptionId)
        val body = JSONObject().put("devices", safeCount)
        val response = authenticatedRequest("POST", path, body)
        parseObject(response.body).toDevicePurchaseResult()
    }

    suspend fun reduceDevices(
        newDeviceLimit: Int,
        subscriptionId: Long? = null,
    ): String = withContext(Dispatchers.IO) {
        require(newDeviceLimit > 0) { t("Лимит должен быть больше нуля", "The limit must be greater than zero") }
        val path = withSubscriptionId("/cabinet/subscription/devices/reduce", subscriptionId)
        val response = authenticatedRequest(
            "POST",
            path,
            JSONObject().put("new_device_limit", newDeviceLimit),
        )
        parseObject(response.body).optString("message")
            .ifBlank { t("Лимит устройств уменьшен", "Device limit reduced") }
    }


    suspend fun revokeSubscription(subscriptionId: Long? = null): Boolean = withContext(Dispatchers.IO) {
        val path = withSubscriptionId("/cabinet/subscription/revoke", subscriptionId)
        val response = authenticatedRequest("POST", path)
        response.code in 200..299
    }

    suspend fun getPaymentMethods(): List<ParadisePaymentMethod> = withContext(Dispatchers.IO) {
        authenticatedRequest("GET", "/cabinet/balance/payment-methods")
            .let { parseArray(it.body).toPaymentMethods() }
            .filter { it.isAvailable }
    }

    suspend fun createTopUp(
        amountKopeks: Long,
        paymentMethod: String,
        paymentOption: String? = null,
    ): ParadiseTopUp = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("amount_kopeks", amountKopeks)
            .put("payment_method", paymentMethod)
            .put("language", if (appLocale(appContext).language.equals("ru", ignoreCase = true)) "ru" else "en")
        paymentOption?.takeIf { it.isNotBlank() }?.let { body.put("payment_option", it) }
        authenticatedRequest("POST", "/cabinet/balance/topup", body)
            .let { parseObject(it.body).toTopUp() }
    }

    suspend fun getReferralInfo(): ParadiseReferralInfo = withContext(Dispatchers.IO) {
        authenticatedRequest("GET", "/cabinet/referral")
            .let { parseObject(it.body).toReferralInfo() }
    }

    suspend fun getGiftConfig(): ParadiseGiftConfig = withContext(Dispatchers.IO) {
        val response = try {
            authenticatedRequest("GET", "/cabinet/gift/config")
        } catch (e: ApiException) {
            if (e.statusCode == 404) authenticatedRequest("GET", "/cabinet/gifts/config") else throw e
        }
        parseObject(response.body).toGiftConfig()
    }

    suspend fun purchaseGift(
        tariffId: Long,
        periodDays: Int,
        paymentMethod: String,
        paymentOption: String? = null,
        customDays: Int? = null,
        recipientUserId: Long? = null,
    ): ParadiseGiftPurchaseResult = withContext(Dispatchers.IO) {
        val body = JSONObject()
        if (tariffId > 0) {
            body.put("tariff_id", tariffId)
        }
        val isBalance = paymentMethod.equals("balance", ignoreCase = true)
        body.put("payment_mode", if (isBalance) "balance" else "gateway")
        body.put("payment_method", if (isBalance) "balance" else paymentMethod)
        body.put("period_days", periodDays)
        body.put("days", periodDays)
        if (isBalance) {
            body.put("is_balance", true)
            body.put("from_balance", true)
        }
        paymentOption?.takeIf { it.isNotBlank() }?.let { body.put("payment_option", it) }
        customDays?.let { body.put("custom_days", it) }
        recipientUserId?.let { body.put("recipient_user_id", it) }

        val response = try {
            authenticatedRequest("POST", "/cabinet/gift/purchase", body)
        } catch (e: ApiException) {
            if (e.statusCode == 404) {
                try {
                    authenticatedRequest("POST", "/cabinet/gifts/purchase", body)
                } catch (e2: ApiException) {
                    if (e2.statusCode == 404) {
                        authenticatedRequest("POST", "/cabinet/gift/buy", body)
                    } else throw e2
                }
            } else throw e
        }
        parseObject(response.body).toGiftPurchaseResult()
    }

    suspend fun getSentGifts(): List<ParadiseGiftItem> = withContext(Dispatchers.IO) {
        val response = try {
            authenticatedRequest("GET", "/cabinet/gift/sent")
        } catch (e: ApiException) {
            if (e.statusCode == 404) authenticatedRequest("GET", "/cabinet/gifts/sent") else throw e
        }
        parseArray(response.body).toSentGiftItems()
    }

    suspend fun getReceivedGifts(): List<ParadiseGiftItem> = withContext(Dispatchers.IO) {
        val response = try {
            authenticatedRequest("GET", "/cabinet/gift/received")
        } catch (e: ApiException) {
            if (e.statusCode == 404) authenticatedRequest("GET", "/cabinet/gifts/received") else throw e
        }
        parseArray(response.body).toReceivedGiftItems()
    }

    suspend fun activateGift(code: String): String = withContext(Dispatchers.IO) {
        val body = JSONObject().put("code", code.trim())
        val response = try {
            authenticatedRequest("POST", "/cabinet/gift/activate", body)
        } catch (e: ApiException) {
            if (e.statusCode == 404) authenticatedRequest("POST", "/cabinet/gifts/activate", body) else throw e
        }
        val obj = parseObject(response.body)
        obj.optString("message", "Подарок успешно активирован")
    }

    suspend fun getTickets(limit: Int = 5): TicketListResponse = withContext(Dispatchers.IO) {
        authenticatedRequest("GET", "/cabinet/tickets?page=1&per_page=${limit.coerceIn(1, 25)}")
            .let { parseObject(it.body).toTicketListResponse() }
    }

    suspend fun getTicket(ticketId: Long): ParadiseTicketDetail = withContext(Dispatchers.IO) {
        authenticatedRequest("GET", "/cabinet/tickets/$ticketId")
            .let { parseObject(it.body).toParadiseTicketDetail() }
    }

    suspend fun addTicketMessage(ticketId: Long, message: String): ParadiseTicketMessage = withContext(Dispatchers.IO) {
        authenticatedRequest(
            "POST",
            "/cabinet/tickets/$ticketId/messages",
            JSONObject().put("message", message.trim()),
        ).let { parseObject(it.body).toParadiseTicketMessage() }
    }

    suspend fun activateGiftCode(code: String): String = withContext(Dispatchers.IO) {
        val json = authenticatedRequest(
            "POST",
            "/cabinet/gift/activate",
            JSONObject().put("code", code.trim()),
        ).let { parseObject(it.body) }
        val tariff = json.optString("tariff_name").takeIf { it.isNotBlank() }
        val days = json.optInt("period_days").takeIf { it > 0 }
        when {
            tariff != null && days != null -> t("Подарок активирован: $tariff, $days дн.", "Gift activated: $tariff, $days days")
            tariff != null -> t("Подарок активирован: $tariff", "Gift activated: $tariff")
            else -> t("Подарок активирован", "Gift activated")
        }
    }

    suspend fun createTicket(title: String, message: String): ParadiseTicket = withContext(Dispatchers.IO) {
        val response = authenticatedRequest(
            "POST",
            "/cabinet/tickets",
            JSONObject()
                .put("title", title.trim())
                .put("message", message.trim()),
        )
        parseObject(response.body).toParadiseTicketDirect()
    }

    suspend fun activatePromo(code: String, subscriptionId: Long? = null): String = withContext(Dispatchers.IO) {
        val body = JSONObject().put("code", code.trim())
        subscriptionId?.let { body.put("subscription_id", it) }
        val json = authenticatedRequest("POST", "/cabinet/promocode/activate", body)
            .let { parseObject(it.body) }
        json.optString("message").ifBlank {
            if (json.optBoolean("success", false)) t("Промокод активирован", "Promo code activated") else t("Готово", "Done")
        }
    }

    suspend fun updateAutopay(
        enabled: Boolean,
        daysBefore: Int?,
        subscriptionId: Long? = null,
    ): Pair<Boolean, Int> = withContext(Dispatchers.IO) {
        val body = JSONObject().put("enabled", enabled)
        daysBefore?.let { body.put("days_before", it) }
        val path = withSubscriptionId("/cabinet/subscription/autopay", subscriptionId)
        val json = authenticatedRequest("PATCH", path, body).let { parseObject(it.body) }
        json.optBoolean("autopay_enabled", enabled) to json.optInt("autopay_days_before", daysBefore ?: 3)
    }

    suspend fun revokeSession(refresh: String?) = withContext(Dispatchers.IO) {
        if (refresh != null) {
            runCatching {
                val response = execute(
                    "POST",
                    "/cabinet/auth/logout",
                    JSONObject().put("refresh_token", refresh),
                )
                if (response.code !in 200..299) throw apiError(response)
            }
        }
    }

    private fun authenticatedRequest(
        method: String,
        path: String,
        body: JSONObject? = null,
    ): HttpResponse {
        val generation = tokenStore.generation()
        var access = tokenStore.withGeneration(generation) { tokenStore.accessToken() }
        if (access == null) {
            runCatching { refreshTokens(generation, expectedAccessToken = null) }
            access = tokenStore.withGeneration(generation) { tokenStore.accessToken() }
        }
        var response = execute(method, path, body, access ?: throw sessionExpired())
        if (response.code == 401) {
            refreshTokens(generation, expectedAccessToken = access)
            val newAccess = tokenStore.withGeneration(generation) { tokenStore.accessToken() }
            if (!newAccess.isNullOrBlank()) {
                response = execute(method, path, body, newAccess)
            }
        }
        if (generation != tokenStore.generation()) throw sessionExpired()
        ensureSuccess(response)
        return response
    }

    private fun sessionExpired() = ApiException(401, t("Сессия истекла. Войдите снова.", "Session expired. Sign in again."))

    private fun refreshTokens(generation: Long, expectedAccessToken: String?) = synchronized(REFRESH_LOCK) {
        // Another request may already have rotated the token while this one waited.
        val currentAccess = tokenStore.accessToken()
        if (currentAccess != null && currentAccess != expectedAccessToken) return@synchronized

        val expired = sessionExpired()
        val refresh = tokenStore.withGeneration(generation) { tokenStore.refreshToken() } ?: throw expired

        val body = JSONObject().put("refresh_token", refresh)
        val response = execute(
            method = "POST",
            path = "/cabinet/auth/refresh",
            body = body,
            bearerToken = refresh,
        )

        if (response.code == 401 || response.code == 403) {
            // Truly invalid or expired refresh token on the backend
            tokenStore.withGeneration(generation) {
                tokenStore.endSession { SubscriptionConfigCache(appContext).clear() }
            }
            throw expired
        }

        if (response.code !in 200..299) {
            // Transient server/gateway error (500, 502, 503, 504, 429)
            // DO NOT clear tokenStore!
            throw ApiException(
                response.code,
                t("Сервер временно недоступен (${response.code})", "Server temporarily unavailable (${response.code})"),
            )
        }

        val tokens = parseObject(response.body).toTokenResponse(fallbackRefreshToken = refresh)
        if (tokens.accessToken.isNotBlank()) {
            if (!tokenStore.save(generation, tokens.accessToken, tokens.refreshToken)) throw expired
        } else {
            throw ApiException(500, t("Некорректный ответ сервера при обновлении токена", "Invalid server response during token refresh"))
        }
    }

    private fun execute(
        method: String,
        path: String,
        body: JSONObject? = null,
        bearerToken: String? = null,
    ): HttpResponse {
        val connection = (URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection)
        return try {
            connection.requestMethod = method
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15_000
            connection.readTimeout = 20_000
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("User-Agent", "ParadiseVPN-Android/0.9.0")
            bearerToken?.let { connection.setRequestProperty("Authorization", "Bearer $it") }

            if (body != null && method != "GET") {
                connection.doOutput = true
                connection.outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(body.toString()) }
            }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val responseBody = stream?.readBoundedUtf8(2 * 1024 * 1024).orEmpty()
            HttpResponse(code, responseBody)
        } finally {
            connection.disconnect()
        }
    }

    private fun ensureSuccess(response: HttpResponse) {
        if (response.code !in 200..299) throw apiError(response)
    }

    private fun apiError(response: HttpResponse): ApiException {
        val json = runCatching { parseObject(response.body) }.getOrNull()
        val code = json?.stringOrNull("code")
            ?: (json?.optJSONObject("detail"))?.stringOrNull("code")
        val rawMessage = json?.let(::extractErrorMessage) ?: response.body.takeIf { it.isNotBlank() && !it.startsWith("<") }
        val fallback = when (response.code) {
            400 -> t("Проверьте введённые данные", "Check the entered data")
            401 -> t("Неверные данные или сессия истекла", "Invalid credentials or the session has expired")
            403 -> t("Доступ запрещён", "Access denied")
            404 -> t("Запрошенные данные не найдены", "Requested data was not found")
            409 -> t("Действие уже выполнено", "This action has already been completed")
            422 -> t("Проверьте введённые данные", "Check the entered data")
            else -> t("Ошибка сервера (${response.code})", "Server error (${response.code})")
        }
        return ApiException(response.code, localizeApiMessage(code, rawMessage ?: fallback))
    }

    private fun extractErrorMessage(json: JSONObject): String? {
        for (key in listOf("detail", "message", "error", "msg", "description", "title")) {
            if (!json.has(key) || json.isNull(key)) continue
            val value = json.opt(key)
            when (value) {
                is JSONObject -> {
                    extractErrorMessage(value)?.let { return it }
                    value.stringOrNull("message")?.let { return it }
                    value.stringOrNull("detail")?.let { return it }
                    value.stringOrNull("msg")?.let { return it }
                }
                is JSONArray -> if (value.length() > 0) {
                    val first = value.opt(0)
                    if (first is JSONObject) {
                        val field = first.optJSONArray("loc")?.let { loc ->
                            (0 until loc.length()).map { loc.opt(it).toString() }.filter { it != "body" }.joinToString(".")
                        }
                        val msg = first.optString("msg", first.optString("message", ""))
                        if (msg.isNotBlank()) {
                            return if (!field.isNullOrBlank()) "$field: $msg" else msg
                        }
                        extractErrorMessage(first)?.let { return it }
                    }
                    first?.toString()?.takeIf { it.isNotBlank() }?.let { return it }
                }
                is String -> {
                    val trimmed = value.trim()
                    if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
                        runCatching { JSONObject(trimmed) }.getOrNull()?.let { nested ->
                            extractErrorMessage(nested)?.let { return it }
                        }
                    }
                    trimmed.takeIf { it.isNotBlank() }?.let { return it }
                }
                else -> value?.toString()?.takeIf { it.isNotBlank() }?.let { return it }
            }
        }
        return null
    }

    private fun localizeApiMessage(code: String?, message: String): String {
        val normalizedCode = code.orEmpty().lowercase()
        val normalized = message.lowercase()
        return when {
            (normalizedCode == "not_found" || "not found" in normalized) &&
                ("promo" in normalized || "promocode" in normalized) ->
                t("Промокод не найден. Проверьте код и попробуйте ещё раз.", "Promo code not found. Check the code and try again.")

            "promo code has expired" in normalized || "promocode expired" in normalized ||
                normalizedCode in setOf("expired", "promocode_expired") ->
                t("Срок действия промокода истёк.", "This promo code has expired.")

            "already used" in normalized || "already activated" in normalized ||
                normalizedCode in setOf("already_used", "already_activated") ->
                t("Вы уже использовали этот промокод.", "You have already used this promo code.")

            "usage limit" in normalized || "limit reached" in normalized ||
                normalizedCode in setOf("usage_limit_reached", "limit_reached") ->
                t("Лимит активаций этого промокода исчерпан.", "This promo code has reached its activation limit.")

            "promo" in normalized && "inactive" in normalized ->
                t("Этот промокод сейчас неактивен.", "This promo code is currently inactive.")

            "telegram stars payments are only available through the bot" in normalized ->
                t("Telegram Stars доступны только через @paradise_vpn_bot.", "Telegram Stars are available only through @paradise_vpn_bot.")

            ("insufficient" in normalized && "balance" in normalized) ||
                normalizedCode in setOf("insufficient_balance", "not_enough_balance") ->
                t("Недостаточно средств на балансе. Пополните баланс и повторите попытку.", "Insufficient balance. Top up your balance and try again.")

            ("email" in normalized && ("already" in normalized || "exists" in normalized)) ||
                normalizedCode in setOf("email_exists", "email_already_registered", "user_exists") ->
                t("Аккаунт с таким email уже существует.", "An account with this email already exists.")

            "verification" in normalized && "email" in normalized ->
                t("Подтвердите email по ссылке из письма.", "Verify your email using the link in the message we sent.")

            "trial" in normalized && ("already" in normalized || "used" in normalized) ->
                t("Пробный период уже был использован.", "The trial period has already been used.")

            "trial" in normalized && ("disabled" in normalized || "unavailable" in normalized) ->
                t("Пробный период сейчас недоступен.", "The trial period is currently unavailable.")

            else -> message
        }
    }

    private fun parseObject(body: String): JSONObject = if (body.isBlank()) JSONObject() else JSONObject(body)

    private fun parseArray(body: String): JSONArray = if (body.isBlank()) JSONArray() else JSONArray(body)

    private fun withSubscriptionId(path: String, subscriptionId: Long?): String =
        if (subscriptionId == null) path else "$path?subscription_id=$subscriptionId"

    private data class HttpResponse(val code: Int, val body: String)

    companion object {
        const val DEFAULT_BASE_URL = "https://cabinet.paradisevpn.su/api"
        private val REFRESH_LOCK = Any()
    }
}
