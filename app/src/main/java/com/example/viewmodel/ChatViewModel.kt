package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.LoadedAttachment
import com.example.data.AiService
import com.example.data.AppRepository
import com.example.model.AiBotsCatalog
import com.example.model.AppConfig
import com.example.model.BotDefinition
import com.example.model.ChatMessage
import com.google.firebase.ai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val TAG = "ChatViewModel"

data class LocalChatEntry(
    val id: String,
    val role: String,
    val text: String,
    val attachmentLabel: String? = null,
    val isStreaming: Boolean = false
)

class ChatViewModel(
    private val userId: String,
    private val repository: AppRepository,
    private val aiService: AiService
) : ViewModel() {

    private val _selectedBot = MutableStateFlow(AiBotsCatalog.allBots.first())
    val selectedBot: StateFlow<BotDefinition> = _selectedBot.asStateFlow()

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    private val _messages = MutableStateFlow<List<LocalChatEntry>>(emptyList())
    val messages: StateFlow<List<LocalChatEntry>> = _messages.asStateFlow()

    private val _isSending = MutableStateFlow(false)
    val isSending: StateFlow<Boolean> = _isSending.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _pendingAttachment = MutableStateFlow<LoadedAttachment?>(null)
    val pendingAttachment: StateFlow<LoadedAttachment?> = _pendingAttachment.asStateFlow()

    fun selectBot(bot: BotDefinition) {
        _selectedBot.value = bot
        _activeConversationId.value = null
        _messages.value = emptyList()
        _errorMessage.value = null
        _pendingAttachment.value = null
    }

    fun startNewChat() {
        _activeConversationId.value = null
        _messages.value = emptyList()
        _errorMessage.value = null
        _pendingAttachment.value = null
    }

    fun loadExistingConversation(conversationId: String, botId: String, initialMessages: List<ChatMessage>) {
        _selectedBot.value = AiBotsCatalog.byId(botId)
        _activeConversationId.value = conversationId
        _messages.value = initialMessages.map {
            LocalChatEntry(
                id = it.id,
                role = it.role,
                text = it.text,
                attachmentLabel = it.attachmentLabel
            )
        }
        _errorMessage.value = null
    }

    fun openConversationById(conversationId: String, botId: String) {
        _selectedBot.value = AiBotsCatalog.byId(botId)
        _activeConversationId.value = conversationId
        _messages.value = emptyList()
        _errorMessage.value = null
        viewModelScope.launch {
            try {
                val loaded = repository.observeMessages(userId, conversationId).first()
                _messages.value = loaded.map {
                    LocalChatEntry(
                        id = it.id,
                        role = it.role,
                        text = it.text,
                        attachmentLabel = it.attachmentLabel
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load conversation messages", e)
                _errorMessage.value = e.localizedMessage ?: "Failed to load messages."
            }
        }
    }

    fun setAttachment(attachment: LoadedAttachment?) {
        _pendingAttachment.value = attachment
    }

    fun dismissError() {
        _errorMessage.value = null
    }

    fun sendMessage(rawPrompt: String, appConfig: AppConfig) {
        val prompt = rawPrompt.trim()
        val attachment = _pendingAttachment.value
        if ((prompt.isEmpty() && attachment == null) || _isSending.value) return
        val bot = _selectedBot.value
        if (bot.id in appConfig.disabledBots) {
            _errorMessage.value = "This bot is currently disabled by administrator."
            return
        }

        val effectivePrompt = prompt.ifBlank { "Please analyze the attached file in detail." }
        _pendingAttachment.value = null
        _errorMessage.value = null
        _isSending.value = true

        val userEntryId = "u_${System.currentTimeMillis()}"
        val modelEntryId = "m_${System.currentTimeMillis() + 1}"
        val historySnapshot = _messages.value.filter { !it.isStreaming }.map { entry ->
            content(if (entry.role == "model") "model" else "user") {
                text(entry.text)
            }
        }

        _messages.value = _messages.value + listOf(
            LocalChatEntry(userEntryId, "user", effectivePrompt, attachment?.name),
            LocalChatEntry(modelEntryId, "model", "", isStreaming = true)
        )

        viewModelScope.launch {
            try {
                var convId = _activeConversationId.value
                if (convId == null) {
                    val created = repository.createConversation(
                        botId = bot.id,
                        title = effectivePrompt.take(56),
                        modelName = appConfig.defaultModel
                    )
                    convId = created.getOrNull()
                    if (convId != null) _activeConversationId.value = convId
                }
                if (convId != null) {
                    repository.addMessage(convId, "user", effectivePrompt, attachment?.name, appConfig.defaultModel)
                }

                val result = aiService.streamChatTurn(
                    history = historySnapshot,
                    userPrompt = effectivePrompt,
                    attachment = attachment,
                    systemInstruction = bot.systemPrompt,
                    primaryModelName = appConfig.defaultModel,
                    fallbackModelName = appConfig.fallbackModel,
                    preferFast = bot.preferFastModel,
                    onChunk = { accumulated ->
                        _messages.value = _messages.value.map {
                            if (it.id == modelEntryId) it.copy(text = accumulated, isStreaming = true) else it
                        }
                    }
                )

                val finalText = result.text.ifBlank {
                    throw IllegalStateException("Model returned an empty response.")
                }

                _messages.value = _messages.value.map {
                    if (it.id == modelEntryId) it.copy(text = finalText, isStreaming = false) else it
                }

                if (convId != null) {
                    repository.addMessage(convId, "model", finalText, null, result.modelUsed)
                }
                repository.recordUsage(
                    studioType = "chat",
                    toolId = bot.id,
                    modelName = result.modelUsed,
                    approxTokens = ((effectivePrompt.length + finalText.length) / 4L).coerceAtLeast(10L),
                    status = "success"
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Chat timed out", e)
                removeStreamingPlaceholder(modelEntryId)
                _errorMessage.value = "Request timed out. Please retry."
                repository.recordUsage("chat", bot.id, appConfig.defaultModel, 0L, "error")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat generation failed", e)
                removeStreamingPlaceholder(modelEntryId)
                _errorMessage.value = e.localizedMessage ?: "AI generation failed."
                repository.recordUsage("chat", bot.id, appConfig.defaultModel, 0L, "error")
            } finally {
                _isSending.value = false
            }
        }
    }

    private fun removeStreamingPlaceholder(entryId: String) {
        _messages.value = _messages.value.filterNot { it.id == entryId && it.text.isBlank() }
            .map { if (it.id == entryId) it.copy(isStreaming = false) else it }
    }

    companion object {
        fun provideFactory(
            userId: String,
            repository: AppRepository,
            aiService: AiService
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { ChatViewModel(userId, repository, aiService) }
        }
    }
}
