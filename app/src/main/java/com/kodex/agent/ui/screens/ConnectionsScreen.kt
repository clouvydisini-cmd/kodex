package com.kodex.agent.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kodex.agent.KodexUiState
import com.kodex.agent.data.AppSettings
import com.kodex.agent.data.KodexJson
import com.kodex.agent.data.PluginConfig
import com.kodex.agent.data.SshProfile
import com.kodex.agent.data.newId
import com.kodex.agent.ui.components.InfoBanner
import com.kodex.agent.ui.components.ScreenHeader
import com.kodex.agent.ui.components.SectionLabel
import com.kodex.agent.ui.components.StatusPill
import com.kodex.agent.ui.theme.KodexPalette

private sealed interface ConnDialog {
    data object GitHub : ConnDialog
    data object Vercel : ConnDialog
    data object Supabase : ConnDialog
    data object SshList : ConnDialog
    data class SshEdit(val profile: SshProfile, val isNew: Boolean) : ConnDialog
    data object PluginList : ConnDialog
    data class PluginEdit(val plugin: PluginConfig, val isNew: Boolean) : ConnDialog
}

@Composable
fun ConnectionsScreen(
    state: KodexUiState,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit
) {
    var dialog by remember { mutableStateOf<ConnDialog?>(null) }
    val settings = state.settings
    val scheme = MaterialTheme.colorScheme

    when (val current = dialog) {
        ConnDialog.GitHub -> GitHubDialog(
            token = settings.githubToken,
            username = settings.githubUsername,
            onDismiss = { dialog = null },
            onSave = { token, username ->
                onUpdateSettings {
                    it.copy(
                        githubToken = token.trim(),
                        githubUsername = username.trim().removePrefix("@")
                    )
                }
                dialog = null
            }
        )

        ConnDialog.Vercel -> TokenDialog(
            title = "Vercel",
            description = "Hubungkan akun Vercel untuk melihat project dan deployment lewat REST API.",
            token = settings.vercelToken,
            placeholder = "Token Vercel…",
            onDismiss = { dialog = null },
            onSave = { token ->
                onUpdateSettings { it.copy(vercelToken = token.trim()) }
                dialog = null
            }
        )

        ConnDialog.Supabase -> TokenDialog(
            title = "Supabase",
            description = "Gunakan Personal Access Token Supabase untuk melihat project dan menjalankan SQL lewat Management API.",
            token = settings.supabaseToken,
            placeholder = "sbp_…",
            onDismiss = { dialog = null },
            onSave = { token ->
                onUpdateSettings { it.copy(supabaseToken = token.trim()) }
                dialog = null
            }
        )

        ConnDialog.SshList -> SshListDialog(
            profiles = settings.sshProfiles,
            onDismiss = { dialog = null },
            onAdd = { dialog = ConnDialog.SshEdit(SshProfile(), isNew = true) },
            onEdit = { dialog = ConnDialog.SshEdit(it, isNew = false) }
        )

        is ConnDialog.SshEdit -> SshEditorDialog(
            initial = current.profile,
            isNew = current.isNew,
            onDismiss = { dialog = ConnDialog.SshList },
            onSave = { profile ->
                onUpdateSettings { currentSettings ->
                    val list = if (current.isNew) currentSettings.sshProfiles + profile
                    else currentSettings.sshProfiles.map { if (it.id == profile.id) profile else it }
                    currentSettings.copy(sshProfiles = list)
                }
                dialog = ConnDialog.SshList
            },
            onDelete = {
                onUpdateSettings { currentSettings ->
                    currentSettings.copy(sshProfiles = currentSettings.sshProfiles.filterNot { it.id == current.profile.id })
                }
                dialog = ConnDialog.SshList
            }
        )

        ConnDialog.PluginList -> PluginListDialog(
            plugins = settings.plugins,
            onDismiss = { dialog = null },
            onAdd = { dialog = ConnDialog.PluginEdit(PluginConfig(), isNew = true) },
            onEdit = { dialog = ConnDialog.PluginEdit(it, isNew = false) },
            onToggle = { plugin, enabled ->
                onUpdateSettings { currentSettings ->
                    currentSettings.copy(plugins = currentSettings.plugins.map {
                        if (it.id == plugin.id) it.copy(enabled = enabled) else it
                    })
                }
            }
        )

        is ConnDialog.PluginEdit -> PluginEditorDialog(
            initial = current.plugin,
            isNew = current.isNew,
            onDismiss = { dialog = ConnDialog.PluginList },
            onSave = { plugin ->
                onUpdateSettings { currentSettings ->
                    val list = if (current.isNew) currentSettings.plugins + plugin
                    else currentSettings.plugins.map { if (it.id == plugin.id) plugin else it }
                    currentSettings.copy(plugins = list)
                }
                dialog = ConnDialog.PluginList
            },
            onDelete = {
                onUpdateSettings { currentSettings ->
                    currentSettings.copy(plugins = currentSettings.plugins.filterNot { it.id == current.plugin.id })
                }
                dialog = ConnDialog.PluginList
            }
        )

        null -> Unit
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp)
    ) {
        item {
            ScreenHeader(
                title = "Koneksi",
                subtitle = "Tool yang bisa dipakai agent, langsung dari HP."
            )
        }
        item {
            InfoBanner(
                text = "Token dan kredensial disimpan terenkripsi di perangkat ini dan tidak ditampilkan ke model. Agent hanya memakai tool yang kamu hubungkan.",
                icon = Icons.Rounded.Shield,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
        }

        item { SectionLabel("Integrasi", Modifier.padding(start = 20.dp, top = 16.dp)) }
        item {
            Column(
                Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                IntegrationCard(
                    icon = Icons.Rounded.Code,
                    tint = KodexPalette.Violet,
                    title = "GitHub",
                    description = "Baca/tulis repo, issue, dan REST API.",
                    connected = settings.githubToken.isNotBlank(),
                    statusText = if (settings.githubToken.isNotBlank()) {
                        settings.githubUsername.takeIf { it.isNotBlank() }?.let { "@$it" } ?: "Terhubung"
                    } else "Belum diatur",
                    onClick = { dialog = ConnDialog.GitHub }
                )
                IntegrationCard(
                    icon = Icons.Rounded.CloudUpload,
                    tint = KodexPalette.Info,
                    title = "Vercel",
                    description = "Lihat project dan status deployment.",
                    connected = settings.vercelToken.isNotBlank(),
                    statusText = if (settings.vercelToken.isNotBlank()) "Terhubung" else "Belum diatur",
                    onClick = { dialog = ConnDialog.Vercel }
                )
                IntegrationCard(
                    icon = Icons.Rounded.Storage,
                    tint = KodexPalette.Success,
                    title = "Supabase",
                    description = "List project dan jalankan SQL.",
                    connected = settings.supabaseToken.isNotBlank(),
                    statusText = if (settings.supabaseToken.isNotBlank()) "Terhubung" else "Belum diatur",
                    onClick = { dialog = ConnDialog.Supabase }
                )
            }
        }

        item { SectionLabel("Server", Modifier.padding(start = 20.dp, top = 18.dp)) }
        item {
            Box(Modifier.padding(horizontal = 20.dp)) {
                IntegrationCard(
                    icon = Icons.Rounded.Dns,
                    tint = KodexPalette.Warning,
                    title = "SSH / VPS",
                    description = "Jalankan perintah dan transfer file via SFTP.",
                    connected = settings.sshProfiles.isNotEmpty(),
                    statusText = if (settings.sshProfiles.isEmpty()) "Belum ada server"
                    else "${settings.sshProfiles.size} server",
                    onClick = { dialog = ConnDialog.SshList }
                )
            }
        }

        item { SectionLabel("Ekstensi", Modifier.padding(start = 20.dp, top = 18.dp)) }
        item {
            Box(Modifier.padding(horizontal = 20.dp)) {
                IntegrationCard(
                    icon = Icons.Rounded.Extension,
                    tint = KodexPalette.Cyan,
                    title = "Plugin kustom",
                    description = "Ubah API HTTP apa pun menjadi tool agent.",
                    connected = settings.plugins.any { it.enabled },
                    statusText = if (settings.plugins.isEmpty()) "Belum ada plugin"
                    else "${settings.plugins.count { it.enabled }} dari ${settings.plugins.size} aktif",
                    onClick = { dialog = ConnDialog.PluginList }
                )
            }
        }

        item {
            Text(
                text = "Cara cepat: GitHub → Settings → Developer settings → Personal access tokens. Vercel dan Supabase → Account Settings → Tokens.",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 8.dp)
            )
        }
    }
}

