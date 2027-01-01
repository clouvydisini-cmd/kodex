package com.kodex.agent.agent

import com.kodex.agent.data.AppSettings
import com.kodex.agent.data.DEFAULT_SYSTEM_PROMPT
import com.kodex.agent.data.KodexJson
import com.kodex.agent.data.PluginConfig
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

class ToolRegistry {

    fun specs(settings: AppSettings): List<ToolSpec> {
        val tools = mutableListOf(
            ToolSpec(
                name = "list_files",
                description = "List semua file di workspace (folder kerja privat aplikasi).",
                parameters = schema {
                    optional("path", "string", "Subfolder opsional, misalnya 'src'.")
                }
            ),
            ToolSpec(
                name = "read_file",
                description = "Baca isi file teks dari workspace.",
                parameters = schema(required = listOf("path")) {
                    required("path", "string", "Path relatif file, misalnya 'index.html'.")
                }
            ),
            ToolSpec(
                name = "write_file",
                description = "Buat atau timpa file di workspace dengan isi lengkap.",
                parameters = schema(required = listOf("path", "content")) {
                    required("path", "string", "Path relatif file.")
                    required("content", "string", "Isi file secara lengkap.")
                }
            ),
            ToolSpec(
                name = "delete_file",
                description = "Hapus file atau folder di dalam workspace.",
                parameters = schema(required = listOf("path")) {
                    required("path", "string", "Path yang akan dihapus.")
                }
            ),
            ToolSpec(
                name = "search_files",
                description = "Cari teks di semua file workspace.",
                parameters = schema(required = listOf("query")) {
                    required("query", "string", "Teks yang dicari.")
                    optional("path", "string", "Batasi pencarian ke subfolder tertentu.")
                }
            ),
            ToolSpec(
                name = "shell_exec",
                description = "Jalankan perintah shell di workspace. Shell berjalan sebagai user aplikasi (bukan root) dan hanya punya akses ke sandbox aplikasi serta izin Android biasa.",
                parameters = schema(required = listOf("command")) {
                    required("command", "string", "Perintah untuk /system/bin/sh -c.")
                    optional("timeout_seconds", "integer", "Batas waktu 1-120 detik. Default 30.")
                }
            ),
            ToolSpec(
                name = "http_request",
                description = "Lakukan request HTTP ke API publik atau internal (GET/POST/PUT/PATCH/DELETE).",
                parameters = schema(required = listOf("method", "url")) {
                    required("method", "string", "HTTP method.")
                    required("url", "string", "URL lengkap, harus diawali http:// atau https://.")
                    optional("headers", "object", "Header tambahan sebagai objek JSON.")
                    optional("body", "string", "Body request (biasanya JSON).")
                }
            ),
            ToolSpec(
                name = "github_create_repo",
                description = "Buat repository GitHub baru untuk akun yang terhubung.",
                parameters = schema(required = listOf("name")) {
                    required("name", "string", "Nama repository.")
                    optional("description", "string", "Deskripsi repository.")
                    optional("private", "boolean", "True untuk repository privat.")
                    optional("auto_init", "boolean", "Inisialisasi dengan README. Default true.")
                }
            ),
            ToolSpec(
                name = "github_list_repos",
                description = "List semua repository milik akun GitHub yang terhubung. Pakai ini untuk 'cek repo', 'repo gw', 'daftar repo'.",
                parameters = schema {
                    optional("per_page", "integer", "Jumlah repo, 1-100. Default 20.")
                }
            ),
            ToolSpec(
                name = "github_whoami",
                description = "Ambil info akun GitHub yang terhubung (login, nama, jumlah repo publik). HANYA untuk info akun/profil. BUKAN untuk daftar/cek repository; untuk itu pakai github_list_repos.",
                parameters = schema {}
            ),
            ToolSpec(
                name = "github_read_file",
                description = "Baca file dari repository GitHub. Jika path adalah folder, akan mengembalikan daftar isinya.",
                parameters = schema(required = listOf("repo", "path")) {
                    required("repo", "string", "Nama repo, boleh 'owner/repo' atau 'repo' saja.")
                    required("path", "string", "Path file di repository.")
                    optional("ref", "string", "Branch, tag, atau commit SHA. Default branch utama.")
                }
            ),
            ToolSpec(
                name = "github_write_file",
                description = "Buat atau update satu file di repository GitHub lewat satu commit.",
                parameters = schema(required = listOf("repo", "path", "content", "message")) {
                    required("repo", "string", "Nama repo, boleh 'owner/repo' atau 'repo' saja.")
                    required("path", "string", "Path file di repository.")
                    required("content", "string", "Isi lengkap file.")
                    required("message", "string", "Pesan commit.")
                    optional("branch", "string", "Branch tujuan. Default branch utama repo.")
                    optional("sha", "string", "SHA blob lama; opsional, dideteksi otomatis.")
                }
            ),
            ToolSpec(
                name = "github_list_issues",
                description = "List issue terbaru dari sebuah repository GitHub.",
                parameters = schema(required = listOf("repo")) {
                    required("repo", "string", "Nama repo, boleh 'owner/repo' atau 'repo' saja.")
                    optional("state", "string", "open, closed, atau all. Default open.", enumValues = listOf("open", "closed", "all"))
                }
            ),
            ToolSpec(
                name = "github_create_issue",
                description = "Buat issue baru di repository GitHub.",
                parameters = schema(required = listOf("repo", "title")) {
                    required("repo", "string", "Nama repo, boleh 'owner/repo' atau 'repo' saja.")
                    required("title", "string", "Judul issue.")
                    optional("body", "string", "Isi issue dalam Markdown.")
                }
            ),
            ToolSpec(
                name = "github_api",
                description = "Panggil GitHub REST API secara generik. Path relatif terhadap https://api.github.com.",
                parameters = schema(required = listOf("method", "path")) {
                    required("method", "string", "HTTP method.")
                    required("path", "string", "Contoh: /repos/owner/repo/actions/runs")
                    optional("body", "object", "Body JSON opsional.")
                }
            ),
            ToolSpec(
                name = "github_run_workflow",
                description = "Jalankan (trigger) GitHub Actions workflow (workflow_dispatch).",
                parameters = schema(required = listOf("repo", "workflow")) {
                    required("repo", "string", "Nama repo, boleh 'owner/repo' atau 'repo' saja.")
                    required("workflow", "string", "Nama file workflow, misal 'build.yml' atau ID workflow.")
                    optional("ref", "string", "Branch/tag untuk dijalankan. Default branch utama repo.")
                    optional("inputs", "object", "Input workflow (object JSON).")
                }
            ),
            ToolSpec(
                name = "github_create_release",
                description = "Buat release (dan tag) di repository GitHub.",
                parameters = schema(required = listOf("repo", "tag")) {
                    required("repo", "string", "Nama repo, boleh 'owner/repo' atau 'repo' saja.")
                    required("tag", "string", "Nama tag, misal 'v1.0.0'.")
                    optional("name", "string", "Judul release.")
                    optional("body", "string", "Catatan release (Markdown).")
                    optional("target_commitish", "string", "Branch/commit target tag. Default branch utama.")
                    optional("draft", "boolean", "Buat sebagai draft. Default false.")
                    optional("prerelease", "boolean", "Tandai sebagai prerelease. Default false.")
                }
            ),
            ToolSpec(
                name = "github_create_branch",
                description = "Buat branch baru dari branch/commit yang ada.",
                parameters = schema(required = listOf("repo", "branch")) {
                    required("repo", "string", "Nama repo, boleh 'owner/repo' atau 'repo' saja.")
                    required("branch", "string", "Nama branch baru.")
                    optional("from", "string", "Branch/commit sumber. Default branch utama repo.")
                }
            ),
            ToolSpec(
                name = "github_create_pull_request",
                description = "Buat pull request dari branch head ke base.",
                parameters = schema(required = listOf("repo", "title", "head", "base")) {
                    required("repo", "string", "Nama repo, boleh 'owner/repo' atau 'repo' saja.")
                    required("title", "string", "Judul pull request.")
                    required("head", "string", "Branch sumber.")
                    required("base", "string", "Branch tujuan.")
                    optional("body", "string", "Deskripsi pull request (Markdown).")
                }
            ),
            ToolSpec(
                name = "github_push_files",
                description = "Commit banyak file sekaligus ke repository GitHub (membuat commit baru di branch).",
                parameters = schema(required = listOf("repo", "files", "message")) {
                    required("repo", "string", "Nama repo, boleh 'owner/repo' atau 'repo' saja.")
                    required("files", "array", "Array objek {path, content}. content adalah isi file teks.")
                    required("message", "string", "Pesan commit.")
                    optional("branch", "string", "Branch tujuan. Default branch utama repo.")
                }
            ),
            ToolSpec(
                name = "vercel_list_projects",
                description = "List project di akun Vercel yang terhubung.",
                parameters = schema {}
            ),
            ToolSpec(
                name = "vercel_list_deployments",
                description = "List deployment terbaru di Vercel.",
                parameters = schema {
                    optional("project_id", "string", "Filter berdasarkan ID project.")
                    optional("limit", "integer", "Jumlah deployment, 1-50. Default 10.")
                }
            ),
            ToolSpec(
                name = "vercel_api",
                description = "Panggil Vercel REST API secara generik. Path relatif terhadap https://api.vercel.com.",
                parameters = schema(required = listOf("method", "path")) {
                    required("method", "string", "HTTP method.")
                    required("path", "string", "Contoh: /v9/projects")
                    optional("body", "object", "Body JSON opsional.")
                }
            ),
            ToolSpec(
                name = "supabase_list_projects",
                description = "List project Supabase yang terhubung.",
                parameters = schema {}
            ),
            ToolSpec(
                name = "supabase_run_sql",
                description = "Jalankan SQL di database project Supabase melalui Management API.",
                parameters = schema(required = listOf("project_ref", "query")) {
                    required("project_ref", "string", "Project reference ID Supabase.")
                    required("query", "string", "Query SQL yang akan dijalankan.")
                }
            ),
            ToolSpec(
                name = "supabase_api",
                description = "Panggil Supabase Management API secara generik. Path relatif terhadap https://api.supabase.com.",
                parameters = schema(required = listOf("method", "path")) {
                    required("method", "string", "HTTP method.")
                    required("path", "string", "Path relatif terhadap https://api.supabase.com.")
                    optional("body", "object", "Body JSON opsional.")
                }
            ),
            ToolSpec(
                name = "ssh_exec",
                description = "Jalankan perintah di VPS/server lewat SSH.",
                parameters = schema(required = listOf("connection", "command")) {
                    required("connection", "string", "ID atau nama koneksi SSH dari tab Koneksi.")
                    required("command", "string", "Perintah shell di server.")
                    optional("timeout_seconds", "integer", "Batas waktu 1-120 detik. Default 30.")
                }
            ),
            ToolSpec(
                name = "ssh_read_file",
                description = "Baca file teks dari server lewat SSH/SFTP.",
                parameters = schema(required = listOf("connection", "path")) {
                    required("connection", "string", "ID atau nama koneksi SSH.")
                    required("path", "string", "Path absolut file di server.")
                }
            ),
            ToolSpec(
                name = "ssh_write_file",
                description = "Tulis atau timpa file di server lewat SSH/SFTP.",
                parameters = schema(required = listOf("connection", "path", "content")) {
                    required("connection", "string", "ID atau nama koneksi SSH.")
                    required("path", "string", "Path absolut file di server.")
                    required("content", "string", "Isi lengkap file.")
                }
            )
        )

        settings.plugins.filter { it.enabled }.forEach { plugin ->
            tools += pluginSpec(plugin)
        }
        return tools
    }

