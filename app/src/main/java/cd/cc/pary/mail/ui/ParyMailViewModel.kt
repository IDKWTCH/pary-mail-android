package cd.cc.pary.mail.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cd.cc.pary.mail.data.*
import cd.cc.pary.mail.ui.i18n.mapApiError
import cd.cc.pary.mail.ui.i18n.stringsFor
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

enum class AppScreen {
    BOOT,
    AUTH,
    VERIFY,
    INBOX,
    MESSAGE_DETAIL,
    API_KEYS
}

data class MainUiState(
    val screen: AppScreen = AppScreen.BOOT,
    val language: AppLanguage = AppLanguage.FA,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val blockRemoteImages: Boolean = true,
    val authMode: AuthMode = AuthMode.NONE,
    val user: UserProfile? = null,
    val apiKeyInfo: ApiKeyInfo? = null,
    val verification: VerificationInfo? = null,
    val mailboxes: List<Mailbox> = emptyList(),
    val selectedMailbox: Mailbox? = null,
    val messages: List<MessageSummary> = emptyList(),
    val selectedMessage: MessageDetail? = null,
    val apiKeys: List<ApiKeyInfo> = emptyList(),
    val revealedNewKey: String? = null,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isWaitingOtp: Boolean = false,
    val searchQuery: String = "",
    val toastMessage: String? = null,
    val authError: String? = null,
    val availabilityResult: CheckAddressResult? = null,
    val isCheckingAvailability: Boolean = false
)

class ParyMailViewModel(app: Application) : AndroidViewModel(app) {
    val store = SecureStore(app)
    val api = ParyMailApi(store)

    private val _state = MutableStateFlow(
        MainUiState(
            language = store.language,
            themeMode = store.themeMode,
            blockRemoteImages = store.blockRemoteImages,
            authMode = store.authMode
        )
    )
    val state: StateFlow<MainUiState> = _state.asStateFlow()

    private var verifyPollJob: Job? = null
    private var waitOtpJob: Job? = null

    init {
        bootstrap()
    }

    private fun s() = stringsFor(_state.value.language)

    private fun showToast(msg: String) {
        _state.update { it.copy(toastMessage = msg) }
    }

    fun consumeToast() {
        _state.update { it.copy(toastMessage = null) }
    }

    fun clearAuthError() {
        _state.update { it.copy(authError = null) }
    }

    fun setLanguage(lang: AppLanguage) {
        store.language = lang
        _state.update { it.copy(language = lang) }
    }

    fun setThemeMode(mode: ThemeMode) {
        store.themeMode = mode
        _state.update { it.copy(themeMode = mode) }
    }

    fun setBlockRemoteImages(block: Boolean) {
        store.blockRemoteImages = block
        _state.update { it.copy(blockRemoteImages = block) }
    }

    fun copyToClipboard(text: String, customToast: String? = null) {
        val cm = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Pary Mail", text))
        showToast(customToast ?: s().copied)
    }

    fun bootstrap() {
        viewModelScope.launch {
            _state.update { it.copy(screen = AppScreen.BOOT, isLoading = true, authError = null) }
            when (store.authMode) {
                AuthMode.API_KEY -> {
                    if (store.apiKey.isNullOrBlank()) {
                        goAuth()
                        return@launch
                    }
                    try {
                        val info = api.inspectApiKey()
                        _state.update {
                            it.copy(
                                authMode = AuthMode.API_KEY,
                                apiKeyInfo = info,
                                user = null,
                                screen = AppScreen.INBOX,
                                isLoading = false
                            )
                        }
                        loadMailboxes()
                    } catch (_: Exception) {
                        goAuth()
                    }
                }
                AuthMode.ACCOUNT -> {
                    if (store.sessionCookie.isNullOrBlank()) {
                        goAuth()
                        return@launch
                    }
                    try {
                        val user = api.getMeSession()
                        if (user.emailVerified) {
                            _state.update {
                                it.copy(
                                    authMode = AuthMode.ACCOUNT,
                                    user = user,
                                    apiKeyInfo = null,
                                    screen = AppScreen.INBOX,
                                    isLoading = false
                                )
                            }
                            loadMailboxes()
                        } else {
                            val verif = try { api.resendVerification(false) } catch (_: Exception) { null }
                            _state.update {
                                it.copy(
                                    authMode = AuthMode.ACCOUNT,
                                    user = user,
                                    verification = verif,
                                    screen = AppScreen.VERIFY,
                                    isLoading = false
                                )
                            }
                            startVerifyPolling()
                        }
                    } catch (_: Exception) {
                        goAuth()
                    }
                }
                AuthMode.NONE -> goAuth()
            }
        }
    }

