package com.acessamogi.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.acessamogi.app.auth.AuthRepository
import com.acessamogi.app.auth.AuthResult
import com.acessamogi.app.auth.AuthState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

// Debug-only adapter: no tokens/passwords in UI state, SavedStateHandle or logs.
class AuthTestViewModel(private val repository: AuthRepository?) : ViewModel() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    var state by mutableStateOf<AuthState>(AuthState.Initializing)
        private set
    var busy by mutableStateOf(false)
        private set
    var result by mutableStateOf<AuthResult?>(null)
        private set
    val configured get() = repository != null

    init { repository?.let { scope.launch { it.state.collect { value -> state = value } } } }

    fun signIn(email: String, password: String): Unit = execute { signIn(email, password) }
    fun verifyUser(): Unit = execute { verifyCurrentUser() }
    fun refresh(): Unit = execute { refreshSession() }
    fun signOut(): Unit = execute { signOut() }

    private fun execute(operation: suspend AuthRepository.() -> AuthResult) {
        val repo = repository ?: return
        if (busy || state == AuthState.Initializing) return
        busy = true
        result = null
        scope.launch {
            try { result = repo.operation() } finally { busy = false }
        }
    }

    override fun onCleared() { scope.cancel(); super.onCleared() }
}
