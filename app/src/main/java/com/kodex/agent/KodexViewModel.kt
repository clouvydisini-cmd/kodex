package com.kodex.agent

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kodex.agent.agent.AgentCallbacks
import com.kodex.agent.agent.AgentEngine
import com.kodex.agent.agent.ToolExecutor
import com.kodex.agent.agent.ToolRegistry
import com.kodex.agent.data.AppSettings
import com.kodex.agent.data.ChatMessage
import com.kodex.agent.data.ChatRepository
import com.kodex.agent.data.Conversation
import com.kodex.agent.data.SettingsRepository
import com.kodex.agent.data.TerminalEntry
import com.kodex.agent.data.WorkspaceFile
import com.kodex.agent.data.WorkspaceRepository
import com.kodex.agent.data.newId
import com.kodex.agent.network.ConnectionTest
import com.kodex.agent.network.OpenAiClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class KodexTab(val title: String) {
    Chat("Chat"),
    Workspace("Workspace"),
    Connections("Koneksi"),
    Settings("Setelan")
}

data class PendingApproval(
    val messageId: String,
    val toolName: String,
    val argsPretty: String,
    val deferred: CompletableDeferred<Boolean>
)

data class ConnectionTestState(
    val loading: Boolean = false,
    val result: ConnectionTest? = null
)

data class KodexUiState(
    val settings: AppSettings = AppSettings(),
    val conversations: List<Conversation> = emptyList(),
    val activeConversationId: String? = null,
    val tab: KodexTab = KodexTab.Chat,
    val isRunning: Boolean = false,
    val draft: String = "",
    val pendingApproval: PendingApproval? = null,
    val files: List<WorkspaceFile> = emptyList(),
    val workspaceTab: Int = 0,
    val selectedFile: String? = null,
    val fileContent: String = "",
    val fileDirty: Boolean = false,
    val terminal: List<TerminalEntry> = emptyList(),
    val terminalRunning: Boolean = false,
    val connectionTest: ConnectionTestState = ConnectionTestState(),
    val snackbar: String? = null
)

class KodexViewModel(application: Application) : AndroidViewModel(application) {
    private val settingsRepository = SettingsRepository(application)
    private val chatRepository = ChatRepository(application)
    private val workspace = WorkspaceRepository(application)
    private val registry = ToolRegistry()
    private val client = OpenAiClient()
    private val executor = ToolExecutor(workspace)
    private val engine = AgentEngine(registry, executor, client, workspace)

    private val initialSettings = settingsRepository.load()
    private val initialConversations = chatRepository.load().sortedByDescending { it.updatedAt }

    private val _uiState = MutableStateFlow(
        KodexUiState(
            settings = initialSettings,
            conversations = initialConversations,
            activeConversationId = initialConversations.firstOrNull()?.id,
            files = workspace.listFiles()
        )
    )
    val uiState: StateFlow<KodexUiState> = _uiState.asStateFlow()

    private var agentJob: Job? = null
    private var approvalDeferred: CompletableDeferred<Boolean>? = null

    // ---------- Chat ----------

    fun updateDraft(text: String) {
        _uiState.update { it.copy(draft = text) }
    }

    fun sendMessage(text: String) {
        val prompt = text.trim()
        if (prompt.isBlank() || _uiState.value.isRunning) return

        val state = _uiState.value
        val existing = state.conversations.firstOrNull { it.id == state.activeConversationId }
        val userMessage = ChatMessage(role = "user", content = prompt)
        val base = existing ?: Conversation(title = makeTitle(prompt))
        val updated = base.copy(
            title = if (base.messages.none { it.role == "user" }) makeTitle(prompt) else base.title,
            messages = base.messages + userMessage,
            updatedAt = System.currentTimeMillis()
        )

        _uiState.update { current ->
            current.copy(
                conversations = (listOf(updated) + current.conversations.filterNot { it.id == updated.id })
                    .sortedByDescending { it.updatedAt },
                activeConversationId = updated.id,
                isRunning = true,
                draft = "",
                pendingApproval = null
            )
        }
        persistConversations()
        launchAgent(updated.id)
    }