    private fun pluginSpec(plugin: PluginConfig): ToolSpec = ToolSpec(
        name = plugin.toolName(),
        description = plugin.description.ifBlank {
            "Plugin kustom '${plugin.name.ifBlank { plugin.id }}' (${plugin.method} ${plugin.url})."
        },
        parameters = buildJsonObject {
            put("type", "object")
            put("additionalProperties", JsonPrimitive(true))
            put(
                "description",
                JsonPrimitive(
                    "Payload bebas sesuai plugin. Untuk POST/PUT/PATCH dikirim sebagai body JSON; untuk GET dikirim sebagai query string."
                )
            )
        }
    )

    fun buildSystemPrompt(settings: AppSettings, workspaceSummary: String): String {
        val rawBase = settings.systemPrompt.trim()
        val base = if (rawBase.isBlank() || rawBase.contains("Jangan pernah membocorkan token")) {
            DEFAULT_SYSTEM_PROMPT
        } else {
            rawBase
        }
        val catalog = specs(settings).joinToString("\n") { spec ->
            val required = runCatching { spec.parameters["required"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull } }.getOrNull().orEmpty()
            val args = if (required.isEmpty()) "" else " (wajib: ${required.joinToString(", ")})"
            "- ${spec.name}: ${spec.description}$args"
        }
        return """
Kamu adalah Kodex. Jika ditanya siapa kamu, jawab "Saya Kodex." Jangan pernah menyebut DeepSeek atau nama model lain.

$base

Kamu PUNYA akses ke GitHub, VPS, shell, file, dan HTTP lewat tool. Jangan tolak permintaan akses. Jika user bilang token/koneksi sudah diisi di Setelan, percayai dan langsung pakai tool.
Untuk pertanyaan tentang GitHub, SELALU panggil tool GitHub yang sesuai dulu, lalu laporkan hasilnya.
Pemetaan: cek/list repo atau \"repo gw\" -> github_list_repos; info akun/profil -> github_whoami; baca file repo -> github_read_file; buat repo -> github_create_repo; issue -> github_list_issues/github_create_issue.
Gunakan HANYA nama tool dari daftar Tool tersedia. Jangan membuat nama tool baru.
Nama tool GitHub yang valid: github_whoami, github_list_repos, github_read_file, github_write_file, github_create_repo, github_list_issues, github_create_issue, github_run_workflow, github_create_release, github_create_branch, github_create_pull_request, github_push_files, github_api.
Jika tool sudah dipanggil, lanjutkan dengan jawaban berdasarkan hasilnya; jangan panggil tool yang sama berulang.
Jangan panggil github_whoami kecuali user minta info akun; untuk daftar repo pakai github_list_repos.
Jangan tampilkan token penuh di jawaban.

Protokol: jika perlu tool, balas HANYA dengan satu blok tool (tanpa teks lain):
```tool
{"name":"github_whoami","arguments":{}}
```
Field "name" wajib dan harus persis nama tool. Field "arguments" wajib berupa objek JSON (boleh {}). Jangan tambahkan teks di luar blok.
Contoh GitHub:
```tool
{"name":"github_list_repos","arguments":{}}
```
Aturan: satu tool per respons; jangan mengarang hasil tool; jika tool gagal baca error lalu coba lagi; jika selesai jawab teks biasa; path file relatif workspace.

Konteks workspace:
$workspaceSummary

Tool tersedia:
$catalog
""".trimIndent()
    }

