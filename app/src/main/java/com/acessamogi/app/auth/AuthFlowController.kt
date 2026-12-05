package com.acessamogi.app.auth

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

enum class AuthScreen { WELCOME, LOGIN, REGISTER, CONFIRM, FORGOT, RECOVERY_SENT, RESET, RESET_DONE }
data class AuthFormState(val screen: AuthScreen=AuthScreen.WELCOME,val busy: Boolean=false,val failure: AuthFailure?=null)

// Application-lifetime presentation controller: callback exchanges survive Activity recreation.
// Passwords, credentials, OAuth codes and PKCE state NEVER enter this public UI state.
class AuthFlowController(private val repository: AccountAuthRepository,private val scope: CoroutineScope,
                         seenWelcome: Boolean=false,private val rememberWelcome: ()->Unit={}) {
    private val mutable=MutableStateFlow(AuthFormState(if(seenWelcome) AuthScreen.LOGIN else AuthScreen.WELCOME))
    val state: StateFlow<AuthFormState> = mutable.asStateFlow()
    private var lastUser: String?=null
    init {
        scope.launch {
            repository.state.collect { auth ->
                when(auth) {
                    is AuthState.SignedIn -> { lastUser=auth.userId; rememberWelcome() }
                    is AuthState.PasswordRecovery -> { lastUser=auth.userId; mutable.value=mutable.value.copy(screen=AuthScreen.RESET) }
                    AuthState.SignedOut, AuthState.RefreshUnavailable -> {
                        if(lastUser!=null) {
                            lastUser=null
                            if(!mutable.value.busy && mutable.value.screen!=AuthScreen.RESET_DONE) mutable.value=mutable.value.copy(screen=AuthScreen.LOGIN)
                        }
                    }
                    AuthState.Initializing -> Unit
                }
            }
        }
        scope.launch {
            repository.emailStage.collect { stage ->
                if(!mutable.value.busy) when(stage) {
                    EmailActionStage.CONFIRMATION_SENT -> show(AuthScreen.CONFIRM)
                    EmailActionStage.RECOVERY_SENT -> show(AuthScreen.RECOVERY_SENT)
                    EmailActionStage.RESET_PASSWORD -> show(AuthScreen.RESET)
                    EmailActionStage.NONE -> Unit
                }
            }
        }
    }
    fun show(screen: AuthScreen) {
        if(mutable.value.busy) return
        if(screen in setOf(AuthScreen.LOGIN,AuthScreen.REGISTER)) rememberWelcome()
        mutable.value=AuthFormState(screen)
    }
    fun login(email: String,password: String) {
        if(!AuthInput.email(email) || password.isEmpty()) { invalid(); return }
        perform {
            when(val result=repository.signIn(email,password)) {
                AuthResult.Success -> AccountAuthResult.Completed
                is AuthResult.Failure -> AccountAuthResult.Failure(result.reason)
            }
        }
    }
    fun register(name: String,email: String,password: String,confirmation: String) {
        if(!AuthInput.registration(name,email,password,confirmation)) { invalid(); return }
        perform(checkEmail=AuthScreen.CONFIRM) { repository.register(name,email,password) }
    }
    fun recover(email: String) {
        if(!AuthInput.email(email)) { invalid(); return }
        perform(checkEmail=AuthScreen.RECOVERY_SENT) { repository.requestRecovery(email) }
    }
    fun handleCallback(uri: String) = perform { repository.consumeEmailCallback(uri) }
    fun replacePassword(password: String,confirmation: String) {
        if(!AuthInput.password(password) || password!=confirmation) { invalid(); return }
        perform(done=AuthScreen.RESET_DONE) { repository.replacePassword(password) }
    }
    fun google(request: suspend ()->GoogleResult) = perform {
        when(val result=request()) {
            is GoogleResult.Failure -> AccountAuthResult.Failure(result.reason)
            is GoogleResult.Received -> repository.googleIdToken(result.credential.idToken,result.credential.rawNonce)
        }
    }
    private fun invalid() { if(!mutable.value.busy) mutable.value=mutable.value.copy(failure=AuthFailure.INVALID_INPUT) }
    private fun perform(checkEmail: AuthScreen=AuthScreen.CONFIRM,done: AuthScreen=AuthScreen.LOGIN,
                        block: suspend ()->AccountAuthResult) {
        if(mutable.value.busy) return
        mutable.value=mutable.value.copy(busy=true,failure=null)
        scope.launch {
            try {
                when(val result=block()) {
                    AccountAuthResult.Completed -> mutable.value=AuthFormState(done,busy=true)
                    AccountAuthResult.CheckEmail -> mutable.value=AuthFormState(checkEmail,busy=true)
                    AccountAuthResult.RecoveryReady -> mutable.value=AuthFormState(AuthScreen.RESET,busy=true)
                    is AccountAuthResult.Failure -> mutable.value=mutable.value.copy(failure=result.reason)
                }
            } catch(e: CancellationException) { throw e }
            catch (_: Exception) { mutable.value=mutable.value.copy(failure=AuthFailure.STORAGE_OR_UNEXPECTED) }
            finally { mutable.value=mutable.value.copy(busy=false) }
        }
    }
}
