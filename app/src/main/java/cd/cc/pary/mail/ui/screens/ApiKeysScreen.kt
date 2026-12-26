package cd.cc.pary.mail.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import cd.cc.pary.mail.data.ALL_API_SCOPES
import cd.cc.pary.mail.data.ApiKeyInfo
import cd.cc.pary.mail.data.AppLanguage
import cd.cc.pary.mail.ui.MainUiState
import cd.cc.pary.mail.ui.i18n.stringsFor

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ApiKeysScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onCopy: (String) -> Unit,
    onCreateKey: (
        name: String,
        scopes: List<String>,
        allowedMailboxes: List<String>,
        quotaTotal: Int?,
        quotaPeriod: String,
        expiresInDays: Int?,
        onDone: () -> Unit
    ) -> Unit,
    onDismissRevealed: () -> Unit,
    onResetQuota: (String) -> Unit,
    onToggleRevoked: (ApiKeyInfo) -> Unit,
    onDeleteKey: (String) -> Unit
) {
    val s = stringsFor(state.language)
    var showCreate by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = s.close)
                    }
                },
                title = { Text(s.apiKeys, fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Outlined.Refresh, contentDescription = s.refresh)
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showCreate = true },
                icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                text = { Text(s.createApiKey) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            state.revealedNewKey?.let { newKey ->
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                s.keyCreatedTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                s.keyCreatedWarn,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    newKey,
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { onCopy(newKey) }, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(s.copy)
                                }
                                OutlinedButton(onClick = onDismissRevealed) {
                                    Text(s.close)
                                }
                            }
                        }
                    }
                }
            }

            if (state.apiKeys.isEmpty() && !state.isRefreshing) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(s.noApiKeys, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            items(state.apiKeys, key = { it.id }) { key ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(key.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    "${key.prefix}…",
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            val statusText = when {
                                key.revoked -> s.revoked
                                key.isExpired -> s.expired
                                else -> s.active
                            }
                            Surface(
                                color = if (key.revoked || key.isExpired) {
                                    MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer
                                },
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    statusText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (key.revoked || key.isExpired) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        // Quota bar
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "${s.quotaLabel} (${key.quotaPeriod})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                if (key.quotaTotal == null) s.unlimited
                                else "${key.quotaUsed} / ${key.quotaTotal}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (key.quotaTotal != null && key.quotaTotal > 0) {
                            LinearProgressIndicator(
                                progress = { (key.quotaUsed.toFloat() / key.quotaTotal.toFloat()).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }

                        // Scopes & Allowlist
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            key.scopes.forEach { sc ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        sc,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        Text(
                            text = if (key.allowedMailboxes.contains("*")) s.allMailboxes
                            else key.allowedMailboxes.joinToString(", "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        HorizontalDivider()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            if (key.quotaTotal != null) {
                                TextButton(onClick = { onResetQuota(key.id) }) { Text(s.resetQuota) }
                            }
                            TextButton(onClick = { onToggleRevoked(key) }) {
                                Text(if (key.revoked) s.restore else s.revoke)
                            }
                            TextButton(onClick = { onDeleteKey(key.id) }) {
                                Text(s.delete, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreate) {
        CreateApiKeyDialog(
            state = state,
            onDismiss = { showCreate = false },
            onCreate = { name, scopes, allowed, quota, period, days ->
                onCreateKey(name, scopes, allowed, quota, period, days) {
                    showCreate = false
                }
            }
        )
    }
}

@Composable
private fun CreateApiKeyDialog(
    state: MainUiState,
    onDismiss: () -> Unit,
    onCreate: (String, List<String>, List<String>, Int?, String, Int?) -> Unit
) {
    val s = stringsFor(state.language)
    val fa = state.language == AppLanguage.FA

    var name by remember { mutableStateOf("") }
    var selectedScopes by remember { mutableStateOf(setOf("mailboxes:list", "messages:read", "otp:read")) }
    var allowAllMailboxes by remember { mutableStateOf(true) }
    var selectedBoxes by remember { mutableStateOf(setOf<String>()) }
    var quotaText by remember { mutableStateOf("100") }
    var quotaPeriod by remember { mutableStateOf("monthly") }
    var expiresDaysText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.createApiKey) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(s.keyName) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(s.scopesLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                ALL_API_SCOPES.forEach { scope ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Checkbox(
                            checked = selectedScopes.contains(scope),
                            onCheckedChange = { checked ->
                                selectedScopes = if (checked) selectedScopes + scope else selectedScopes - scope
                            }
                        )
                        Text(scope, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                    }
                }

                Text(s.allowedMailboxesLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = allowAllMailboxes,
                        onCheckedChange = { allowAllMailboxes = it }
                    )
                    Text(s.allMailboxes, style = MaterialTheme.typography.bodySmall)
                }
                if (!allowAllMailboxes) {
                    state.mailboxes.forEach { mb ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = selectedBoxes.contains(mb.address),
                                onCheckedChange = { checked ->
                                    selectedBoxes = if (checked) selectedBoxes + mb.address else selectedBoxes - mb.address
                                }
                            )
                            Text(mb.address, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                OutlinedTextField(
                    value = quotaText,
                    onValueChange = { quotaText = it.filter(Char::isDigit) },
                    label = { Text(s.quotaOptional) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )

                Text(s.quotaPeriod, style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "lifetime" to (if (fa) "کل دوره" else "Lifetime"),
                        "daily" to (if (fa) "روزانه" else "Daily"),
                        "monthly" to (if (fa) "ماهانه" else "Monthly")
                    ).forEach { (id, label) ->
                        FilterChip(
                            selected = quotaPeriod == id,
                            onClick = { quotaPeriod = id },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                OutlinedTextField(
                    value = expiresDaysText,
                    onValueChange = { expiresDaysText = it.filter(Char::isDigit) },
                    label = { Text(s.expiresDaysOptional) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val allowed = if (allowAllMailboxes || selectedBoxes.isEmpty()) listOf("*") else selectedBoxes.toList()
                    onCreate(
                        name.trim(),
                        selectedScopes.toList().ifEmpty { listOf("otp:read") },
                        allowed,
                        quotaText.toIntOrNull(),
                        quotaPeriod,
                        expiresDaysText.toIntOrNull()
                    )
                },
                enabled = !state.isLoading && name.trim().length >= 2 && selectedScopes.isNotEmpty()
            ) {
                Text(s.createApiKey)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(s.cancel) }
        }
    )
}