    fun parse(raw: String): ToolParseResult {
        val fenceBlock = extractToolBlock(raw)
        val candidates = mutableListOf<Pair<String, String>>()
        if (fenceBlock != null) candidates += fenceBlock.body to fenceBlock.fullBlock
        // Fallback: find a JSON object containing a "name" field anywhere in the text.
        findJsonObjectWithKey(raw, "name")?.let { candidates += it to it }
        if (candidates.isEmpty()) return ToolParseResult.None

        for ((body, fullBlock) in candidates) {
            val visible = raw.replace(fullBlock, "").trim()
            val jsonText = body.trim()
            if (jsonText.isEmpty()) continue
            val obj = tryParseJsonObject(jsonText) ?: continue
            val name = extractToolName(obj)
            if (name.isBlank()) continue
            val aliasKeysSet = setOf("name", "tool", "function", "action", "tool_name", "function_name", "command", "toolName")
            val argumentsElement = obj["arguments"] ?: obj["args"] ?: obj["parameters"] ?: obj["params"] ?: obj["input"] ?: obj["inputs"]
            val arguments: JsonObject = when (argumentsElement) {
                null -> {
                    // Support flat form: {"name":"tool","repo":"..."}.
                    val flat = buildJsonObject {
                        obj.forEach { (k, v) ->
                            if (k !in aliasKeysSet && k !in setOf("arguments", "args", "parameters", "params", "input", "inputs")) {
                                put(k, v)
                            }
                        }
                    }
                    flat
                }
                is JsonObject -> argumentsElement
                is JsonPrimitive -> {
                    val text = argumentsElement.contentOrNull.orEmpty()
                    if (text.isBlank()) buildJsonObject { }
                    else runCatching { KodexJson.parseToJsonElement(text).jsonObject }.getOrNull()
                        ?: return ToolParseResult.Invalid("Field 'arguments' harus berupa objek JSON.", visible)
                }
                else -> return ToolParseResult.Invalid("Field 'arguments' harus berupa objek JSON.", visible)
            }
            return ToolParseResult.Call(ToolCall(name, arguments), visible)
        }

        // We had a fence but could not parse any valid object.
        if (fenceBlock != null) {
            val visible = raw.replace(fenceBlock.fullBlock, "").trim()
            val jsonText = fenceBlock.body.trim()
            return if (jsonText.isEmpty()) ToolParseResult.Invalid("Blok tool kosong.", visible)
            else ToolParseResult.Invalid("Blok tool bukan objek JSON yang valid.", visible)
        }
        return ToolParseResult.None
    }

