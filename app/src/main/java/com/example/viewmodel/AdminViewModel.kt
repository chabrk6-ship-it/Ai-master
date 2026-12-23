package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AppRepository
import com.example.model.AppConfig
import com.example.model.DataState
import com.example.model.UsageLog
import com.example.model.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AdminViewModel(
    private val userId: String,
    private val repository: AppRepository
) : ViewModel() {

    val usersState: StateFlow<DataState<List<UserProfile>>> = repository.observeAllUsers(userId)
        .map<List<UserProfile>, DataState<List<UserProfile>>> { DataState.Success(it) }
        .catch { error ->
            val root = unwrapFirestoreOrThrow(error)
            emit(DataState.Error(root.message ?: "Failed to load users"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DataState.Loading)

    val logsState: StateFlow<DataState<List<UsageLog>>> = repository.observeAllUsageLogs(userId)
        .map<List<UsageLog>, DataState<List<UsageLog>>> { DataState.Success(it) }
        .catch { error ->
            val root = unwrapFirestoreOrThrow(error)
            emit(DataState.Error(root.message ?: "Failed to load usage logs"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DataState.Loading)

    private val _feedback = MutableStateFlow<String?>(null)
    val feedback: StateFlow<String?> = _feedback.asStateFlow()

    fun updateUserTier(targetUserId: String, tier: String, dailyLimit: Long) {
        viewModelScope.launch {
            val res = repository.adminUpdateUserSubscription(targetUserId, tier, dailyLimit)
            _feedback.value = if (res.isSuccess) "Updated" else res.exceptionOrNull()?.localizedMessage ?: "Failed"
        }
    }

    fun saveConfig(config: AppConfig) {
        viewModelScope.launch {
            val res = repository.adminSaveAppConfig(config)
            _feedback.value = if (res.isSuccess) "Saved" else res.exceptionOrNull()?.localizedMessage ?: "Failed"
        }
    }

    fun clearFeedback() {
        _feedback.value = null
    }

    private fun unwrapFirestoreOrThrow(error: Throwable): Throwable {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        return firestoreError ?: error
    }

    companion object {
        fun provideFactory(
            userId: String,
            repository: AppRepository
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { AdminViewModel(userId, repository) }
        }
    }
}
