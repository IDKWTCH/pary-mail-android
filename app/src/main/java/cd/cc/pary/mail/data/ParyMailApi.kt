package cd.cc.pary.mail.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class ParyMailApi(
    private val store: SecureStore,
    val baseUrl: String = "https://mail.pary.cc.cd"
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val cookieJar = object : CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            for (cookie in cookies) {
                if (cookie.name == "__Host-pary_session") {
                    if (cookie.value.isBlank() || cookie.expiresAt <= System.currentTimeMillis()) {
                        store.sessionCookie = null
                    } else {
                        store.sessionCookie = cookie.value
                    }
                }
            }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val value = store.sessionCookie ?: return emptyList()
            if (store.authMode != AuthMode.ACCOUNT) return emptyList()
            if (!url.isHttps) return emptyList()
            val c = Cookie.Builder()
                .name("__Host-pary_session")
                .value(value)
                .hostOnlyDomain(url.host)
                .path("/")
                .secure()
                .httpOnly()
                .build()
            return listOf(c)
        }
    }

    private val client = OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val waitClient = client.newBuilder()
        .readTimeout(40, TimeUnit.SECONDS)
        .build()

    private fun buildRequest(
        path: String,
        method: String = "GET",
        jsonBody: JSONObject? = null,
        apiKeyOverride: String? = null,
        forceNoApiKey: Boolean = false
    ): Request {
        val builder = Request.Builder()
            .url(baseUrl.trimEnd('/') + path)
            .header("Accept", "application/json")
            .header("User-Agent", "ParyMailAndroid/1.0.0")

        val keyToUse = when {
            forceNoApiKey -> null
            apiKeyOverride != null -> apiKeyOverride
            store.authMode == AuthMode.API_KEY -> store.apiKey
            else -> null
        }
        if (!keyToUse.isNullOrBlank()) {
            builder.header("Authorization", "Bearer $keyToUse")
        }

        val body = jsonBody?.toString()?.toRequestBody(jsonMediaType)
        when (method.uppercase()) {
            "GET" -> builder.get()
            "POST" -> builder.post(body ?: "{}".toRequestBody(jsonMediaType))
            "PATCH" -> builder.patch(body ?: "{}".toRequestBody(jsonMediaType))
            "DELETE" -> if (body != null) builder.delete(body) else builder.delete()
        }
        return builder.build()
    }

    private suspend fun executeJson(
        request: Request,
        useWaitClient: Boolean = false
    ): Pair<Int, JSONObject?> = withContext(Dispatchers.IO) {
        val http = if (useWaitClient) waitClient else client
        http.newCall(request).execute().use { res ->
            val code = res.code
            if (code == 204) return@withContext Pair(204, null)
            val text = res.body?.string().orEmpty()
            val obj = if (text.isBlank()) null else try {
                JSONObject(text)
            } catch (_: Exception) {
                null
            }
            if (!res.isSuccessful) {
                val err = obj?.optString("error")?.takeIf { it.isNotBlank() } ?: "http_$code"
                val msg = obj?.optString("message")?.takeIf { it.isNotBlank() } ?: err
                throw ApiException(code, err, msg)
            }
            Pair(code, obj)
        }
    }

    private fun encodePath(segment: String): String =
        URLEncoder.encode(segment, "UTF-8").replace("+", "%20")

    // --- API Key Verification ---

    suspend fun inspectApiKey(rawKey: String? = null): ApiKeyInfo {
        val req = buildRequest("/api/v1/me", apiKeyOverride = rawKey)
        val (_, obj) = executeJson(req)
        val json = obj ?: throw ApiException(500, "empty_response")
        return parseApiKeyInfo(json)
    }

    // --- Account Auth ---

    suspend fun login(email: String, password: String): AuthResult {
        val body = JSONObject().put("email", email.trim()).put("password", password)
        val req = buildRequest("/api/auth/login", "POST", body, forceNoApiKey = true)
        val (_, obj) = executeJson(req)
        val json = obj ?: throw ApiException(500, "empty_response")
        val user = parseUser(json.getJSONObject("user"))
        val verif = json.optJSONObject("verification")?.let(::parseVerification)
        return AuthResult(user, verif)
    }

    suspend fun register(email: String, password: String): AuthResult {
        val body = JSONObject().put("email", email.trim()).put("password", password)
        val req = buildRequest("/api/auth/register", "POST", body, forceNoApiKey = true)
        val (_, obj) = executeJson(req)
        val json = obj ?: throw ApiException(500, "empty_response")
        val user = parseUser(json.getJSONObject("user"))
        val verif = json.optJSONObject("verification")?.let(::parseVerification)
        return AuthResult(user, verif)
    }

    suspend fun getMeSession(): UserProfile {
        val req = buildRequest("/api/auth/me", "GET", forceNoApiKey = true)
        val (_, obj) = executeJson(req)
        val userObj = obj?.optJSONObject("user") ?: throw ApiException(401, "unauthorized")
        return parseUser(userObj)
    }

    suspend fun verifyEmailCode(code: String): Boolean {
        val body = JSONObject().put("code", code.trim())
        val req = buildRequest("/api/auth/verify", "POST", body, forceNoApiKey = true)
        val (_, obj) = executeJson(req)
        return obj?.optBoolean("ok", true) ?: true
    }

    suspend fun resendVerification(preferReverse: Boolean = false): VerificationInfo? {
        val body = JSONObject()
        if (preferReverse) body.put("preferReverse", true)
        val req = buildRequest("/api/auth/verify/resend", "POST", body, forceNoApiKey = true)
        val (_, obj) = executeJson(req)
        return obj?.optJSONObject("verification")?.let(::parseVerification)
    }

    suspend fun logout() {
        try {
            val req = buildRequest("/api/auth/logout", "POST", JSONObject(), forceNoApiKey = true)
            executeJson(req)
        } catch (_: Exception) {
            // Ignore logout network failures
        }
    }

    // --- Mailboxes ---

    suspend fun listMailboxes(): List<Mailbox> {
        val path = if (store.authMode == AuthMode.API_KEY) "/api/v1/mailboxes" else "/api/mailboxes"
        val (_, obj) = executeJson(buildRequest(path))
        val arr = obj?.optJSONArray("mailboxes") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val m = arr.optJSONObject(i) ?: continue
                add(parseMailbox(m))
            }
        }
    }

    suspend fun checkLocalAvailable(local: String): CheckAddressResult {
        val (_, obj) = executeJson(buildRequest("/api/mailboxes/check?local=${encodePath(local)}"))
        val available = obj?.optBoolean("available", false) ?: false
        val reason = obj?.optString("reason")?.takeIf { it.isNotBlank() && it != "null" }
        return CheckAddressResult(available, reason)
    }

    suspend fun createMailbox(
        local: String?,
        ttlSeconds: Long,
        label: String?,
        style: String = "readable"
    ): Mailbox {
        val body = JSONObject()
            .put("ttlSeconds", ttlSeconds)
            .put("style", style)
        if (!local.isNullOrBlank()) body.put("local", local.trim().lowercase())
        if (!label.isNullOrBlank()) body.put("label", label.trim())
        val path = if (store.authMode == AuthMode.API_KEY) "/api/v1/mailboxes" else "/api/mailboxes"
        val (_, obj) = executeJson(buildRequest(path, "POST", body))
        return parseMailbox(obj ?: throw ApiException(500, "empty_response"))
    }

    suspend fun deleteMailbox(address: String) {
        val path = if (store.authMode == AuthMode.API_KEY) {
            "/api/v1/mailboxes/${encodePath(address)}"
        } else {
            "/api/mailboxes/${encodePath(address)}"
        }
        executeJson(buildRequest(path, "DELETE"))
    }

    // --- Messages ---

    suspend fun listMessages(address: String, limit: Int = 50): Pair<Mailbox?, List<MessageSummary>> {
        val prefix = if (store.authMode == AuthMode.API_KEY) "/api/v1/mailboxes" else "/api/mailboxes"
        val (_, obj) = executeJson(buildRequest("$prefix/${encodePath(address)}/messages?limit=$limit"))
        val json = obj ?: return Pair(null, emptyList())
        val arr = json.optJSONArray("messages") ?: JSONArray()
        val list = buildList {
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                add(parseMessageSummary(item))
            }
        }
        val mb = if (json.has("address")) {
            Mailbox(
                address = json.optString("address", address),
                createdAt = json.optLong("createdAt", 0L),
                expiresAt = optNullableLong(json, "expiresAt"),
                ttlSeconds = optNullableLong(json, "ttlSeconds"),
                label = optNullableString(json, "label"),
                totalCount = json.optInt("totalCount", list.size),
                unreadCount = json.optInt("unreadCount", list.count { !it.isRead })
            )
        } else null
        return Pair(mb, list)
    }

    suspend fun getMessageDetail(address: String, messageId: String, peek: Boolean = false): MessageDetail {
        val prefix = if (store.authMode == AuthMode.API_KEY) "/api/v1/mailboxes" else "/api/mailboxes"
        val q = if (peek) "?peek=1" else ""
        val (_, obj) = executeJson(buildRequest("$prefix/${encodePath(address)}/messages/${encodePath(messageId)}$q"))
        val json = obj ?: throw ApiException(500, "empty_response")
        return parseMessageDetail(json)
    }

    suspend fun setMessageRead(address: String, messageId: String, isRead: Boolean) {
        val prefix = if (store.authMode == AuthMode.API_KEY) "/api/v1/mailboxes" else "/api/mailboxes"
        val body = JSONObject().put("isRead", isRead)
        executeJson(buildRequest("$prefix/${encodePath(address)}/messages/${encodePath(messageId)}", "PATCH", body))
    }

    suspend fun deleteMessage(address: String, messageId: String) {
        val prefix = if (store.authMode == AuthMode.API_KEY) "/api/v1/mailboxes" else "/api/mailboxes"
        executeJson(buildRequest("$prefix/${encodePath(address)}/messages/${encodePath(messageId)}", "DELETE"))
    }

    suspend fun waitForOtp(address: String, sinceMs: Long, timeoutSec: Int = 25): OtpResponse? {
        val prefix = if (store.authMode == AuthMode.API_KEY) "/api/v1/mailboxes" else "/api/mailboxes"
        val path = "$prefix/${encodePath(address)}/wait?timeout=$timeoutSec&otp_only=1&since=$sinceMs"
        val (code, obj) = executeJson(buildRequest(path), useWaitClient = true)
        if (code == 204 || obj == null) return null
        return OtpResponse(
            messageId = obj.optString("messageId"),
            code = optNullableString(obj, "code"),
            codes = parseStringList(obj.optJSONArray("codes")),
            magicLink = optNullableString(obj, "magicLink"),
            from = obj.optString("from"),
            fromName = optNullableString(obj, "fromName"),
            subject = obj.optString("subject"),
            snippet = optNullableString(obj, "snippet"),
            receivedAt = obj.optLong("receivedAt", 0L)
        )
    }

    suspend fun downloadAttachment(address: String, messageId: String, attachmentId: String): ByteArray =
        withContext(Dispatchers.IO) {
            val prefix = if (store.authMode == AuthMode.API_KEY) "/api/v1/mailboxes" else "/api/mailboxes"
            val req = buildRequest(
                "$prefix/${encodePath(address)}/messages/${encodePath(messageId)}/attachments/${encodePath(attachmentId)}"
            )
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    throw ApiException(res.code, "attachment_download_failed")
                }
                res.body?.bytes() ?: ByteArray(0)
            }
        }

    // --- API Keys Management (Account Mode) ---

    suspend fun listApiKeys(): List<ApiKeyInfo> {
        val (_, obj) = executeJson(buildRequest("/api/keys", forceNoApiKey = true))
        val arr = obj?.optJSONArray("keys") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                add(parseApiKeyInfo(item))
            }
        }
    }

    suspend fun createApiKey(
        name: String,
        scopes: List<String>,
        allowedMailboxes: List<String>,
        quotaTotal: Int?,
        quotaPeriod: String,
        expiresInDays: Int?
    ): CreateKeyResult {
        val body = JSONObject()
            .put("name", name.trim())
            .put("scopes", JSONArray(scopes))
            .put("allowedMailboxes", JSONArray(allowedMailboxes))
            .put("quotaPeriod", quotaPeriod)
        if (quotaTotal != null) body.put("quotaTotal", quotaTotal)
        if (expiresInDays != null && expiresInDays > 0) body.put("expiresInDays", expiresInDays)
        val (_, obj) = executeJson(buildRequest("/api/keys", "POST", body, forceNoApiKey = true))
        val json = obj ?: throw ApiException(500, "empty_response")
        return CreateKeyResult(
            fullKey = json.getString("key"),
            info = parseApiKeyInfo(json.getJSONObject("info"))
        )
    }

    suspend fun resetApiKeyQuota(keyId: String) {
        executeJson(buildRequest("/api/keys/${encodePath(keyId)}/reset-quota", "POST", JSONObject(), forceNoApiKey = true))
    }

    suspend fun setApiKeyRevoked(keyId: String, revoked: Boolean) {
        val body = JSONObject().put("revoked", revoked)
        executeJson(buildRequest("/api/keys/${encodePath(keyId)}", "PATCH", body, forceNoApiKey = true))
    }

    suspend fun deleteApiKey(keyId: String) {
        executeJson(buildRequest("/api/keys/${encodePath(keyId)}", "DELETE", forceNoApiKey = true))
    }

    // --- JSON Parsers ---

    private fun parseUser(j: JSONObject) = UserProfile(
        id = j.optString("id"),
        email = j.optString("email"),
        role = j.optString("role", "user"),
        emailVerified = j.optBoolean("emailVerified", false),
        mailboxQuota = j.optInt("mailboxQuota", 10),
        emailQuotaMonthly = j.optInt("emailQuotaMonthly", 500)
    )

    private fun parseVerification(j: JSONObject) = VerificationInfo(
        method = j.optString("method", "reverse"),
        sent = j.optBoolean("sent", false),
        email = j.optString("email"),
        verifyTo = optNullableString(j, "verifyTo"),
        code = optNullableString(j, "code"),
        expiresAt = optNullableLong(j, "expiresAt"),
        fallbackReason = optNullableString(j, "fallbackReason")
    )

    private fun parseApiKeyInfo(j: JSONObject) = ApiKeyInfo(
        id = j.optString("id"),
        name = j.optString("name"),
        prefix = j.optString("prefix"),
        scopes = parseStringList(j.optJSONArray("scopes")),
        allowedMailboxes = parseStringList(j.optJSONArray("allowedMailboxes")),
        quotaTotal = optNullableInt(j, "quotaTotal"),
        quotaUsed = j.optInt("quotaUsed", 0),
        quotaRemaining = optNullableInt(j, "quotaRemaining"),
        quotaPeriod = j.optString("quotaPeriod", "lifetime"),
        periodResetAt = optNullableLong(j, "periodResetAt"),
        expiresAt = optNullableLong(j, "expiresAt"),
        revoked = j.optBoolean("revoked", false),
        lastUsedAt = optNullableLong(j, "lastUsedAt"),
        createdAt = optNullableLong(j, "createdAt")
    )

    private fun parseMailbox(j: JSONObject) = Mailbox(
        address = j.optString("address"),
        createdAt = j.optLong("createdAt", 0L),
        expiresAt = optNullableLong(j, "expiresAt"),
        ttlSeconds = optNullableLong(j, "ttlSeconds"),
        label = optNullableString(j, "label"),
        totalCount = j.optInt("totalCount", 0),
        unreadCount = j.optInt("unreadCount", 0)
    )

    private fun parseMessageSummary(j: JSONObject) = MessageSummary(
        id = j.optString("id"),
        envelopeFrom = j.optString("envelopeFrom"),
        from = j.optString("from"),
        fromName = optNullableString(j, "fromName"),
        subject = j.optString("subject", "(No subject)"),
        snippet = j.optString("snippet", ""),
        otpCodes = parseStringList(j.optJSONArray("otpCodes")),
        isRead = j.optBoolean("isRead", false),
        isTest = j.optBoolean("isTest", false),
        hasAttachments = j.optBoolean("hasAttachments", false),
        sizeBytes = j.optLong("sizeBytes", 0L),
        receivedAt = j.optLong("receivedAt", 0L)
    )

    private fun parseMessageDetail(j: JSONObject): MessageDetail {
        val headersArr = j.optJSONArray("headers") ?: JSONArray()
        val headers = buildList {
            for (i in 0 until headersArr.length()) {
                val h = headersArr.optJSONObject(i) ?: continue
                add(
                    EmailHeader(
                        name = h.optString("key").ifBlank { h.optString("name") },
                        value = h.optString("value")
                    )
                )
            }
        }
        val attArr = j.optJSONArray("attachments") ?: JSONArray()
        val attachments = buildList {
            for (i in 0 until attArr.length()) {
                val a = attArr.optJSONObject(i) ?: continue
                add(
                    AttachmentInfo(
                        id = a.optString("id"),
                        filename = a.optString("filename", "attachment"),
                        contentType = a.optString("contentType", "application/octet-stream"),
                        sizeBytes = a.optLong("sizeBytes", 0L),
                        dangerous = a.optBoolean("dangerous", false)
                    )
                )
            }
        }
        return MessageDetail(
            id = j.optString("id"),
            envelopeFrom = j.optString("envelopeFrom"),
            from = j.optString("from"),
            fromName = optNullableString(j, "fromName"),
            to = j.optString("to"),
            replyTo = optNullableString(j, "replyTo"),
            subject = j.optString("subject", "(No subject)"),
            snippet = j.optString("snippet", ""),
            textBody = j.optString("textBody", ""),
            htmlBody = j.optString("htmlBody", ""),
            otpCodes = parseStringList(j.optJSONArray("otpCodes")),
            magicLink = optNullableString(j, "magicLink"),
            authResults = j.optString("authResults", ""),
            headers = headers,
            attachments = attachments,
            isRead = j.optBoolean("isRead", false),
            isTest = j.optBoolean("isTest", false),
            sizeBytes = j.optLong("sizeBytes", 0L),
            receivedAt = j.optLong("receivedAt", 0L)
        )
    }

    private fun parseStringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val v = arr.optString(i)
                if (v.isNotBlank()) add(v)
            }
        }
    }

    private fun optNullableString(j: JSONObject, key: String): String? =
        if (!j.has(key) || j.isNull(key)) null else j.optString(key).takeIf { it.isNotBlank() }

    private fun optNullableLong(j: JSONObject, key: String): Long? =
        if (!j.has(key) || j.isNull(key)) null else j.optLong(key)

    private fun optNullableInt(j: JSONObject, key: String): Int? =
        if (!j.has(key) || j.isNull(key)) null else j.optInt(key)
}
