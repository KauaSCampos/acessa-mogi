package com.acessamogi.app.data.supabase

import com.acessamogi.app.auth.*
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.providers.builtin.IDToken
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.exceptions.RestException
import io.ktor.client.plugins.HttpRequestTimeoutException
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.*
import kotlinx.serialization.json.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class SupabaseAuthRepository(client: SupabaseClient, private val storage: AuthFlowStorage,
                                      private val clearGoogle: suspend ()->Unit = {}) : AccountAuthRepository {
    private val auth = client.auth
    private val operations = Mutex()
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private val ready=MutableStateFlow(false)
    private val recovery=MutableStateFlow(false)
    private val securityFailed=MutableStateFlow(false)
    private val stage=MutableStateFlow(EmailActionStage.NONE)
    override val emailStage: StateFlow<EmailActionStage> = stage.asStateFlow()

    init {
        scope.launch {
            try {
                auth.awaitInitialization()
                val record=storage.read()
                if(record.recovery && auth.currentSessionOrNull()==null) storage.clear()
                else publish(record)
            } catch(e: Exception) {
                if(e is CancellationException) throw e
                securityFailed.value=true
                // Corrupt pending security state must not expose a recovery session as a normal session.
                try { auth.clearSession(); storage.clear() } catch (_: Exception) { }
            } finally { ready.value=true }
        }
    }

    override val state: Flow<AuthState> = combine(auth.sessionStatus,ready,recovery,securityFailed) { status,initialized,recovering,failed ->
        if(!initialized) AuthState.Initializing else if(failed) AuthState.SignedOut else when (status) {
            SessionStatus.Initializing -> AuthState.Initializing
            is SessionStatus.NotAuthenticated -> AuthState.SignedOut
            is SessionStatus.RefreshFailure -> AuthState.RefreshUnavailable
            is SessionStatus.Authenticated -> status.session.user?.id?.let { id ->
                if(recovering) AuthState.PasswordRecovery(id) else AuthState.SignedIn(id,
                    (status.session.user?.userMetadata?.get("full_name") as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                        ?: (status.session.user?.userMetadata?.get("name") as? JsonPrimitive)?.contentOrNull,
                    status.session.user?.email)
            }
                ?: AuthState.SignedOut
        }
    }.distinctUntilChanged()

    override suspend fun signIn(email: String, password: String): AuthResult {
        if (email.isBlank() || password.isEmpty()) return AuthResult.Failure(AuthFailure.INVALID_INPUT)
        return operation {
            clearInteractiveSession(keepConfirmation=true)
            auth.signInWith(Email) { this.email = email.trim(); this.password = password }
            storage.clear(); publish(AuthFlowRecord())
        }
    }

    override suspend fun verifyCurrentUser(): AuthResult = withSession {
        auth.retrieveUserForCurrentSession(updateSession = true)
    }

    override suspend fun refreshSession(): AuthResult = withSession { auth.refreshCurrentSession() }

    override suspend fun signOut(): AuthResult = operation {
        // A network failure is reported, but credentials still leave this device.
        try { auth.signOut() } finally { withContext(NonCancellable) {
            auth.clearSession(); storage.clear(); publish(AuthFlowRecord())
            try { clearGoogle() } catch (_: Exception) { }
        } }
    }

    override suspend fun register(name: String,email: String,password: String): AccountAuthResult = accountOperation {
        if(!AuthInput.registration(name,email,password,password)) return@accountOperation AccountAuthResult.Failure(AuthFailure.INVALID_INPUT)
        clearInteractiveSession()
        val pending=prepare(EmailPurpose.CONFIRM)
        try {
            auth.signUpWith(Email,redirectUrl=AuthLinks.redirect(pending)) {
                this.email=email.trim(); this.password=password
                data=buildJsonObject { put("full_name",name.trim()) }
            }
        } catch(e: RestException) {
            if(e.error !in setOf("user_already_exists","email_exists")) throw e
            return@accountOperation AccountAuthResult.CheckEmail
        }
        if(auth.currentSessionOrNull()!=null) {
            storage.clear(); publish(AuthFlowRecord()); AccountAuthResult.Completed
        } else AccountAuthResult.CheckEmail
    }

    override suspend fun requestRecovery(email: String): AccountAuthResult = accountOperation {
        if(!AuthInput.email(email)) return@accountOperation AccountAuthResult.Failure(AuthFailure.INVALID_INPUT)
        clearInteractiveSession()
        val pending=prepare(EmailPurpose.RECOVERY)
        try { auth.resetPasswordForEmail(email.trim(),redirectUrl=AuthLinks.redirect(pending)) }
        catch(e: RestException) { if(e.error!="user_not_found") throw e }
        AccountAuthResult.CheckEmail
    }

    override suspend fun consumeEmailCallback(uri: String): AccountAuthResult = accountOperation {
        val record=storage.read()
        val callback=AuthLinks.parse(uri,record.pending) ?: return@accountOperation AccountAuthResult.Failure(AuthFailure.LINK_INVALID)
        if(record.verifier.isNullOrBlank()) return@accountOperation AccountAuthResult.Failure(AuthFailure.LINK_INVALID)
        val isRecovery=callback.purpose==EmailPurpose.RECOVERY
        publish(storage.update { it.copy(pending=it.pending?.copy(consuming=true),recovery=isRecovery) })
        try {
            auth.exchangeCodeForSession(callback.code)
            if(isRecovery) {
                publish(storage.update { it.copy(pending=null,verifier=null,recovery=true) })
                AccountAuthResult.RecoveryReady
            } else {
                storage.clear(); publish(AuthFlowRecord()); AccountAuthResult.Completed
            }
        } catch(e: Exception) {
            if(e is CancellationException) throw e
            withContext(NonCancellable) { auth.clearSession(); storage.clear(); publish(AuthFlowRecord()) }
            if(e is RestException && e.statusCode in 400..499 && e.statusCode!=429) return@accountOperation AccountAuthResult.Failure(AuthFailure.LINK_INVALID)
            throw e
        }
    }

    override suspend fun replacePassword(password: String): AccountAuthResult = accountOperation {
        if(!AuthInput.password(password)) return@accountOperation AccountAuthResult.Failure(AuthFailure.PASSWORD_POLICY)
        if(securityFailed.value || !recovery.value || auth.currentSessionOrNull()==null) return@accountOperation AccountAuthResult.Failure(AuthFailure.SESSION_REQUIRED)
        auth.updateUser { this.password=password }
        // Never silently grant access to the app with a recovery session.
        try { auth.signOut() } catch(e: CancellationException) { throw e } catch (_: Exception) { }
        finally { withContext(NonCancellable) {
            auth.clearSession(); storage.clear(); publish(AuthFlowRecord())
        } }
        AccountAuthResult.Completed
    }

    override suspend fun googleIdToken(idToken: String,rawNonce: String): AccountAuthResult = accountOperation {
        if(idToken.isBlank() || rawNonce.isBlank()) return@accountOperation AccountAuthResult.Failure(AuthFailure.INVALID_INPUT)
        clearInteractiveSession()
        auth.signInWith(IDToken) { provider=Google; this.idToken=idToken; nonce=rawNonce }
        AccountAuthResult.Completed
    }

    private suspend fun prepare(purpose: EmailPurpose): PendingEmail {
        val pending=PendingEmail(purpose,AuthLinks.randomState())
        publish(storage.update { AuthFlowRecord(pending=pending) })
        return pending
    }
    private suspend fun clearInteractiveSession(keepConfirmation: Boolean=false) {
        auth.clearSession()
        val old=if(keepConfirmation && !securityFailed.value) storage.read() else AuthFlowRecord()
        if(old.pending?.purpose==EmailPurpose.CONFIRM && !old.recovery) publish(old)
        else { storage.clear(); publish(AuthFlowRecord()) }
        securityFailed.value=false
    }
    private fun publish(record: AuthFlowRecord) {
        recovery.value=record.recovery
        stage.value=when {
            record.recovery && record.pending==null -> EmailActionStage.RESET_PASSWORD
            record.pending?.purpose==EmailPurpose.CONFIRM -> EmailActionStage.CONFIRMATION_SENT
            record.pending?.purpose==EmailPurpose.RECOVERY -> EmailActionStage.RECOVERY_SENT
            else -> EmailActionStage.NONE
        }
    }
    private suspend fun accountOperation(block: suspend () -> AccountAuthResult): AccountAuthResult {
        var result: AccountAuthResult=AccountAuthResult.Completed
        val status=operation { result=block() }
        return if(status is AuthResult.Failure) AccountAuthResult.Failure(status.reason) else result
    }

    private suspend fun withSession(block: suspend () -> Unit): AuthResult = operation {
        if (securityFailed.value || recovery.value || auth.currentSessionOrNull() == null) throw SessionRequired()
        block()
    }

    private suspend fun operation(block: suspend () -> Unit): AuthResult = operations.withLock {
        try {
            auth.awaitInitialization()
            ready.first { it }
            block()
            AuthResult.Success
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // SDK exception messages may contain Authorization headers. Never forward/log them.
            AuthResult.Failure(when (e) {
                is SessionRequired -> AuthFailure.SESSION_REQUIRED
                is RestException -> classifyAuthError(e.statusCode, e.error)
                is HttpRequestTimeoutException -> AuthFailure.NETWORK
                is IOException -> AuthFailure.NETWORK
                else -> AuthFailure.STORAGE_OR_UNEXPECTED
            })
        }
    }

    private class SessionRequired : Exception()
}

internal fun classifyAuthError(status: Int, code: String): AuthFailure = when {
    status == 429 -> AuthFailure.RATE_LIMITED
    status in 500..599 -> AuthFailure.SERVER
    code == "email_not_confirmed" -> AuthFailure.EMAIL_NOT_CONFIRMED
    code == "invalid_credentials" -> AuthFailure.INVALID_CREDENTIALS
    code in setOf("weak_password","same_password","reauthentication_needed") -> AuthFailure.PASSWORD_POLICY
    code in setOf("otp_expired","flow_state_expired","flow_state_not_found","bad_code_verifier") -> AuthFailure.LINK_INVALID
    status == 401 || status == 403 -> AuthFailure.SESSION_REQUIRED
    else -> AuthFailure.STORAGE_OR_UNEXPECTED
}
