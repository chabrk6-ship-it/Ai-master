package com.example.model

import android.graphics.Bitmap

sealed interface AiUiState {
    data object Idle : AiUiState
    data object Loading : AiUiState
    data class Streaming(val text: String) : AiUiState
    data class Success(val text: String, val modelUsed: String = "") : AiUiState
    data class Error(val message: String) : AiUiState
}

sealed interface ImageAiState {
    data object Idle : ImageAiState
    data object Loading : ImageAiState
    data class Success(val bitmap: Bitmap, val caption: String = "") : ImageAiState
    data class Error(val message: String) : ImageAiState
}

sealed interface DataState<out T> {
    data object Loading : DataState<Nothing>
    data class Success<T>(val data: T) : DataState<T>
    data class Error(val message: String) : DataState<Nothing>
}
