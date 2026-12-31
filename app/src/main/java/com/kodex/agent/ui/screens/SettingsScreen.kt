package com.kodex.agent.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Article
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kodex.agent.ConnectionTestState
import com.kodex.agent.KodexUiState
import com.kodex.agent.data.AppSettings
import com.kodex.agent.data.DEFAULT_SYSTEM_PROMPT
import com.kodex.agent.ui.components.InfoBanner
import com.kodex.agent.ui.components.KodexCard
import com.kodex.agent.ui.components.KodexLogo
import com.kodex.agent.ui.components.ScreenHeader
import com.kodex.agent.ui.components.SectionLabel
import com.kodex.agent.ui.components.StatusPill
import com.kodex.agent.ui.theme.KodexPalette
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    state: KodexUiState,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onTestConnection: () -> Unit
) {
    val settings = state.settings
    val scheme = MaterialTheme.colorScheme
    var editPrompt by remember { mutableStateOf(false) }

    if (editPrompt) {
        PromptEditorDialog(
            prompt = settings.systemPrompt,
            onDismiss = { editPrompt = false },
            onSave = { value ->
                onUpdateSettings { it.copy(systemPrompt = value) }
                editPrompt = false
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 34.dp)
    ) {
        item {
            ScreenHeader(
                title = "Setelan",
                subtitle = "Model, perilaku agent, dan tampilan."
            )
        }

        item { SectionLabel("Model AI", Modifier.padding(start = 20.dp, top = 6.dp)) }
        item {
            KodexCard(
                modifier = Modifier.padding(horizontal = 20.dp),
                contentPadding = PaddingValues(16.dp)
            ) {
                FormFieldLabel("Base URL")
                OutlinedTextField(
                    value = settings.baseUrl,
                    onValueChange = { value -> onUpdateSettings { it.copy(baseUrl = value.trim()) } },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("https://…/v1") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        keyboardType = KeyboardType.Uri
                    ),
                    supportingText = { Text("OpenAI-compatible. Aplikasi menambahkan /chat/completions otomatis.") }
                )
                Spacer(Modifier.height(8.dp))

                FormFieldLabel("API Key")
                var showKey by remember { mutableStateOf(false) }
                OutlinedTextField(
                    value = settings.apiKey,
                    onValueChange = { value -> onUpdateSettings { it.copy(apiKey = value) } },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("no-key") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        keyboardType = KeyboardType.Password
                    ),
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showKey) "Sembunyikan" else "Tampilkan",
                                tint = scheme.onSurfaceVariant
                            )
                        }
                    },
                    supportingText = { Text("Gateway MALZAI publik memakai 'no-key'. Isi jika memakai provider lain.") }
                )
                Spacer(Modifier.height(8.dp))

                FormFieldLabel("Model")
                OutlinedTextField(
                    value = settings.model,
                    onValueChange = { value -> onUpdateSettings { it.copy(model = value.trim()) } },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("deepseek-v4.1-flash-1017") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None)
                )
                val models = state.connectionTest.result?.models.orEmpty()
                if (models.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        models.take(4).forEach { availableModel ->
                            FilterChip(
                                selected = settings.model == availableModel,
                                onClick = { onUpdateSettings { it.copy(model = availableModel) } },
                                label = {
                                    Text(
                                        availableModel,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = scheme.primaryContainer,
                                    selectedLabelColor = scheme.onPrimaryContainer
                                )
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                ConnectionTester(
                    testState = state.connectionTest,
                    onTest = onTestConnection
                )

                Spacer(Modifier.height(16.dp))
                HorizontalDivider(color = scheme.outlineVariant)
                Spacer(Modifier.height(14.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Temperature", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Rendah = fokus dan konsisten; tinggi = lebih eksploratif.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                    StatusPill(
                        text = String.format("%.2f", settings.temperature),
                        tint = scheme.primary
                    )
                }
                Slider(
                    value = settings.temperature.coerceIn(0f, 1.2f),
                    onValueChange = { value -> onUpdateSettings { it.copy(temperature = value) } },
                    valueRange = 0f..1.2f,
                    steps = 11
                )

                Spacer(Modifier.height(4.dp))
                ToggleRow(
                    title = "Streaming respons",
                    description = "Tampilkan jawaban token demi token saat model menulis.",
                    checked = settings.streaming,
                    onCheckedChange = { value -> onUpdateSettings { it.copy(streaming = value) } }
                )
                HorizontalDivider(color = scheme.outlineVariant, modifier = Modifier.padding(vertical = 12.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Max output tokens", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Batas panjang satu respons model.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                    StatusPill(text = settings.maxTokens.toString(), tint = scheme.tertiary)
                }
                Slider(
                    value = settings.maxTokens.coerceIn(512, 8192).toFloat(),
                    onValueChange = { value ->
                        val snapped = (value / 256f).roundToInt().coerceIn(512, 8192)
                        onUpdateSettings { it.copy(maxTokens = snapped) }
                    },
                    valueRange = 512f..8192f,
                    steps = 29
                )
            }
        }

        item { SectionLabel("Perilaku Agent", Modifier.padding(start = 20.dp, top = 18.dp)) }
        item {
            KodexCard(
                modifier = Modifier.padding(horizontal = 20.dp),
                contentPadding = PaddingValues(16.dp)
            ) {
                ToggleRow(
                    title = "Auto-approve tool",
                    description = "Agent menjalankan tool tanpa meminta izin. Aktifkan hanya untuk tugas yang kamu percaya penuh.",
                    checked = settings.autoApproveTools,
                    onCheckedChange = { value -> onUpdateSettings { it.copy(autoApproveTools = value) } }
                )
                if (settings.autoApproveTools) {
                    Spacer(Modifier.height(10.dp))
                    InfoBanner(
                        text = "Mode otonom aktif: perintah terminal dan SSH bisa berjalan tanpa konfirmasi. Token tetap tidak pernah dikirim ke model.",
                        icon = Icons.Rounded.WarningAmber,
                        tint = KodexPalette.Warning
                    )
                }
                HorizontalDivider(color = scheme.outlineVariant, modifier = Modifier.padding(vertical = 14.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Max langkah agent", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Batas panggilan model/tool dalam satu tugas.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                    StatusPill(text = "${settings.maxSteps} langkah", tint = scheme.primary)
                }
                Slider(
                    value = settings.maxSteps.coerceIn(2, 30).toFloat(),
                    onValueChange = { value ->
                        onUpdateSettings { it.copy(maxSteps = value.roundToInt().coerceIn(2, 30)) }
                    },
                    valueRange = 2f..30f,
                    steps = 13
                )
            }
        }

        item { SectionLabel("System Prompt", Modifier.padding(start = 20.dp, top = 18.dp)) }
        item {
            val isDefault = settings.systemPrompt.trim() == DEFAULT_SYSTEM_PROMPT.trim()
            KodexCard(
                modifier = Modifier.padding(horizontal = 20.dp),
                onClick = { editPrompt = true },
                contentPadding = PaddingValues(15.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(scheme.tertiary.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Article,
                            contentDescription = null,
                            tint = scheme.tertiary,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Kepribadian & aturan agent",
                                style = MaterialTheme.typography.titleSmall,
                                color = scheme.onSurface
                            )
                            Spacer(Modifier.width(8.dp))
                            StatusPill(
                                text = if (isDefault) "Default" else "Kustom",
                                tint = if (isDefault) scheme.primary else KodexPalette.Violet
                            )
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            settings.systemPrompt.replace("\n", " ").take(125) + "…",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "Protokol tool dan daftar tool selalu ditambahkan otomatis di belakang prompt ini.",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant
                )
            }
        }

        item { SectionLabel("Tampilan", Modifier.padding(start = 20.dp, top = 18.dp)) }
        item {
            KodexCard(
                modifier = Modifier.padding(horizontal = 20.dp),
                contentPadding = PaddingValues(16.dp)
            ) {
                Text("Tema aplikasi", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(3.dp))
                Text(
                    "Ikuti sistem atau pilih tampilan terang/gelap.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "system" to "Sistem",
                        "light" to "Terang",
                        "dark" to "Gelap"
                    ).forEach { (mode, label) ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { onUpdateSettings { it.copy(themeMode = mode) } },
                            label = { Text(label) },
                            shape = RoundedCornerShape(11.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = scheme.primaryContainer,
                                selectedLabelColor = scheme.onPrimaryContainer
                            )
                        )
                    }
                }
            }
        }

        item { SectionLabel("Tentang", Modifier.padding(start = 20.dp, top = 18.dp)) }
        item {
            KodexCard(
                modifier = Modifier.padding(horizontal = 20.dp),
                contentPadding = PaddingValues(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    KodexLogo(size = 44.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Kodex", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Versi 1.0.0 · AI coding agent untuk Android",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                    StatusPill("Local-first", scheme.primary, icon = Icons.Rounded.Shield)
                }
                HorizontalDivider(color = scheme.outlineVariant, modifier = Modifier.padding(vertical = 14.dp))
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Kredensial tersimpan terenkripsi di perangkat. Chat dan workspace tersimpan lokal. Shell berjalan di sandbox privat aplikasi, bukan root perangkat.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            Text(
                "Dibuat untuk developer yang bergerak cepat.",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant.copy(alpha = 0.75f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 22.dp, bottom = 8.dp)
            )
        }
    }
}

@Composable
private fun FormFieldLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(bottom = 6.dp, start = 2.dp)
    )
}