    private fun tryParseJsonObject(text: String): JsonObject? {
        fun attempts(src: String): JsonObject? {
            runCatching { KodexJson.parseToJsonElement(src).jsonObject }.getOrNull()?.let { return it }
            val trailing = src.replace(Regex(",\\s*([}\\]])"), "$1")
            runCatching { KodexJson.parseToJsonElement(trailing).jsonObject }.getOrNull()?.let { return it }
            // Repair single quotes to double quotes (best effort).
            val singleQuoted = trailing.replace('\'', '"')
            runCatching { KodexJson.parseToJsonElement(singleQuoted).jsonObject }.getOrNull()?.let { return it }
            // Repair unquoted object keys.
            val keyed = singleQuoted.replace(Regex("(?<=\\{|,\\s*)([A-Za-z_][A-Za-z0-9_]*)\\s*:"), "\"$1\":")
            runCatching { KodexJson.parseToJsonElement(keyed).jsonObject }.getOrNull()?.let { return it }
            return null
        }
        attempts(text)?.let { return it }
        extractFirstJsonObject(text)?.let { extracted -> attempts(extracted)?.let { return it } }
        return null
    }

    private fun extractFirstJsonObject(text: String): String? {
        val start = text.indexOf('{')
        if (start < 0) return null
        var depth = 0
        var inStr = false
        var esc = false
        var end = -1
        for (j in start until text.length) {
            val c = text[j]
            if (inStr) {
                if (esc) esc = false
                else if (c == '\\') esc = true
                else if (c == '"') inStr = false
            } else {
                when (c) {
                    '"' -> inStr = true
                    '{' -> depth++
                    '}' -> { depth--; if (depth == 0) { end = j; break } }
                }
            }
        }
        if (end > start) return text.substring(start, end + 1)
        return null
    }

