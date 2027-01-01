package com.kodex.agent.agent

import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import com.kodex.agent.data.AppSettings
import com.kodex.agent.data.KodexJson
import com.kodex.agent.data.PluginConfig
import com.kodex.agent.data.SshProfile
import com.kodex.agent.data.WorkspaceRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URLEncoder
import java.util.Base64
import java.util.Properties
import java.util.concurrent.TimeUnit

class ToolExecutor(
    private val workspace: WorkspaceRepository
) {
    private val json = KodexJson
    private val prettyJson = kotlinx.serialization.json.Json { prettyPrint = true }
    private val mediaTypeJson = "application/json; charset=utf-8".toMediaType()
    private val http = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .build()

    suspend fun execute(call: ToolCall, settings: AppSettings): ToolExecutionResult =
        withContext(Dispatchers.IO) {
            try {
                when {
                    call.name.startsWith("plugin_") -> executePlugin(call, settings)
                    else -> when (call.name) {
                        "list_files" -> listFiles(call.arguments)
                        "read_file" -> readFile(call.arguments)
                        "write_file" -> writeFile(call.arguments)
                        "delete_file" -> deleteFile(call.arguments)
                        "search_files" -> searchFiles(call.arguments)
                        "shell_exec" -> shellExec(call.arguments)
                        "http_request" -> httpRequest(call.arguments)
                        "github_create_repo" -> githubCreateRepo(call.arguments, settings)
                        "github_whoami" -> githubWhoAmI(settings)
                        "github_list_repos" -> githubListRepos(call.arguments, settings)
                        "github_read_file" -> githubReadFile(call.arguments, settings)
                        "github_write_file" -> githubWriteFile(call.arguments, settings)
                        "github_list_issues" -> githubListIssues(call.arguments, settings)
                        "github_create_issue" -> githubCreateIssue(call.arguments, settings)
                        "github_api" -> githubGeneric(call.arguments, settings)
                        "github_run_workflow" -> githubRunWorkflow(call.arguments, settings)
                        "github_create_release" -> githubCreateRelease(call.arguments, settings)
                        "github_create_branch" -> githubCreateBranch(call.arguments, settings)
                        "github_create_pull_request" -> githubCreatePullRequest(call.arguments, settings)
                        "github_push_files" -> githubPushFiles(call.arguments, settings)
                        "vercel_list_projects" -> vercelListProjects(settings)
                        "vercel_list_deployments" -> vercelListDeployments(call.arguments, settings)
                        "vercel_api" -> vercelGeneric(call.arguments, settings)
                        "supabase_list_projects" -> supabaseListProjects(settings)
                        "supabase_run_sql" -> supabaseRunSql(call.arguments, settings)
                        "supabase_api" -> supabaseGeneric(call.arguments, settings)
                        "ssh_exec" -> sshExec(call.arguments, settings)
                        "ssh_read_file" -> sshReadFile(call.arguments, settings)
                        "ssh_write_file" -> sshWriteFile(call.arguments, settings)
                        else -> ToolExecutionResult(false, "Tool tidak dikenal: ${call.name}. Gunakan salah satu tool yang terdaftar, misal github_whoami atau github_list_repos.")
                    }
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                ToolExecutionResult(false, error.message ?: error.javaClass.simpleName)
            }
        }

    suspend fun runTerminal(command: String): ToolExecutionResult = withContext(Dispatchers.IO) {
        try {
            shellExec(buildJsonObject {
                put("command", command)
                put("timeout_seconds", 30)
            })
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            ToolExecutionResult(false, error.message ?: error.javaClass.simpleName)
        }
    }

    // ---------- Workspace & terminal ----------

    private fun listFiles(args: JsonObject): ToolExecutionResult {
        val prefix = workspace.normalizePath(args.stringArg("path", ""))
        val files = workspace.listFiles().filter {
            prefix.isBlank() || it.path == prefix || it.path.startsWith("$prefix/")
        }
        if (files.isEmpty()) {
            return ToolExecutionResult(true, if (prefix.isBlank()) "Workspace masih kosong." else "Tidak ada file di '$prefix'.")
        }
        return ToolExecutionResult(
            true,
            files.joinToString("\n") { "${it.path} (${it.size} B)" }
        )
    }

    private fun readFile(args: JsonObject): ToolExecutionResult {
        val path = args.stringArg("path")
        require(path.isNotBlank()) { "Argumen 'path' wajib diisi." }
        val content = workspace.read(path)
        return ToolExecutionResult(true, truncateOutput(content.ifEmpty { "(file kosong)" }))
    }

    private fun writeFile(args: JsonObject): ToolExecutionResult {
        val path = args.stringArg("path")
        val content = args.stringArg("content")
        require(path.isNotBlank()) { "Argumen 'path' wajib diisi." }
        val file = workspace.write(path, content)
        return ToolExecutionResult(true, "Berhasil menulis ${file.path} (${file.size} B).")
    }

    private fun deleteFile(args: JsonObject): ToolExecutionResult {
        val path = args.stringArg("path")
        require(path.isNotBlank()) { "Argumen 'path' wajib diisi." }
        val deleted = workspace.delete(path)
        return ToolExecutionResult(deleted, if (deleted) "Berhasil menghapus $path." else "Gagal menghapus $path.")
    }

    private fun searchFiles(args: JsonObject): ToolExecutionResult {
        val query = args.stringArg("query")
        val path = args.stringArg("path", "")
        return ToolExecutionResult(true, workspace.search(query, path))
    }

    private fun shellExec(args: JsonObject): ToolExecutionResult {
        val command = args.stringArg("command")
        require(command.isNotBlank()) { "Argumen 'command' wajib diisi." }
        val timeout = args.intArg("timeout_seconds", 30).coerceIn(1, 120)
        val process = ProcessBuilder("/system/bin/sh", "-c", command)
            .directory(workspace.root)
            .redirectErrorStream(true)
            .apply {
                environment()["HOME"] = workspace.root.absolutePath
                environment()["TMPDIR"] = workspace.root.absolutePath
            }
            .start()

        val output = StringBuilder()
        val reader = Thread {
            runCatching {
                process.inputStream.bufferedReader().use { buffered ->
                    val buffer = CharArray(4096)
                    while (true) {
                        val read = buffered.read(buffer)
                        if (read < 0) break
                        synchronized(output) { output.append(buffer, 0, read) }
                        if (output.length > 500_000) {
                            // Keep bounded; the process can still run to completion.
                            synchronized(output) { output.setLength(500_000) }
                        }
                    }
                }
            }
        }
        reader.start()
        val finished = process.waitFor(timeout.toLong(), TimeUnit.SECONDS)
        if (!finished) {
            process.destroy()
            process.destroyForcibly()
            process.waitFor(1, TimeUnit.SECONDS)
        }
        reader.join(1500)

        val raw = synchronized(output) { output.toString() }.trimEnd()
        val exit = if (finished) runCatching { process.exitValue() }.getOrDefault(-1) else -1
        val header = buildString {
            append("exit_code=").append(exit)
            if (!finished) append(" (timeout ${timeout}s)")
            append("\n")
        }
        val body = raw.ifBlank { "(tidak ada output)" }
        return ToolExecutionResult(
            success = finished && exit == 0,
            output = truncateOutput(header + body)
        )
    }

    private fun httpRequest(args: JsonObject): ToolExecutionResult {
        val method = args.stringArg("method", "GET").trim().uppercase()
        val url = args.stringArg("url").trim()
        require(url.startsWith("http://") || url.startsWith("https://")) {
            "URL harus diawali http:// atau https://"
        }
        val headers = args.objArg("headers") ?: buildJsonObject { }
        val body = args.stringArg("body", "")
        val result = executeHttp(method, url, headersToStringMap(headers), body.ifBlank { null })
        val formatted = if (result.text.isBlank()) "(body kosong)" else prettyIfJson(result.text)
        return ToolExecutionResult(result.success, truncateOutput("HTTP ${result.status}\n$formatted"))
    }

    // ---------- HTTP / API helpers ----------

    private data class HttpResult(val success: Boolean, val status: Int, val text: String)

    private fun executeHttp(
        method: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        body: String? = null
    ): HttpResult {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", "Kodex-Agent/1.0 (Android)")
        headers.forEach { (key, value) -> builder.header(key, value) }

        val upper = method.uppercase()
        val requestBody = if (body != null && upper != "GET" && upper != "HEAD") {
            body.toRequestBody(mediaTypeJson)
        } else null
        builder.method(upper, requestBody)

        http.newCall(builder.build()).execute().use { response ->
            val text = runCatching { response.peekBody(1_000_000).string() }.getOrDefault("")
            return HttpResult(response.isSuccessful, response.code, text)
        }
    }

    private fun executeJsonApi(
        method: String,
        url: String,
        token: String,
        body: JsonElement? = null,
        extraHeaders: Map<String, String> = emptyMap()
    ): ApiResult {
        val headers = linkedMapOf(
            "Authorization" to "Bearer $token",
            "Accept" to "application/json"
        )
        headers.putAll(extraHeaders)
        val bodyText = body?.toString()
        val result = executeHttp(method, url, headers, bodyText)
        return ApiResult(result.success, result.status, result.text)
    }

    private data class ApiResult(val success: Boolean, val status: Int, val text: String) {
        fun element(): JsonElement? = runCatching { KodexJson.parseToJsonElement(text) }.getOrNull()

        fun errorMessage(): String {
            val obj = element() as? JsonObject
            val message = obj?.get("message")?.jsonPrimitive?.contentOrNull
                ?: text.take(500)
            return "HTTP $status: $message"
        }

        fun requireSuccess(label: String): ApiResult {
            if (!success) throw IOException("$label API ${errorMessage()}")
            return this
        }
    }

    private fun prettyIfJson(text: String): String {
        val element = runCatching { KodexJson.parseToJsonElement(text) }.getOrNull() ?: return text
        return runCatching { prettyJson.encodeToString(JsonElement.serializer(), element) }.getOrDefault(text)
    }

    private fun headersToStringMap(obj: JsonObject): Map<String, String> =
        obj.mapNotNull { (key, value) ->
            val text = runCatching { value.jsonPrimitive.contentOrNull }.getOrNull()
            if (text != null) key to text else null
        }.toMap()

    private fun jsonOrNull(text: String): JsonElement? =
        runCatching { KodexJson.parseToJsonElement(text) }.getOrNull()

    // ---------- GitHub ----------

    private fun githubToken(settings: AppSettings): String {
        val token = settings.githubToken.trim()
        if (token.isBlank()) {
            throw IllegalStateException("Token GitHub belum diatur. Buka tab Koneksi, lalu hubungkan GitHub.")
        }
        return token
    }

    private fun resolveRepo(settings: AppSettings, repoArg: String): Pair<String, String> {
        val repo = repoArg.trim().removePrefix("https://github.com/").trim('/')
        if (repo.contains("/")) {
            val parts = repo.split("/")
            require(parts.size >= 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                "Format repo harus 'owner/repo' atau 'repo'."
            }
            return parts[0] to parts[1].removeSuffix(".git")
        }
        require(repo.isNotBlank()) { "Argumen 'repo' wajib diisi." }
        val owner = settings.githubUsername.trim().removePrefix("@")
        if (owner.isBlank()) {
            throw IllegalStateException("Gunakan format 'owner/repo' atau isi username GitHub di tab Koneksi.")
        }
        return owner to repo
    }

    private fun encodePath(path: String): String =
        path.trim().trimStart('/').split("/").filter { it.isNotEmpty() }
            .joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }

    private fun githubApi(
        settings: AppSettings,
        method: String,
        path: String,
        body: JsonElement? = null
    ): ApiResult {
        val url = if (path.startsWith("http://") || path.startsWith("https://")) path
        else "https://api.github.com/${path.trimStart('/')}"
        return executeJsonApi(
            method = method,
            url = url,
            token = githubToken(settings),
            body = body,
            extraHeaders = mapOf(
                "Accept" to "application/vnd.github+json",
                "X-GitHub-Api-Version" to "2022-11-28"
            )
        )
    }

    private fun githubCreateRepo(args: JsonObject, settings: AppSettings): ToolExecutionResult {
        val name = args.stringArg("name").trim()
        require(name.isNotBlank()) { "Argumen 'name' wajib diisi." }
        val payload = buildJsonObject {
            put("name", name)
            put("description", args.stringArg("description", ""))
            put("private", args.boolArg("private", false))
            put("auto_init", args.boolArg("auto_init", true))
        }
        val result = githubApi(settings, "POST", "/user/repos", payload).requireSuccess("GitHub")
        val obj = result.element() as? JsonObject
        val fullName = obj?.get("full_name")?.jsonPrimitive?.contentOrNull ?: name
        val url = obj?.get("html_url")?.jsonPrimitive?.contentOrNull.orEmpty()
        val branch = obj?.get("default_branch")?.jsonPrimitive?.contentOrNull ?: "main"
        return ToolExecutionResult(true, "Repository dibuat: $fullName\nURL: $url\nDefault branch: $branch")
    }

    private fun githubWhoAmI(settings: AppSettings): ToolExecutionResult {
        val result = githubApi(settings, "GET", "/user").requireSuccess("GitHub")
        val obj = result.element() as? JsonObject ?: return ToolExecutionResult(false, "Respons GitHub tidak dikenali.")
        val login = obj["login"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val repos = obj["public_repos"]?.jsonPrimitive?.intOrNull ?: 0
        val url = obj["html_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
        return ToolExecutionResult(true, "Login: $login\nNama: ${name.ifBlank { "-" }}\nRepo publik: $repos\nProfil: $url")
    }

    private fun githubListRepos(args: JsonObject, settings: AppSettings): ToolExecutionResult {
        val perPage = args.intArg("per_page", 20).coerceIn(1, 100)
        val result = githubApi(settings, "GET", "/user/repos?per_page=$perPage&sort=updated").requireSuccess("GitHub")
        val arr = result.element() as? JsonArray ?: return ToolExecutionResult(false, "Respons GitHub bukan array.")
        if (arr.isEmpty()) return ToolExecutionResult(true, "Belum ada repository.")
        val lines = arr.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val fullName = obj["full_name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val private = obj["private"]?.jsonPrimitive?.booleanOrNull == true
            val desc = obj["description"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val language = obj["language"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val branch = obj["default_branch"]?.jsonPrimitive?.contentOrNull.orEmpty()
            buildString {
                append(fullName).append(if (private) " [private]" else "")
                if (language.isNotBlank()) append(" • $language")
                if (branch.isNotBlank()) append(" • $branch")
                if (desc.isNotBlank()) append("\n  ").append(desc.take(160))
            }
        }
        return ToolExecutionResult(true, lines.joinToString("\n"))
    }

    private fun githubReadFile(args: JsonObject, settings: AppSettings): ToolExecutionResult {
        val (owner, repo) = resolveRepo(settings, args.stringArg("repo"))
        val path = args.stringArg("path").trim().trimStart('/')
        require(path.isNotBlank()) { "Argumen 'path' wajib diisi." }
        val ref = args.optStringArg("ref")
        val query = if (ref != null) "?ref=${URLEncoder.encode(ref, "UTF-8")}" else ""
        val result = githubApi(settings, "GET", "/repos/$owner/$repo/contents/${encodePath(path)}$query")
            .requireSuccess("GitHub")
        return when (val element = result.element()) {
            is JsonArray -> {
                val lines = element.mapNotNull { item ->
                    val obj = item as? JsonObject ?: return@mapNotNull null
                    val type = obj["type"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val p = obj["path"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val size = obj["size"]?.jsonPrimitive?.intOrNull
                    if (type == "dir") "DIR  $p/" else "FILE $p${if (size != null) " ($size B)" else ""}"
                }
                ToolExecutionResult(true, "Isi folder $path:\n" + lines.joinToString("\n"))
            }
            is JsonObject -> {
                val type = element["type"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (type != "file") {
                    ToolExecutionResult(false, "Path '$path' bukan file (type=$type).")
                } else {
                    val encoded = element["content"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    if (encoded.isNotBlank()) {
                        val decoded = runCatching {
                            String(Base64.getMimeDecoder().decode(encoded), Charsets.UTF_8)
                        }.getOrElse { encoded }
                        ToolExecutionResult(true, truncateOutput("File: $owner/$repo/$path\n\n$decoded"))
                    } else {
                        val downloadUrl = element["download_url"]?.jsonPrimitive?.contentOrNull
                        if (downloadUrl != null) {
                            val raw = executeHttp("GET", downloadUrl, mapOf("Authorization" to "Bearer ${githubToken(settings)}"))
                            ToolExecutionResult(raw.success, truncateOutput(raw.text.ifBlank { "(file kosong)" }))
                        } else {
                            ToolExecutionResult(false, "Isi file tidak tersedia (mungkin file terlalu besar untuk Contents API).")
                        }
                    }
                }
            }
            else -> ToolExecutionResult(false, "Respons GitHub tidak dikenali.")
        }
    }

    private fun githubWriteFile(args: JsonObject, settings: AppSettings): ToolExecutionResult {
        val (owner, repo) = resolveRepo(settings, args.stringArg("repo"))
        val path = args.stringArg("path").trim().trimStart('/')
        val content = args.stringArg("content")
        val message = args.stringArg("message").ifBlank { "Update $path via Kodex" }
        val branch = args.optStringArg("branch")
        require(path.isNotBlank()) { "Argumen 'path' wajib diisi." }

        var sha = args.optStringArg("sha")
        if (sha == null) {
            val refQuery = if (branch != null) "?ref=${URLEncoder.encode(branch, "UTF-8")}" else ""
            val existing = githubApi(settings, "GET", "/repos/$owner/$repo/contents/${encodePath(path)}$refQuery")
            if (existing.status == 404) {
                sha = null
            } else if (existing.success) {
                sha = (existing.element() as? JsonObject)?.get("sha")?.jsonPrimitive?.contentOrNull
            } else {
                // An empty repository returns 404 "This repository is empty" — that is fine.
                val messageText = existing.errorMessage()
                if (!messageText.contains("empty", ignoreCase = true)) {
                    throw IOException("GitHub API $messageText")
                }
            }
        }

        val payload = buildJsonObject {
            put("message", message)
            put("content", Base64.getEncoder().encodeToString(content.toByteArray(Charsets.UTF_8)))
            if (branch != null) put("branch", branch)
            if (sha != null) put("sha", sha!!)
        }
        val result = githubApi(settings, "PUT", "/repos/$owner/$repo/contents/${encodePath(path)}", payload)
            .requireSuccess("GitHub")
        val obj = result.element() as? JsonObject
        val commitSha = obj?.get("commit")?.jsonObject?.get("sha")?.jsonPrimitive?.contentOrNull.orEmpty()
        val commitUrl = obj?.get("commit")?.jsonObject?.get("html_url")?.jsonPrimitive?.contentOrNull.orEmpty()
        val action = if (sha == null) "dibuat" else "diperbarui"
        return ToolExecutionResult(
            true,
            "File $path berhasil $action di $owner/$repo.\nCommit: ${commitSha.take(12)}\n$commitUrl"
        )
    }

    private fun githubListIssues(args: JsonObject, settings: AppSettings): ToolExecutionResult {
        val (owner, repo) = resolveRepo(settings, args.stringArg("repo"))
        val state = args.stringArg("state", "open").let { if (it in listOf("open", "closed", "all")) it else "open" }
        val result = githubApi(settings, "GET", "/repos/$owner/$repo/issues?state=$state&per_page=20")
            .requireSuccess("GitHub")
        val arr = result.element() as? JsonArray ?: return ToolExecutionResult(false, "Respons GitHub bukan array.")
        val issues = arr.mapNotNull { it as? JsonObject }.filter { it["pull_request"] == null }
        if (issues.isEmpty()) return ToolExecutionResult(true, "Tidak ada issue dengan state '$state'.")
        val lines = issues.map { issue ->
            val number = issue["number"]?.jsonPrimitive?.intOrNull ?: 0
            val title = issue["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val user = issue["user"]?.jsonObject?.get("login")?.jsonPrimitive?.contentOrNull.orEmpty()
            val issueState = issue["state"]?.jsonPrimitive?.contentOrNull.orEmpty()
            "#$number [$issueState] $title — @$user"
        }
        return ToolExecutionResult(true, lines.joinToString("\n"))
    }

    private fun githubCreateIssue(args: JsonObject, settings: AppSettings): ToolExecutionResult {
        val (owner, repo) = resolveRepo(settings, args.stringArg("repo"))
        val title = args.stringArg("title").trim()
        require(title.isNotBlank()) { "Argumen 'title' wajib diisi." }
        val payload = buildJsonObject {
            put("title", title)
            put("body", args.stringArg("body", ""))
        }
        val result = githubApi(settings, "POST", "/repos/$owner/$repo/issues", payload).requireSuccess("GitHub")
        val obj = result.element() as? JsonObject
        val number = obj?.get("number")?.jsonPrimitive?.intOrNull
        val url = obj?.get("html_url")?.jsonPrimitive?.contentOrNull.orEmpty()
        return ToolExecutionResult(true, "Issue #$number berhasil dibuat.\n$url")
    }

    private fun githubGeneric(args: JsonObject, settings: AppSettings): ToolExecutionResult {
        val method = args.stringArg("method", "GET").uppercase()
        val path = args.stringArg("path").trim()
        require(path.isNotBlank()) { "Argumen 'path' wajib diisi." }
        val body = args.objArg("body")
        val result = githubApi(settings, method, path, body)
        if (!result.success) return ToolExecutionResult(false, "GitHub API ${result.errorMessage()}")
        val formatted = if (result.text.isBlank()) "(respons kosong)" else prettyIfJson(result.text)
        return ToolExecutionResult(true, truncateOutput(formatted))
    }

    private fun githubRunWorkflow(args: JsonObject, settings: AppSettings): ToolExecutionResult {
        val (owner, repo) = resolveRepo(settings, args.stringArg("repo"))
        val workflow = args.stringArg("workflow").trim()
        require(workflow.isNotBlank()) { "Argumen 'workflow' wajib diisi." }
        val ref = args.optStringArg("ref")
        val inputs = args.objArg("inputs")
        // resolve default branch if ref not given
        var branch = ref
        if (branch == null) {
            val repoInfo = githubApi(settings, "GET", "/repos/$owner/$repo").requireSuccess("GitHub")
            branch = (repoInfo.element() as? JsonObject)?.get("default_branch")?.jsonPrimitive?.contentOrNull ?: "main"
        }
        val payload = buildJsonObject {
            put("ref", branch!!)
            if (inputs != null) put("inputs", inputs)
        }
        val path = "/repos/$owner/$repo/actions/workflows/${URLEncoder.encode(workflow, "UTF-8")}/dispatches"
        githubApi(settings, "POST", path, payload).requireSuccess("GitHub")
        return ToolExecutionResult(true, "Workflow '$workflow' di-trigger pada branch '$branch' di $owner/$repo.")
    }

    private fun githubCreateRelease(args: JsonObject, settings: AppSettings): ToolExecutionResult {
        val (owner, repo) = resolveRepo(settings, args.stringArg("repo"))
        val tag = args.stringArg("tag").trim()
        require(tag.isNotBlank()) { "Argumen 'tag' wajib diisi." }
        val payload = buildJsonObject {
            put("tag_name", tag)
            put("name", args.stringArg("name", tag))
            put("body", args.stringArg("body", ""))
            put("draft", args.boolArg("draft", false))
            put("prerelease", args.boolArg("prerelease", false))
            val target = args.optStringArg("target_commitish")
            if (target != null) put("target_commitish", target)
        }
        val result = githubApi(settings, "POST", "/repos/$owner/$repo/releases", payload).requireSuccess("GitHub")
        val obj = result.element() as? JsonObject
        val url = obj?.get("html_url")?.jsonPrimitive?.contentOrNull.orEmpty()
        val id = obj?.get("id")?.jsonPrimitive?.contentOrNull.orEmpty()
        return ToolExecutionResult(true, "Release dibuat: $tag\nID: $id\nURL: $url")
    }

    private fun githubCreateBranch(args: JsonObject, settings: AppSettings): ToolExecutionResult {
        val (owner, repo) = resolveRepo(settings, args.stringArg("repo"))
        val branch = args.stringArg("branch").trim()
        require(branch.isNotBlank()) { "Argumen 'branch' wajib diisi." }
        val from = args.optStringArg("from")
        // resolve source sha
        val sourceRef = from ?: run {
            val repoInfo = githubApi(settings, "GET", "/repos/$owner/$repo").requireSuccess("GitHub")
            (repoInfo.element() as? JsonObject)?.get("default_branch")?.jsonPrimitive?.contentOrNull ?: "main"
        }
        val refResult = githubApi(settings, "GET", "/repos/$owner/$repo/git/ref/heads/$sourceRef")
        val sha = if (refResult.success) {
            (refResult.element() as? JsonObject)?.get("object")?.jsonObject?.get("sha")?.jsonPrimitive?.contentOrNull
        } else {
            // maybe sourceRef is a commit sha already
            sourceRef
        } ?: throw IllegalStateException("Gagal mendapatkan SHA sumber untuk branch '$sourceRef'.")
        val payload = buildJsonObject {
            put("ref", "refs/heads/$branch")
            put("sha", sha)
        }
        githubApi(settings, "POST", "/repos/$owner/$repo/git/refs", payload).requireSuccess("GitHub")
        return ToolExecutionResult(true, "Branch '$branch' dibuat di $owner/$repo dari '$sourceRef'.")
    }

    private fun githubCreatePullRequest(args: JsonObject, settings: AppSettings): ToolExecutionResult {
        val (owner, repo) = resolveRepo(settings, args.stringArg("repo"))
        val title = args.stringArg("title").trim()
        val head = args.stringArg("head").trim()
        val base = args.stringArg("base").trim()
        require(title.isNotBlank() && head.isNotBlank() && base.isNotBlank()) { "Argumen title/head/base wajib diisi." }
        val payload = buildJsonObject {
            put("title", title)
            put("head", head)
            put("base", base)
            put("body", args.stringArg("body", ""))
        }
        val result = githubApi(settings, "POST", "/repos/$owner/$repo/pulls", payload).requireSuccess("GitHub")
        val obj = result.element() as? JsonObject
        val number = obj?.get("number")?.jsonPrimitive?.intOrNull
        val url = obj?.get("html_url")?.jsonPrimitive?.contentOrNull.orEmpty()
        return ToolExecutionResult(true, "Pull request #$number dibuat.\n$url")
    }

    private fun githubPushFiles(args: JsonObject, settings: AppSettings): ToolExecutionResult {
        val (owner, repo) = resolveRepo(settings, args.stringArg("repo"))
        val message = args.stringArg("message").ifBlank { "Update via Kodex" }
        val branchArg = args.optStringArg("branch")
        // resolve branch
        val repoInfo = githubApi(settings, "GET", "/repos/$owner/$repo").requireSuccess("GitHub")
        val repoObj = repoInfo.element() as? JsonObject
        val defaultBranch = repoObj?.get("default_branch")?.jsonPrimitive?.contentOrNull ?: "main"
        val branch = branchArg ?: defaultBranch

        // get current commit sha of branch
        val refResult = githubApi(settings, "GET", "/repos/$owner/$repo/git/ref/heads/${URLEncoder.encode(branch, "UTF-8").replace("+", "%20")}")
        val parentSha = if (refResult.success) {
            (refResult.element() as? JsonObject)?.get("object")?.jsonObject?.get("sha")?.jsonPrimitive?.contentOrNull
        } else null

        // build tree entries
        val filesElement = args.get("files")
        val filesArray = filesElement as? kotlinx.serialization.json.JsonArray
            ?: throw IllegalStateException("Argumen 'files' harus array.")
        // create blobs
        val treeEntries = kotlinx.serialization.json.buildJsonArray {
            for (item in filesArray) {
                val obj = item as? JsonObject ?: continue
                val path = obj["path"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val content = obj["content"]?.jsonPrimitive?.contentOrNull.orEmpty()
                require(path.isNotBlank()) { "Setiap file butuh 'path'." }
                val blobPayload = buildJsonObject {
                    put("content", content)
                    put("encoding", "utf-8")
                }
                val blobResult = githubApi(settings, "POST", "/repos/$owner/$repo/git/blobs", blobPayload).requireSuccess("GitHub")
                val blobSha = (blobResult.element() as? JsonObject)?.get("sha")?.jsonPrimitive?.contentOrNull
                    ?: throw IllegalStateException("Gagal membuat blob untuk $path.")
                add(buildJsonObject {
                    put("path", path)
                    put("mode", "100644")
                    put("type", "blob")
                    put("sha", blobSha)
                })
            }
        }

        val baseTreeSha = if (parentSha != null) {
            val commitResult = githubApi(settings, "GET", "/repos/$owner/$repo/git/commits/$parentSha")
            (commitResult.element() as? JsonObject)?.get("tree")?.jsonObject?.get("sha")?.jsonPrimitive?.contentOrNull
        } else null

        val treePayload = buildJsonObject {
            if (baseTreeSha != null) put("base_tree", baseTreeSha)
            put("tree", treeEntries)
        }
        val treeResult = githubApi(settings, "POST", "/repos/$owner/$repo/git/trees", treePayload).requireSuccess("GitHub")
        val treeSha = (treeResult.element() as? JsonObject)?.get("sha")?.jsonPrimitive?.contentOrNull
            ?: throw IllegalStateException("Gagal membuat tree.")

        val commitPayload = buildJsonObject {
            put("message", message)
            put("tree", treeSha)
            if (parentSha != null) put("parents", kotlinx.serialization.json.buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive(parentSha)) })
        }
        val newCommitResult = githubApi(settings, "POST", "/repos/$owner/$repo/git/commits", commitPayload).requireSuccess("GitHub")
        val newCommitSha = (newCommitResult.element() as? JsonObject)?.get("sha")?.jsonPrimitive?.contentOrNull
            ?: throw IllegalStateException("Gagal membuat commit.")

        if (parentSha == null) {
            // create ref
            val createRefPayload = buildJsonObject {
                put("ref", "refs/heads/$branch")
                put("sha", newCommitSha)
            }
            githubApi(settings, "POST", "/repos/$owner/$repo/git/refs", createRefPayload).requireSuccess("GitHub")
        } else {
            val updateRefPayload = buildJsonObject {
                put("sha", newCommitSha)
                put("force", false)
            }
            githubApi(settings, "PATCH", "/repos/$owner/$repo/git/refs/heads/$branch", updateRefPayload).requireSuccess("GitHub")
        }
        return ToolExecutionResult(true, "Berhasil push ${filesArray.size} file ke $owner/$repo branch '$branch'.\nCommit: ${newCommitSha.take(12)}")
    }

    // ---------- Vercel ----------

    private fun vercelToken(settings: AppSettings): String {
        val token = settings.vercelToken.trim()
        if (token.isBlank()) throw IllegalStateException("Token Vercel belum diatur. Buka tab Koneksi, lalu hubungkan Vercel.")
        return token
    }

    private fun vercelApi(settings: AppSettings, method: String, path: String, body: JsonElement? = null): ApiResult {
        val url = if (path.startsWith("http")) path else "https://api.vercel.com/${path.trimStart('/')}"
        return executeJsonApi(method, url, vercelToken(settings), body)
    }

    private fun vercelListProjects(settings: AppSettings): ToolExecutionResult {
        val result = vercelApi(settings, "GET", "/v9/projects?limit=20").requireSuccess("Vercel")
        val arr = (result.element() as? JsonObject)?.get("projects") as? JsonArray
            ?: return ToolExecutionResult(false, "Respons Vercel tidak berisi daftar project.")
        if (arr.isEmpty()) return ToolExecutionResult(true, "Belum ada project Vercel.")
        val lines = arr.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            val name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val id = obj["id"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val framework = obj["framework"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val updated = obj["updatedAt"]?.jsonPrimitive?.contentOrNull.orEmpty()
            "$name\n  id=$id${if (framework.isNotBlank()) " • $framework" else ""}${if (updated.isNotBlank()) " • updated=$updated" else ""}"
        }
        return ToolExecutionResult(true, lines.joinToString("\n\n"))
    }

    private fun vercelListDeployments(args: JsonObject, settings: AppSettings): ToolExecutionResult {
        val limit = args.intArg("limit", 10).coerceIn(1, 50)
        val projectId = args.optStringArg("project_id")
        val query = buildString {
            append("?limit=").append(limit)
            if (projectId != null) append("&projectId=").append(URLEncoder.encode(projectId, "UTF-8"))
        }
        val result = vercelApi(settings, "GET", "/v6/deployments$query").requireSuccess("Vercel")
        val arr = (result.element() as? JsonObject)?.get("deployments") as? JsonArray
            ?: return ToolExecutionResult(false, "Respons Vercel tidak berisi daftar deployment.")
        if (arr.isEmpty()) return ToolExecutionResult(true, "Belum ada deployment.")
        val lines = arr.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            val name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val url = obj["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val state = obj["state"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val target = obj["target"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val created = obj["createdAt"]?.jsonPrimitive?.contentOrNull.orEmpty()
            buildString {
                append(name).append(" — ").append(state.ifBlank { "?" })
                if (target.isNotBlank()) append(" (").append(target).append(")")
                if (url.isNotBlank()) append("\n  https://").append(url)
                if (created.isNotBlank()) {
                    val seconds = created.toLongOrNull()?.let { if (it > 10_000_000_000L) it / 1000 else it }
                    if (seconds != null) append("\n  created=").append(java.util.Date(seconds * 1000).toString())
                }
            }
        }
        return ToolExecutionResult(true, lines.joinToString("\n\n"))
    }

    private fun vercelGeneric(args: JsonObject, settings: AppSettings): ToolExecutionResult {
        val method = args.stringArg("method", "GET").uppercase()
        val path = args.stringArg("path").trim()
        require(path.isNotBlank()) { "Argumen 'path' wajib diisi." }
        val result = vercelApi(settings, method, path, args.objArg("body"))
        if (!result.success) return ToolExecutionResult(false, "Vercel API ${result.errorMessage()}")
        val formatted = if (result.text.isBlank()) "(respons kosong)" else prettyIfJson(result.text)
        return ToolExecutionResult(true, truncateOutput(formatted))
    }

    // ---------- Supabase ----------

    private fun supabaseToken(settings: AppSettings): String {
        val token = settings.supabaseToken.trim()
        if (token.isBlank()) throw IllegalStateException("Token Supabase belum diatur. Buka tab Koneksi, lalu hubungkan Supabase.")
        return token
    }

    private fun supabaseApi(settings: AppSettings, method: String, path: String, body: JsonElement? = null): ApiResult {
        val url = if (path.startsWith("http")) path else "https://api.supabase.com/${path.trimStart('/')}"
        return executeJsonApi(method, url, supabaseToken(settings), body)
    }

    private fun supabaseListProjects(settings: AppSettings): ToolExecutionResult {
        val result = supabaseApi(settings, "GET", "/v1/projects").requireSuccess("Supabase")
        val arr = result.element() as? JsonArray ?: return ToolExecutionResult(false, "Respons Supabase bukan array.")
        if (arr.isEmpty()) return ToolExecutionResult(true, "Belum ada project Supabase.")
        val lines = arr.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            val ref = obj["id"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val region = obj["region"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val status = obj["status"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val dbHost = obj["database"]?.jsonObject?.get("host")?.jsonPrimitive?.contentOrNull.orEmpty()
            buildString {
                append(name).append("\n  ref=").append(ref)
                if (region.isNotBlank()) append(" • region=").append(region)
                if (status.isNotBlank()) append(" • status=").append(status)
                if (dbHost.isNotBlank()) append("\n  db=").append(dbHost)
            }
        }
        return ToolExecutionResult(true, lines.joinToString("\n\n"))
    }

    private fun supabaseRunSql(args: JsonObject, settings: AppSettings): ToolExecutionResult {
        val ref = args.stringArg("project_ref").trim()
        val query = args.stringArg("query").trim()
        require(ref.isNotBlank()) { "Argumen 'project_ref' wajib diisi." }
        require(query.isNotBlank()) { "Argumen 'query' wajib diisi." }
        val payload = buildJsonObject { put("query", query) }
        val result = supabaseApi(settings, "POST", "/v1/projects/$ref/database/query", payload).requireSuccess("Supabase")
        val formatted = if (result.text.isBlank()) "(query selesai, tanpa output)" else prettyIfJson(result.text)
        return ToolExecutionResult(true, truncateOutput(formatted))
    }

    private fun supabaseGeneric(args: JsonObject, settings: AppSettings): ToolExecutionResult {
        val method = args.stringArg("method", "GET").uppercase()
        val path = args.stringArg("path").trim()
        require(path.isNotBlank()) { "Argumen 'path' wajib diisi." }
        val result = supabaseApi(settings, method, path, args.objArg("body"))
        if (!result.success) return ToolExecutionResult(false, "Supabase API ${result.errorMessage()}")
        val formatted = if (result.text.isBlank()) "(respons kosong)" else prettyIfJson(result.text)
        return ToolExecutionResult(true, truncateOutput(formatted))
    }

    // ---------- SSH / VPS ----------

    private fun findProfile(settings: AppSettings, key: String): SshProfile {
        if (settings.sshProfiles.isEmpty()) {
            throw IllegalStateException("Belum ada koneksi SSH. Tambahkan VPS di tab Koneksi.")
        }
        val profile = settings.sshProfiles.firstOrNull {
            it.id == key || it.name.equals(key, ignoreCase = true)
        } ?: throw IllegalStateException(
            "Koneksi SSH '$key' tidak ditemukan. Tersedia: " +
                settings.sshProfiles.joinToString(", ") { "'${it.name}'" }
        )
        require(profile.host.isNotBlank() && profile.username.isNotBlank()) {
            "Koneksi SSH '${profile.name}' belum lengkap (host/username)."
        }
        return profile
    }

    private fun <T> withSsh(profile: SshProfile, block: (Session) -> T): T {
        val jsch = JSch()
        if (profile.authType == "key") {
            require(profile.privateKey.isNotBlank()) { "Private key untuk '${profile.name}' belum diisi." }
            val passphrase = profile.passphrase.ifBlank { null }?.toByteArray(Charsets.UTF_8)
            jsch.addIdentity(
                "kodex-${profile.id}",
                profile.privateKey.toByteArray(Charsets.UTF_8),
                null,
                passphrase
            )
        }
        val session = jsch.getSession(profile.username.trim(), profile.host.trim(), profile.port.coerceIn(1, 65535))
        if (profile.authType != "key") {
            session.setPassword(profile.password)
        }
        val config = Properties()
        config["StrictHostKeyChecking"] = "no"
        config["PreferredAuthentications"] = if (profile.authType == "key") "publickey" else "password,keyboard-interactive"
        session.setConfig(config)
        session.connect(15_000)
        try {
            return block(session)
        } finally {
            runCatching { session.disconnect() }
        }
    }

    private fun sshExec(args: JsonObject, settings: AppSettings): ToolExecutionResult {
        val profile = findProfile(settings, args.stringArg("connection"))
        val command = args.stringArg("command")
        require(command.isNotBlank()) { "Argumen 'command' wajib diisi." }
        val timeout = args.intArg("timeout_seconds", 30).coerceIn(1, 120)
        return withSsh(profile) { session ->
            val channel = session.openChannel("exec") as ChannelExec
            channel.setCommand(command)
            channel.setInputStream(null)
            val stderr = ByteArrayOutputStream()
            channel.setErrStream(stderr)
            val stdout = ByteArrayOutputStream()
            val input = channel.inputStream
            channel.connect(15_000)
            val reader = Thread { runCatching { input.copyTo(stdout) } }
            reader.start()
            val deadline = System.currentTimeMillis() + timeout * 1000L
            var timedOut = false
            while (channel.isConnected && System.currentTimeMillis() < deadline) {
                Thread.sleep(80)
            }
            if (channel.isConnected) {
                timedOut = true
                runCatching { channel.disconnect() }
            }
            reader.join(1500)
            val exit = runCatching { channel.exitStatus }.getOrDefault(-1)
            runCatching { channel.disconnect() }
            val combined = buildString {
                append(stdout.toString("UTF-8"))
                val errText = stderr.toString("UTF-8")
                if (errText.isNotBlank()) {
                    if (isNotEmpty()) append("\n")
                    append("[stderr]\n").append(errText)
                }
            }.trimEnd()
            val header = "host=${profile.host} exit_code=$exit" + if (timedOut) " (timeout ${timeout}s)" else ""
            ToolExecutionResult(
                success = !timedOut && exit == 0,
                output = truncateOutput("$header\n" + combined.ifBlank { "(tidak ada output)" })
            )
        }
    }

    private fun sshReadFile(args: JsonObject, settings: AppSettings): ToolExecutionResult {
        val profile = findProfile(settings, args.stringArg("connection"))
        val path = args.stringArg("path").trim()
        require(path.isNotBlank()) { "Argumen 'path' wajib diisi." }
        return withSsh(profile) { session ->
            val channel = session.openChannel("sftp") as ChannelSftp
            channel.connect(15_000)
            try {
                val out = ByteArrayOutputStream()
                channel.get(path, out)
                val text = out.toString("UTF-8")
                ToolExecutionResult(true, truncateOutput("File: ${profile.host}:$path\n\n${text.ifEmpty { "(file kosong)" }}"))
            } finally {
                runCatching { channel.disconnect() }
            }
        }
    }

    private fun sshWriteFile(args: JsonObject, settings: AppSettings): ToolExecutionResult {
        val profile = findProfile(settings, args.stringArg("connection"))
        val path = args.stringArg("path").trim()
        val content = args.stringArg("content")
        require(path.isNotBlank()) { "Argumen 'path' wajib diisi." }
        return withSsh(profile) { session ->
            val channel = session.openChannel("sftp") as ChannelSftp
            channel.connect(15_000)
            try {
                channel.put(ByteArrayInputStream(content.toByteArray(Charsets.UTF_8)), path, ChannelSftp.OVERWRITE)
                ToolExecutionResult(true, "Berhasil menulis ${profile.host}:$path (${content.toByteArray(Charsets.UTF_8).size} B).")
            } finally {
                runCatching { channel.disconnect() }
            }
        }
    }

    // ---------- Plugins ----------

    private fun executePlugin(call: ToolCall, settings: AppSettings): ToolExecutionResult {
        val plugin = settings.plugins.firstOrNull { it.enabled && it.toolName() == call.name }
            ?: return ToolExecutionResult(false, "Plugin untuk tool '${call.name}' tidak ditemukan atau nonaktif.")
        require(plugin.url.startsWith("http://") || plugin.url.startsWith("https://")) {
            "URL plugin '${plugin.name}' tidak valid."
        }
        val headerObj = runCatching { KodexJson.parseToJsonElement(plugin.headersJson).jsonObject }.getOrNull()
            ?: return ToolExecutionResult(false, "Headers JSON plugin '${plugin.name}' tidak valid.")
        val headers = headersToStringMap(headerObj).toMutableMap()
        val method = plugin.method.trim().uppercase().ifBlank { "POST" }

        val result: HttpResult = if (method == "GET" || method == "HEAD") {
            val base = plugin.url.toHttpUrlOrNull()
                ?: return ToolExecutionResult(false, "URL plugin tidak dapat diparse.")
            val urlBuilder = base.newBuilder()
            call.arguments.forEach { (key, value) ->
                val text = when (value) {
                    is JsonPrimitive -> value.contentOrNull ?: value.toString()
                    else -> value.toString()
                }
                urlBuilder.addQueryParameter(key, text)
            }
            executeHttp(method, urlBuilder.build().toString(), headers, null)
        } else {
            executeHttp(method, plugin.url, headers, call.arguments.toString())
        }
        val formatted = if (result.text.isBlank()) "(respons kosong)" else prettyIfJson(result.text)
        return ToolExecutionResult(result.success, truncateOutput("HTTP ${result.status}\n$formatted"))
    }
}
