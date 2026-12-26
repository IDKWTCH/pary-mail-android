package cd.cc.pary.mail

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.viewmodel.compose.viewModel
import cd.cc.pary.mail.data.AppLanguage
import cd.cc.pary.mail.data.ThemeMode
import cd.cc.pary.mail.ui.AppScreen
import cd.cc.pary.mail.ui.ParyMailViewModel
import cd.cc.pary.mail.ui.screens.*
import cd.cc.pary.mail.ui.theme.ParyMailTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: ParyMailViewModel = viewModel()
            val state by vm.state.collectAsState()
            val snackbarHostState = remember { SnackbarHostState() }
            var showSettings by remember { mutableStateOf(false) }

            LaunchedEffect(state.toastMessage) {
                val msg = state.toastMessage ?: return@LaunchedEffect
                snackbarHostState.showSnackbar(msg)
                vm.consumeToast()
            }

            val layoutDirection = if (state.language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

            CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
                ParyMailTheme(themeMode = state.themeMode) {
                    Scaffold(
                        snackbarHost = { SnackbarHost(snackbarHostState) }
                    ) { _ ->
                        when (state.screen) {
                            AppScreen.BOOT -> {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator()
                                }
                            }
                            AppScreen.AUTH -> {
                                AuthScreen(
                                    state = state,
                                    onConnectApiKey = vm::connectWithApiKey,
                                    onLogin = vm::login,
                                    onRegister = vm::register,
                                    onClearError = vm::clearAuthError,
                                    onToggleLang = {
                                        vm.setLanguage(
                                            if (state.language == AppLanguage.FA) AppLanguage.EN else AppLanguage.FA
                                        )
                                    },
                                    onCycleTheme = {
                                        val next = when (state.themeMode) {
                                            ThemeMode.SYSTEM -> ThemeMode.DARK
                                            ThemeMode.DARK -> ThemeMode.LIGHT
                                            ThemeMode.LIGHT -> ThemeMode.SYSTEM
                                        }
                                        vm.setThemeMode(next)
                                    }
                                )
                            }
                            AppScreen.VERIFY -> {
                                VerifyScreen(
                                    state = state,
                                    onSubmitCode = vm::submitVerificationCode,
                                    onCheckNow = { vm.checkVerificationNow(silent = false) },
                                    onResend = vm::resendVerification,
                                    onCopy = { vm.copyToClipboard(it) },
                                    onSignOut = vm::signOut
                                )
                            }
                            AppScreen.INBOX -> {
                                InboxScreen(
                                    state = state,
                                    onRefresh = vm::loadMailboxes,
                                    onSelectMailbox = vm::selectMailbox,
                                    onCopy = { vm.copyToClipboard(it) },
                                    onCreateMailbox = vm::createMailbox,
                                    onCheckLocal = vm::checkLocalAvailability,
                                    onClearAvailability = vm::clearAvailability,
                                    onDeleteMailbox = vm::deleteSelectedMailbox,
                                    onSearchChange = vm::setSearchQuery,
                                    onOpenMessage = vm::openMessage,
                                    onWaitForOtp = vm::startWaitForOtp,
                                    onOpenApiKeys = vm::openApiKeys,
                                    onOpenSettings = { showSettings = true }
                                )
                            }
                            AppScreen.MESSAGE_DETAIL -> {
                                val msg = state.selectedMessage
                                if (msg != null) {
                                    MessageReaderScreen(
                                        state = state,
                                        msg = msg,
                                        onBack = vm::openInbox,
                                        onCopy = { vm.copyToClipboard(it) },
                                        onToggleRead = { vm.toggleReadState(msg) },
                                        onDelete = { vm.deleteMessage(msg.id) },
                                        onToggleBlockImages = vm::setBlockRemoteImages,
                                        onDownloadAttachment = vm::downloadAndOpenAttachment
                                    )
                                } else {
                                    LaunchedEffect(Unit) { vm.openInbox() }
                                }
                            }
                            AppScreen.API_KEYS -> {
                                ApiKeysScreen(
                                    state = state,
                                    onBack = vm::openInbox,
                                    onRefresh = vm::loadApiKeys,
                                    onCopy = { vm.copyToClipboard(it) },
                                    onCreateKey = vm::createApiKey,
                                    onDismissRevealed = vm::dismissRevealedKey,
                                    onResetQuota = vm::resetKeyQuota,
                                    onToggleRevoked = vm::toggleKeyRevoked,
                                    onDeleteKey = vm::deleteKey
                                )
                            }
                        }

                        if (showSettings) {
                            SettingsSheet(
                                state = state,
                                onDismiss = { showSettings = false },
                                onSetLanguage = vm::setLanguage,
                                onSetTheme = vm::setThemeMode,
                                onSignOut = vm::signOut
                            )
                        }
                    }
                }
            }
        }
    }
}
