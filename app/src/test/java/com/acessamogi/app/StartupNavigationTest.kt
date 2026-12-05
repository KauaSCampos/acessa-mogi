package com.acessamogi.app

import androidx.lifecycle.ViewModelStore
import com.acessamogi.app.auth.*
import com.acessamogi.app.data.*
import com.acessamogi.app.model.*
import com.acessamogi.app.navigation.*
import com.acessamogi.app.ui.main.MainTab
import com.acessamogi.app.ui.main.MainViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

// Offline lifecycle/state tests. This store models restoration, not Android Keystore persistence.
@OptIn(ExperimentalCoroutinesApi::class)
class StartupNavigationTest {
    @get:Rule val main=MainDispatcherRule()
    private class SessionFixture(var userId: String? = null)
    private class Auth(private val saved: SessionFixture) : AuthRepository {
        override val state=MutableStateFlow<AuthState>(AuthState.Initializing)
        var logins=0
        fun restore() { state.value=saved.userId?.let(AuthState::SignedIn) ?: AuthState.SignedOut }
        override suspend fun signIn(email: String,password: String): AuthResult {
            logins++; saved.userId="test-user"; restore(); return AuthResult.Success
        }
        override suspend fun signOut(): AuthResult { saved.userId=null; restore(); return AuthResult.Success }
        override suspend fun verifyCurrentUser()=AuthResult.Success
        override suspend fun refreshSession()=AuthResult.Success
    }
    private class Repo(var name: String="Perfil do servidor") : AppRepository {
        var reads=0
        var error: DataProblem?=null
        override suspend fun load(userId: String): AppSnapshot {
            reads++; error?.let { throw DataException(it) }
            return AppSnapshot(AccountData(userId,MockProfile(name,"PS","@servidor",emptyList(),0,0,0,
                "nov 2026",0,emptyList(),accuracyPercent=0,goldProgress=0 to 50),emptyList()),emptyList(),emptyList())
        }
        override suspend fun saveProfile(userId: String,edit: ProfileEdit) { name=edit.name }
        override suspend fun assessment(userId: String,establishmentId: String): SavedAssessment?=null
        override suspend fun submit(userId: String,command: AssessmentCommand): SavedAssessment=kotlin.error("Not part of startup")
        override suspend fun reviews(userId: String,establishmentId: String)=emptyList<CommunityReview>()
    }
    private fun viewModel(auth: Auth,repo: Repo,store: ViewModelStore)=MainViewModel(repo,auth).also { store.put("main",it) }

    @Test fun sessionInitializationShowsLoadingBeforeSignedOutLoginWithoutDataRequests()=runTest {
        val store=ViewModelStore(); val auth=Auth(SessionFixture()); val repo=Repo()
        try {
            val vm=viewModel(auth,repo,store); runCurrent()
            assertEquals(StartupDestination.SESSION_LOADING,vm.startupDestination)
            auth.restore(); advanceUntilIdle()
            assertEquals(StartupDestination.LOGIN,vm.startupDestination); assertEquals(0,repo.reads)
        } finally { store.clear() }
    }

    @Test fun restoredSessionEntersMainAutomaticallyWithoutAnotherLogin()=runTest {
        val store=ViewModelStore(); val auth=Auth(SessionFixture("test-user")); val repo=Repo()
        try {
            val vm=viewModel(auth,repo,store); runCurrent(); auth.restore(); advanceUntilIdle()
            assertEquals(StartupDestination.MAIN,vm.startupDestination)
            assertEquals(0,auth.logins); assertTrue(vm.isReal); assertEquals("Perfil do servidor",vm.profile.name)
        } finally { store.clear() }
    }

    @Test fun loginFromLoginScreenEntersMainWithoutDiagnosticActivityOrManualNavigation()=runTest {
        val store=ViewModelStore(); val auth=Auth(SessionFixture()); val repo=Repo()
        try {
            val vm=viewModel(auth,repo,store); auth.restore(); advanceUntilIdle()
            vm.login("synthetic@example.invalid","synthetic-password"); advanceUntilIdle()
            assertEquals(StartupDestination.MAIN,vm.startupDestination); assertEquals(1,auth.logins)
        } finally { store.clear() }
    }

    @Test fun logoutReturnsToLoginAndRemovesPrivateData()=runTest {
        val store=ViewModelStore(); val auth=Auth(SessionFixture("test-user"))
        try {
            val vm=viewModel(auth,Repo(),store); auth.restore(); advanceUntilIdle()
            vm.selectTab(MainTab.PROFILE); vm.logout(); advanceUntilIdle()
            assertEquals(StartupDestination.LOGIN,vm.startupDestination)
            assertNull(vm.snapshot); assertTrue(vm.contributions.isEmpty()); assertEquals("",vm.profile.name)
        } finally { store.clear() }
    }

