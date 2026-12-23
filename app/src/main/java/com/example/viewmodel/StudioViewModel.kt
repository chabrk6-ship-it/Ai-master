package com.example.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.LoadedAttachment
import com.example.data.AiService
import com.example.data.AppRepository
import com.example.data.ImageRatioOption
import com.example.model.AiUiState
import com.example.model.AppConfig
import com.example.model.ImageAiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val TAG = "StudioViewModel"

class StudioViewModel(
    private val userId: String,
    private val repository: AppRepository,
    private val aiService: AiService
) : ViewModel() {

    private val _imageState = MutableStateFlow<ImageAiState>(ImageAiState.Idle)
    val imageState: StateFlow<ImageAiState> = _imageState.asStateFlow()

    private val _videoState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val videoState: StateFlow<AiUiState> = _videoState.asStateFlow()

    private val _audioState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val audioState: StateFlow<AiUiState> = _audioState.asStateFlow()

    private val _builderState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val builderState: StateFlow<AiUiState> = _builderState.asStateFlow()

    private val _builderLogoState = MutableStateFlow<ImageAiState>(ImageAiState.Idle)
    val builderLogoState: StateFlow<ImageAiState> = _builderLogoState.asStateFlow()

    private val _filesState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val filesState: StateFlow<AiUiState> = _filesState.asStateFlow()

    fun generateImage(
        modePromptPrefix: String,
        userPrompt: String,
        inputBitmap: Bitmap?,
        ratio: ImageRatioOption,
        toolId: String,
        appConfig: AppConfig
    ) {
        val fullPrompt = "$modePromptPrefix\n${userPrompt.trim()}".trim()
        if (fullPrompt.isBlank()) return
        _imageState.value = ImageAiState.Loading

        viewModelScope.launch {
            try {
                val res = aiService.generateOrEditImage(
                    prompt = fullPrompt,
                    inputBitmap = inputBitmap,
                    ratioOption = ratio
                )
                _imageState.value = ImageAiState.Success(res.bitmap, userPrompt.trim())
                repository.recordUsage("image", toolId, res.modelUsed, 250L, "success")
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Image generation timed out", e)
                _imageState.value = ImageAiState.Error("Image generation timed out after 60 seconds.")
                repository.recordUsage("image", toolId, "gemini-nano-banana-2.1", 0L, "error")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Image generation failed", e)
                _imageState.value = ImageAiState.Error(e.localizedMessage ?: "Image generation failed.")
                repository.recordUsage("image", toolId, "gemini-nano-banana-2.1", 0L, "error")
            }
        }
    }

    fun generateBrandLogo(
        brandPrompt: String,
        appConfig: AppConfig
    ) {
        if (brandPrompt.isBlank()) return
        _builderLogoState.value = ImageAiState.Loading
        viewModelScope.launch {
            try {
                val prompt = "Minimalist, modern, high-craft professional vector-style brand logo emblem on a clean solid background, balanced negative space, no clutter, no watermarks. Brief: ${brandPrompt.trim()}"
                val res = aiService.generateOrEditImage(
                    prompt = prompt,
                    ratioOption = ImageRatioOption.SQUARE
                )
                _builderLogoState.value = ImageAiState.Success(res.bitmap, brandPrompt.trim())
                repository.recordUsage("builder", "logo_gen", res.modelUsed, 250L, "success")
            } catch (e: TimeoutCancellationException) {
                _builderLogoState.value = ImageAiState.Error("Logo generation timed out after 60 seconds.")
                repository.recordUsage("builder", "logo_gen", "gemini-nano-banana-2.1", 0L, "error")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Logo generation failed", e)
                _builderLogoState.value = ImageAiState.Error(e.localizedMessage ?: "Logo generation failed.")
                repository.recordUsage("builder", "logo_gen", "gemini-nano-banana-2.1", 0L, "error")
            }
        }
    }

    fun runTextStudioTool(
        studioType: String,
        toolId: String,
        systemInstruction: String,
        prompt: String,
        attachment: LoadedAttachment? = null,
        appConfig: AppConfig
    ) {
        val targetState = when (studioType) {
            "video" -> _videoState
            "audio" -> _audioState
            "builder" -> _builderState
            else -> _filesState
        }

        if (prompt.isBlank() && attachment == null) return
        targetState.value = AiUiState.Loading

        viewModelScope.launch {
            try {
                val res = aiService.streamText(
                    prompt = prompt.ifBlank { "Analyze the attached content carefully." },
                    systemInstruction = systemInstruction,
                    attachment = attachment,
                    primaryModelName = appConfig.defaultModel,
                    fallbackModelName = appConfig.fallbackModel,
                    onChunk = { accumulated ->
                        targetState.value = AiUiState.Streaming(accumulated)
                    }
                )
                if (res.text.isNotBlank()) {
                    targetState.value = AiUiState.Success(res.text, res.modelUsed)
                    repository.recordUsage(
                        studioType = studioType,
                        toolId = toolId,
                        modelName = res.modelUsed,
                        approxTokens = ((prompt.length + res.text.length) / 4L).coerceAtLeast(10L),
                        status = "success"
                    )
                } else {
                    targetState.value = AiUiState.Error("Model returned an empty response.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Studio tool $toolId timed out", e)
                targetState.value = AiUiState.Error("Generation timed out. Please retry.")
                repository.recordUsage(studioType, toolId, appConfig.defaultModel, 0L, "error")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Studio tool $toolId failed", e)
                targetState.value = AiUiState.Error(e.localizedMessage ?: "AI processing failed.")
                repository.recordUsage(studioType, toolId, appConfig.defaultModel, 0L, "error")
            }
        }
    }

    suspend fun saveProjectToCloud(
        studioType: String,
        toolId: String,
        title: String,
        prompt: String,
        outputText: String,
        outputFormat: String,
        modelName: String
    ): Result<String> = repository.saveProject(
        studioType = studioType,
        toolId = toolId,
        title = title,
        prompt = prompt,
        outputText = outputText,
        outputFormat = outputFormat,
        modelName = modelName
    )

    companion object {
        fun provideFactory(
            userId: String,
            repository: AppRepository,
            aiService: AiService
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { StudioViewModel(userId, repository, aiService) }
        }
    }
}
