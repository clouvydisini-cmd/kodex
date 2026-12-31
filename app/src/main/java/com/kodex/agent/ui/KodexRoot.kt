package com.kodex.agent.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kodex.agent.KodexTab
import com.kodex.agent.KodexUiState
import com.kodex.agent.KodexViewModel
import com.kodex.agent.data.Conversation
import com.kodex.agent.ui.components.StatusPill
import com.kodex.agent.ui.screens.ChatScreen
import com.kodex.agent.ui.screens.ConnectionsScreen
import com.kodex.agent.ui.screens.SettingsScreen
import com.kodex.agent.ui.screens.WorkspaceScreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun KodexRoot(viewModel: KodexViewModel) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var showHistory by remember { mutableStateOf(false) }

    LaunchedEffect(state.snackbar) {
        val message = state.snackbar
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.onSnackbarShown()
        }
    }

    if (showHistory) {
        HistorySheet(
            conversations = state.conversations,
            activeId = state.activeConversationId,
            running = state.isRunning,
            onDismiss = { showHistory = false },
            onSelect = {
                viewModel.selectConversation(it)
                showHistory = false
            },
            onDelete = { viewModel.deleteConversation(it) },
            onNew = {
                showHistory = false
                viewModel.newChat()
            }
        )
    }

    val imeHeight = WindowInsets.ime.getBottom(LocalDensity.current)
    val showBottomBar = imeHeight == 0

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                KodexBottomBar(
                    selected = state.tab,
                    onSelect = viewModel::setTab
                )
            }
        }
    ) { innerPadding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (state.tab) {
                KodexTab.Chat -> ChatScreen(
                    state = state,
                    onDraftChange = viewModel::updateDraft,
                    onSend = { viewModel.sendMessage(state.draft) },
                    onStop = viewModel::stopAgent,
                    onApproval = viewModel::resolveApproval,
                    onRegenerate = viewModel::regenerateLast,
                    onOpenHistory = { showHistory = true },
                    onNewChat = viewModel::newChat,
                    onOpenConnections = { viewModel.setTab(KodexTab.Connections) },
                    onSuggestion = viewModel::updateDraft
                )

                KodexTab.Workspace -> WorkspaceScreen(
                    state = state,
                    onWorkspaceTab = viewModel::setWorkspaceTab,
                    onRefresh = viewModel::refreshFiles,
                    onOpenFile = viewModel::openFile,
                    onCloseFile = viewModel::closeFile,
                    onContentChange = viewModel::updateFileContent,
                    onSaveFile = viewModel::saveFile,
                    onDeleteFile = viewModel::deleteSelectedFile,
                    onCreateFile = viewModel::createFile,
                    onRunTerminal = viewModel::runTerminal,
                    onClearTerminal = viewModel::clearTerminal
                )

                KodexTab.Connections -> ConnectionsScreen(
                    state = state,
                    onUpdateSettings = viewModel::updateSettings
                )

                KodexTab.Settings -> SettingsScreen(
                    state = state,
                    onUpdateSettings = viewModel::updateSettings,
                    onTestConnection = viewModel::testModelConnection
                )
            }
        }
    }
}

private data class TabItem(
    val tab: KodexTab,
    val icon: ImageVector,
    val selectedIcon: ImageVector
)

@Composable
private fun KodexBottomBar(selected: KodexTab, onSelect: (KodexTab) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val items = listOf(
        TabItem(KodexTab.Chat, Icons.Rounded.ChatBubbleOutline, Icons.Rounded.ChatBubble),
        TabItem(KodexTab.Workspace, Icons.Rounded.Terminal, Icons.Rounded.Terminal),
        TabItem(KodexTab.Connections, Icons.Rounded.Hub, Icons.Rounded.Hub),
        TabItem(KodexTab.Settings, Icons.Rounded.Tune, Icons.Rounded.Tune)
    )
    Column {
        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.75f))
        NavigationBar(
            containerColor = scheme.surfaceContainerLow,
            tonalElevation = 0.dp
        ) {
            items.forEach { item ->
                val isSelected = selected == item.tab
                NavigationBarItem(
                    selected = isSelected,
                    onClick = { onSelect(item.tab) },
                    icon = {
                        Icon(
                            imageVector = if (isSelected) item.selectedIcon else item.icon,
                            contentDescription = item.tab.title
                        )
                    },
                    label = {
                        Text(
                            item.tab.title,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                            )
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = scheme.primary,
                        selectedTextColor = scheme.primary,
                        indicatorColor = scheme.primary.copy(alpha = 0.13f),
                        unselectedIconColor = scheme.onSurfaceVariant,
                        unselectedTextColor = scheme.onSurfaceVariant
                    )
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HistorySheet(
    conversations: List<Conversation>,
    activeId: String?,
    running: Boolean,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
    onDelete: (String) -> Unit,
    onNew: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = scheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = scheme.outline) }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Riwayat",
                        style = MaterialTheme.typography.headlineSmall,
                        color = scheme.onSurface
                    )
                    Text(
                        "${conversations.size} percakapan tersimpan di perangkat",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = onNew,
                    enabled = !running,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.AddComment, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Baru")
                }
            }
            Spacer(Modifier.height(14.dp))

            if (conversations.isEmpty()) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 34.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        Modifier
                            .size(58.dp)
                            .background(scheme.primary.copy(alpha = 0.1f), RoundedCornerShape(18.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.History,
                            contentDescription = null,
                            tint = scheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Belum ada riwayat", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Mulai percakapan baru dan riwayatnya akan muncul di sini.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 480.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 6.dp)
                ) {
                    items(conversations, key = { it.id }) { conversation ->
                        val active = conversation.id == activeId
                        Surface(
                            onClick = { onSelect(conversation.id) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = if (active) scheme.primaryContainer.copy(alpha = 0.65f) else scheme.surfaceContainer,
                            border = BorderStroke(
                                1.dp,
                                if (active) scheme.primary.copy(alpha = 0.35f) else scheme.outlineVariant
                            )
                        ) {
                            Row(
                                Modifier.padding(start = 13.dp, end = 5.dp, top = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        conversation.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = scheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            "${conversation.messages.size} pesan · ${relativeTime(conversation.updatedAt)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = scheme.onSurfaceVariant
                                        )
                                        if (active) {
                                            Spacer(Modifier.width(7.dp))
                                            StatusPill("Aktif", scheme.primary)
                                        }
                                    }
                                }
                                IconButton(
                                    onClick = { onDelete(conversation.id) },
                                    enabled = !running,
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Hapus percakapan",
                                        tint = scheme.onSurfaceVariant.copy(alpha = if (running) 0.35f else 0.85f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun relativeTime(timestamp: Long): String {
    val diff = System.currentTimeMillis() - timestamp
    val minutes = diff / 60_000
    val hours = diff / 3_600_000
    val days = diff / 86_400_000
    return when {
        minutes < 1 -> "baru saja"
        minutes < 60 -> "$minutes menit lalu"
        hours < 24 -> "$hours jam lalu"
        days < 7 -> "$days hari lalu"
        else -> SimpleDateFormat("d MMM yyyy", Locale("id", "ID")).format(Date(timestamp))
    }
}