    @Test fun newViewModelUsesRestoredSessionFixtureAfterPreviousInstanceWasDestroyed()=runTest {
        val saved=SessionFixture(); val firstStore=ViewModelStore()
        val firstAuth=Auth(saved)
        try {
            val first=viewModel(firstAuth,Repo(),firstStore); firstAuth.restore(); advanceUntilIdle()
            first.login("synthetic@example.invalid","synthetic-password"); advanceUntilIdle()
            assertEquals(StartupDestination.MAIN,first.startupDestination)
        } finally { firstStore.clear() }
        val secondStore=ViewModelStore(); val restored=Auth(saved)
        try {
            val second=viewModel(restored,Repo(),secondStore); runCurrent()
            assertEquals(StartupDestination.SESSION_LOADING,second.startupDestination)
            restored.restore(); advanceUntilIdle()
            assertEquals(StartupDestination.MAIN,second.startupDestination); assertEquals(0,restored.logins)
        } finally { secondStore.clear() }
    }

    @Test fun allFourTabsRemainAccessibleWithAnEmptyRealCatalogAndHistory()=runTest {
        val store=ViewModelStore(); val auth=Auth(SessionFixture("test-user"))
        try {
            val vm=viewModel(auth,Repo(),store); auth.restore(); advanceUntilIdle()
            for(tab in listOf(MainTab.MAP,MainTab.SEARCH,MainTab.HISTORY,MainTab.PROFILE)) {
                vm.selectTab(tab)
                assertEquals(tab,vm.uiState.tab); assertEquals(StartupDestination.MAIN,vm.startupDestination)
                assertTrue(vm.establishments.isEmpty()); assertTrue(vm.contributions.isEmpty())
                assertTrue(vm.profile.achievements.isEmpty()); assertEquals(0,vm.profile.totalPoints)
            }
        } finally { store.clear() }
    }

    @Test fun authenticatedLoadFailureShowsErrorAndNeverFallsBackToDemonstration()=runTest {
        val store=ViewModelStore(); val auth=Auth(SessionFixture("test-user")); val repo=Repo().apply { error=DataProblem.NETWORK }
        try {
            val vm=viewModel(auth,repo,store); auth.restore(); advanceUntilIdle()
            assertEquals(StartupDestination.DATA_ERROR,vm.startupDestination); assertTrue(vm.isReal)
            assertNull(vm.snapshot); assertTrue(vm.establishments.isEmpty()); assertEquals("",vm.profile.name)
        } finally { store.clear() }
    }

    @Test fun sessionExpirationDuringAnAuthenticatedReadReturnsToLogin()=runTest {
        val store=ViewModelStore(); val auth=Auth(SessionFixture("test-user")); val repo=Repo()
        try {
            val vm=viewModel(auth,repo,store); auth.restore(); advanceUntilIdle()
            repo.error=DataProblem.SESSION; vm.refreshData(); advanceUntilIdle()
            assertEquals(StartupDestination.LOGIN,vm.startupDestination); assertNull(vm.snapshot)
        } finally { store.clear() }
    }

    @Test fun newProfilesUseTheExistingSetupOnlyUntilConfirmedSave()=runTest {
        val store=ViewModelStore(); val auth=Auth(SessionFixture("test-user"))
        try {
            val vm=viewModel(auth,Repo(name=""),store); auth.restore(); advanceUntilIdle()
            assertEquals(StartupDestination.PROFILE_SETUP,vm.startupDestination)
            vm.saveProfile(ProfileEdit("Nome confirmado","",emptySet())); advanceUntilIdle()
            assertEquals(StartupDestination.MAIN,vm.startupDestination)
        } finally { store.clear() }
    }

    @Test fun flagsSelectSupabaseOnlyInAuthorizedDebugAndMisconfigurationDoesNotSelectMocks() {
        assertEquals(AppDataMode.SUPABASE,StartupPolicy.dataMode(true,true,true))
        assertEquals(AppDataMode.CONFIGURATION_ERROR,StartupPolicy.dataMode(true,false,true))
        assertEquals(AppDataMode.MOCK,StartupPolicy.dataMode(true,true,false))
        assertEquals(AppDataMode.MOCK,StartupPolicy.dataMode(true,false,false))
        assertEquals(AppDataMode.MOCK,StartupPolicy.dataMode(false,true,true))
    }

    @Test fun legacyAuthEntryForwardsToMainOnlyWhenConnectedModeIsRequested() {
        assertTrue(StartupPolicy.forwardDiagnosticToMain(true,true))
        assertFalse(StartupPolicy.forwardDiagnosticToMain(true,false))
        assertFalse(StartupPolicy.forwardDiagnosticToMain(false,true))
    }

    @Test fun authRefreshFailureRequiresLoginAndCachedDataCanStayVisibleOnNetworkErrors() {
        assertEquals(StartupDestination.LOGIN,StartupPolicy.destination(AuthState.RefreshUnavailable,false,false,null,null))
        assertEquals(StartupDestination.MAIN,StartupPolicy.destination(AuthState.SignedIn("test-user"),true,true,false,DataProblem.NETWORK))
        assertEquals(StartupDestination.DATA_LOADING,StartupPolicy.destination(AuthState.SignedIn("test-user"),false,true,null,null))
    }
}
