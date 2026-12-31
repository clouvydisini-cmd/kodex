package com.kodex.agent.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kodex.agent.KodexUiState
import com.kodex.agent.PendingApproval
import com.kodex.agent.data.ChatMessage
import com.kodex.agent.ui.components.KodexCard
import com.kodex.agent.ui.components.KodexLogo
import com.kodex.agent.ui.components.MarkdownContent
import com.kodex.agent.ui.components.StatusPill
import com.kodex.agent.ui.theme.KodexPalette

@Composable
fun ChatScreen(
    state: KodexUiState,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onApproval: (Boolean) -> Unit,
    onRegenerate: () -> Unit,
    onOpenHistory: () -> Unit,
    onNewChat: () -> Unit,
    onOpenConnections: () -> Unit,
    onSuggestion: (String) -> Unit
) {
    val conversation = state.conversations.firstOrNull { it.id == state.activeConversationId }
    val messages = conversation?.messages.orEmpty()

    Column(Modifier.fillMaxSize()) {
        ChatTopBar(
            model = state.settings.model,
            running = state.isRunning,
            onOpenHistory = onOpenHistory,
            onNewChat = onNewChat
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (messages.isEmpty()) {
                ChatEmptyState(
                    hasIntegration = state.settings.githubToken.isNotBlank() ||
                        state.settings.vercelToken.isNotBlank() ||
                        state.settings.supabaseToken.isNotBlank() ||
                        state.settings.sshProfiles.isNotEmpty(),
                    onOpenConnections = onOpenConnections,
                    onSuggestion = onSuggestion
                )
            } else {
                ChatMessageList(
                    messages = messages,
                    pendingApproval = state.pendingApproval,
                    onApproval = onApproval,
                    onRegenerate = onRegenerate
                )
            }
        }
        ChatComposer(
            draft = state.draft,
            onDraftChange = onDraftChange,
            onSend = onSend,
            onStop = onStop,
            isRunning = state.isRunning,
            isWaitingApproval = state.pendingApproval != null
        )
    }
}