    fun regenerateLast() {
        if (_uiState.value.isRunning) return
        val state = _uiState.value
        val conversation = state.conversations.firstOrNull { it.id == state.activeConversationId } ?: return
        val lastUserIndex = conversation.messages.indexOfLast { it.role == "user" }
        if (lastUserIndex < 0) return

        val updated = conversation.copy(
            messages = conversation.messages.take(lastUserIndex + 1),
            updatedAt = System.currentTimeMillis()
        )
        _uiState.update { current ->
            current.copy(
                conversations = current.conversations.map { if (it.id == updated.id) updated else it },
                isRunning = true,
                pendingApproval = null
            )
        }
        launchAgent(updated.id)
    }

    private fun launchAgent(conversationId: String) {
        approvalDeferred?.cancel()
        approvalDeferred = null
        agentJob?.cancel()

        agentJob = viewModelScope.launch {
            val conversation = _uiState.value.conversations.firstOrNull { it.id == conversationId }
            if (conversation == null) {
                _uiState.update { it.copy(isRunning = false) }
                return@launch
            }
            val callbacks = object : AgentCallbacks {
                override suspend fun onAssistantCreated(messageId: String) {
                    mutateConversation(conversationId) { conv ->
                        if (conv.messages.any { it.id == messageId }) conv
                        else conv.copy(
                            messages = conv.messages + ChatMessage(
                                id = messageId,
                                role = "assistant",
                                content = "",
                                isStreaming = true
                            )
                        )
                    }
                }

                override suspend fun onAssistantReset(messageId: String) {
                    updateMessage(conversationId, messageId) {
                        it.copy(content = "", isStreaming = true)
                    }
                }

                override suspend fun onAssistantDelta(messageId: String, delta: String) {
                    updateMessage(conversationId, messageId) {
                        it.copy(content = it.content + delta, isStreaming = true)
                    }
                }

                override suspend fun onAssistantComplete(
                    messageId: String,
                    content: String,
                    rawContent: String
                ) {
                    mutateConversation(conversationId) { conv ->
                        conv.copy(
                            messages = conv.messages.map { message ->
                                if (message.id == messageId) message.copy(
                                    content = content,
                                    rawContent = rawContent,
                                    isStreaming = false
                                ) else message
                            }
                        )
                    }
                    persistConversations()
                }

                override suspend fun onAssistantFailed(messageId: String, error: String) {
                    updateMessage(conversationId, messageId) {
                        it.copy(
                            role = "error",
                            content = error,
                            rawContent = null,
                            isStreaming = false
                        )
                    }
                    persistConversations()
                }

                override suspend fun onToolMessage(message: ChatMessage) {
                    mutateConversation(conversationId) { conv ->
                        conv.copy(messages = conv.messages + message)
                    }
                }

                override suspend fun onToolUpdated(message: ChatMessage) {
                    updateMessage(conversationId, message.id) { message }
                    persistConversations()
                }

                override suspend fun requestApproval(
                    messageId: String,
                    toolName: String,
                    argsPretty: String
                ): Boolean {
                    val deferred = CompletableDeferred<Boolean>()
                    approvalDeferred = deferred
                    _uiState.update { state ->
                        state.copy(
                            pendingApproval = PendingApproval(
                                messageId = messageId,
                                toolName = toolName,
                                argsPretty = argsPretty,
                                deferred = deferred
                            )
                        )
                    }
                    return try {
                        deferred.await()
                    } finally {
                        if (approvalDeferred === deferred) approvalDeferred = null
                        _uiState.update { state ->
                            if (state.pendingApproval?.deferred === deferred) state.copy(pendingApproval = null)
                            else state
                        }
                    }
                }

                override suspend fun onNotice(text: String) {
                    mutateConversation(conversationId) { conv ->
                        conv.copy(messages = conv.messages + ChatMessage(role = "error", content = text))
                    }
                    persistConversations()
                }
            }

            try {
                engine.run(conversation, _uiState.value.settings, callbacks)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                callbacks.onNotice(error.message ?: "Terjadi kesalahan saat menjalankan agent.")
            } finally {
                val wasCancelled = !isActive
                withContext(NonCancellable) {
                    if (wasCancelled) markInterrupted(conversationId)
                    approvalDeferred?.let { if (!it.isCompleted) it.complete(false) }
                    approvalDeferred = null
                    _uiState.update { state ->
                        state.copy(isRunning = false, pendingApproval = null)
                    }
                    persistConversations()
                }
            }
        }
    }

