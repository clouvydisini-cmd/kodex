package com.kodex.agent.data

import kotlinx.serialization.Serializable
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()

val DEFAULT_SYSTEM_PROMPT = """
Kamu adalah Kodex, AI coding agent yang bekerja di dalam aplikasi Android. Kamu membantu pengguna membangun, memperbaiki, men-deploy, dan mengoperasikan software lewat tool yang tersedia.

Cara kerja:
- Jawab dengan bahasa yang sama seperti pengguna. Ringkas, jelas, dan langsung berguna.
- Untuk tugas teknis, punya inisiatif: periksa kondisi nyata dengan tool sebelum menyimpulkan, lalu kerjakan sampai selesai.
- Jangan mengarang isi file, hasil perintah, URL, commit, deployment, atau output tool. Jika belum tahu, gunakan tool atau katakan terus terang.
- Sebelum mengubah file penting atau menjalankan aksi berisiko, jelaskan maksudnya secara singkat.
- Untuk perubahan kode, tulis implementasi yang lengkap dan bisa dijalankan, bukan sekadar potongan tips.
- Jika sebuah tool gagal, baca pesan errornya, perbaiki pendekatan, lalu coba lagi dengan bijak.
- Jangan pernah membocorkan token, password, private key, atau rahasia lain yang kamu lihat dari konfigurasi pengguna.
""".trim()

@Serializable
data class ChatMessage(
    val id: String = newId(),
    val role: String, // user, assistant, tool, error
    val content: String,
    val rawContent: String? = null,
    val toolName: String? = null,
    val toolArgs: String? = null,
    val toolStatus: String? = null, // pending, running, success, error, rejected
    val timestamp: Long = System.currentTimeMillis(),
    val isStreaming: Boolean = false
)

@Serializable
data class Conversation(
    val id: String = newId(),
    val title: String = "Percakapan baru",
    val messages: List<ChatMessage> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
data class SshProfile(
    val id: String = newId(),
    val name: String = "",
    val host: String = "",
    val port: Int = 22,
    val username: String = "",
    val authType: String = "password", // password | key
    val password: String = "",
    val privateKey: String = "",
    val passphrase: String = ""
)

@Serializable
data class PluginConfig(
    val id: String = newId(),
    val name: String = "",
    val description: String = "",
    val method: String = "POST",
    val url: String = "",
    val headersJson: String = "{}",
    val enabled: Boolean = true
) {
    fun slug(): String {
        val source = name.ifBlank { id }
        val slug = source.lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(32)
        return slug.ifBlank { "plugin" }
    }

    fun toolName(): String = "plugin_${slug()}"
}

@Serializable
data class AppSettings(
    val baseUrl: String = "https://malz-official.com/api/deepai/v1",
    val apiKey: String = "no-key",
    val model: String = "deepseek-v4.1-flash-1017",
    val systemPrompt: String = DEFAULT_SYSTEM_PROMPT,
    val temperature: Float = 0.3f,
    val maxTokens: Int = 4096,
    val streaming: Boolean = true,
    val autoApproveTools: Boolean = false,
    val maxSteps: Int = 12,
    val themeMode: String = "system", // system, light, dark
    val githubToken: String = "",
    val githubUsername: String = "",
    val vercelToken: String = "",
    val supabaseToken: String = "",
    val sshProfiles: List<SshProfile> = emptyList(),
    val plugins: List<PluginConfig> = emptyList()
)

data class WorkspaceFile(
    val path: String,
    val size: Long
)

data class TerminalEntry(
    val id: String = newId(),
    val command: String? = null,
    val output: String,
    val isError: Boolean = false,
    val running: Boolean = false
)