@Composable
private fun ChatTopBar(
    model: String,
    running: Boolean,
    onOpenHistory: () -> Unit,
    onNewChat: () -> Unit
) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            KodexLogo(size = 40.dp)
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Kodex",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (running) KodexPalette.Warning else KodexPalette.Success)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = if (running) "Agent sedang bekerja…" else model,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onOpenHistory) {
                Icon(
                    Icons.Rounded.History,
                    contentDescription = "Riwayat percakapan",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onNewChat) {
                Icon(
                    Icons.Rounded.AddComment,
                    contentDescription = "Percakapan baru",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private data class Suggestion(
    val icon: ImageVector,
    val title: String,
    val description: String,
    val prompt: String,
    val tint: Color
)

@Composable
private fun ChatEmptyState(
    hasIntegration: Boolean,
    onOpenConnections: () -> Unit,
    onSuggestion: (String) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val suggestions = listOf(
        Suggestion(
            icon = Icons.Rounded.FactCheck,
            title = "Audit repo GitHub",
            description = "Cek struktur, bug, dan prioritas perbaikan.",
            prompt = "Periksa repository GitHub saya yang paling baru diperbarui. Jelaskan struktur proyeknya, temukan bug atau risiko utama, lalu sarankan perbaikan yang konkret.",
            tint = scheme.primary
        ),
        Suggestion(
            icon = Icons.Rounded.Code,
            title = "Bangun REST API",
            description = "Scaffold proyek dan tes di workspace.",
            prompt = "Buat REST API sederhana yang siap jalan di workspace: struktur proyek, endpoint CRUD, validasi, dan tes. Lalu jelaskan cara menjalankannya.",
            tint = KodexPalette.Violet
        ),
        Suggestion(
            icon = Icons.Rounded.CloudUpload,
            title = "Deploy ke Vercel",
            description = "Cek project dan deployment terakhir.",
            prompt = "Cek project dan deployment Vercel saya. Laporkan status terbaru dan bantu deploy jika diperlukan.",
            tint = KodexPalette.Info
        ),
        Suggestion(
            icon = Icons.Rounded.Dns,
            title = "Cek kesehatan VPS",
            description = "Disk, memori, service, dan log error.",
            prompt = "Cek kesehatan VPS saya lewat SSH: penggunaan disk, memori, load, service yang gagal, dan error log terbaru. Ringkas temuannya.",
            tint = KodexPalette.Warning
        )
    )

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        KodexLogo(size = 66.dp)
        Spacer(Modifier.height(18.dp))
        Text(
            text = "Apa yang mau kita bangun?",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(7.dp))
        Text(
            text = "Satu agent untuk ngoding, terminal, GitHub, Vercel, Supabase, dan VPS kamu.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        )

        if (!hasIntegration) {
            Spacer(Modifier.height(18.dp))
            Surface(
                onClick = onOpenConnections,
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.13f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Hub,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Hubungkan tools ngoding kamu",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            "GitHub, Vercel, Supabase, atau VPS — cukup dari tab Koneksi.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(22.dp))
        suggestions.chunked(2).forEach { rowItems ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowItems.forEach { suggestion ->
                    SuggestionCard(
                        suggestion = suggestion,
                        onClick = { onSuggestion(suggestion.prompt) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
                if (rowItems.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Agent meminta izin sebelum menjalankan tool, kecuali kamu mengaktifkan auto-approve di Setelan.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 14.dp)
        )
    }
}

@Composable
private fun SuggestionCard(
    suggestion: Suggestion,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    KodexCard(
        modifier = modifier,
        onClick = onClick,
        contentPadding = PaddingValues(13.dp)
    ) {
        Box(
            Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(suggestion.tint.copy(alpha = 0.13f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                suggestion.icon,
                contentDescription = null,
                tint = suggestion.tint,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            suggestion.title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(3.dp))
        Text(
            suggestion.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ChatMessageList(
    messages: List<ChatMessage>,
    pendingApproval: PendingApproval?,
    onApproval: (Boolean) -> Unit,
    onRegenerate: () -> Unit
) {
    val listState = rememberLazyListState()
    val lastMessage = messages.lastOrNull()

    LaunchedEffect(
        messages.size,
        lastMessage?.toolStatus,
        pendingApproval?.messageId
    ) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(0)
    }

    LazyColumn(
        state = listState,
        reverseLayout = true,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        items(items = messages.asReversed(), key = { it.id }) { message ->
            when (message.role) {
                "user" -> UserBubble(message)
                "assistant" -> AssistantMessage(
                    message = message,
                    isLast = message.id == lastMessage?.id,
                    onRegenerate = onRegenerate
                )
                "tool" -> ToolCard(
                    message = message,
                    awaitingApproval = message.toolStatus == "pending" &&
                        pendingApproval?.messageId == message.id,
                    onApproval = onApproval
                )
                "error" -> ErrorMessage(
                    message = message,
                    isLast = message.id == lastMessage?.id,
                    onRegenerate = onRegenerate
                )
            }
        }
    }
}

@Composable
private fun UserBubble(message: ChatMessage) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Surface(
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.widthIn(max = 360.dp)
        ) {
            SelectionContainer {
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp, lineHeight = 23.sp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(horizontal = 15.dp, vertical = 11.dp)
                )
            }
        }
    }
}

@Composable
private fun AssistantMessage(
    message: ChatMessage,
    isLast: Boolean,
    onRegenerate: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            KodexLogo(size = 27.dp)
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Kodex",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (message.isStreaming) {
                        Spacer(Modifier.width(8.dp))
                        StatusPill("menulis", MaterialTheme.colorScheme.primary)
                    }
                }
                Spacer(Modifier.height(5.dp))
                if (message.isStreaming && message.content.isEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            "Kodex sedang berpikir…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    SelectionContainer {
                        MarkdownContent(
                            text = if (message.isStreaming) message.content + " ▍" else message.content,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                if (!message.isStreaming) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        IconButton(
                            onClick = { clipboard.setText(AnnotatedString(message.content)) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Rounded.ContentCopy,
                                contentDescription = "Salin jawaban",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        if (isLast) {
                            TextButton(
                                onClick = onRegenerate,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Ulangi", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolCard(
    message: ChatMessage,
    awaitingApproval: Boolean,
    onApproval: (Boolean) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val status = message.toolStatus.orEmpty()
    val tint: Color = when (status) {
        "pending" -> KodexPalette.Warning
        "running" -> KodexPalette.Info
        "success" -> KodexPalette.Success
        "rejected" -> scheme.onSurfaceVariant
        else -> scheme.error
    }
    val label = when (status) {
        "pending" -> "Perlu izin"
        "running" -> "Berjalan"
        "success" -> "Berhasil"
        "rejected" -> "Ditolak"
        else -> "Gagal"
    }
    val icon: ImageVector = when (status) {
        "pending" -> Icons.Rounded.HourglassTop
        "success" -> Icons.Rounded.CheckCircle
        "rejected" -> Icons.Rounded.Block
        else -> Icons.Rounded.ErrorOutline
    }

    var expanded by remember(message.id) { mutableStateOf(status == "pending") }
    val resultText = message.content.trim()
    val argsText = message.toolArgs.orEmpty().trim()
    val summary = when (status) {
        "pending" -> "Perlu persetujuan sebelum dijalankan."
        "running" -> "Sedang dijalankan…"
        else -> resultText.lineSequence().firstOrNull().orEmpty().ifBlank { "Selesai tanpa output." }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(17.dp),
        color = scheme.surfaceContainerLow,
        border = BorderStroke(
            1.dp,
            if (status == "pending") KodexPalette.Warning.copy(alpha = 0.45f) else scheme.outlineVariant
        )
    ) {
        Column(Modifier.padding(13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(tint.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (status == "running") {
                        CircularProgressIndicator(
                            modifier = Modifier.size(17.dp),
                            strokeWidth = 2.dp,
                            color = tint
                        )
                    } else {
                        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = message.toolName ?: "tool",
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = if (expanded) 3 else 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                StatusPill(text = label, tint = tint)
            }

            if (expanded) {
                if (argsText.isNotBlank() && argsText != "{}") {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "ARGUMEN",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                        color = scheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(5.dp))
                    Surface(
                        shape = RoundedCornerShape(11.dp),
                        color = scheme.surfaceContainer,
                        border = BorderStroke(1.dp, scheme.outlineVariant)
                    ) {
                        Text(
                            text = argsText.take(2600) + if (argsText.length > 2600) "\n…" else "",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            color = scheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp)
                                .horizontalScroll(rememberScrollState())
                        )
                    }
                }
                if (resultText.isNotBlank() && status != "pending" && status != "running") {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "HASIL",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                        color = scheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(5.dp))
                    Surface(
                        shape = RoundedCornerShape(11.dp),
                        color = scheme.surfaceContainer,
                        border = BorderStroke(1.dp, scheme.outlineVariant)
                    ) {
                        Text(
                            text = resultText.take(3600) + if (resultText.length > 3600) "\n…" else "",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            color = if (status == "error" || status == "rejected") scheme.error else scheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(9.dp))
            if (status == "pending" && awaitingApproval) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    OutlinedButton(
                        onClick = { onApproval(false) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(vertical = 9.dp)
                    ) {
                        Text("Tolak")
                    }
                    Button(
                        onClick = { onApproval(true) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        contentPadding = PaddingValues(vertical = 9.dp)
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Izinkan")
                    }
                }
            } else {
                TextButton(
                    onClick = { expanded = !expanded },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Icon(
                        if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        if (expanded) "Sembunyikan detail" else "Lihat detail",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}

@Composable
private fun ErrorMessage(
    message: ChatMessage,
    isLast: Boolean,
    onRegenerate: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.25f))
    ) {
        Column(Modifier.padding(13.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .padding(top = 1.dp)
                        .size(18.dp)
                )
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "Ada yang tidak beres",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        message.content,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
            if (isLast) {
                TextButton(
                    onClick = onRegenerate,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier
                        .padding(top = 4.dp, start = 20.dp)
                        .height(30.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Coba lagi", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun ChatComposer(
    draft: String,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    isRunning: Boolean,
    isWaitingApproval: Boolean
) {
    val scheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val canSend = draft.isNotBlank() && !isRunning

    Surface(color = scheme.background) {
        Column(Modifier.fillMaxWidth()) {
            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.7f))
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 9.dp, bottom = 9.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = scheme.surfaceContainerLow,
                    border = BorderStroke(
                        1.2.dp,
                        when {
                            isWaitingApproval -> KodexPalette.Warning.copy(alpha = 0.55f)
                            focused -> scheme.primary.copy(alpha = 0.65f)
                            else -> scheme.outlineVariant
                        }
                    )
                ) {
                    Column(Modifier.padding(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 6.dp)) {
                        BasicTextField(
                            value = draft,
                            onValueChange = onDraftChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp, max = 132.dp)
                                .padding(horizontal = 9.dp, vertical = 9.dp),
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 15.5.sp,
                                lineHeight = 23.sp,
                                color = scheme.onSurface
                            ),
                            cursorBrush = SolidColor(scheme.primary),
                            maxLines = 6,
                            interactionSource = interactionSource,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Sentences,
                                imeAction = ImeAction.Send
                            ),
                            keyboardActions = KeyboardActions(
                                onSend = { if (canSend) onSend() }
                            ),
                            decorationBox = { innerTextField ->
                                Box {
                                    if (draft.isEmpty()) {
                                        Text(
                                            text = "Tanya apa saja atau minta agent mengerjakan sesuatu…",
                                            style = MaterialTheme.typography.bodyLarge.copy(
                                                fontSize = 15.5.sp,
                                                lineHeight = 23.sp
                                            ),
                                            color = scheme.onSurfaceVariant.copy(alpha = 0.75f)
                                        )
                                    }
                                    innerTextField()
                                }
                            }
                        )
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = 5.dp, end = 1.dp, top = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val (statusLabel, statusTint, statusIcon) = when {
                                isWaitingApproval -> Triple("Menunggu izin", KodexPalette.Warning, Icons.Rounded.Lock)
                                isRunning -> Triple("Agent bekerja", scheme.primary, Icons.Rounded.AutoAwesome)
                                else -> Triple("Siap membantu", KodexPalette.Success, Icons.Rounded.CheckCircle)
                            }
                            StatusPill(statusLabel, statusTint, icon = statusIcon)
                            Spacer(Modifier.weight(1f))
                            Box(
                                Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            isRunning -> Brush.linearGradient(listOf(scheme.error, scheme.error))
                                            canSend -> Brush.linearGradient(listOf(scheme.primary, scheme.tertiary))
                                            else -> SolidColor(scheme.surfaceContainerHighest)
                                        }
                                    )
                                    .clickable(
                                        enabled = isRunning || canSend,
                                        onClick = { if (isRunning) onStop() else onSend() }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isRunning) Icons.Rounded.Stop else Icons.Rounded.ArrowUpward,
                                    contentDescription = if (isRunning) "Hentikan agent" else "Kirim pesan",
                                    tint = when {
                                        isRunning -> scheme.onError
                                        canSend -> scheme.onPrimary
                                        else -> scheme.onSurfaceVariant.copy(alpha = 0.5f)
                                    },
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
