package com.kodex.agent.network

import com.kodex.agent.data.AppSettings
import com.kodex.agent.data.KodexJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

data class ApiMessage(
    val role: String,
    val content: String
)

data class ConnectionTest(
    val ok: Boolean,
    val message: String,
    val models: List<String> = emptyList()
)

class OpenAiClient {
    private val json = KodexJson
    private val mediaType = "application/json; charset=utf-8".toMediaType()

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    fun chatUrl(baseUrl: String): String {
        val base = baseUrl.trim().trimEnd('/')
        return if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
    }

    fun modelsUrl(baseUrl: String): String {
        val root = baseUrl.trim().trimEnd('/')
            .removeSuffix("/chat/completions")
            .trimEnd('/')
        return "$root/models"
    }

    suspend fun streamChat(
        settings: AppSettings,
        messages: List<ApiMessage>,
        onDelta: suspend (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        if (settings.baseUrl.isBlank()) throw IOException("Base URL model belum diisi.")
        if (settings.model.isBlank()) throw IOException("Nama model belum diisi.")

        val payload = buildJsonObject {
            put("model", settings.model)
            put("stream", settings.streaming)
            put("temperature", settings.temperature)
            put("max_tokens", settings.maxTokens)
            putJsonArray("messages") {
                messages.forEach { message ->
                    addJsonObject {
                        put("role", message.role)
                        put("content", message.content)
                    }
                }
            }
        }

        val requestBuilder = Request.Builder()
            .url(chatUrl(settings.baseUrl))
            .header("Content-Type", "application/json")
            .header("Accept", if (settings.streaming) "text/event-stream" else "application/json")
            .post(payload.toString().toRequestBody(mediaType))
        if (settings.apiKey.isNotBlank()) {
            requestBuilder.header("Authorization", "Bearer ${settings.apiKey.trim()}")
        }

        client.newCall(requestBuilder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                val errorBody = runCatching { response.body?.string() }.getOrNull().orEmpty()
                throw IOException(httpErrorMessage(response.code, errorBody))
            }

            val contentType = response.header("Content-Type").orEmpty()
            val body = response.body ?: throw IOException("Respons server kosong.")

            if (!settings.streaming || !contentType.contains("text/event-stream", ignoreCase = true)) {
                val raw = body.string()
                val text = parseCompleteResponse(raw)
                if (text.isNotEmpty()) onDelta(text)
                return@withContext text
            }

            val full = StringBuilder()
            body.source().use { source ->
                while (true) {
                    val line = source.readUtf8Line() ?: break
                    val trimmed = line.trim()
                    if (!trimmed.startsWith("data:")) continue
                    val data = trimmed.removePrefix("data:").trim()
                    if (data == "[DONE]") break
                    if (data.isEmpty()) continue

                    val chunk = runCatching { json.parseToJsonElement(data).jsonObject }.getOrNull()
                        ?: continue
                    val choice = chunk["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                    val text = choice?.get("delta")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
                        ?: choice?.get("message")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
                    if (!text.isNullOrEmpty()) {
                        full.append(text)
                        onDelta(text)
                    }
                }
            }
            full.toString()
        }
    }

    suspend fun testConnection(settings: AppSettings): ConnectionTest = withContext(Dispatchers.IO) {
        runCatching {
            val builder = Request.Builder()
                .url(modelsUrl(settings.baseUrl))
                .header("Accept", "application/json")
                .get()
            if (settings.apiKey.isNotBlank()) {
                builder.header("Authorization", "Bearer ${settings.apiKey.trim()}")
            }
            client.newCall(builder.build()).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IOException(httpErrorMessage(response.code, raw))
                }
                val root = json.parseToJsonElement(raw).jsonObject
                val models = root["data"]?.jsonArray?.mapNotNull { element ->
                    element.jsonObject["id"]?.jsonPrimitive?.contentOrNull
                }.orEmpty()
                val modelInfo = if (models.isEmpty()) "Terhubung." else "Terhubung • ${models.size} model tersedia."
                ConnectionTest(true, modelInfo, models)
            }
        }.getOrElse { error ->
            ConnectionTest(false, error.message ?: "Gagal terhubung ke endpoint.")
        }
    }

    private fun parseCompleteResponse(raw: String): String {
        val root = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
            ?: throw IOException("Respons model bukan JSON yang valid.")
        val choice = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
        val message = choice?.get("message")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
            ?: choice?.get("text")?.jsonPrimitive?.contentOrNull
            ?: ""
        if (message.isBlank()) {
            val error = root["error"]?.let { element ->
                runCatching { element.jsonObject["message"]?.jsonPrimitive?.contentOrNull }.getOrNull()
            }
            if (!error.isNullOrBlank()) throw IOException(error)
        }
        return message
    }

    private fun httpErrorMessage(code: Int, body: String): String {
        val cleaned = runCatching {
            val root = json.parseToJsonElement(body).jsonObject
            root["error"]?.let { error ->
                runCatching { error.jsonObject["message"]?.jsonPrimitive?.contentOrNull }.getOrNull()
                    ?: error.jsonPrimitive.contentOrNull
            } ?: root["message"]?.jsonPrimitive?.contentOrNull
        }.getOrNull() ?: body.take(400)
        val suffix = if (cleaned.isNullOrBlank()) "" else ": ${cleaned.trim().take(600)}"
        return "HTTP $code$suffix"
    }
}
