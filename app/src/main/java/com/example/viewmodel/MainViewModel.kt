package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.PreferencesManager
import com.example.data.AppRepository
import com.example.model.AppConfig
import com.example.model.AppLanguage
import com.example.model.Conversation
import com.example.model.DataState
import com.example.model.ProjectItem
import com.example.model.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(
    private val userId: String,
    private val repository: AppRepository,
    private val prefs: PreferencesManager
) : ViewModel() {

    val isAdmin: Boolean = repository.isCurrentUserAdmin()

    val profileState: StateFlow<DataState<UserProfile?>> = repository.observeUserProfile(userId)
        .map<UserProfile?, DataState<UserProfile?>> { DataState.Success(it) }
        .catch { error ->
            val root = unwrapFirestoreOrThrow(error)
            emit(DataState.Error(root.message ?: "Failed to load profile"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DataState.Loading)

    val appConfig: StateFlow<AppConfig> = repository.observeAppConfig(userId)
        .catch { error ->
            unwrapFirestoreOrThrow(error)
            emit(AppConfig())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AppConfig())

    val conversationsState: StateFlow<DataState<List<Conversation>>> = repository.observeConversations(userId)
        .map<List<Conversation>, DataState<List<Conversation>>> { DataState.Success(it) }
        .catch { error ->
            val root = unwrapFirestoreOrThrow(error)
            emit(DataState.Error(root.message ?: "Failed to load conversations"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DataState.Loading)

    val projectsState: StateFlow<DataState<List<ProjectItem>>> = repository.observeProjects(userId)
        .map<List<ProjectItem>, DataState<List<ProjectItem>>> { DataState.Success(it) }
        .catch { error ->
            val root = unwrapFirestoreOrThrow(error)
            emit(DataState.Error(root.message ?: "Failed to load projects"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DataState.Loading)

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    init {
        viewModelScope.launch {
            val lang = prefs.languageFlow.first()
            val theme = prefs.themeFlow.first()
            repository.ensureUserProfile(lang, theme)
        }
    }

    fun setLanguage(lang: AppLanguage) {
        viewModelScope.launch {
            prefs.setLanguage(lang.code)
            repository.updateUserPreferences(language = lang.code)
        }
    }

    fun setThemeMode(mode: String) {
        viewModelScope.launch {
            prefs.setThemeMode(mode)
            repository.updateUserPreferences(themeMode = mode)
        }
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            repository.deleteConversation(conversationId)
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(projectId)
        }
    }

    fun clearToast() {
        _toastMessage.value = null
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
            repository: AppRepository,
            prefs: PreferencesManager
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { MainViewModel(userId, repository, prefs) }
        }
    }
}