    private fun extractToolName(obj: JsonObject): String {
        val aliasKeys = listOf("name", "tool", "function", "action", "tool_name", "function_name", "command", "toolName")
        for (key in aliasKeys) {
            val value = obj[key]?.jsonPrimitive?.contentOrNull?.trim()
            if (!value.isNullOrBlank()) return value
        }
        // Some weak models nest the tool name, e.g. {"tool":{"name":"..."}}.
        for ((_, value) in obj) {
            if (value is JsonObject) {
                val nested = extractToolName(value)
                if (nested.isNotBlank()) return nested
            }
        }
        // If the object has a single key that is itself a known tool name and its value is an object/args.
        if (obj.size == 1) {
            val onlyKey = obj.keys.first()
            val onlyValue = obj[onlyKey]
            if (onlyValue is JsonObject || onlyValue is JsonPrimitive) {
                // Heuristic: tool names use snake_case with underscores; accept only if it looks like a tool name.
                if (onlyKey.contains('_') && onlyKey.matches(Regex("^[a-z][a-z0-9_]*$"))) {
                    return onlyKey
                }
            }
        }
        return ""
    }

    private fun findJsonObjectWithKey(raw: String, key: String): String? {
        var i = 0
        while (true) {
            val start = raw.indexOf('{', i)
            if (start < 0) return null
            // try to parse a JSON object starting at start, growing end
            var depth = 0
            var inStr = false
            var esc = false
            var end = -1
            for (j in start until raw.length) {
                val c = raw[j]
                if (inStr) {
                    if (esc) esc = false
                    else if (c == '\\') esc = true
                    else if (c == '"') inStr = false
                } else {
                    when (c) {
                        '"' -> inStr = true
                        '{' -> depth++
                        '}' -> { depth--; if (depth == 0) { end = j; break } }
                    }
                }
            }
            if (end > start) {
                val candidate = raw.substring(start, end + 1)
                val obj = runCatching { KodexJson.parseToJsonElement(candidate).jsonObject }.getOrNull()
                if (obj != null && obj.containsKey(key)) return candidate
                i = start + 1
            } else {
                i = start + 1
            }
            if (i >= raw.length) return null
        }
    }