@Composable
private fun ConnectionTester(
    testState: ConnectionTestState,
    onTest: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Button(
        onClick = onTest,
        enabled = !testState.loading,
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 11.dp)
    ) {
        if (testState.loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = scheme.onPrimary
            )
            Spacer(Modifier.width(8.dp))
            Text("Menguji koneksi…")
        } else {
            Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
            Text("Tes koneksi model")
        }
    }
    val result = testState.result
    if (result != null) {
        Spacer(Modifier.height(10.dp))
        InfoBanner(
            text = if (result.ok) {
                val modelLine = result.models.joinToString(", ").take(140)
                "${result.message}${if (modelLine.isNotBlank()) "\nModel: $modelLine" else ""}"
            } else {
                "Gagal: ${result.message}"
            },
            icon = if (result.ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
            tint = if (result.ok) KodexPalette.Success else scheme.error
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(2.dp))
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PromptEditorDialog(
    prompt: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var value by remember { mutableStateOf(prompt) }
    var confirmReset by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = scheme.surfaceContainerLow,
            title = { Text("Reset ke prompt default?") },
            text = { Text("Teks prompt saat ini akan diganti dengan prompt bawaan Kodex. Belum tersimpan sampai kamu menekan Simpan.") },
            confirmButton = {
                Button(
                    onClick = {
                        value = DEFAULT_SYSTEM_PROMPT
                        confirmReset = false
                    },
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Batal") } }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = scheme.background) {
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
                        Text("System Prompt", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Atur kepribadian, gaya jawaban, dan aturan kerja agent.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                }
                HorizontalDivider(color = scheme.outlineVariant)
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    InfoBanner(
                        text = "Protokol tool, daftar tool aktif, dan konteks workspace selalu ditambahkan otomatis di belakang prompt ini.",
                        tint = scheme.primary
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = value,
                        onValueChange = { value = it },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.5.sp,
                            lineHeight = 19.sp,
                            color = scheme.onSurface
                        ),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${value.length} karakter",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant
                        )
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { confirmReset = true }) { Text("Reset default") }
                        Spacer(Modifier.width(4.dp))
                        Button(
                            onClick = { onSave(value.trim()) },
                            enabled = value.isNotBlank(),
                            shape = RoundedCornerShape(13.dp)
                        ) { Text("Simpan prompt") }
                    }
                }
            }
        }
    }
}
