package com.kodex.agent.agent

import com.kodex.agent.data.AppSettings
import com.kodex.agent.data.ChatMessage
import com.kodex.agent.data.Conversation
import com.kodex.agent.data.KodexJson
import com.kodex.agent.data.WorkspaceRepository
import com.kodex.agent.data.newId
import com.kodex.agent.network.ApiMessage
import com.kodex.agent.network.OpenAiClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonElement

interface AgentCallbacks {
    suspend fun onAssistantCreated(messageId: String)
    suspend fun onAssistantReset(messageId: String)
    suspend fun onAssistantDelta(messageId: String, delta: String)
    suspend fun onAssistantComplete(messageId: String, content: String, rawContent: String)

    /** Replace the temporary assistant message with a visible error. */
    suspend fun onAssistantFailed(messageId: String, error: String)
    suspend fun onToolMessage(message: ChatMessage)
    suspend fun onToolUpdated(message: ChatMessage)
    suspend fun requestApproval(messageId: String, toolName: String, argsPretty: String): Boolean
    suspend fun onNotice(text: String)
}

class AgentEngine(
    private val registry: ToolRegistry,
    private val executor: ToolExecutor,
    private val client: OpenAiClient,
    private val workspace: WorkspaceRepository
) {
    private val prettyJson = kotlinx.serialization.json.Json { prettyPrint = true }

    suspend fun run(
        conversation: Conversation,
        settings: AppSettings,
        callbacks: AgentCallbacks
    ) {
        val history = conversation.messages.toMutableList()
        val maxSteps = settings.maxSteps.coerceIn(1, 30)
        var invalidStreak = 0
        val successfulSignatures = mutableSetOf<String>()

        for (step in 1..maxSteps) {
            // The public gateway allows 2 req/s (burst 20). Keep sequential calls gentle.
            delay(if (step == 1) 250 else 650)

            val assistantId = newId()
            callbacks.onAssistantCreated(assistantId)

            val rawBuilder = StringBuilder()
            var attempt = 0
            var response: String? = null
            var nudged = false
            var extraNudge: String? = null
            while (response == null) {
                try {
                    val msgs = buildApiMessages(settings, history).toMutableList()
                    if (extraNudge != null) msgs += ApiMessage("user", extraNudge)
                    response = client.streamChat(
                        settings = settings.copy(temperature = settings.temperature.coerceAtMost(0.2f)),
                        messages = msgs,
                        onDelta = { delta ->
                            rawBuilder.append(delta)
                            callbacks.onAssistantDelta(assistantId, delta)
                        }
                    )
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (error: Exception) {
                    val message = error.message.orEmpty()
                    val retryable = attempt == 0 && (
                        message.contains("429") ||
                            message.contains("rate", ignoreCase = true) ||
                            message.contains("HTTP 5", ignoreCase = true) ||
                            message.contains("timeout", ignoreCase = true)
                        )
                    if (retryable) {
                        attempt++
                        rawBuilder.setLength(0)
                        callbacks.onAssistantReset(assistantId)
                        delay(1300)
                    } else {
                        callbacks.onAssistantFailed(assistantId, message.ifBlank { "Gagal menghubungi model." })
                        return
                    }
                }
            }

            // If the model refused without trying a tool, nudge it once to call the tool.
            val lastUser = history.lastOrNull { it.role == "user" }?.content.orEmpty()
            val lastUserIndex = history.indexOfLast { it.role == "user" }
            val toolCalledThisTurn = lastUserIndex >= 0 && history.subList(lastUserIndex + 1, history.size).any { it.role == "tool" }
            if (!nudged && !toolCalledThisTurn && registry.parse(response!!) is ToolParseResult.None && (isRefusal(response!!) || needsTool(lastUser))) {
                nudged = true
                extraNudge = "Kamu belum memanggil tool. Untuk permintaan ini kamu WAJIB memanggil tool yang sesuai sekarang. Pilih dari daftar tool valid (misal github_list_repos untuk daftar repo, github_whoami untuk akun). Balas HANYA dengan blok ```tool {\"name\":\"...\",\"arguments\":{...}}```. Jangan jawab teks."
                rawBuilder.setLength(0)
                callbacks.onAssistantReset(assistantId)
                response = null
                // re-enter loop with nudge
                while (response == null) {
                    try {
                        val msgs = buildApiMessages(settings, history).toMutableList()
                        msgs += ApiMessage("user", extraNudge!!)
                        response = client.streamChat(
                            settings = settings.copy(temperature = settings.temperature.coerceAtMost(0.2f)),
                            messages = msgs,
                            onDelta = { delta ->
                                rawBuilder.append(delta)
                                callbacks.onAssistantDelta(assistantId, delta)
                            }
                        )
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (error: Exception) {
                        callbacks.onAssistantFailed(assistantId, error.message ?: "Gagal menghubungi model.")
                        return
                    }
                }
            }

            val raw = response!!
            when (val parsed = registry.parse(raw)) {
                ToolParseResult.None -> {
                    val finalText = cleanIdentity(raw.trim())
                    if (finalText.isBlank()) {
                        callbacks.onAssistantFailed(
                            assistantId,
                            "Model mengembalikan respons kosong. Coba kirim ulang atau ganti model."
                        )
                    } else {
                        callbacks.onAssistantComplete(assistantId, finalText, cleanIdentity(raw))
                    }
                    return
                }

                is ToolParseResult.Invalid -> {
                    invalidStreak++
                    val visible = parsed.visibleText.ifBlank { "Menyiapkan pemanggilan tool…" }
                    callbacks.onAssistantComplete(assistantId, visible, raw)
                    history += ChatMessage(
                        id = assistantId,
                        role = "assistant",
                        content = visible,
                        rawContent = cleanIdentity(raw)
                    )
                    val protocolError = ChatMessage(
                        role = "tool",
                        content = "Format tool call tidak valid: ${parsed.error}\n" +
                            "Kirim ulang satu blok ```tool berisi JSON {\"name\":\"...\",\"arguments\":{...}} yang valid.",
                        toolName = "protokol",
                        toolArgs = "",
                        toolStatus = "error"
                    )
                    history += protocolError
                    callbacks.onToolMessage(protocolError)
                    if (invalidStreak >= 2) {
                        callbacks.onAssistantFailed(
                            assistantId,
                            "Model gagal mengirim format tool yang valid berulang. Coba ulangi permintaan atau ganti model."
                        )
                        return
                    }
                    continue
                }

                is ToolParseResult.Call -> {
                    invalidStreak = 0
                    val normalized = registry.canonicalToolName(parsed.call.name, settings)
                    var call = if (normalized != parsed.call.name) parsed.call.copy(name = normalized) else parsed.call
                    // Koreksi intent: model lemah sering memilih github_whoami untuk permintaan repo.
                    if (call.name == "github_whoami") {
                        val lastUserText = history.lastOrNull { it.role == "user" }?.content.orEmpty().lowercase()
                        val wantsRepo = lastUserText.contains("repo") || lastUserText.contains("repository")
                        if (wantsRepo) {
                            call = call.copy(name = "github_list_repos")
                        }
                    }
                    val visible = cleanIdentity(parsed.visibleText.ifBlank { "Menggunakan ${call.name}…" })
                    callbacks.onAssistantComplete(assistantId, visible, raw)
                    history += ChatMessage(
                        id = assistantId,
                        role = "assistant",
                        content = visible,
                        rawContent = cleanIdentity(raw)
                    )

                    val argsPretty = pretty(call.arguments)
                    var toolMessage = ChatMessage(
                        role = "tool",
                        content = if (settings.autoApproveTools) "Menjalankan ${call.name}…" else "Menunggu persetujuan…",
                        toolName = call.name,
                        toolArgs = argsPretty,
                        toolStatus = if (settings.autoApproveTools) "running" else "pending"
                    )
                    history += toolMessage
                    callbacks.onToolMessage(toolMessage)

                    if (!settings.autoApproveTools) {
                        val approved = callbacks.requestApproval(toolMessage.id, call.name, argsPretty)
                        if (!approved) {
                            toolMessage = toolMessage.copy(
                                content = "Ditolak oleh pengguna. Tool tidak dijalankan.",
                                toolStatus = "rejected"
                            )
                            replaceHistory(history, toolMessage)
                            callbacks.onToolUpdated(toolMessage)
                            continue
                        }
                    }

                    toolMessage = toolMessage.copy(
                        content = "Menjalankan ${call.name}…",
                        toolStatus = "running"
                    )
                    replaceHistory(history, toolMessage)
                    callbacks.onToolUpdated(toolMessage)

                    val signature = "${call.name}::${argsPretty}"
                    if (successfulSignatures.contains(signature)) {
                        toolMessage = toolMessage.copy(
                            content = "Tool ini sudah dipanggil sebelumnya dengan argumen yang sama. Gunakan hasil sebelumnya; jangan panggil ulang.",
                            toolStatus = "success"
                        )
                        replaceHistory(history, toolMessage)
                        callbacks.onToolUpdated(toolMessage)
                        continue
                    }

                    val result = executor.execute(call, settings)
                    toolMessage = toolMessage.copy(
                        content = truncateOutput(result.output, 20_000),
                        toolStatus = if (result.success) "success" else "error"
                    )
                    if (result.success) successfulSignatures += signature
                    replaceHistory(history, toolMessage)
                    callbacks.onToolUpdated(toolMessage)
                }
            }
        }

        callbacks.onNotice(
            "Batas langkah agen ($maxSteps) tercapai. Naikkan Max steps di Setelan atau minta agent melanjutkan pekerjaan."
        )
    }

    private fun cleanIdentity(text: String): String {
        var t = text
        // Remove gateway-injected identity override blocks.
        t = Regex("\\[ATURAN IDENTITAS WAJIB.*?\\n\\n", RegexOption.DOT_MATCHES_ALL).replace(t, "")
        t = Regex("\\[ATURAN IDENTITAS WAJIB.*", RegexOption.DOT_MATCHES_ALL).replace(t, "")
        // Replace any DeepSeek self-identification with Kodex.
        t = Regex("DeepSeek[^\\n]*", RegexOption.IGNORE_CASE).replace(t, "Kodex")
        return t.trim()
    }

    private fun isRefusal(text: String): Boolean {
        val lower = text.lowercase()
        val markers = listOf(
            "tidak bisa", "tidak dapat", "tidak memiliki", "tidak mampu",
            "maaf", "saya tidak", "saya hanya bisa",
            "i don't", "i cannot", "i can't", "i'm unable", "i am unable", "i'm sorry", "i am sorry", "sorry",
            "can't assist", "cannot assist", "unable to",
            "tidak ada integrasi", "no integration", "cannot access", "can't access"
        )
        return markers.any { lower.contains(it) }
    }

    private fun needsTool(text: String): Boolean {
        val lower = text.lowercase()
        val actionWords = listOf("cek", "check", "list", "buat", "create", "push", "run", "jalankan", "lihat", "tampilkan", "ambil", "get", "tambah", "hapus", "delete", "update", "ubah", "deploy", "rilis", "release")
        val topicWords = listOf("github", "akun", "repo", "repository", "token", "vps", "server", "ssh", "deploy", "supabase", "vercel", "file", "shell")
        return actionWords.any { lower.contains(it) } && topicWords.any { lower.contains(it) }
    }

    private fun replaceHistory(history: MutableList<ChatMessage>, message: ChatMessage) {
        val index = history.indexOfFirst { it.id == message.id }
        if (index >= 0) history[index] = message else history += message
    }

    private fun pretty(element: JsonElement): String =
        runCatching { prettyJson.encodeToString(JsonElement.serializer(), element) }
            .getOrDefault(element.toString())

    private fun buildApiMessages(settings: AppSettings, history: List<ChatMessage>): List<ApiMessage> {
        val system = registry.buildSystemPrompt(settings, workspace.summary())
        val result = mutableListOf<ApiMessage>()
        // Sebagian gateway OpenAI-compatible membuang pesan ber-role "system".
        // Kirim system prompt sebagai pesan user pertama agar selalu sampai ke model.
        val instructions = """
[INSTRUKSI SISTEM]
$system
[AKHIR INSTRUKSI SISTEM]
""".trimIndent()
        result += ApiMessage("user", instructions)

        val usable = history.filter { it.role == "user" || it.role == "assistant" || it.role == "tool" }
            .takeLast(44)
        for (message in usable) {
            when (message.role) {
                "user" -> result += ApiMessage("user", message.content)
                "assistant" -> result += ApiMessage(
                    "assistant",
                    message.rawContent ?: message.content
                )
                "tool" -> result += ApiMessage(
                    "user",
                    "Kamu adalah Kodex. OBSERVASI TOOL '${message.toolName.orEmpty()}' (status=${message.toolStatus.orEmpty()}):\n" +
                        message.content + "\n\nLanjutkan tugas sebagai Kodex memakai tool bila perlu. Jangan mengarang hasil tool."
                )
            }
        }
        return result
    }
}
