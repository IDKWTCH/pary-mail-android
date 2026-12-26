package cd.cc.pary.mail.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class SecureStore(context: Context) {
    private val prefs: SharedPreferences = try {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "pary_mail_secure_prefs",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (_: Exception) {
        // Fallback only if Keystore is temporarily unavailable on unusual ROMs
        context.getSharedPreferences("pary_mail_fallback_prefs", Context.MODE_PRIVATE)
    }

    var authMode: AuthMode
        get() = when (prefs.getString(KEY_AUTH_MODE, null)) {
            "api_key" -> AuthMode.API_KEY
            "account" -> AuthMode.ACCOUNT
            else -> AuthMode.NONE
        }
        set(value) {
            val raw = when (value) {
                AuthMode.API_KEY -> "api_key"
                AuthMode.ACCOUNT -> "account"
                AuthMode.NONE -> "none"
            }
            prefs.edit().putString(KEY_AUTH_MODE, raw).apply()
        }

    var apiKey: String?
        get() = prefs.getString(KEY_API_KEY, null)?.takeIf { it.isNotBlank() }
        set(value) {
            prefs.edit().putString(KEY_API_KEY, value).apply()
        }

    var sessionCookie: String?
        get() = prefs.getString(KEY_SESSION_COOKIE, null)?.takeIf { it.isNotBlank() }
        set(value) {
            prefs.edit().putString(KEY_SESSION_COOKIE, value).apply()
        }

    var lastMailbox: String?
        get() = prefs.getString(KEY_LAST_MAILBOX, null)?.takeIf { it.isNotBlank() }
        set(value) {
            prefs.edit().putString(KEY_LAST_MAILBOX, value).apply()
        }

    var language: AppLanguage
        get() = AppLanguage.fromCode(prefs.getString(KEY_LANGUAGE, "fa"))
        set(value) {
            prefs.edit().putString(KEY_LANGUAGE, value.code).apply()
        }

    var themeMode: ThemeMode
        get() = ThemeMode.fromCode(prefs.getString(KEY_THEME, "system"))
        set(value) {
            prefs.edit().putString(KEY_THEME, value.code).apply()
        }

    var blockRemoteImages: Boolean
        get() = prefs.getBoolean(KEY_BLOCK_IMAGES, true)
        set(value) {
            prefs.edit().putBoolean(KEY_BLOCK_IMAGES, value).apply()
        }

    fun clearCredentials() {
        prefs.edit()
            .remove(KEY_AUTH_MODE)
            .remove(KEY_API_KEY)
            .remove(KEY_SESSION_COOKIE)
            .remove(KEY_LAST_MAILBOX)
            .apply()
    }

    companion object {
        private const val KEY_AUTH_MODE = "auth_mode"
        private const val KEY_API_KEY = "api_key"
        private const val KEY_SESSION_COOKIE = "session_cookie"
        private const val KEY_LAST_MAILBOX = "last_mailbox"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_BLOCK_IMAGES = "block_remote_images"
    }
}