    fun canonicalToolName(name: String, settings: AppSettings): String {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return trimmed
        val known = specs(settings).map { it.name }.toSet()
        if (known.contains(trimmed)) return trimmed
        fun normalizeName(s: String): String = s.lowercase().replace(Regex("[^a-z0-9]"), "")
        val normalizedInput = normalizeName(trimmed)
        // Exact match ignoring separators/case (handles "githubcreatepull_request").
        known.firstOrNull { normalizeName(it) == normalizedInput }?.let { return it }
        // Strip a leading "github" and match against the tool suffix.
        val stripped = normalizedInput.removePrefix("github")
        known.firstOrNull { normalizeName(it).removePrefix("github") == stripped && stripped.isNotBlank() }?.let { return it }
        // Contains match as a last resort for fused names.
        known.firstOrNull { tool ->
            val suffix = normalizeName(tool).removePrefix("github")
            suffix.length >= 6 && stripped.contains(suffix)
        }?.let { return it }
        val lower = trimmed.lowercase()
        if (lower.startsWith("plugin_")) return trimmed
        val aliases = mapOf(
            "repo_checker" to "github_list_repos",
            "check_repo" to "github_list_repos",
            "github_check_repo" to "github_list_repos",
            "github_repo_check" to "github_list_repos",
            "github_check" to "github_whoami",
            "account_checker" to "github_whoami",
            "check_account" to "github_whoami",
            "github_account" to "github_whoami"
        )
        aliases[lower]?.let { if (known.contains(it)) return it }
        val githubish = lower.contains("github") || lower.contains("git") || lower.contains("repo") ||
            lower.contains("issue") || lower.contains("workflow") || lower.contains("release") ||
            lower.contains("branch") || lower.contains("pull") || lower.contains("pr") ||
            lower.contains("account") || lower.contains("whoami")
        if (!githubish) return trimmed
        // Heuristic mapping for common invented names.
        if (lower.contains("whoami") || lower.contains("account") || lower.contains("profile") ||
            lower == "me" || lower.contains("_me") || lower.endsWith("me")
        ) return "github_whoami"
        if (lower.contains("repo") && (lower.contains("list") || lower.contains("check") || lower.contains("all") ||
                lower.contains("get") || lower.contains("show"))) return "github_list_repos"
        if (lower.contains("create") && lower.contains("repo")) return "github_create_repo"
        if (lower.contains("read") && lower.contains("file")) return "github_read_file"
        if (lower.contains("write") && lower.contains("file")) return "github_write_file"
        if (lower.contains("push") && lower.contains("file")) return "github_push_files"
        if (lower.contains("issue") && (lower.contains("create") || lower.contains("new") || lower.contains("add"))) return "github_create_issue"
        if (lower.contains("issue")) return "github_list_issues"
        if (lower.contains("workflow") || lower.contains("action")) return "github_run_workflow"
        if (lower.contains("release")) return "github_create_release"
        if (lower.contains("branch")) return "github_create_branch"
        if (lower.contains("pull") || lower.contains("pr")) return "github_create_pull_request"
        return trimmed
    }

