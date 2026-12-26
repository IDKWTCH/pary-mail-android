package cd.cc.pary.mail.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import cd.cc.pary.mail.data.AttachmentInfo
import cd.cc.pary.mail.data.AuthMode
import cd.cc.pary.mail.data.MessageDetail
import cd.cc.pary.mail.ui.MainUiState
import cd.cc.pary.mail.ui.i18n.stringsFor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageReaderScreen(
    state: MainUiState,
    msg: MessageDetail,
    onBack: () -> Unit,
    onCopy: (String) -> Unit,
    onToggleRead: () -> Unit,
    onDelete: () -> Unit,
    onToggleBlockImages: (Boolean) -> Unit,
    onDownloadAttachment: (AttachmentInfo) -> Unit
) {
    val s = stringsFor(state.language)
    val ctx = LocalContext.current
    var tabIndex by remember { mutableIntStateOf(if (msg.htmlBody.isNotBlank()) 0 else 1) }
    var pendingExternalUrl by remember { mutableStateOf<String?>(null) }
    var pendingDangerousAttachment by remember { mutableStateOf<AttachmentInfo?>(null) }

    val canDelete = state.authMode == AuthMode.ACCOUNT ||
        (state.apiKeyInfo?.hasScope("messages:delete") == true)

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = s.close)
                    }
                },
                title = {
                    Text(
                        msg.subject,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                actions = {
                    if (state.authMode == AuthMode.ACCOUNT) {
                        IconButton(onClick = onToggleRead) {
                            Icon(
                                if (msg.isRead) Icons.Outlined.MarkEmailUnread else Icons.Outlined.MarkEmailRead,
                                contentDescription = if (msg.isRead) s.markUnread else s.markRead
                            )
                        }
                    }
                    if (canDelete) {
                        IconButton(onClick = onDelete) {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = s.deleteMessage,
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Sender Metadata Card
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        msg.subject,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "${msg.fromName?.takeIf { it.isNotBlank() } ?: msg.from} <${msg.from}>",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "To: ${msg.to}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (msg.authResults.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                msg.authResults.take(120),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // OTP & Magic Link Banner
            if (msg.otpCodes.isNotEmpty() || !msg.magicLink.isNullOrBlank()) {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            s.otpDetected,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (msg.otpCodes.isNotEmpty()) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                msg.otpCodes.forEach { code ->
                                    Button(
                                        onClick = { onCopy(code) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.surface,
                                            contentColor = MaterialTheme.colorScheme.onSurface
                                        ),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            code,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Icon(Icons.Outlined.ContentCopy, contentDescription = s.copy, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                        msg.magicLink?.let { link ->
                            val host = remember(link) { runCatching { Uri.parse(link).host }.getOrNull() ?: link }
                            FilledTonalButton(
                                onClick = { pendingExternalUrl = link },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("${s.openVerifyLink} ($host)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            // Attachments
            if (msg.attachments.isNotEmpty()) {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "${s.attachments} (${msg.attachments.size})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        msg.attachments.forEach { att ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    if (att.dangerous) Icons.Outlined.WarningAmber else Icons.Outlined.AttachFile,
                                    contentDescription = null,
                                    tint = if (att.dangerous) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        att.filename,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${att.sizeBytes / 1024} KB • ${att.contentType}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        if (att.dangerous) pendingDangerousAttachment = att
                                        else onDownloadAttachment(att)
                                    }
                                ) {
                                    Text(s.download)
                                }
                            }
                        }
                    }
                }
            }

            // Content Tabs
            TabRow(selectedTabIndex = tabIndex) {
                Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text(s.tabHtml) })
                Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text(s.tabText) })
                Tab(selected = tabIndex == 2, onClick = { tabIndex = 2 }, text = { Text(s.tabHeaders) })
            }

            when (tabIndex) {
                0 -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (state.blockRemoteImages) s.blockImagesOn else s.blockImagesOff,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Switch(
                            checked = state.blockRemoteImages,
                            onCheckedChange = onToggleBlockImages
                        )
                    }
                    SandboxedHtmlViewer(
                        html = msg.htmlBody.ifBlank { "<pre>${msg.textBody}</pre>" },
                        blockNetworkLoads = state.blockRemoteImages,
                        onLinkClick = { url -> pendingExternalUrl = url }
                    )
                }
                1 -> {
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Text(
                            text = msg.textBody.ifBlank { msg.snippet },
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp)
                        )
                    }
                }
                2 -> {
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            msg.headers.forEach { h ->
                                Text(
                                    text = "${h.name}: ${h.value}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    pendingExternalUrl?.let { url ->
        val host = runCatching { Uri.parse(url).host }.getOrNull() ?: url
        AlertDialog(
            onDismissRequest = { pendingExternalUrl = null },
            title = { Text(s.externalLinkWarningTitle) },
            text = { Text("${s.externalLinkWarningMsg}\n\n$host\n\n$url") },
            confirmButton = {
                Button(onClick = {
                    pendingExternalUrl = null
                    val parsed = runCatching { Uri.parse(url) }.getOrNull()
                    if (parsed != null && (parsed.scheme == "https" || parsed.scheme == "http")) {
                        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, parsed)) }
                    }
                }) { Text(s.openLink) }
            },
            dismissButton = {
                TextButton(onClick = { pendingExternalUrl = null }) { Text(s.cancel) }
            }
        )
    }

    pendingDangerousAttachment?.let { att ->
        AlertDialog(
            onDismissRequest = { pendingDangerousAttachment = null },
            title = { Text(s.dangerousAttachmentTitle) },
            text = { Text("${s.dangerousAttachmentMsg}\n\n${att.filename}") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        pendingDangerousAttachment = null
                        onDownloadAttachment(att)
                    }
                ) { Text(s.downloadAnyway) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDangerousAttachment = null }) { Text(s.cancel) }
            }
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SandboxedHtmlViewer(
    html: String,
    blockNetworkLoads: Boolean,
    onLinkClick: (String) -> Unit
) {
    val wrapped = remember(html) {
        """
        <!doctype html>
        <html>
        <head>
          <meta charset="utf-8">
          <meta name="viewport" content="width=device-width, initial-scale=1">
          <meta http-equiv="Content-Security-Policy" content="default-src 'none'; img-src data: https:; style-src 'unsafe-inline';">
          <style>
            body { font-family: system-ui, -apple-system, sans-serif; padding: 12px; margin: 0; line-height: 1.5; word-break: break-word; background: #ffffff; color: #0f172a; }
            img { max-width: 100%; height: auto; }
            pre, code { white-space: pre-wrap; }
            a { color: #0f766e; }
          </style>
        </head>
        <body>$html</body>
        </html>
        """.trimIndent()
    }

    Card(shape = RoundedCornerShape(12.dp)) {
        AndroidView(
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = false
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.domStorageEnabled = false
                    settings.databaseEnabled = false
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    settings.loadsImagesAutomatically = !blockNetworkLoads
                    settings.blockNetworkLoads = blockNetworkLoads
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            val target = request?.url?.toString() ?: return true
                            if (target.startsWith("https://") || target.startsWith("http://")) {
                                onLinkClick(target)
                            }
                            return true
                        }
                    }
                    loadDataWithBaseURL(null, wrapped, "text/html", "UTF-8", null)
                }
            },
            update = { webView ->
                webView.settings.loadsImagesAutomatically = !blockNetworkLoads
                webView.settings.blockNetworkLoads = blockNetworkLoads
                webView.loadDataWithBaseURL(null, wrapped, "text/html", "UTF-8", null)
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 240.dp, max = 900.dp)
        )
    }
}
