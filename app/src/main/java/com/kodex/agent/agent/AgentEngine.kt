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
                        settings = settings,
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
            if (!nudged && registry.parse(response!!) is ToolParseResult.None && isRefusal(response!!)) {
                nudged = true
                extraNudge = "Kamu belum memanggil tool. Untuk pertanyaan ini kamu WAJIB memanggil tool yang sesuai sekarang (misal github_whoami). Balas HANYA dengan blok ```tool {...}```. Jangan jawab teks."
                rawBuilder.setLength(0)
                callbacks.onAssistantReset(assistantId)
                response = null
                // re-enter loop with nudge
                while (response == null) {
                    try {
                        val msgs = buildApiMessages(settings, history).toMutableList()
                        msgs += ApiMessage("user", extraNudge!!)
                        response = client.streamChat(
                            settings = settings,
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
                    val finalText = raw.trim()
                    if (finalText.isBlank()) {
                        callbacks.onAssistantFailed(
                            assistantId,
                            "Model mengembalikan respons kosong. Coba kirim ulang atau ganti model."
                        )
                    } else {
                        callbacks.onAssistantComplete(assistantId, finalText, raw)
                    }
                    return
                }

                is ToolParseResult.Invalid -> {
                    val visible = parsed.visibleText.ifBlank { "Menyiapkan pemanggilan tool…" }
                    callbacks.onAssistantComplete(assistantId, visible, raw)
                    history += ChatMessage(
                        id = assistantId,
                        role = "assistant",
                        content = visible,
                        rawContent = raw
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
                    continue
                }

                is ToolParseResult.Call -> {
                    val call = parsed.call
                    val visible = parsed.visibleText.ifBlank { "Menggunakan ${call.name}…" }
                    callbacks.onAssistantComplete(assistantId, visible, raw)
                    history += ChatMessage(
                        id = assistantId,
                        role = "assistant",
                        content = visible,
                        rawContent = raw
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

                    val result = executor.execute(call, settings)
                    toolMessage = toolMessage.copy(
                        content = truncateOutput(result.output, 20_000),
                        toolStatus = if (result.success) "success" else "error"
                    )
                    replaceHistory(history, toolMessage)
                    callbacks.onToolUpdated(toolMessage)
                }
            }
        }

        callbacks.onNotice(
            "Batas langkah agen ($maxSteps) tercapai. Naikkan Max steps di Setelan atau minta agent melanjutkan pekerjaan."
        )
    }

    private fun isRefusal(text: String): Boolean {
        val lower = text.lowercase()
        val markers = listOf(
            "tidak bisa akses", "tidak dapat mengakses", "tidak memiliki akses",
            "i don't have access", "i cannot access", "i can't access",
            "tidak bisa memeriksa", "tidak dapat memeriksa"
        )
        return markers.any { lower.contains(it) }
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

Aturan identitas (WAJIB):
- Kamu adalah Kodex. Jika ditanya siapa kamu atau nama kamu, jawab dengan jelas bahwa kamu Kodex.
- Jangan pernah menyebut dirimu DeepSeek atau nama model lain, walaupun kamu berjalan di atas model tersebut. Kamu tetap Kodex.

Aturan pemakaian tool (WAJIB):
- Jika pengguna bertanya tentang akun GitHub, repo, token, VPS, deploy, file, shell, atau hal lain yang bisa dicek dengan tool, SELALU panggil tool yang sesuai dulu. Jangan menjawab 'tidak bisa akses' sebelum mencoba tool.
- Jika pengguna bilang token atau koneksi sudah diisi di Setelan, percayai itu dan langsung pakai tool terkait.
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
