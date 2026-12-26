package cd.cc.pary.mail.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cd.cc.pary.mail.data.AppLanguage
import cd.cc.pary.mail.data.AuthMode
import cd.cc.pary.mail.data.ThemeMode
import cd.cc.pary.mail.ui.MainUiState
import cd.cc.pary.mail.ui.i18n.stringsFor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    state: MainUiState,
    onDismiss: () -> Unit,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetTheme: (ThemeMode) -> Unit,
    onSignOut: () -> Unit
) {
    val s = stringsFor(state.language)
    val ctx = LocalContext.current

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(s.settings, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

            // Account / Key identity
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        if (state.authMode == AuthMode.API_KEY) Icons.Outlined.Key else Icons.Outlined.AccountCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = when (state.authMode) {
                                AuthMode.API_KEY -> state.apiKeyInfo?.name ?: s.tabApiKey
                                AuthMode.ACCOUNT -> state.user?.email ?: s.tabAccount
                                AuthMode.NONE -> ""
                            },
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${s.server}: mail.pary.cc.cd",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Language
            Text(s.language, style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.language == AppLanguage.FA,
                    onClick = { onSetLanguage(AppLanguage.FA) },
                    label = { Text("فارسی (RTL)") },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = state.language == AppLanguage.EN,
                    onClick = { onSetLanguage(AppLanguage.EN) },
                    label = { Text("English (LTR)") },
                    modifier = Modifier.weight(1f)
                )
            }

            // Theme
            Text(s.theme, style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.themeMode == ThemeMode.SYSTEM,
                    onClick = { onSetTheme(ThemeMode.SYSTEM) },
                    label = { Text(s.themeSystem) },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = state.themeMode == ThemeMode.LIGHT,
                    onClick = { onSetTheme(ThemeMode.LIGHT) },
                    label = { Text(s.themeLight) },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = state.themeMode == ThemeMode.DARK,
                    onClick = { onSetTheme(ThemeMode.DARK) },
                    label = { Text(s.themeDark) },
                    modifier = Modifier.weight(1f)
                )
            }

            HorizontalDivider()

            OutlinedButton(
                onClick = {
                    runCatching {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://mail.pary.cc.cd")))
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Outlined.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(s.openWebApp)
            }

            Button(
                onClick = {
                    onDismiss()
                    onSignOut()
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Outlined.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(s.signOut)
            }
        }
    }
}
