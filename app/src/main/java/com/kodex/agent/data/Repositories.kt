package com.kodex.agent.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

val KodexJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    prettyPrint = false
}

class SettingsRepository(context: Context) {
    private val prefs: SharedPreferences = createSecurePrefs(context.applicationContext)

    private fun createSecurePrefs(context: Context): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                "kodex_secure_settings",
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (_: Throwable) {
            // If the keystore is temporarily unavailable, keep the app usable.
            context.getSharedPreferences("kodex_secure_fallback", Context.MODE_PRIVATE)
        }
    }

    @Synchronized
    fun load(): AppSettings {
        val raw = prefs.getString(KEY_SETTINGS, null) ?: return AppSettings()
        return runCatching { KodexJson.decodeFromString<AppSettings>(raw) }
            .getOrElse { AppSettings() }
    }

    @Synchronized
    fun save(settings: AppSettings) {
        runCatching {
            prefs.edit().putString(KEY_SETTINGS, KodexJson.encodeToString(settings)).apply()
        }
    }

    companion object {
        private const val KEY_SETTINGS = "settings_json_v1"
    }
}

class ChatRepository(context: Context) {
    private val dir = File(context.filesDir, "chats").apply { mkdirs() }
    private val file = File(dir, "conversations.json")

    @Synchronized
    fun load(): List<Conversation> {
        if (!file.exists()) return emptyList()
        return runCatching {
            KodexJson.decodeFromString<List<Conversation>>(file.readText())
        }.getOrElse { emptyList() }
    }

    @Synchronized
    fun save(conversations: List<Conversation>) {
        runCatching {
            val tmp = File(dir, "conversations.json.tmp")
            tmp.writeText(KodexJson.encodeToString(conversations))
            if (file.exists()) file.delete()
            tmp.renameTo(file)
        }
    }
}

class WorkspaceRepository(context: Context) {
    val root: File = File(context.filesDir, "workspace").apply { mkdirs() }

    fun normalizePath(path: String): String {
        var clean = path.replace('\\', '/').trim()
        while (clean.startsWith("./")) clean = clean.removePrefix("./")
        clean = clean.trimStart('/')
        if (clean == "workspace") clean = ""
        if (clean.startsWith("workspace/")) clean = clean.removePrefix("workspace/")
        return clean.trimEnd('/')
    }

    fun resolve(path: String): File {
        val clean = normalizePath(path)
        val target = if (clean.isBlank()) root else File(root, clean)
        val canonicalRoot = root.canonicalFile
        val canonicalTarget = target.canonicalFile
        if (canonicalTarget != canonicalRoot &&
            !canonicalTarget.path.startsWith(canonicalRoot.path + File.separator)
        ) {
            throw IllegalArgumentException("Path di luar workspace tidak diizinkan: $path")
        }
        return canonicalTarget
    }

    fun listFiles(): List<WorkspaceFile> {
        root.mkdirs()
        return root.walkTopDown()
            .filter { it.isFile }
            .map { WorkspaceFile(it.relativeTo(root).path.replace(File.separatorChar, '/'), it.length()) }
            .sortedBy { it.path.lowercase() }
            .toList()
    }

    fun read(path: String): String {
        val file = resolve(path)
        require(file.exists() && file.isFile) { "File tidak ditemukan: $path" }
        require(file.length() <= 2_000_000L) { "File terlalu besar untuk dibaca (maks 2 MB)." }
        return file.readText()
    }

    fun write(path: String, content: String): WorkspaceFile {
        require(normalizePath(path).isNotBlank()) { "Path file tidak boleh kosong." }
        val file = resolve(path)
        require(!file.isDirectory) { "Path tersebut adalah folder: $path" }
        file.parentFile?.mkdirs()
        file.writeText(content)
        return WorkspaceFile(file.relativeTo(root).path.replace(File.separatorChar, '/'), file.length())
    }

    fun delete(path: String): Boolean {
        val file = resolve(path)
        require(file.canonicalFile != root.canonicalFile) { "Workspace root tidak boleh dihapus." }
        if (file.isDirectory) {
            file.deleteRecursively()
            return true
        }
        return file.delete()
    }

    fun search(query: String, pathPrefix: String = ""): String {
        if (query.isBlank()) return "Query pencarian kosong."
        val start = if (pathPrefix.isBlank()) root else resolve(pathPrefix)
        if (!start.exists()) return "Path tidak ditemukan: $pathPrefix"
        val files = if (start.isFile) sequenceOf(start) else start.walkTopDown().filter { it.isFile }
        val matches = mutableListOf<String>()
        for (file in files) {
            if (file.length() > 512_000L) continue
            val rel = file.relativeTo(root).path.replace(File.separatorChar, '/')
            val text = runCatching { file.readText() }.getOrNull() ?: continue
            text.lineSequence().forEachIndexed { index, line ->
                if (line.contains(query, ignoreCase = true)) {
                    matches += "$rel:${index + 1}: ${line.trim().take(240)}"
                }
            }
            if (matches.size >= 80) break
        }
        return if (matches.isEmpty()) "Tidak ada hasil untuk: $query"
        else matches.take(80).joinToString("\n")
    }

    fun summary(): String {
        val files = listFiles()
        if (files.isEmpty()) return "(workspace masih kosong)"
        return files.take(30).joinToString("\n") { "${it.path} (${it.size} B)" } +
            if (files.size > 30) "\n... dan ${files.size - 30} file lain" else ""
    }
}
