package cd.cc.pary.mail.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cd.cc.pary.mail.data.*
import cd.cc.pary.mail.ui.MainUiState
import cd.cc.pary.mail.ui.i18n.stringsFor
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun InboxScreen(
    state: MainUiState,
    onRefresh: () -> Unit,
    onSelectMailbox: (Mailbox) -> Unit,
    onCopy: (String) -> Unit,
    onCreateMailbox: (local: String?, ttlSeconds: Long, label: String?, onDone: () -> Unit) -> Unit,
    onCheckLocal: (String) -> Unit,
    onClearAvailability: () -> Unit,
    onDeleteMailbox: () -> Unit,
    onSearchChange: (String) -> Unit,
    onOpenMessage: (MessageSummary) -> Unit,
    onWaitForOtp: () -> Unit,
    onOpenApiKeys: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val s = stringsFor(state.language)
    val fa = state.language == AppLanguage.FA
    val mb = state.selectedMailbox

    var showMailboxMenu by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val canCreateMailbox = state.authMode == AuthMode.ACCOUNT ||
        (state.apiKeyInfo?.hasScope("mailboxes:create") == true)
    val canDeleteMailbox = state.authMode == AuthMode.ACCOUNT ||
        (state.apiKeyInfo?.hasScope("mailboxes:delete") == true)
    val canWaitOtp = state.authMode == AuthMode.ACCOUNT ||
        (state.apiKeyInfo?.hasScope("otp:read") == true) ||
        (state.apiKeyInfo?.hasScope("messages:read") == true)

    val filteredMessages = remember(state.messages, state.searchQuery) {
        val q = state.searchQuery.trim().lowercase()
        if (q.isEmpty()) state.messages
        else state.messages.filter {
            it.subject.lowercase().contains(q) ||
                it.from.lowercase().contains(q) ||
                (it.fromName?.lowercase()?.contains(q) == true) ||
                it.snippet.lowercase().contains(q) ||
                it.otpCodes.any { c -> c.contains(q) }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.MarkEmailRead,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(s.appName, fontWeight = FontWeight.Bold)
                    }
                },
                actions = {
                    if (state.authMode == AuthMode.ACCOUNT) {
                        IconButton(onClick = onOpenApiKeys) {
                            Icon(Icons.Outlined.Key, contentDescription = s.apiKeys)
                        }
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Outlined.Settings, contentDescription = s.settings)
                    }
                }
            )
        },
        floatingActionButton = {
            if (canCreateMailbox) {
                ExtendedFloatingActionButton(
                    onClick = { onClearAvailability(); showCreateDialog = true },
                    icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                    text = { Text(s.newMailbox) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // API Key Quota Card
            state.apiKeyInfo?.let { info ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${info.name} (${info.prefix}…)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = if (info.quotaTotal == null) s.unlimited
                                else "${info.quotaRemaining ?: 0} / ${info.quotaTotal}",
                                style = MaterialTheme.typography.labelLarge,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (info.quotaTotal != null && info.quotaTotal > 0) {
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { (info.quotaUsed.toFloat() / info.quotaTotal.toFloat()).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            info.scopes.take(5).forEach { scope ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        scope,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Mailbox Selector Bar
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(enabled = state.mailboxes.isNotEmpty()) { showMailboxMenu = true }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = mb?.address ?: s.noMailboxes,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (mb != null) {
                                        Spacer(Modifier.height(3.dp))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            if (mb.isPermanent) {
                                                Surface(
                                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                                    shape = RoundedCornerShape(6.dp)
                                                ) {
                                                    Text(
                                                        s.permanent,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                    )
                                                }
                                            } else {
                                                Text(
                                                    formatExpiry(mb.expiresAt, fa),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (!mb.label.isNullOrBlank()) {
                                                Text(
                                                    mb.label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                                if (state.mailboxes.isNotEmpty()) {
                                    Icon(Icons.Outlined.ArrowDropDown, contentDescription = s.mailboxes)
                                }
                            }

                            DropdownMenu(
                                expanded = showMailboxMenu,
                                onDismissRequest = { showMailboxMenu = false }
                            ) {
                                state.mailboxes.forEach { item ->
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(
                                                    item.address,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = if (item.address == mb?.address) FontWeight.Bold else FontWeight.Normal
                                                )
                                                Text(
                                                    buildString {
                                                        append(if (item.isPermanent) s.permanent else formatExpiry(item.expiresAt, fa))
                                                        if (item.unreadCount > 0) append(" • ${item.unreadCount}")
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        },
                                        leadingIcon = {
                                            Icon(
                                                if (item.isPermanent) Icons.Outlined.Bookmark else Icons.Outlined.AlternateEmail,
                                                contentDescription = null,
                                                tint = if (item.isPermanent) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                                            )
                                        },
                                        onClick = {
                                            showMailboxMenu = false
                                            onSelectMailbox(item)
                                        }
                                    )
                                }
                            }
                        }

                        if (mb != null) {
                            IconButton(onClick = { onCopy(mb.address) }) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = s.copy)
                            }
                            if (canDeleteMailbox) {
                                IconButton(onClick = { showDeleteConfirm = true }) {
                                    Icon(
                                        Icons.Outlined.DeleteOutline,
                                        contentDescription = s.delete,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }

                    if (mb != null && canWaitOtp) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = state.searchQuery,
                                onValueChange = onSearchChange,
                                placeholder = { Text(s.searchMessages, style = MaterialTheme.typography.bodySmall) },
                                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                                textStyle = MaterialTheme.typography.bodySmall
                            )
                            FilledTonalButton(
                                onClick = onWaitForOtp,
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                if (state.isWaitingOtp) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Outlined.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    if (state.isWaitingOtp) "..." else "OTP",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }

            // Messages List with Pull-to-Refresh
            PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.weight(1f)
            ) {
                if (filteredMessages.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Outlined.Inbox,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.size(56.dp)
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = if (state.isWaitingOtp) s.waitingForOtp else s.emptyInbox,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filteredMessages, key = { it.id }) { msg ->
                            MessageCard(
                                msg = msg,
                                fa = fa,
                                onOpen = { onOpenMessage(msg) },
                                onCopyOtp = { code -> onCopy(code) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateMailboxDialog(
            state = state,
            onDismiss = { showCreateDialog = false },
            onCheckLocal = onCheckLocal,
            onCreate = { local, ttl, label ->
                onCreateMailbox(local, ttl, label) { showCreateDialog = false }
            }
        )
    }

    if (showDeleteConfirm && mb != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(s.deleteMailboxTitle) },
            text = { Text("${s.deleteMailboxMsg}\n\n${mb.address}") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteMailbox()
                    }
                ) {
                    Text(s.delete, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text(s.cancel) }
            }
        )
    }
}

@Composable
private fun MessageCard(
    msg: MessageSummary,
    fa: Boolean,
    onOpen: () -> Unit,
    onCopyOtp: (String) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (msg.isRead) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
            }
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!msg.isRead) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = msg.fromName?.takeIf { it.isNotBlank() } ?: msg.from,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (msg.isRead) FontWeight.Medium else FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                if (msg.hasAttachments) {
                    Icon(
                        Icons.Outlined.AttachFile,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    text = formatRelativeTime(msg.receivedAt, fa),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(4.dp))

            Text(
                text = msg.subject,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (msg.isRead) FontWeight.Normal else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (msg.snippet.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = msg.snippet,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (msg.otpCodes.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    msg.otpCodes.take(2).forEach { code ->
                        AssistChip(
                            onClick = { onCopyOtp(code) },
                            leadingIcon = {
                                Icon(Icons.Outlined.Pin, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            trailingIcon = {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                            },
                            label = {
                                Text(
                                    code,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                labelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                leadingIconContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                trailingIconContentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateMailboxDialog(
    state: MainUiState,
    onDismiss: () -> Unit,
    onCheckLocal: (String) -> Unit,
    onCreate: (local: String?, ttlSeconds: Long, label: String?) -> Unit
) {
    val s = stringsFor(state.language)
    val fa = state.language == AppLanguage.FA
    var customMode by remember { mutableStateOf(false) }
    var localPart by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    var selectedTtl by remember { mutableLongStateOf(86400L) }

    val ttlOptions = listOf(
        3600L to (if (fa) "۱ ساعت" else "1 hour"),
        86400L to (if (fa) "۲۴ ساعت" else "24 hours"),
        604800L to (if (fa) "۷ روز" else "7 days"),
        2592000L to (if (fa) "۳۰ روز" else "30 days")
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.newMailbox) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !customMode,
                        onClick = { customMode = false },
                        label = { Text(s.randomAddress) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = customMode,
                        onClick = { customMode = true },
                        label = { Text(s.customAddress) },
                        modifier = Modifier.weight(1f)
                    )
                }

                if (customMode) {
                    OutlinedTextField(
                        value = localPart,
                        onValueChange = { localPart = it },
                        label = { Text(s.localPartLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (state.authMode == AuthMode.ACCOUNT) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TextButton(
                                onClick = { onCheckLocal(localPart) },
                                enabled = localPart.trim().length >= 3 && !state.isCheckingAvailability
                            ) {
                                Text(s.checkAvailability)
                            }
                            state.availabilityResult?.let { res ->
                                Text(
                                    text = if (res.available) s.available else s.unavailable,
                                    color = if (res.available) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text(s.labelOptional) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(s.ttlLabel, style = MaterialTheme.typography.labelLarge)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ttlOptions.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { (sec, text) ->
                                FilterChip(
                                    selected = selectedTtl == sec,
                                    onClick = { selectedTtl = sec },
                                    label = { Text(text) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onCreate(
                        if (customMode) localPart.trim().ifBlank { null } else null,
                        selectedTtl,
                        label.trim().ifBlank { null }
                    )
                },
                enabled = !state.isLoading && (!customMode || localPart.trim().length >= 3)
            ) {
                Text(s.create)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(s.cancel) }
        }
    )
}

private fun formatExpiry(expiresAt: Long?, fa: Boolean): String {
    if (expiresAt == null) return if (fa) "دائمی" else "Permanent"
    val diffMin = ((expiresAt - System.currentTimeMillis()) / 60000L).coerceAtLeast(0L)
    return when {
        diffMin < 60 -> if (fa) "$diffMin دقیقه مانده" else "${diffMin}m left"
        diffMin < 1440 -> if (fa) "${diffMin / 60} ساعت مانده" else "${diffMin / 60}h left"
        else -> if (fa) "${diffMin / 1440} روز مانده" else "${diffMin / 1440}d left"
    }
}

private fun formatRelativeTime(timestampMs: Long, fa: Boolean): String {
    val diffSec = ((System.currentTimeMillis() - timestampMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60 -> if (fa) "الان" else "now"
        diffSec < 3600 -> if (fa) "${diffSec / 60} دقیقه" else "${diffSec / 60}m"
        diffSec < 86400 -> if (fa) "${diffSec / 3600} ساعت" else "${diffSec / 3600}h"
        else -> SimpleDateFormat("MMM d", Locale.US).format(Date(timestampMs))
    }
}
