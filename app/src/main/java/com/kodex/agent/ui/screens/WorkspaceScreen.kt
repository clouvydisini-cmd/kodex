package com.kodex.agent.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kodex.agent.KodexUiState
import com.kodex.agent.data.TerminalEntry
import com.kodex.agent.data.WorkspaceFile
import com.kodex.agent.ui.components.KodexCard
import com.kodex.agent.ui.components.ScreenHeader
import com.kodex.agent.ui.theme.KodexPalette

@Composable
fun WorkspaceScreen(
    state: KodexUiState,
    onWorkspaceTab: (Int) -> Unit,
    onRefresh: () -> Unit,
    onOpenFile: (String) -> Unit,
    onCloseFile: () -> Unit,
    onContentChange: (String) -> Unit,
    onSaveFile: () -> Unit,
    onDeleteFile: () -> Unit,
    onCreateFile: (String) -> Unit,
    onRunTerminal: (String) -> Unit,
    onClearTerminal: () -> Unit
) {
    if (state.selectedFile != null) {
        FileEditor(
            path = state.selectedFile,
            content = state.fileContent,
            dirty = state.fileDirty,
            onBack = onCloseFile,
            onContentChange = onContentChange,
            onSave = onSaveFile,
            onDelete = onDeleteFile
        )
        return
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(
            title = "Workspace",
            subtitle = "File privat aplikasi & terminal sandbox.",
            actions = {
                IconButton(onClick = onRefresh) {
                    Icon(
                        Icons.Rounded.Refresh,
                        contentDescription = "Muat ulang file",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        )
        WorkspaceTabs(selected = state.workspaceTab, onSelect = onWorkspaceTab)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (state.workspaceTab == 0) {
                FilesTab(
                    files = state.files,
                    onOpenFile = onOpenFile,
                    onCreateFile = onCreateFile
                )
            } else {
                TerminalTab(
                    entries = state.terminal,
                    running = state.terminalRunning,
                    onRun = onRunTerminal,
                    onClear = onClearTerminal
                )
            }
        }
    }
}

@Composable
private fun WorkspaceTabs(selected: Int, onSelect: (Int) -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            WorkspaceTabButton(
                label = "File",
                icon = Icons.Rounded.Description,
                selected = selected == 0,
                onClick = { onSelect(0) },
                modifier = Modifier.weight(1f)
            )
            WorkspaceTabButton(
                label = "Terminal",
                icon = Icons.Rounded.Terminal,
                selected = selected == 1,
                onClick = { onSelect(1) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun WorkspaceTabButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) scheme.primary else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
            modifier = Modifier.size(17.dp)
        )
        Spacer(Modifier.width(7.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) scheme.onPrimary else scheme.onSurfaceVariant
        )
    }
}

@Composable
private fun FilesTab(
    files: List<WorkspaceFile>,
    onOpenFile: (String) -> Unit,
    onCreateFile: (String) -> Unit
) {
    var showCreate by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme

    if (showCreate) {
        CreateFileDialog(
            onDismiss = { showCreate = false },
            onCreate = { path ->
                showCreate = false
                onCreateFile(path)
            }
        )
    }

    if (files.isEmpty()) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                Modifier
                    .size(76.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(scheme.primary.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.FolderOpen,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(36.dp)
                )
            }
            Spacer(Modifier.height(18.dp))
            Text(
                "Workspace masih kosong",
                style = MaterialTheme.typography.titleLarge,
                color = scheme.onSurface
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Buat file pertama, atau minta Kodex menulis code langsung dari tab Chat.",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = { showCreate = true },
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 11.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Buat file baru")
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        item {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "${files.size} file",
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant
                )
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = { showCreate = true },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("File baru", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        items(files, key = { it.path }) { file ->
            FileRow(file = file, onClick = { onOpenFile(file.path) })
        }
    }
}

private fun fileTint(path: String): Color {
    val ext = path.substringAfterLast('.', "").lowercase()
    return when (ext) {
        "kt", "kts", "java" -> Color(0xFFA78BFA)
        "js", "jsx", "ts", "tsx" -> Color(0xFFFACC15)
        "py" -> Color(0xFF60A5FA)
        "html", "css", "scss" -> Color(0xFFFB923C)
        "json", "yaml", "yml", "toml", "xml" -> Color(0xFF5EEAD4)
        "md", "txt" -> Color(0xFF94A3B8)
        "sh", "bash" -> Color(0xFF4ADE80)
        else -> Color(0xFF38BDF8)
    }
}

private fun fileBadge(path: String): String {
    val name = path.substringAfterLast('/')
    val ext = name.substringAfterLast('.', "").lowercase()
    return when (ext) {
        "kt", "kts" -> "KT"
        "java" -> "JV"
        "js", "jsx" -> "JS"
        "ts", "tsx" -> "TS"
        "py" -> "PY"
        "html" -> "<>"
        "css", "scss" -> "#"
        "json" -> "{}"
        "md" -> "MD"
        "sh", "bash" -> "\$"
        "yml", "yaml" -> "YML"
        "xml" -> "XML"
        "" -> "TXT"
        else -> ext.uppercase().take(3)
    }
}

@Composable
private fun FileRow(file: WorkspaceFile, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val name = file.path.substringAfterLast('/')
    val folder = file.path.substringBeforeLast('/', "").ifBlank { "root" }
    val tint = fileTint(file.path)

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = scheme.surfaceContainerLow,
        border = BorderStroke(1.dp, scheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tint.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    fileBadge(file.path),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = tint
                )
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    name,
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "$folder · ${formatBytes(file.size)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = scheme.onSurfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> String.format("%.1f KB", bytes / 1024.0)
    else -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
}

@Composable
private fun CreateFileDialog(onDismiss: () -> Unit, onCreate: (String) -> Unit) {
    var path by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = {
            Text("File baru", style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Column {
                Text(
                    "Tentukan nama dan folder file di workspace.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = path,
                    onValueChange = { path = it },
                    label = { Text("Path file") },
                    placeholder = { Text("src/index.js") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None)
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Gunakan '/' untuk membuat folder otomatis.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(path.trim()) },
                enabled = path.isNotBlank(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Buat")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
private fun FileEditor(
    path: String,
    content: String,
    dirty: Boolean,
    onBack: () -> Unit,
    onContentChange: (String) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    var showDelete by remember { mutableStateOf(false) }
    var showDiscard by remember { mutableStateOf(false) }

    fun attemptClose() {
        if (dirty) showDiscard = true else onBack()
    }

    BackHandler { attemptClose() }

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = scheme.surfaceContainerLow,
            icon = { Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = scheme.error) },
            title = { Text("Hapus file ini?") },
            text = {
                Text(
                    "$path akan dihapus permanen dari workspace.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDelete = false
                        onDelete()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.error, contentColor = scheme.onError),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Hapus") }
            },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text("Batal") } }
        )
    }

    if (showDiscard) {
        AlertDialog(
            onDismissRequest = { showDiscard = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = scheme.surfaceContainerLow,
            title = { Text("Buang perubahan?") },
            text = {
                Text(
                    "Perubahan pada $path belum disimpan.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDiscard = false
                        onBack()
                    },
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Buang") }
            },
            dismissButton = { TextButton(onClick = { showDiscard = false }) { Text("Batal") } }
        )
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { attemptClose() }) {
                Icon(Icons.Rounded.Close, contentDescription = "Tutup editor")
            }
            Column(Modifier.weight(1f)) {
                Text(
                    path.substringAfterLast('/'),
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (dirty) KodexPalette.Warning else KodexPalette.Success)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        if (dirty) "Belum disimpan · $path" else "Tersimpan · $path",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = { showDelete = true }) {
                Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = "Hapus file",
                    tint = scheme.onSurfaceVariant
                )
            }
            Button(
                onClick = onSave,
                enabled = dirty,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("Simpan")
            }
        }

        Surface(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 2.dp),
            shape = RoundedCornerShape(18.dp),
            color = scheme.surfaceContainerLow,
            border = BorderStroke(1.dp, scheme.outlineVariant)
        ) {
            Box(Modifier.fillMaxSize()) {
                if (content.isEmpty()) {
                    Text(
                        "// Mulai tulis code di sini…",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        color = scheme.onSurfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.padding(15.dp)
                    )
                }
                BasicTextField(
                    value = content,
                    onValueChange = onContentChange,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 13.dp, vertical = 12.dp),
                    textStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        lineHeight = 21.sp,
                        color = scheme.onSurface
                    ),
                    cursorBrush = SolidColor(scheme.primary),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None)
                )
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "${content.lineSequence().count()} baris · ${content.length} karakter",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant
            )
            Spacer(Modifier.weight(1f))
            Text(
                "Editor teks",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TerminalTab(
    entries: List<TerminalEntry>,
    running: Boolean,
    onRun: (String) -> Unit,
    onClear: () -> Unit
) {
    var input by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(entries.size, entries.lastOrNull()?.running, entries.lastOrNull()?.output?.length) {
        if (entries.isNotEmpty()) listState.animateScrollToItem(entries.lastIndex)
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 10.dp)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(20.dp),
            color = KodexPalette.TerminalBg,
            border = BorderStroke(1.dp, Color(0xFF1E293B))
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(Color(0xFFF87171)))
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.size(9.dp).clip(CircleShape).background(Color(0xFFFBBF24)))
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.size(9.dp).clip(CircleShape).background(Color(0xFF4ADE80)))
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "sandbox — /system/bin/sh",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = Color(0xFF94A3B8),
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    IconButton(
                        onClick = onClear,
                        enabled = !running && entries.isNotEmpty(),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            Icons.Rounded.DeleteSweep,
                            contentDescription = "Bersihkan terminal",
                            tint = Color(0xFF94A3B8).copy(alpha = if (running || entries.isEmpty()) 0.35f else 0.9f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                HorizontalDivider(color = Color(0xFF1E293B))
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(13.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    if (entries.isEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    "Kodex Terminal",
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = Color(0xFF5EEAD4)
                                )
                                Text(
                                    "Shell berjalan sebagai user aplikasi di folder workspace.\nIni sandbox privat aplikasi, bukan shell root perangkat.",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.5.sp,
                                    lineHeight = 18.sp,
                                    color = Color(0xFF94A3B8)
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Coba:  ls   ·   pwd   ·   echo halo   ·   cat namafile",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.5.sp,
                                    color = Color(0xFF64748B)
                                )
                            }
                        }
                    }
                    items(entries, key = { it.id }) { entry ->
                        TerminalEntryView(entry)
                    }
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(Color(0xFF0D141D))
                        .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(13.dp))
                        .padding(start = 11.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "\$",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = Color(0xFF5EEAD4)
                    )
                    Spacer(Modifier.width(8.dp))
                    BasicTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 10.dp),
                        singleLine = true,
                        textStyle = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.5.sp,
                            color = Color(0xFFE2E8F0)
                        ),
                        cursorBrush = SolidColor(Color(0xFF5EEAD4)),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            imeAction = ImeAction.Send
                        ),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                val command = input.trim()
                                if (command.isNotEmpty() && !running) {
                                    input = ""
                                    onRun(command)
                                }
                            }
                        ),
                        decorationBox = { inner ->
                            Box {
                                if (input.isEmpty()) {
                                    Text(
                                        if (running) "menunggu perintah selesai…" else "ketik perintah…",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.5.sp,
                                        color = Color(0xFF64748B)
                                    )
                                }
                                inner()
                            }
                        }
                    )
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(if (!running && input.isNotBlank()) Color(0xFF5EEAD4) else Color(0xFF1E293B))
                            .clickable(enabled = !running && input.isNotBlank()) {
                                val command = input.trim()
                                input = ""
                                onRun(command)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (running) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(15.dp),
                                strokeWidth = 2.dp,
                                color = Color(0xFF5EEAD4)
                            )
                        } else {
                            Icon(
                                Icons.Rounded.ArrowUpward,
                                contentDescription = "Jalankan perintah",
                                tint = if (input.isNotBlank()) Color(0xFF042F2E) else Color(0xFF64748B),
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TerminalEntryView(entry: TerminalEntry) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (entry.command != null) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    "\$",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.5.sp,
                    color = Color(0xFF5EEAD4)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    entry.command,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    color = Color(0xFFF1F5F9),
                    modifier = Modifier.weight(1f)
                )
            }
        }
        when {
            entry.running -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.padding(start = 2.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(12.dp),
                    strokeWidth = 1.8.dp,
                    color = Color(0xFF5EEAD4)
                )
                Text(
                    "menjalankan…",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.5.sp,
                    color = Color(0xFF94A3B8)
                )
            }
            entry.output.isNotBlank() -> Text(
                text = entry.output,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.5.sp,
                lineHeight = 18.sp,
                color = if (entry.isError) Color(0xFFFCA5A5) else Color(0xFFCBD5E1),
                modifier = Modifier.padding(start = 2.dp)
            )
        }
    }
}
