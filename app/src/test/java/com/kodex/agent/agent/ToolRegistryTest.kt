package com.kodex.agent.agent

import com.kodex.agent.data.AppSettings
import com.kodex.agent.data.KodexJson
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolRegistryTest {
    private val registry = ToolRegistry()

    @Test
    fun parsesFencedToolCallAndStripsItFromVisibleText() {
        val raw = """
            Saya akan membuat filenya dulu.

            ```tool
            {"name":"write_file","arguments":{"path":"hello.txt","content":"Halo\nDunia"}}
            ```
        """.trimIndent()

        val parsed = registry.parse(raw)
        assertTrue(parsed is ToolParseResult.Call)
        val call = parsed as ToolParseResult.Call
        assertEquals("write_file", call.call.name)
        assertEquals("hello.txt", call.call.arguments.stringArg("path"))
        assertEquals("Halo\nDunia", call.call.arguments.stringArg("content"))
        assertEquals("Saya akan membuat filenya dulu.", call.visibleText)
    }

    @Test
    fun toolContentCanContainMarkdownCodeFences() {
        val content = "```kotlin\nfun main() = println(\"hi\")\n```"
        val json = buildJsonObject {
            put("name", "write_file")
            putJsonObject("arguments") {
                put("path", "Main.kt")
                put("content", content)
            }
        }.toString()
        val parsed = registry.parse("Menulis file.\n\n```tool\n$json\n```")
        assertTrue(parsed is ToolParseResult.Call)
        val call = parsed as ToolParseResult.Call
        assertEquals(content, call.call.arguments.stringArg("content"))
    }

    @Test
    fun invalidJsonIsReportedAsInvalid() {
        val parsed = registry.parse("```tool\n{\"name\": \"write_file\", \"arguments\": }\n```")
        assertTrue(parsed is ToolParseResult.Invalid)
    }

    @Test
    fun plainAnswerIsNotAToolCall() {
        val parsed = registry.parse("Ini jawaban biasa tanpa tool.")
        assertEquals(ToolParseResult.None, parsed)
    }

    @Test
    fun parsesXmlFallbackTag() {
        val parsed = registry.parse("<tool>{\"name\":\"list_files\",\"arguments\":{}}</tool>")
        assertTrue(parsed is ToolParseResult.Call)
        assertEquals("list_files", (parsed as ToolParseResult.Call).call.name)
    }

    @Test
    fun systemPromptAlwaysContainsProtocolAndTools() {
        val settings = AppSettings(
            systemPrompt = "Prompt kustom pengguna.",
            plugins = listOf(
                com.kodex.agent.data.PluginConfig(
                    name = "Cek Order",
                    description = "Cek status order.",
                    method = "GET",
                    url = "https://example.com/orders"
                )
            )
        )
        val prompt = registry.buildSystemPrompt(settings, "(workspace kosong)")
        assertTrue(prompt.contains("Prompt kustom pengguna."))
        assertTrue(prompt.contains("```tool"))
        assertTrue(prompt.contains("github_write_file"))
        assertTrue(prompt.contains("plugin_cek_order"))
        assertTrue(prompt.contains("(workspace kosong)"))
    }

    @Test
    fun settingsRoundTripKeepsSecretsAndPlugins() {
        val settings = AppSettings(
            githubToken = "ghp_example",
            githubUsername = "octocat",
            vercelToken = "vercel_example",
            supabaseToken = "sbp_example",
            plugins = listOf(com.kodex.agent.data.PluginConfig(name = "My API", url = "https://example.com")),
            themeMode = "dark"
        )
        val decoded = KodexJson.decodeFromString<AppSettings>(KodexJson.encodeToString(settings))
        assertEquals(settings, decoded)
    }
}