    private fun goAuth() {
        stopVerifyPolling()
        stopWaitOtp()
        _state.update {
            it.copy(
                screen = AppScreen.AUTH,
                isLoading = false,
                authMode = AuthMode.NONE
            )
        }
    }

    fun connectWithApiKey(rawKey: String) {
        val clean = rawKey.trim()
        if (!clean.startsWith("pm_live_") || clean.length < 24) {
            _state.update { it.copy(authError = mapApiError("invalid_api_key", it.language)) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, authError = null) }
            try {
                val info = api.inspectApiKey(rawKey = clean)
                store.authMode = AuthMode.API_KEY
                store.apiKey = clean
                store.sessionCookie = null
                _state.update {
                    it.copy(
                        authMode = AuthMode.API_KEY,
                        apiKeyInfo = info,
                        user = null,
                        screen = AppScreen.INBOX,
                        isLoading = false
                    )
                }
                loadMailboxes()
            } catch (e: ApiException) {
                _state.update {
                    it.copy(
                        isLoading = false,
                        authError = mapApiError(e.errorCode, it.language)
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(isLoading = false, authError = e.localizedMessage ?: "Network error") }
            }
        }
    }

    fun login(email: String, password: String) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, authError = null) }
            try {
                store.authMode = AuthMode.ACCOUNT
                store.apiKey = null
                val res = api.login(email, password)
                if (res.user.emailVerified) {
                    _state.update {
                        it.copy(
                            authMode = AuthMode.ACCOUNT,
                            user = res.user,
                            apiKeyInfo = null,
                            verification = null,
                            screen = AppScreen.INBOX,
                            isLoading = false
                        )
                    }
                    loadMailboxes()
                } else {
                    val verif = res.verification ?: try { api.resendVerification(false) } catch (_: Exception) { null }
                    _state.update {
                        it.copy(
                            authMode = AuthMode.ACCOUNT,
                            user = res.user,
                            verification = verif,
                            screen = AppScreen.VERIFY,
                            isLoading = false
                        )
                    }
                    startVerifyPolling()
                }
            } catch (e: ApiException) {
                store.authMode = AuthMode.NONE
                _state.update { it.copy(isLoading = false, authError = mapApiError(e.errorCode, it.language)) }
            } catch (e: Exception) {
                store.authMode = AuthMode.NONE
                _state.update { it.copy(isLoading = false, authError = e.localizedMessage ?: "Network error") }
            }
        }
    }

    fun register(email: String, password: String) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, authError = null) }
            try {
                store.authMode = AuthMode.ACCOUNT
                store.apiKey = null
                val res = api.register(email, password)
                val verif = res.verification ?: try { api.resendVerification(false) } catch (_: Exception) { null }
                _state.update {
                    it.copy(
                        authMode = AuthMode.ACCOUNT,
                        user = res.user,
                        verification = verif,
                        screen = AppScreen.VERIFY,
                        isLoading = false
                    )
                }
                startVerifyPolling()
            } catch (e: ApiException) {
                store.authMode = AuthMode.NONE
                _state.update { it.copy(isLoading = false, authError = mapApiError(e.errorCode, it.language)) }
            } catch (e: Exception) {
                store.authMode = AuthMode.NONE
                _state.update { it.copy(isLoading = false, authError = e.localizedMessage ?: "Network error") }
            }
        }
    }

    fun submitVerificationCode(code: String) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, authError = null) }
            try {
                val ok = api.verifyEmailCode(code)
                if (ok) {
                    checkVerificationNow(silent = false)
                } else {
                    _state.update { it.copy(isLoading = false, authError = mapApiError("invalid_code", it.language)) }
                }
            } catch (e: ApiException) {
                _state.update { it.copy(isLoading = false, authError = mapApiError(e.errorCode, it.language)) }
            } catch (e: Exception) {
                _state.update { it.copy(isLoading = false, authError = e.localizedMessage ?: "Network error") }
            }
        }
    }

    fun resendVerification(preferReverse: Boolean) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, authError = null) }
            try {
                val verif = api.resendVerification(preferReverse)
                _state.update { it.copy(verification = verif, isLoading = false) }
            } catch (e: ApiException) {
                _state.update { it.copy(isLoading = false, authError = mapApiError(e.errorCode, it.language)) }
            } catch (e: Exception) {
                _state.update { it.copy(isLoading = false, authError = e.localizedMessage ?: "Network error") }
            }
        }
    }

    fun checkVerificationNow(silent: Boolean = true) {
        viewModelScope.launch {
            try {
                val user = api.getMeSession()
                if (user.emailVerified) {
                    stopVerifyPolling()
                    _state.update {
                        it.copy(
                            user = user,
                            verification = null,
                            screen = AppScreen.INBOX,
                            isLoading = false
                        )
                    }
                    loadMailboxes()
                } else if (!silent) {
                    _state.update { it.copy(isLoading = false) }
                    showToast(if (itLang() == AppLanguage.FA) "هنوز تأیید نشده است" else "Not verified yet")
                }
            } catch (_: Exception) {
                if (!silent) _state.update { it.copy(isLoading = false) }
            }
        }
    }

    private fun itLang() = _state.value.language

    private fun startVerifyPolling() {
        stopVerifyPolling()
        verifyPollJob = viewModelScope.launch {
            while (isActive && _state.value.screen == AppScreen.VERIFY) {
                delay(3000)
                checkVerificationNow(silent = true)
            }
        }
    }

    private fun stopVerifyPolling() {
        verifyPollJob?.cancel()
        verifyPollJob = null
    }

    fun signOut() {
        stopVerifyPolling()
        stopWaitOtp()
        viewModelScope.launch {
            if (_state.value.authMode == AuthMode.ACCOUNT) {
                api.logout()
            }
            store.clearCredentials()
            _state.update {
                MainUiState(
                    screen = AppScreen.AUTH,
                    language = it.language,
                    themeMode = it.themeMode,
                    blockRemoteImages = it.blockRemoteImages,
                    authMode = AuthMode.NONE
                )
            }
        }
    }

    // --- Navigation ---

    fun openInbox() {
        _state.update { it.copy(screen = AppScreen.INBOX, selectedMessage = null) }
        refreshQuotaIfApiKey()
    }

    fun openApiKeys() {
        if (_state.value.authMode != AuthMode.ACCOUNT) return
        stopWaitOtp()
        _state.update { it.copy(screen = AppScreen.API_KEYS, revealedNewKey = null) }
        loadApiKeys()
    }

    fun dismissRevealedKey() {
        _state.update { it.copy(revealedNewKey = null) }
    }

    // --- Mailboxes ---

    fun loadMailboxes() {
        viewModelScope.launch {
            _state.update { it.copy(isRefreshing = true) }
            try {
                val list = api.listMailboxes()
                val preferred = store.lastMailbox
                val current = _state.value.selectedMailbox?.address
                val nextSelected = list.firstOrNull { it.address == current }
                    ?: list.firstOrNull { it.address == preferred }
                    ?: list.firstOrNull()
                if (nextSelected != null) {
                    store.lastMailbox = nextSelected.address
                }
                _state.update {
                    it.copy(
                        mailboxes = list,
                        selectedMailbox = nextSelected,
                        isRefreshing = false
                    )
                }
                if (nextSelected != null) {
                    loadMessages(nextSelected.address, showSpinner = false)
                } else {
                    _state.update { it.copy(messages = emptyList()) }
                }
            } catch (e: ApiException) {
                _state.update { it.copy(isRefreshing = false) }
                if (e.statusCode == 401) {
                    signOut()
                } else {
                    showToast(mapApiError(e.errorCode, _state.value.language))
                }
            } catch (e: Exception) {
                _state.update { it.copy(isRefreshing = false) }
                showToast(e.localizedMessage ?: "Network error")
            }
        }
    }

    fun selectMailbox(mailbox: Mailbox) {
        stopWaitOtp()
        store.lastMailbox = mailbox.address
        _state.update { it.copy(selectedMailbox = mailbox, messages = emptyList(), searchQuery = "") }
        loadMessages(mailbox.address)
    }

    fun checkLocalAvailability(local: String) {
        val clean = local.trim().lowercase()
        if (clean.length < 3) {
            _state.update { it.copy(availabilityResult = null) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isCheckingAvailability = true) }
            try {
                val res = api.checkLocalAvailable(clean)
                _state.update { it.copy(availabilityResult = res, isCheckingAvailability = false) }
            } catch (_: Exception) {
                _state.update { it.copy(isCheckingAvailability = false) }
            }
        }
    }

    fun clearAvailability() {
        _state.update { it.copy(availabilityResult = null) }
    }

    fun createMailbox(local: String?, ttlSeconds: Long, label: String?, onDone: () -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            try {
                val created = api.createMailbox(local, ttlSeconds, label)
                store.lastMailbox = created.address
                _state.update { it.copy(isLoading = false, selectedMailbox = created, availabilityResult = null) }
                onDone()
                loadMailboxes()
                copyToClipboard(created.address, created.address + " — " + s().copied)
            } catch (e: ApiException) {
                _state.update { it.copy(isLoading = false) }
                showToast(mapApiError(e.errorCode, _state.value.language))
            } catch (e: Exception) {
                _state.update { it.copy(isLoading = false) }
                showToast(e.localizedMessage ?: "Network error")
            }
        }
    }

    fun deleteSelectedMailbox() {
        val mb = _state.value.selectedMailbox ?: return
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            try {
                api.deleteMailbox(mb.address)
                _state.update { it.copy(isLoading = false, selectedMailbox = null, messages = emptyList()) }
                loadMailboxes()
            } catch (e: ApiException) {
                _state.update { it.copy(isLoading = false) }
                showToast(mapApiError(e.errorCode, _state.value.language))
            } catch (e: Exception) {
                _state.update { it.copy(isLoading = false) }
                showToast(e.localizedMessage ?: "Network error")
            }
        }
    }

    // --- Messages ---

    fun setSearchQuery(q: String) {
        _state.update { it.copy(searchQuery = q) }
    }

    fun loadMessages(address: String? = _state.value.selectedMailbox?.address, showSpinner: Boolean = true) {
        if (address.isNullOrBlank()) return
        viewModelScope.launch {
            if (showSpinner) _state.update { it.copy(isRefreshing = true) }
            try {
                val (updatedMb, list) = api.listMessages(address)
                _state.update { st ->
                    val newBoxes = if (updatedMb != null) {
                        st.mailboxes.map { if (it.address == updatedMb.address) updatedMb else it }
                    } else st.mailboxes
                    st.copy(
                        mailboxes = newBoxes,
                        selectedMailbox = updatedMb ?: st.selectedMailbox,
                        messages = list,
                        isRefreshing = false
                    )
                }
                refreshQuotaIfApiKey()
            } catch (e: ApiException) {
                _state.update { it.copy(isRefreshing = false) }
                showToast(mapApiError(e.errorCode, _state.value.language))
            } catch (e: Exception) {
                _state.update { it.copy(isRefreshing = false) }
                showToast(e.localizedMessage ?: "Network error")
            }
        }
    }

    fun openMessage(summary: MessageSummary) {
        val mb = _state.value.selectedMailbox ?: return
        stopWaitOtp()
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            try {
                val detail = api.getMessageDetail(mb.address, summary.id)
                _state.update { st ->
                    st.copy(
                        isLoading = false,
                        selectedMessage = detail,
                        screen = AppScreen.MESSAGE_DETAIL,
                        messages = st.messages.map {
                            if (it.id == summary.id) it.copy(isRead = true) else it
                        }
                    )
                }
                refreshQuotaIfApiKey()
            } catch (e: ApiException) {
                _state.update { it.copy(isLoading = false) }
                showToast(mapApiError(e.errorCode, _state.value.language))
            } catch (e: Exception) {
                _state.update { it.copy(isLoading = false) }
                showToast(e.localizedMessage ?: "Network error")
            }
        }
    }

    fun toggleReadState(detail: MessageDetail) {
        val mb = _state.value.selectedMailbox ?: return
        if (_state.value.authMode == AuthMode.API_KEY) return
        val nextRead = !detail.isRead
        viewModelScope.launch {
            try {
                api.setMessageRead(mb.address, detail.id, nextRead)
                _state.update { st ->
                    st.copy(
                        selectedMessage = detail.copy(isRead = nextRead),
                        messages = st.messages.map { if (it.id == detail.id) it.copy(isRead = nextRead) else it }
                    )
                }
            } catch (e: ApiException) {
                showToast(mapApiError(e.errorCode, _state.value.language))
            }
        }
    }

    fun deleteMessage(messageId: String) {
        val mb = _state.value.selectedMailbox ?: return
        viewModelScope.launch {
            try {
                api.deleteMessage(mb.address, messageId)
                _state.update { st ->
                    st.copy(
                        messages = st.messages.filterNot { it.id == messageId },
                        selectedMessage = if (st.selectedMessage?.id == messageId) null else st.selectedMessage,
                        screen = if (st.screen == AppScreen.MESSAGE_DETAIL) AppScreen.INBOX else st.screen
                    )
                }
            } catch (e: ApiException) {
                showToast(mapApiError(e.errorCode, _state.value.language))
            }
        }
    }

    fun downloadAndOpenAttachment(attachment: AttachmentInfo) {
        val mb = _state.value.selectedMailbox ?: return
        val msg = _state.value.selectedMessage ?: return
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            try {
                val bytes = api.downloadAttachment(mb.address, msg.id, attachment.id)
                val ctx = getApplication<Application>()
                val dir = File(ctx.cacheDir, "attachments").apply { mkdirs() }
                val safeName = attachment.filename.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "file.bin" }
                val file = File(dir, safeName)
                file.writeBytes(bytes)
                val uri: Uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, attachment.contentType.ifBlank { "*/*" })
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                _state.update { it.copy(isLoading = false) }
                try {
                    ctx.startActivity(intent)
                } catch (_: Exception) {
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = attachment.contentType.ifBlank { "*/*" }
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    ctx.startActivity(Intent.createChooser(share, safeName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            } catch (e: ApiException) {
                _state.update { it.copy(isLoading = false) }
                showToast(mapApiError(e.errorCode, _state.value.language))
            } catch (e: Exception) {
                _state.update { it.copy(isLoading = false) }
                showToast(e.localizedMessage ?: "Download error")
            }
        }
    }

    fun startWaitForOtp() {
        val mb = _state.value.selectedMailbox ?: return
        if (_state.value.isWaitingOtp) {
            stopWaitOtp()
            return
        }
        val latest = _state.value.messages.maxOfOrNull { it.receivedAt } ?: System.currentTimeMillis()
        waitOtpJob = viewModelScope.launch {
            _state.update { it.copy(isWaitingOtp = true) }
            try {
                val res = api.waitForOtp(mb.address, sinceMs = latest, timeoutSec = 25)
                _state.update { it.copy(isWaitingOtp = false) }
                if (res != null) {
                    val code = res.code
                    if (!code.isNullOrBlank()) {
                        copyToClipboard(code, "${s().otpFound} $code")
                    } else {
                        showToast(s().otpFound)
                    }
                    loadMessages(mb.address, showSpinner = false)
                } else {
                    showToast(s().otpTimeout)
                }
            } catch (e: ApiException) {
                _state.update { it.copy(isWaitingOtp = false) }
                showToast(mapApiError(e.errorCode, _state.value.language))
            } catch (_: Exception) {
                _state.update { it.copy(isWaitingOtp = false) }
            }
        }
    }

    private fun stopWaitOtp() {
        waitOtpJob?.cancel()
        waitOtpJob = null
        _state.update { it.copy(isWaitingOtp = false) }
    }

    private fun refreshQuotaIfApiKey() {
        if (_state.value.authMode != AuthMode.API_KEY) return
        viewModelScope.launch {
            try {
                val info = api.inspectApiKey()
                _state.update { it.copy(apiKeyInfo = info) }
            } catch (_: Exception) { }
        }
    }

    // --- API Keys Management ---

    fun loadApiKeys() {
        if (_state.value.authMode != AuthMode.ACCOUNT) return
        viewModelScope.launch {
            _state.update { it.copy(isRefreshing = true) }
            try {
                val keys = api.listApiKeys()
                _state.update { it.copy(apiKeys = keys, isRefreshing = false) }
            } catch (e: ApiException) {
                _state.update { it.copy(isRefreshing = false) }
                showToast(mapApiError(e.errorCode, _state.value.language))
            } catch (e: Exception) {
                _state.update { it.copy(isRefreshing = false) }
                showToast(e.localizedMessage ?: "Network error")
            }
        }
    }

    fun createApiKey(
        name: String,
        scopes: List<String>,
        allowedMailboxes: List<String>,
        quotaTotal: Int?,
        quotaPeriod: String,
        expiresInDays: Int?,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            try {
                val result = api.createApiKey(
                    name = name,
                    scopes = scopes,
                    allowedMailboxes = allowedMailboxes,
                    quotaTotal = quotaTotal,
                    quotaPeriod = quotaPeriod,
                    expiresInDays = expiresInDays
                )
                _state.update {
                    it.copy(
                        isLoading = false,
                        revealedNewKey = result.fullKey,
                        apiKeys = listOf(result.info) + it.apiKeys
                    )
                }
                onDone()
            } catch (e: ApiException) {
                _state.update { it.copy(isLoading = false) }
                showToast(mapApiError(e.errorCode, _state.value.language))
            } catch (e: Exception) {
                _state.update { it.copy(isLoading = false) }
                showToast(e.localizedMessage ?: "Network error")
            }
        }
    }

    fun resetKeyQuota(keyId: String) {
        viewModelScope.launch {
            try {
                api.resetApiKeyQuota(keyId)
                loadApiKeys()
            } catch (e: ApiException) {
                showToast(mapApiError(e.errorCode, _state.value.language))
            }
        }
    }

    fun toggleKeyRevoked(key: ApiKeyInfo) {
        viewModelScope.launch {
            try {
                api.setApiKeyRevoked(key.id, !key.revoked)
                loadApiKeys()
            } catch (e: ApiException) {
                showToast(mapApiError(e.errorCode, _state.value.language))
            }
        }
    }

    fun deleteKey(keyId: String) {
        viewModelScope.launch {
            try {
                api.deleteApiKey(keyId)
                loadApiKeys()
            } catch (e: ApiException) {
                showToast(mapApiError(e.errorCode, _state.value.language))
            }
        }
    }
}