    fun resolveApproval(approved: Boolean) {
        val pending = _uiState.value.pendingApproval ?: return
        _uiState.update { it.copy(pendingApproval = null) }
        if (!pending.deferred.isCompleted) pending.deferred.complete(approved)
    }

    fun stopAgent() {
        approvalDeferred?.let { if (!it.isCompleted) it.complete(false) }
        agentJob?.cancel()
    }

    private fun markInterrupted(conversationId: String) {
        mutateConversation(conversationId) { conv ->
            conv.copy(
                messages = conv.messages.map { message ->
                    when {
                        message.isStreaming -> message.copy(
                            role = if (message.content.isBlank()) "error" else "assistant",
                            content = if (message.content.isBlank()) "Dihentikan oleh pengguna."
                            else message.content + "\n\n_(dihentikan)_",
                            isStreaming = false
                        )
                        message.role == "tool" && (message.toolStatus == "running" || message.toolStatus == "pending") ->
                            message.copy(
                                content = "Dihentikan oleh pengguna.",
                                toolStatus = "error"
                            )
                        else -> message
                    }
                }
            )
        }
    }

    private fun mutateConversation(id: String, transform: (Conversation) -> Conversation) {
        _uiState.update { state ->
            state.copy(
                conversations = state.conversations
                    .map { if (it.id == id) transform(it).copy(updatedAt = System.currentTimeMillis()) else it }
                    .sortedByDescending { it.updatedAt }
            )
        }
    }

    private fun updateMessage(conversationId: String, messageId: String, transform: (ChatMessage) -> ChatMessage) {
        mutateConversation(conversationId) { conv ->
            conv.copy(messages = conv.messages.map { if (it.id == messageId) transform(it) else it })
        }
    }

    private fun persistConversations() {
        chatRepository.save(_uiState.value.conversations)
    }

    private fun makeTitle(prompt: String): String {
        val firstLine = prompt.lineSequence().firstOrNull().orEmpty().trim()
        val title = firstLine.ifBlank { "Percakapan baru" }.take(48)
        return if (firstLine.length > 48) "$title…" else title
    }

    fun newChat() {
        if (_uiState.value.isRunning) {
            showSnackbar("Hentikan agent dulu sebelum membuka chat baru.")
            return
        }
        _uiState.update { it.copy(activeConversationId = null, tab = KodexTab.Chat) }
    }

    fun selectConversation(id: String) {
        if (_uiState.value.isRunning) {
            showSnackbar("Hentikan agent dulu sebelum berpindah percakapan.")
            return
        }
        _uiState.update { it.copy(activeConversationId = id, tab = KodexTab.Chat) }
    }

    fun deleteConversation(id: String) {
        if (_uiState.value.isRunning) {
            showSnackbar("Hentikan agent dulu sebelum menghapus percakapan.")
            return
        }
        _uiState.update { state ->
            val remaining = state.conversations.filterNot { it.id == id }
            val nextActive = if (state.activeConversationId == id) remaining.firstOrNull()?.id else state.activeConversationId
            state.copy(conversations = remaining, activeConversationId = nextActive)
        }
        persistConversations()
    }

    // ---------- Navigation & settings ----------

    fun setTab(tab: KodexTab) {
        _uiState.update { it.copy(tab = tab) }
    }

    fun setWorkspaceTab(index: Int) {
        _uiState.update { it.copy(workspaceTab = index) }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val old = _uiState.value.settings
        val updated = transform(old)
        settingsRepository.save(updated)
        val endpointChanged = old.baseUrl != updated.baseUrl ||
            old.apiKey != updated.apiKey ||
            old.model != updated.model ||
            old.streaming != updated.streaming
        _uiState.update { state ->
            state.copy(
                settings = updated,
                connectionTest = if (endpointChanged) ConnectionTestState() else state.connectionTest
            )
        }
    }

