package com.acessamogi.app

import com.acessamogi.app.auth.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthAccountTest {
    private val pending=PendingEmail(EmailPurpose.CONFIRM,"state-fixture")
    private val link="com.acessamogi.app://auth/confirm?state=state-fixture&code=one-use"
    @Test fun confirmationLink() { assertEquals("one-use",AuthLinks.parse(link,pending)?.code) }
    @Test fun recoveryLink() {
        val p=pending.copy(purpose=EmailPurpose.RECOVERY)
        assertEquals(EmailPurpose.RECOVERY,AuthLinks.parse(link.replace("/confirm","/recovery"),p)?.purpose)
    }
    @Test fun mismatchedState() { assertNull(AuthLinks.parse(link,pending.copy(state="other"))) }
    @Test fun wrongHost() { assertNull(AuthLinks.parse(link.replace("://auth/","://evil/"),pending)) }
    @Test fun wrongScheme() { assertNull(AuthLinks.parse(link.replace("com.acessamogi.app:","https:"),pending)) }
    @Test fun wrongPurpose() { assertNull(AuthLinks.parse(link,pending.copy(purpose=EmailPurpose.RECOVERY))) }
    @Test fun duplicateParameter() { assertNull(AuthLinks.parse("$link&code=second",pending)) }
    @Test fun implicitTokenRejected() { assertNull(AuthLinks.parse("$link#access_token=fixture",pending)) }
    @Test fun unexpectedParameter() { assertNull(AuthLinks.parse("$link&access_token=fixture",pending)) }
    @Test fun replayRejected() { assertNull(AuthLinks.parse(link,pending.copy(consuming=true))) }
    @Test fun missingPending() { assertNull(AuthLinks.parse(link,null)) }
    @Test fun blankCode() { assertNull(AuthLinks.parse(link.replace("one-use",""),pending)) }
    @Test fun malformedUrl() { assertNull(AuthLinks.parse("%bad",pending)) }
    @Test fun oversizedLink() { assertNull(AuthLinks.parse(link+"x".repeat(8192),pending)) }
    @Test fun queryDecoded() { assertEquals("one+use",AuthLinks.parse(link.replace("one-use","one%2Buse"),pending)?.code) }
    @Test fun redactedDiagnostics() {
        assertFalse(pending.toString().contains("state-fixture"))
        assertFalse(AuthLinks.parse(link,pending).toString().contains("one-use"))
        assertFalse(GoogleCredential("token-fixture","nonce-fixture").toString().contains("token-fixture"))
    }
    @Test fun flowRecordRoundTrip() {
        val record=AuthFlowRecord(pending,"verifier-fixture",true)
        assertEquals(record,AuthFlowCodec.decode(AuthFlowCodec.encode(record)))
    }
    @Test fun emptyRecordRoundTrip() { assertEquals(AuthFlowRecord(),AuthFlowCodec.decode(AuthFlowCodec.encode(AuthFlowRecord()))) }
    @Test fun pendingVerifierEncryptedRoundTrip() {
        val key=javax.crypto.KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val cipher=com.acessamogi.app.data.supabase.SessionCipher(key)
        val record=AuthFlowRecord(pending,"verifier-fixture",true)
        val blob=cipher.encrypt(AuthFlowCodec.encode(record).toByteArray())
        assertFalse(blob.toString(Charsets.UTF_8).contains("verifier-fixture"))
        assertEquals(record,AuthFlowCodec.decode(cipher.decrypt(blob).toString(Charsets.UTF_8)))
        blob[blob.lastIndex]=(blob.last().toInt() xor 1).toByte()
        assertThrows(java.security.GeneralSecurityException::class.java) { cipher.decrypt(blob) }
    }
    @Test(expected=Exception::class) fun malformedRecordFailsClosed() { AuthFlowCodec.decode("{}") }
    @Test fun googleNonceHash() { assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",GoogleNonce.challenge("abc")) }
    @Test fun nonceUnique() { val a=GoogleNonce.raw(); assertEquals(43,a.length); assertNotEquals(a,GoogleNonce.raw()) }
    @Test fun registrationValidation() {
        assertTrue(AuthInput.registration("Nome","test@example.com","123456","123456"))
        assertFalse(AuthInput.registration("","test@example.com","123456","123456"))
        assertFalse(AuthInput.registration("Nome","invalid","123456","123456"))
        assertFalse(AuthInput.registration("Nome","test@example.com","short","short"))
        assertFalse(AuthInput.registration("Nome","test@example.com","123456","654321"))
    }
    @Test fun recoveryCannotOpenPrivateTabs() {
        assertEquals(com.acessamogi.app.navigation.StartupDestination.LOGIN,
            com.acessamogi.app.navigation.StartupPolicy.destination(AuthState.PasswordRecovery("fixture"),true,false,false,null))
    }
    @Test fun profileSuggestionDoesNotOverwriteDraft() {
        val vm=com.acessamogi.app.ui.setup.SetupViewModel()
        vm.bindAccount("one");vm.skipOnboarding();vm.updateName("Digitado");vm.suggestName("Google")
        assertEquals("Digitado",vm.uiState.name)
        vm.bindAccount("two");vm.suggestName("Nova conta");assertEquals("Nova conta",vm.uiState.name)
    }
    private class Fake : AccountAuthRepository {
        override val state=MutableStateFlow<AuthState>(AuthState.SignedOut)
        override val emailStage=MutableStateFlow(EmailActionStage.NONE)
        var result: AccountAuthResult=AccountAuthResult.Completed
        var login: AuthResult=AuthResult.Success
        var calls=0
        var google: Pair<String,String>?=null
        override suspend fun signIn(email:String,password:String):AuthResult { calls++;return login }
        override suspend fun signOut()=AuthResult.Success
        override suspend fun refreshSession()=AuthResult.Success
        override suspend fun verifyCurrentUser()=AuthResult.Success
        override suspend fun register(name:String,email:String,password:String):AccountAuthResult { calls++;return result }
        override suspend fun requestRecovery(email:String):AccountAuthResult { calls++;return result }
        override suspend fun consumeEmailCallback(uri:String)=result
        override suspend fun replacePassword(password:String)=result
        override suspend fun googleIdToken(idToken:String,rawNonce:String):AccountAuthResult { google=idToken to rawNonce;return result }
    }
    private fun check(block:suspend TestScope.(Fake,AuthFlowController)->Unit)=runTest {
        val fake=Fake();val scope=CoroutineScope(SupervisorJob()+StandardTestDispatcher(testScheduler))
        try { val controller=AuthFlowController(fake,scope);runCurrent();block(fake,controller) } finally { scope.cancel() }
    }
    @Test fun startsWithoutSession()=check { _,c -> assertEquals(AuthScreen.WELCOME,c.state.value.screen) }
    @Test fun invalidLogin()=check { f,c -> f.login=AuthResult.Failure(AuthFailure.INVALID_CREDENTIALS);c.login("a@b.com","wrong");runCurrent();assertEquals(AuthFailure.INVALID_CREDENTIALS,c.state.value.failure) }
    @Test fun validLogin()=check { f,c -> c.login("a@b.com","password");runCurrent();assertEquals(1,f.calls);assertNull(c.state.value.failure) }
    @Test fun registrationRequiresEmail()=check { f,c -> f.result=AccountAuthResult.CheckEmail;c.register("Name","a@b.com","123456","123456");runCurrent();assertEquals(AuthScreen.CONFIRM,c.state.value.screen) }
    @Test fun invalidRegistrationNeverCallsServer()=check { f,c -> c.register("Name","a@b.com","123456","wrong");runCurrent();assertEquals(0,f.calls) }
    @Test fun recoveryGenericConfirmation()=check { f,c -> f.result=AccountAuthResult.CheckEmail;c.recover("a@b.com");runCurrent();assertEquals(AuthScreen.RECOVERY_SENT,c.state.value.screen) }
    @Test fun networkFailureNotConfirmation()=check { f,c -> f.result=AccountAuthResult.Failure(AuthFailure.NETWORK);c.recover("a@b.com");runCurrent();assertEquals(AuthFailure.NETWORK,c.state.value.failure);assertNotEquals(AuthScreen.RECOVERY_SENT,c.state.value.screen) }
    @Test fun resetSuccessReturnsToLoginScreen()=check { _,c -> c.replacePassword("123456","123456");runCurrent();assertEquals(AuthScreen.RESET_DONE,c.state.value.screen) }
    @Test fun recoveryRestored()=check { f,c -> f.state.value=AuthState.PasswordRecovery("fixture");runCurrent();assertEquals(AuthScreen.RESET,c.state.value.screen) }
    @Test fun callbackRecovery()=check { f,c -> f.result=AccountAuthResult.RecoveryReady;c.handleCallback(link);runCurrent();assertEquals(AuthScreen.RESET,c.state.value.screen) }
    @Test fun cancelledGoogleDoesNotExchange()=check { f,c -> c.google { GoogleResult.Failure(AuthFailure.CANCELLED) };runCurrent();assertNull(f.google);assertEquals(AuthFailure.CANCELLED,c.state.value.failure) }
    @Test fun googlePassesRawNonce()=check { f,c -> c.google { GoogleResult.Received(GoogleCredential("fixture-token","raw-fixture")) };runCurrent();assertEquals("fixture-token" to "raw-fixture",f.google) }
    @Test fun duplicateSubmissionSuppressed()=check { f,c -> c.login("a@b.com","123456");c.login("a@b.com","123456");runCurrent();assertEquals(1,f.calls) }
    @Test fun expiredSessionReturnsToLogin()=check { f,c -> f.state.value=AuthState.SignedIn("fixture");runCurrent();f.state.value=AuthState.SignedOut;runCurrent();assertEquals(AuthScreen.LOGIN,c.state.value.screen) }
}
