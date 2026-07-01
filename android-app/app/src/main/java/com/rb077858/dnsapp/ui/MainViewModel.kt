package com.rb077858.dnsapp.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rb077858.dnsapp.auth.GoogleAuthManager
import com.rb077858.dnsapp.data.FirestoreRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UiState(
    val loading: Boolean = false,
    val email: String? = null,
    val isAllowed: Boolean? = null,
    val error: String? = null,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val authManager = GoogleAuthManager(application)
    private val repository = FirestoreRepository()

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState

    init {
        authManager.currentUser?.email?.let { checkAllowed(it) }
    }

    fun signIn() {
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null) }
            try {
                val user = authManager.signIn()
                checkAllowed(user.email)
            } catch (e: Exception) {
                _uiState.update { it.copy(loading = false, error = e.message ?: "שגיאת התחברות") }
            }
        }
    }

    fun signOut() {
        authManager.signOut()
        _uiState.value = UiState()
    }

    private fun checkAllowed(email: String?) {
        viewModelScope.launch {
            val allowed = email?.let { repository.isAllowedUser(it) } ?: false
            _uiState.update { it.copy(loading = false, email = email, isAllowed = allowed) }
        }
    }
}