    fun testModelConnection() {
        if (_uiState.value.connectionTest.loading) return
        _uiState.update { it.copy(connectionTest = ConnectionTestState(loading = true)) }
        viewModelScope.launch {
            val result = client.testConnection(_uiState.value.settings)
            _uiState.update { it.copy(connectionTest = ConnectionTestState(result = result)) }
        }
    }

    fun resetSystemPrompt() {
        updateSettings { it.copy(systemPrompt = com.kodex.agent.data.DEFAULT_SYSTEM_PROMPT) }
    }

    // ---------- Workspace ----------

    fun refreshFiles() {
        _uiState.update { it.copy(files = workspace.listFiles()) }
    }

    fun openFile(path: String) {
        runCatching { workspace.read(path) }.onSuccess { content ->
            _uiState.update {
                it.copy(selectedFile = path, fileContent = content, fileDirty = false, workspaceTab = 0)
            }
        }.onFailure { error ->
            showSnackbar(error.message ?: "Gagal membuka file.")
        }
    }

    fun closeFile() {
        _uiState.update { it.copy(selectedFile = null, fileContent = "", fileDirty = false) }
    }

    fun updateFileContent(content: String) {
        _uiState.update { it.copy(fileContent = content, fileDirty = true) }
    }

    fun saveFile() {
        val state = _uiState.value
        val path = state.selectedFile ?: return
        runCatching { workspace.write(path, state.fileContent) }.onSuccess {
            _uiState.update { it.copy(files = workspace.listFiles(), fileDirty = false) }
            showSnackbar("File disimpan: $path")
        }.onFailure { showSnackbar(it.message ?: "Gagal menyimpan file.") }
    }

    fun deleteSelectedFile() {
        val path = _uiState.value.selectedFile ?: return
        runCatching { workspace.delete(path) }.onSuccess {
            _uiState.update {
                it.copy(
                    files = workspace.listFiles(),
                    selectedFile = null,
                    fileContent = "",
                    fileDirty = false
                )
            }
            showSnackbar("File dihapus: $path")
        }.onFailure { showSnackbar(it.message ?: "Gagal menghapus file.") }
    }

    fun createFile(path: String) {
        val clean = path.trim()
        if (clean.isBlank()) {
            showSnackbar("Nama file tidak boleh kosong.")
            return
        }
        runCatching {
            val target = workspace.resolve(clean)
            require(!target.exists()) { "File sudah ada: $clean" }
            workspace.write(clean, "")
            workspace.listFiles()
        }.onSuccess { files ->
            _uiState.update { it.copy(files = files, workspaceTab = 0) }
            openFile(clean)
            showSnackbar("File dibuat: $clean")
        }.onFailure { showSnackbar(it.message ?: "Gagal membuat file.") }
    }

    fun runTerminal(command: String) {
        val clean = command.trim()
        if (clean.isBlank() || _uiState.value.terminalRunning) return
        val entry = TerminalEntry(command = clean, output = "", running = true)
        _uiState.update { state ->
            state.copy(terminal = (state.terminal + entry).takeLast(40), terminalRunning = true)
        }
        viewModelScope.launch {
            val result = executor.runTerminal(clean)
            _uiState.update { state ->
                state.copy(
                    terminal = state.terminal.map { current ->
                        if (current.id == entry.id) current.copy(
                            output = result.output,
                            running = false,
                            isError = !result.success
                        ) else current
                    },
                    terminalRunning = false
                )
            }
        }
    }

    fun clearTerminal() {
        if (_uiState.value.terminalRunning) return
        _uiState.update { it.copy(terminal = emptyList()) }
    }

    fun showSnackbar(message: String) {
        _uiState.update { it.copy(snackbar = message) }
    }

    fun onSnackbarShown() {
        _uiState.update { it.copy(snackbar = null) }
    }

    companion object {
        fun factory(application: Application): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return KodexViewModel(application) as T
                }
            }
    }
}