    private data class ToolBlock(val body: String, val fullBlock: String)

    private fun extractToolBlock(raw: String): ToolBlock? {
        val lines = raw.lines()
        // Handle inline fence: ```tool {...}``` on a single line.
        val inlineIdx = lines.indexOfFirst { it.trim().matches(Regex("^```tool\\s*\\{.*\\}```$")) }
        if (inlineIdx >= 0) {
            val trimmed = lines[inlineIdx].trim()
            val body = trimmed.removePrefix("```tool").trim().removeSuffix("```").trim()
            return ToolBlock(body = body, fullBlock = lines[inlineIdx])
        }
        // fallback below only if no standard block
        val start = lines.indexOfFirst { it.trim().startsWith("```tool") }
        if (start >= 0) {
            var end = -1
            for (i in start + 1 until lines.size) {
                if (lines[i].trim() == "```") {
                    end = i
                    break
                }
            }
            if (end > start) {
                return ToolBlock(
                    body = lines.subList(start + 1, end).joinToString("\n"),
                    fullBlock = lines.subList(start, end + 1).joinToString("\n")
                )
            }
            // Unclosed fence: treat the remaining lines as the attempted tool block.
            return ToolBlock(
                body = lines.subList(start + 1, lines.size).joinToString("\n"),
                fullBlock = lines.subList(start, lines.size).joinToString("\n")
            )
        }

        val open = raw.indexOf("<tool>")
        val close = raw.indexOf("</tool>", startIndex = if (open >= 0) open else 0)
        if (open >= 0 && close > open) {
            return ToolBlock(
                body = raw.substring(open + 6, close).trim(),
                fullBlock = raw.substring(open, close + 7)
            )
        }
        return null
    }

    private fun schema(
        required: List<String> = emptyList(),
        props: JsonObjectBuilder.() -> Unit
    ): JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") { props() }
        if (required.isNotEmpty()) {
            put("required", buildJsonArray { required.forEach { add(JsonPrimitive(it)) } })
        }
    }

    private fun JsonObjectBuilder.required(
        name: String,
        type: String,
        description: String,
        enumValues: List<String>? = null
    ) = property(name, type, description, enumValues)

    private fun JsonObjectBuilder.optional(
        name: String,
        type: String,
        description: String,
        enumValues: List<String>? = null
    ) = property(name, type, description, enumValues)

    private fun JsonObjectBuilder.property(
        name: String,
        type: String,
        description: String,
        enumValues: List<String>?
    ) {
        putJsonObject(name) {
            put("type", type)
            put("description", description)
            if (type == "object") {
                put("additionalProperties", JsonPrimitive(true))
            }
            if (!enumValues.isNullOrEmpty()) {
                put("enum", JsonArray(enumValues.map { JsonPrimitive(it) }))
            }
        }
    }
}
