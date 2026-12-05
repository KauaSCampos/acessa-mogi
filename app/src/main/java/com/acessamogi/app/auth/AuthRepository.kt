package com.acessamogi.app.auth

import kotlinx.coroutines.flow.Flow

// UI-facing state never exposes SDK sessions, access tokens or refresh tokens.
sealed interface AuthState {
    data object Initializing : AuthState
    data object SignedOut : AuthState
    data class SignedIn(val userId: String, val profileName: String? = null, val email: String? = null) : AuthState
    data class PasswordRecovery(val userId: String) : AuthState
    data object RefreshUnavailable : AuthState
}

enum class AuthFailure {
    INVALID_INPUT, INVALID_CREDENTIALS, EMAIL_NOT_CONFIRMED, RATE_LIMITED,
    NETWORK, SERVER, SESSION_REQUIRED, STORAGE_OR_UNEXPECTED,
    PASSWORD_POLICY, LINK_INVALID, GOOGLE_UNAVAILABLE, CANCELLED,
}

sealed interface AuthResult {
    data object Success : AuthResult
    data class Failure(val reason: AuthFailure) : AuthResult
}

interface AuthRepository {
    val state: Flow<AuthState>
    suspend fun signIn(email: String, password: String): AuthResult
    suspend fun verifyCurrentUser(): AuthResult
    suspend fun refreshSession(): AuthResult
    suspend fun signOut(): AuthResult
}
