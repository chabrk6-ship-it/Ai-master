package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.example.core.LoadedAttachment
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

private const val TAG = "AiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class AiTextResult(val text: String, val modelUsed: String)
data class AiImageResult(val bitmap: Bitmap, val modelUsed: String)

enum class ImageRatioOption(val label: String, val ratio: AspectRatio) {
    SQUARE("1:1", AspectRatio.SQUARE_1x1),
    LANDSCAPE("16:9", AspectRatio.LANDSCAPE_16x9),
    PORTRAIT("9:16", AspectRatio.PORTRAIT_9x16),
    CLASSIC("4:3", AspectRatio.LANDSCAPE_4x3),
    TALL("3:4", AspectRatio.PORTRAIT_3x4)
}

class AiService {

    private fun supportedThinkingLevelFor(modelName: String, preferFast: Boolean): ThinkingLevel =
        when {
            modelName.contains("flash-lite") -> ThinkingLevel.MINIMAL
            preferFast -> ThinkingLevel.LOW
            else -> ThinkingLevel.LOW
        }

    private fun createTextModel(
        modelName: String,
        systemInstructionText: String? = null,
        preferFast: Boolean = false
    ): GenerativeModel {
        val level = supportedThinkingLevelFor(modelName, preferFast)
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = systemInstructionText?.let {
                content("system") { text(it) }
            }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }
        }
        return false
    }

    suspend fun streamText(
        prompt: String,
        systemInstruction: String? = null,
        attachment: LoadedAttachment? = null,
        primaryModelName: String = "gemini-4-hydrogen",
        fallbackModelName: String = "gemini-3.5-flash-lite",
        preferFast: Boolean = false,
        onChunk: (String) -> Unit
    ): AiTextResult {
        val effectivePrimary = if (preferFast) fallbackModelName else primaryModelName
        val primary = createTextModel(effectivePrimary, systemInstruction, preferFast)
        val fallback = createTextModel(fallbackModelName, systemInstruction, true)
        val requestContent = buildMultimodalContent(prompt, attachment)

        suspend fun execute(model: GenerativeModel, name: String): AiTextResult {
            val buffer = StringBuilder()
            model.generateContentStream(requestContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            return AiTextResult(buffer.toString(), name)
        }

        return try {
            withTimeout(PRIMARY_TIMEOUT_MS) { execute(primary, effectivePrimary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model $effectivePrimary timed out; failing over to $fallbackModelName", e)
            withTimeout(FALLBACK_TIMEOUT_MS) { execute(fallback, fallbackModelName) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e) || effectivePrimary == fallbackModelName) {
                throw e
            }
            Log.w(TAG, "Primary model $effectivePrimary transient error; failing over to $fallbackModelName", e)
            withTimeout(FALLBACK_TIMEOUT_MS) { execute(fallback, fallbackModelName) }
        }
    }

    suspend fun streamChatTurn(
        history: List<Content>,
        userPrompt: String,
        attachment: LoadedAttachment? = null,
        systemInstruction: String,
        primaryModelName: String = "gemini-4-hydrogen",
        fallbackModelName: String = "gemini-3.5-flash-lite",
        preferFast: Boolean = false,
        onChunk: (String) -> Unit
    ): AiTextResult {
        val effectivePrimary = if (preferFast) fallbackModelName else primaryModelName
        val primary = createTextModel(effectivePrimary, systemInstruction, preferFast)
        val fallback = createTextModel(fallbackModelName, systemInstruction, true)
        val turnContent = buildMultimodalContent(userPrompt, attachment)

        suspend fun execute(model: GenerativeModel, name: String): AiTextResult {
            val chat = model.startChat(history = history)
            val buffer = StringBuilder()
            chat.sendMessageStream(turnContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            return AiTextResult(buffer.toString(), name)
        }

        return try {
            withTimeout(PRIMARY_TIMEOUT_MS) { execute(primary, effectivePrimary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Chat primary $effectivePrimary timed out; falling back", e)
            withTimeout(FALLBACK_TIMEOUT_MS) { execute(fallback, fallbackModelName) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e) || effectivePrimary == fallbackModelName) {
                throw e
            }
            Log.w(TAG, "Chat primary $effectivePrimary hit transient error; falling back", e)
            withTimeout(FALLBACK_TIMEOUT_MS) { execute(fallback, fallbackModelName) }
        }
    }

    suspend fun generateOrEditImage(
        prompt: String,
        inputBitmap: Bitmap? = null,
        ratioOption: ImageRatioOption = ImageRatioOption.SQUARE,
        modelName: String = "gemini-nano-banana-2.1"
    ): AiImageResult {
        val config = generationConfig {
            responseModalities = listOf(ResponseModality.IMAGE)
            imageConfig = ImageConfig.builder()
                .setAspectRatio(ratioOption.ratio)
                .setImageSize(ImageSize.SIZE_1K)
                .build()
        }
        val model = Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = config
        )

        val response = withTimeout(IMAGE_TIMEOUT_MS) {
            if (inputBitmap != null) {
                model.generateContent(
                    content {
                        image(inputBitmap)
                        text(prompt)
                    }
                )
            } else {
                model.generateContent(prompt)
            }
        }
        val bitmap = response.candidates.firstOrNull()
            ?.content?.parts?.filterIsInstance<ImagePart>()
            ?.firstOrNull()?.image
            ?: throw IllegalStateException("No image was returned by the model. Try adjusting your prompt.")
        return AiImageResult(bitmap = bitmap, modelUsed = modelName)
    }

    private fun buildMultimodalContent(prompt: String, attachment: LoadedAttachment?): Content =
        content("user") {
            if (attachment != null) {
                if (attachment.bitmap != null) {
                    image(attachment.bitmap)
                } else {
                    inlineData(attachment.bytes, attachment.mimeType)
                }
            }
            text(prompt)
        }
}
