package cd.cc.pary.mail.data

enum class AuthMode {
    NONE,
    API_KEY,
    ACCOUNT
}

enum class AppLanguage(val code: String, val isRtl: Boolean) {
    FA("fa", true),
    EN("en", false);

    companion object {
        fun fromCode(code: String?): AppLanguage = if (code == "en") EN else FA
    }
}

enum class ThemeMode(val code: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromCode(code: String?): ThemeMode = entries.firstOrNull { it.code == code } ?: SYSTEM
    }
}

data class UserProfile(
    val id: String,
    val email: String,
    val role: String,
    val emailVerified: Boolean,
    val mailboxQuota: Int,
    val emailQuotaMonthly: Int
)

data class VerificationInfo(
    val method: String, // "resend" or "reverse"
    val sent: Boolean,
    val email: String,
    val verifyTo: String?,
    val code: String?,
    val expiresAt: Long?,
    val fallbackReason: String?
)

data class ApiKeyInfo(
    val id: String,
    val name: String,
    val prefix: String,
    val scopes: List<String>,
    val allowedMailboxes: List<String>,
    val quotaTotal: Int?,
    val quotaUsed: Int,
    val quotaRemaining: Int?,
    val quotaPeriod: String,
    val periodResetAt: Long?,
    val expiresAt: Long?,
    val revoked: Boolean = false,
    val lastUsedAt: Long? = null,
    val createdAt: Long? = null
) {
    fun hasScope(scope: String): Boolean = scopes.contains(scope)
    val isExpired: Boolean
        get() = expiresAt != null && expiresAt <= System.currentTimeMillis()
}

data class Mailbox(
    val address: String,
    val createdAt: Long,
    val expiresAt: Long?,
    val ttlSeconds: Long?,
    val label: String?,
    val totalCount: Int = 0,
    val unreadCount: Int = 0
) {
    val isPermanent: Boolean get() = expiresAt == null
}

data class MessageSummary(
    val id: String,
    val envelopeFrom: String,
    val from: String,
    val fromName: String?,
    val subject: String,
    val snippet: String,
    val otpCodes: List<String>,
    val isRead: Boolean,
    val isTest: Boolean,
    val hasAttachments: Boolean,
    val sizeBytes: Long,
    val receivedAt: Long
)

data class EmailHeader(
    val name: String,
    val value: String
)

data class AttachmentInfo(
    val id: String,
    val filename: String,
    val contentType: String,
    val sizeBytes: Long,
    val dangerous: Boolean
)

data class MessageDetail(
    val id: String,
    val envelopeFrom: String,
    val from: String,
    val fromName: String?,
    val to: String,
    val replyTo: String?,
    val subject: String,
    val snippet: String,
    val textBody: String,
    val htmlBody: String,
    val otpCodes: List<String>,
    val magicLink: String?,
    val authResults: String,
    val headers: List<EmailHeader>,
    val attachments: List<AttachmentInfo>,
    val isRead: Boolean,
    val isTest: Boolean,
    val sizeBytes: Long,
    val receivedAt: Long
)

data class OtpResponse(
    val messageId: String,
    val code: String?,
    val codes: List<String>,
    val magicLink: String?,
    val from: String,
    val fromName: String?,
    val subject: String,
    val snippet: String?,
    val receivedAt: Long
)

data class CreateKeyResult(
    val fullKey: String,
    val info: ApiKeyInfo
)

data class CheckAddressResult(
    val available: Boolean,
    val reason: String?
)

data class AuthResult(
    val user: UserProfile,
    val verification: VerificationInfo?
)

class ApiException(
    val statusCode: Int,
    val errorCode: String,
    override val message: String = errorCode
) : Exception(message)

val ALL_API_SCOPES = listOf(
    "mailboxes:list",
    "mailboxes:create",
    "mailboxes:delete",
    "messages:read",
    "otp:read",
    "attachments:read",
    "messages:delete"
)
