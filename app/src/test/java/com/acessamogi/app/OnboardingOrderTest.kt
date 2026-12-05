package com.acessamogi.app

import com.acessamogi.app.auth.*
import com.acessamogi.app.navigation.*
import com.acessamogi.app.ui.setup.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingOrderTest {
    private class Store(var saved: Boolean=false, var fail: Boolean=false): OnboardingStore {
        override fun isComplete()=saved
        override fun complete() { if(fail) error("Offline storage fixture"); saved=true }
    }
    @Test fun firstInstallationWithoutSessionStartsAtFirstPresentation() {
        val controller=OnboardingController(Store())
        assertTrue(controller.shouldPresent(AuthState.SignedOut));assertEquals(0,controller.state.value.slide)
    }
    @Test fun sessionRestorationIsResolvedBeforeChoosingPresentation() {
        assertFalse(OnboardingController(Store()).shouldPresent(AuthState.Initializing))
    }
    @Test fun allThreeSlidesPrecedeAuthentication() {
        val store=Store();val controller=OnboardingController(store)
        for(slide in 0..2) {
            assertEquals(slide,controller.state.value.slide)
            assertTrue(controller.shouldPresent(AuthState.SignedOut));assertFalse(store.saved)
            controller.next()
        }
        assertTrue(store.saved);assertFalse(controller.shouldPresent(AuthState.SignedOut))
    }
    @Test fun skippingPresentationPersistsCompletion() {
        val store=Store();val controller=OnboardingController(store)
        controller.skip();assertTrue(store.saved);assertFalse(controller.shouldPresent(AuthState.SignedOut))
    }
    @Test fun restartingApplicationDoesNotRepeatPresentation() {
        val store=Store();OnboardingController(store).skip()
        assertFalse(OnboardingController(store).shouldPresent(AuthState.SignedOut))
    }
    @Test fun clearingOnlyThisFixtureModelsFreshInstallation() {
        val store=Store(true);store.saved=false
        assertTrue(OnboardingController(store).shouldPresent(AuthState.SignedOut))
    }
    @Test fun restoredSessionBypassesPresentationWithoutClearingSession() {
        val store=Store();val controller=OnboardingController(store);val session=AuthState.SignedIn("same-account")
        controller.authenticated(session)
        assertTrue(store.saved);assertFalse(controller.shouldPresent(session));assertEquals("same-account",session.userId)
    }
    @Test fun incompleteProfileStartsAtNameWithoutPresentation() {
        val controller=OnboardingController(Store());val auth=AuthState.SignedIn("account")
        controller.authenticated(auth)
        assertEquals(StartupDestination.PROFILE_SETUP,StartupPolicy.destination(auth,true,false,true,null))
        val setup=SetupViewModel();setup.bindAccount(auth.userId);setup.skipOnboarding()
        assertEquals(SetupStage.NAME,setup.uiState.stage);assertFalse(controller.shouldPresent(auth))
    }
    @Test fun completeProfileOpensMainDirectly() {
        val auth=AuthState.SignedIn("account");val controller=OnboardingController(Store());controller.authenticated(auth)
        assertEquals(StartupDestination.MAIN,StartupPolicy.destination(auth,true,false,false,null))
        assertFalse(controller.shouldPresent(auth))
    }
    @Test fun logoutDoesNotRepeatPresentation() {
        val controller=OnboardingController(Store());controller.authenticated(AuthState.SignedIn("account"))
        controller.authenticated(AuthState.SignedOut)
        assertFalse(controller.shouldPresent(AuthState.SignedOut))
        assertEquals(StartupDestination.LOGIN,StartupPolicy.destination(AuthState.SignedOut,false,false,null,null))
    }
    @Test fun recoveryCallbackBypassesPresentationButNotPrivateAuthenticationGate() {
        val auth=AuthState.PasswordRecovery("account");val controller=OnboardingController(Store());controller.authenticated(auth)
        assertFalse(controller.shouldPresent(auth));assertFalse(controller.shouldPresent(AuthState.SignedOut))
        assertEquals(StartupDestination.LOGIN,StartupPolicy.destination(auth,true,false,false,null))
    }
    @Test fun failedLocalSaveCanBeRetriedWithoutPretendingCompletion() {
        val store=Store(fail=true);val controller=OnboardingController(store);controller.skip()
        assertTrue(controller.state.value.saveFailed);assertTrue(controller.shouldPresent(AuthState.SignedOut))
        store.fail=false;controller.skip();assertFalse(controller.state.value.saveFailed);assertTrue(store.saved)
    }
    @Test fun existingUsersLocalCompletionIsRespected() {
        assertFalse(OnboardingController(Store(true)).shouldPresent(AuthState.SignedOut))
    }
    private class Auth: AccountAuthRepository {
        override val state=MutableStateFlow<AuthState>(AuthState.SignedOut)
        override val emailStage=MutableStateFlow(EmailActionStage.NONE)
        var logins=0;var registrations=0
        override suspend fun signIn(email:String,password:String):AuthResult { logins++;state.value=AuthState.SignedIn("account");return AuthResult.Success }
        override suspend fun register(name:String,email:String,password:String):AccountAuthResult { registrations++;return AccountAuthResult.CheckEmail }
        override suspend fun signOut():AuthResult { state.value=AuthState.SignedOut;return AuthResult.Success }
        override suspend fun verifyCurrentUser()=AuthResult.Success
        override suspend fun refreshSession()=AuthResult.Success
        override suspend fun requestRecovery(email:String)=AccountAuthResult.CheckEmail
        override suspend fun consumeEmailCallback(uri:String)=AccountAuthResult.Failure(AuthFailure.LINK_INVALID)
        override suspend fun replacePassword(password:String)=AccountAuthResult.Completed
        override suspend fun googleIdToken(idToken:String,rawNonce:String)=AccountAuthResult.Completed
    }
    @Test fun loginAfterPresentationUsesExistingAuthentication()=runTest {
        val scope=CoroutineScope(SupervisorJob()+StandardTestDispatcher(testScheduler))
        try {
            val auth=Auth();val flow=AuthFlowController(auth,scope);val onboarding=OnboardingController(Store());runCurrent()
            assertTrue(onboarding.shouldPresent(auth.state.value));assertEquals(0,auth.logins)
            onboarding.skip();assertEquals(AuthScreen.WELCOME,flow.state.value.screen)
            flow.show(AuthScreen.LOGIN);flow.login("fixture@example.invalid","password");runCurrent()
            assertEquals(1,auth.logins);assertFalse(onboarding.shouldPresent(auth.state.value))
        } finally { scope.cancel() }
    }
    @Test fun registrationAfterPresentationKeepsEmailConfirmationFlow()=runTest {
        val scope=CoroutineScope(SupervisorJob()+StandardTestDispatcher(testScheduler))
        try {
            val auth=Auth();val flow=AuthFlowController(auth,scope);val onboarding=OnboardingController(Store());runCurrent()
            assertEquals(0,auth.registrations);assertTrue(onboarding.shouldPresent(auth.state.value))
            repeat(3) { onboarding.next() };assertEquals(AuthScreen.WELCOME,flow.state.value.screen)
            flow.show(AuthScreen.REGISTER);flow.register("Name","fixture@example.invalid","password","password");runCurrent()
            assertEquals(1,auth.registrations);assertEquals(AuthScreen.CONFIRM,flow.state.value.screen)
            assertFalse(onboarding.shouldPresent(auth.state.value))
        } finally { scope.cancel() }
    }
}