@Composable
private fun IntegrationCard(
    icon: ImageVector,
    tint: Color,
    title: String,
    description: String,
    connected: Boolean,
    statusText: String,
    onClick: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = scheme.surfaceContainerLow,
        border = BorderStroke(1.dp, scheme.outlineVariant)
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(tint.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface
                    )
                    Spacer(Modifier.width(8.dp))
                    StatusPill(
                        text = statusText,
                        tint = if (connected) KodexPalette.Success else scheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(6.dp))
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = scheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun FullScreenDialog(
    title: String,
    subtitle: String? = null,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .imePadding()
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, end = 16.dp, top = 6.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Tutup")
                    }
                    Spacer(Modifier.width(2.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            title,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    content = content
                )
            }
        }
    }
}

@Composable
private fun FormLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(bottom = 6.dp, start = 2.dp)
    )
}

@Composable
private fun FormHint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp, start = 2.dp, bottom = 6.dp)
    )
}

@Composable
private fun PasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String = "",
    modifier: Modifier = Modifier
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text(label) },
        placeholder = { if (placeholder.isNotBlank()) Text(placeholder) },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            keyboardType = KeyboardType.Password
        ),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = if (visible) "Sembunyikan" else "Tampilkan",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    )
}

@Composable
private fun GitHubDialog(
    token: String,
    username: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var tokenValue by remember { mutableStateOf(token) }
    var usernameValue by remember { mutableStateOf(username) }
    FullScreenDialog(
        title = "Hubungkan GitHub",
        subtitle = "Akses repo, issue, dan API GitHub.",
        onDismiss = onDismiss
    ) {
        InfoBanner(
            text = "Gunakan fine-grained personal access token. Untuk repo, aktifkan izin Contents (read/write), Issues, dan Metadata. Token disimpan terenkripsi di perangkat.",
            icon = Icons.Rounded.Key
        )
        Spacer(Modifier.height(18.dp))
        FormLabel("Personal Access Token")
        PasswordField(
            value = tokenValue,
            onValueChange = { tokenValue = it },
            label = "Token GitHub",
            placeholder = "github_pat_… atau ghp_…"
        )
        FormHint("Kosongkan lalu simpan untuk memutuskan koneksi.")
        Spacer(Modifier.height(10.dp))
        FormLabel("Username GitHub (opsional)")
        OutlinedTextField(
            value = usernameValue,
            onValueChange = { usernameValue = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("nama-user") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
            supportingText = { Text("Dipakai saat agent menyebut nama repo tanpa owner.") }
        )
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = { onSave(tokenValue, usernameValue) },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(15.dp)
        ) {
            Text("Simpan koneksi")
        }
        if (token.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            TextButton(
                onClick = { onSave("", "") },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Putuskan GitHub", color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun TokenDialog(
    title: String,
    description: String,
    token: String,
    placeholder: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var value by remember { mutableStateOf(token) }
    FullScreenDialog(
        title = "Hubungkan $title",
        subtitle = "Token disimpan terenkripsi di perangkat.",
        onDismiss = onDismiss
    ) {
        InfoBanner(text = description, icon = Icons.Rounded.Key)
        Spacer(Modifier.height(18.dp))
        FormLabel("Access Token")
        PasswordField(
            value = value,
            onValueChange = { value = it },
            label = "Token $title",
            placeholder = placeholder
        )
        FormHint("Kosongkan lalu simpan untuk memutuskan koneksi.")
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = { onSave(value) },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(15.dp)
        ) { Text("Simpan koneksi") }
        if (token.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            TextButton(
                onClick = { onSave("") },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Putuskan $title", color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun SshListDialog(
    profiles: List<SshProfile>,
    onDismiss: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (SshProfile) -> Unit
) {
    FullScreenDialog(
        title = "SSH / VPS",
        subtitle = "${profiles.size} koneksi tersimpan",
        onDismiss = onDismiss
    ) {
        InfoBanner(
            text = "Agent bisa menjalankan perintah dan membaca/menulis file lewat SFTP. Gunakan akun dengan hak minimum yang kamu butuhkan.",
            icon = Icons.Rounded.Dns
        )
        Spacer(Modifier.height(16.dp))
        if (profiles.isEmpty()) {
            Column(
                Modifier.fillMaxWidth().padding(vertical = 38.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    Modifier
                        .size(66.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Dns,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(31.dp)
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text("Belum ada server", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Tambahkan VPS atau server SSH agar agent bisa mengoperasikannya.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 18.dp)
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                profiles.forEach { profile ->
                    Surface(
                        onClick = { onEdit(profile) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(KodexPalette.Warning.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.Dns,
                                    contentDescription = null,
                                    tint = KodexPalette.Warning,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(Modifier.width(11.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    profile.name.ifBlank { profile.host },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${profile.username}@${profile.host}:${profile.port} · ${if (profile.authType == "key") "private key" else "password"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Button(
            onClick = onAdd,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(15.dp)
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Tambah server")
        }
    }
}

@Composable
private fun SshEditorDialog(
    initial: SshProfile,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (SshProfile) -> Unit,
    onDelete: () -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var host by remember { mutableStateOf(initial.host) }
    var port by remember { mutableStateOf(initial.port.toString()) }
    var username by remember { mutableStateOf(initial.username) }
    var authType by remember { mutableStateOf(initial.authType.ifBlank { "password" }) }
    var password by remember { mutableStateOf(initial.password) }
    var privateKey by remember { mutableStateOf(initial.privateKey) }
    var passphrase by remember { mutableStateOf(initial.passphrase) }
    var confirmDelete by remember { mutableStateOf(false) }

    val portNumber = port.toIntOrNull()
    val valid = name.isNotBlank() && host.isNotBlank() && username.isNotBlank() &&
        portNumber != null && portNumber in 1..65535 &&
        (if (authType == "key") privateKey.isNotBlank() else password.isNotBlank())

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Hapus koneksi SSH?") },
            text = {
                Text(
                    "${name.ifBlank { host }} akan dihapus dari perangkat.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) { Text("Hapus") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Batal") } }
        )
    }

    FullScreenDialog(
        title = if (isNew) "Tambah server SSH" else "Edit server SSH",
        subtitle = if (isNew) "Kredensial tersimpan lokal dan terenkripsi." else initial.host,
        onDismiss = onDismiss
    ) {
        FormLabel("Nama koneksi")
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("VPS Produksi") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp)
        )
        FormHint("Nama ini dipakai agent saat memilih server, misalnya 'vps-produksi'.")
        Spacer(Modifier.height(10.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                FormLabel("Host / IP")
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("203.0.113.10") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None)
                )
            }
            Column(Modifier.width(96.dp)) {
                FormLabel("Port")
                OutlinedTextField(
                    value = port,
                    onValueChange = { value -> port = value.filter { it.isDigit() }.take(5) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            }
        }
        Spacer(Modifier.height(10.dp))

        FormLabel("Username")
        OutlinedTextField(
            value = username,
            onValueChange = { username = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("root atau deploy") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None)
        )
        Spacer(Modifier.height(14.dp))

        FormLabel("Metode autentikasi")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = authType == "password",
                onClick = { authType = "password" },
                label = { Text("Password") },
                shape = RoundedCornerShape(12.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
            FilterChip(
                selected = authType == "key",
                onClick = { authType = "key" },
                label = { Text("Private key") },
                shape = RoundedCornerShape(12.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
        }
        Spacer(Modifier.height(10.dp))

        if (authType == "password") {
            FormLabel("Password SSH")
            PasswordField(
                value = password,
                onValueChange = { password = it },
                label = "Password"
            )
        } else {
            FormLabel("Private key (OpenSSH / PEM)")
            OutlinedTextField(
                value = privateKey,
                onValueChange = { privateKey = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("-----BEGIN OPENSSH PRIVATE KEY-----") },
                minLines = 5,
                maxLines = 11,
                textStyle = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.5.sp,
                    lineHeight = 17.sp
                ),
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None)
            )
            Spacer(Modifier.height(10.dp))
            FormLabel("Passphrase (opsional)")
            PasswordField(
                value = passphrase,
                onValueChange = { passphrase = it },
                label = "Passphrase private key"
            )
        }

        Spacer(Modifier.height(16.dp))
        InfoBanner(
            text = "Host key server tidak diverifikasi otomatis. Sambungkan hanya ke server yang kamu percaya, dan jangan pakai akun root untuk tugas sehari-hari.",
            icon = Icons.Rounded.WarningAmber,
            tint = KodexPalette.Warning
        )
        Spacer(Modifier.height(18.dp))

        Button(
            onClick = {
                onSave(
                    initial.copy(
                        name = name.trim(),
                        host = host.trim(),
                        port = portNumber ?: 22,
                        username = username.trim(),
                        authType = authType,
                        password = password,
                        privateKey = privateKey.trim(),
                        passphrase = passphrase
                    )
                )
            },
            enabled = valid,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(15.dp)
        ) { Text("Simpan server") }

        if (!isNew) {
            Spacer(Modifier.height(8.dp))
            TextButton(
                onClick = { confirmDelete = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(5.dp))
                Text("Hapus koneksi", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun PluginListDialog(
    plugins: List<PluginConfig>,
    onDismiss: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (PluginConfig) -> Unit,
    onToggle: (PluginConfig, Boolean) -> Unit
) {
    FullScreenDialog(
        title = "Plugin kustom",
        subtitle = "${plugins.size} plugin terdaftar",
        onDismiss = onDismiss
    ) {
        InfoBanner(
            text = "Plugin mengubah endpoint HTTP menjadi tool yang bisa dipanggil agent. Cocok untuk API internal, webhook, atau layanan lain di luar integrasi bawaan.",
            icon = Icons.Rounded.Extension
        )
        Spacer(Modifier.height(16.dp))
        if (plugins.isEmpty()) {
            Column(
                Modifier.fillMaxWidth().padding(vertical = 38.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    Modifier
                        .size(66.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.11f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Extension,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(31.dp)
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text("Belum ada plugin", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Tambahkan endpoint API pertamamu untuk memperluas kemampuan agent.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 18.dp)
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                plugins.forEach { plugin ->
                    Surface(
                        onClick = { onEdit(plugin) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            Modifier.padding(start = 14.dp, end = 8.dp, top = 11.dp, bottom = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    plugin.name.ifBlank { "Tanpa nama" },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "${plugin.method} · ${plugin.url}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Switch(
                                checked = plugin.enabled,
                                onCheckedChange = { onToggle(plugin, it) }
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Button(
            onClick = onAdd,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(15.dp)
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Tambah plugin")
        }
    }
}

@Composable
private fun PluginEditorDialog(
    initial: PluginConfig,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (PluginConfig) -> Unit,
    onDelete: () -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var description by remember { mutableStateOf(initial.description) }
    var method by remember { mutableStateOf(initial.method.ifBlank { "POST" }) }
    var url by remember { mutableStateOf(initial.url) }
    var headersJson by remember { mutableStateOf(initial.headersJson.ifBlank { "{}" }) }
    var enabled by remember { mutableStateOf(initial.enabled) }
    var confirmDelete by remember { mutableStateOf(false) }

    val headersValid = runCatching {
        KodexJson.parseToJsonElement(headersJson.ifBlank { "{}" })
    }.getOrNull() is kotlinx.serialization.json.JsonObject
    val urlValid = url.trim().startsWith("http://") || url.trim().startsWith("https://")
    val valid = name.isNotBlank() && description.isNotBlank() && urlValid && headersValid

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Hapus plugin?") },
            text = {
                Text(
                    "Plugin '${name.ifBlank { "ini" }}' akan dihapus dan tool-nya tidak bisa dipakai agent.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) { Text("Hapus") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Batal") } }
        )
    }

    FullScreenDialog(
        title = if (isNew) "Tambah plugin" else "Edit plugin",
        subtitle = "Endpoint HTTP menjadi tool agent.",
        onDismiss = onDismiss
    ) {
        InfoBanner(
            text = "Agent memanggil tool bernama plugin_${PluginConfig(name = name, id = initial.id).slug()}. Argumen dikirim sebagai JSON body (POST/PUT/PATCH) atau query string (GET).",
            icon = Icons.Rounded.Extension
        )
        Spacer(Modifier.height(16.dp))

        FormLabel("Nama plugin")
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Cek Status Order") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp)
        )
        FormHint("Nama ini menjadi nama tool untuk agent.")
        Spacer(Modifier.height(10.dp))

        FormLabel("Deskripsi untuk agent")
        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Ambil status order berdasarkan order_id.") },
            minLines = 2,
            maxLines = 4,
            shape = RoundedCornerShape(14.dp)
        )
        Spacer(Modifier.height(12.dp))

        FormLabel("HTTP method")
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("GET", "POST", "PUT", "PATCH", "DELETE").forEach { item ->
                FilterChip(
                    selected = method == item,
                    onClick = { method = item },
                    label = { Text(item, fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                    shape = RoundedCornerShape(11.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
            }
        }
        Spacer(Modifier.height(10.dp))

        FormLabel("URL endpoint")
        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("https://api.example.com/orders") },
            singleLine = true,
            isError = url.isNotBlank() && !urlValid,
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                keyboardType = KeyboardType.Uri
            ),
            supportingText = {
                if (url.isNotBlank() && !urlValid) Text("URL harus diawali http:// atau https://")
            }
        )
        Spacer(Modifier.height(10.dp))

        FormLabel("Headers (JSON)")
        OutlinedTextField(
            value = headersJson,
            onValueChange = { headersJson = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("{\"Authorization\":\"Bearer ...\"}") },
            minLines = 3,
            maxLines = 6,
            isError = !headersValid,
            textStyle = MaterialTheme.typography.bodySmall.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 18.sp
            ),
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
            supportingText = {
                Text(if (headersValid) "Objek JSON berisi header opsional." else "Headers harus berupa objek JSON yang valid.")
            }
        )
        Spacer(Modifier.height(8.dp))

        Surface(
            shape = RoundedCornerShape(15.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Aktifkan plugin", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Tool langsung tersedia untuk agent.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = enabled, onCheckedChange = { enabled = it })
            }
        }
        Spacer(Modifier.height(18.dp))

        Button(
            onClick = {
                onSave(
                    initial.copy(
                        name = name.trim(),
                        description = description.trim(),
                        method = method,
                        url = url.trim(),
                        headersJson = headersJson.trim().ifBlank { "{}" },
                        enabled = enabled
                    )
                )
            },
            enabled = valid,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(15.dp)
        ) { Text("Simpan plugin") }

        if (!isNew) {
            Spacer(Modifier.height(8.dp))
            TextButton(
                onClick = { confirmDelete = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(5.dp))
                Text("Hapus plugin", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
