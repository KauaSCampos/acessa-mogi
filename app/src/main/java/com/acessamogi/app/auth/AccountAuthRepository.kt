package com.acessamogi.app.auth

import kotlinx.coroutines.flow.StateFlow

enum class EmailPurpose(val path: String) { CONFIRM("confirm"), RECOVERY("recovery") }
enum class EmailActionStage { NONE, CONFIRMATION_SENT, RECOVERY_SENT, RESET_PASSWORD }
sealed interface AccountAuthResult {
    data object Completed : AccountAuthResult
    data object CheckEmail : AccountAuthResult
    data object RecoveryReady : AccountAuthResult
    data class Failure(val reason: AuthFailure) : AccountAuthResult
}

// Extended capabilities of the SAME Auth repository/client, not a parallel identity system.
interface AccountAuthRepository : AuthRepository {
    val emailStage: StateFlow<EmailActionStage>
    suspend fun register(name: String, email: String, password: String): AccountAuthResult
    suspend fun requestRecovery(email: String): AccountAuthResult
    suspend fun consumeEmailCallback(uri: String): AccountAuthResult
    suspend fun replacePassword(password: String): AccountAuthResult
    suspend fun googleIdToken(idToken: String, rawNonce: String): AccountAuthResult
}

object AuthInput {
    // Supabase's default minimum is six; the server enforces its configured policy too.
    fun email(value: String): Boolean = value.trim().matches(Regex("[^\\s@]+@[^\\s@]+\\.[^\\s@]+"))
    fun password(value: String): Boolean = value.length >= 6
    fun registration(name: String, email: String, password: String, confirmation: String): Boolean =
        name.isNotBlank() && AuthInput.email(email) && AuthInput.password(password) && password == confirmation
}
