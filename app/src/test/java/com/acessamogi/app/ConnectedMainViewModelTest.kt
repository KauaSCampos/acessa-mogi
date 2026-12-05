package com.acessamogi.app

import androidx.lifecycle.ViewModelStore
import com.acessamogi.app.auth.*
import com.acessamogi.app.data.*
import com.acessamogi.app.model.*
import com.acessamogi.app.ui.main.MainViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConnectedMainViewModelTest {
    @get:Rule val main=MainDispatcherRule()
    private fun place()=Establishment("real-place","Biblioteca Real","education","Educação","Rua Real","Centro","",0,0,false,
        emptyMap(),MapPosition(0,0),"","","","",remote=true,scoreKnown=false,mapPositionKnown=false)
    private fun data(id: String="account-a", name: String="Pessoa Real", points: Int=0)=AppSnapshot(
        AccountData(id,MockProfile(name,"PR","@real",emptyList(),0,0,points,"jan 2026",0,emptyList(),accuracyPercent=0,goldProgress=0 to 50),emptyList()),
        listOf(PlaceCategory("all","Todos","#000000","#FFFFFF","LayoutGrid")),listOf(place()))
    private class Auth : AuthRepository {
        override val state=MutableStateFlow<AuthState>(AuthState.SignedIn("account-a"))
        override suspend fun signIn(email: String,password: String): AuthResult { state.value=AuthState.SignedIn("account-a"); return AuthResult.Success }
        override suspend fun signOut(): AuthResult { state.value=AuthState.SignedOut; return AuthResult.Success }
        override suspend fun verifyCurrentUser()=AuthResult.Success
        override suspend fun refreshSession()=AuthResult.Success
    }
    private inner class Repo : AppRepository {
        var current=data()
        val commands=mutableListOf<AssessmentCommand>()
        val profiles=mutableListOf<ProfileEdit>()
        var saved: SavedAssessment?=null
        val photoAttempts = mutableListOf<Pair<String, List<String>>>()
        var failPhotoUpload = false
        override suspend fun submitPhotos(
            userId: String, establishmentId: String, batchId: String, photos: List<PhotoUpload>,
        ): List<PhotoReview> {
            assertEquals("real-place", establishmentId)
            photoAttempts += batchId to photos.map { it.id }
            if (failPhotoUpload) throw DataException(DataProblem.NETWORK)
            return photos.map { PhotoReview(it.id, PhotoSendState.PUBLISHED, it.category, it.caption) }
        }
        var failLoad=false
        var failSubmit=false
        var conflict=false
        var delaySubmit=false
        var loadGate: CompletableDeferred<Unit>?=null
        var delayOwner: String?=null
        var ignoreCancellation=false
        var loadProblem: DataProblem?=null
        var failProfileAfterWrite=false
        var ledgerFixture=false
        var assessmentGate: CompletableDeferred<Unit>?=null
        override suspend fun load(userId: String): AppSnapshot {
            val result=current.copy(account=current.account.copy(userId=userId))
            val gate=loadGate?.takeIf { delayOwner==null || delayOwner==userId }
            if(ignoreCancellation) withContext(NonCancellable) { gate?.await() } else gate?.await()
            if(failLoad) throw DataException(DataProblem.NETWORK)
            loadProblem?.let { throw DataException(it) }
            return result
        }
        override suspend fun saveProfile(userId: String,edit: ProfileEdit) {
            profiles+=edit; current=current.copy(account=current.account.copy(profile=current.account.profile.copy(name=edit.name,needs=edit.needs.toList())))
            if(failProfileAfterWrite) throw DataException(DataProblem.UNKNOWN_DELIVERY)
        }
        override suspend fun assessment(userId: String,establishmentId: String): SavedAssessment? {
            val result=saved?.takeIf { it.establishmentId==establishmentId }
            withContext(NonCancellable) { assessmentGate?.await() }
            return result
        }
        override suspend fun reviews(userId: String,establishmentId: String)=emptyList<CommunityReview>()
        override suspend fun submit(userId: String,command: AssessmentCommand): SavedAssessment {
            commands+=command
            if(delaySubmit) delay(20)
            if(failSubmit) { failSubmit=false; throw DataException(DataProblem.UNKNOWN_DELIVERY) }
            if(conflict) throw DataException(DataProblem.CONFLICT)
            if(ledgerFixture) {
                current=current.copy(account=current.account.copy(profile=current.account.profile.copy(totalPoints=50,totalContributions=1),
                    contributions=listOf(Contribution("ledger-fixture",ContributionType.CHECKLIST,"Biblioteca Real","Educação","01/01/2026",50,false,assessmentId=command.id))))
            }
            return SavedAssessment(command.id,command.establishmentId,command.selected,command.note,(command.expectedRevision ?: 0)+1,
                // Deliberately not the UI preview: the server response is authoritative.
                25,1000).also { saved=it }
        }
    }
    private fun vm(repo: Repo,auth: Auth,store: ViewModelStore)=MainViewModel(repo,auth).also { store.put("main",it) }

    @Test fun backgroundAuthInitializationPreservesCameraRequestAndDraftForSameOwner() = runTest {
        val auth = Auth()
        val vm = MainViewModel(Repo(), auth)
        runCurrent()
        vm.openEstablishment("real-place")
        vm.openPhotos()
        val flow = vm.photoFlow
        flow.openEditor()
        flow.selectCategory("Elevador")
        flow.updateCaption("Painel em braille")
        val target = PhotoCaptureTarget("content://camera/photo", "/camera.jpg")
        val request = flow.beginRequest(PhotoSource.CAMERA, target)!!
        val draft = flow.state

        auth.state.value = AuthState.Initializing
        runCurrent()
        assertTrue(vm.canReceivePhotoResults)
        assertEquals(draft, flow.state)
        assertEquals("real-place", vm.detailPlace?.id)
        val image = LocalPhotoImage("/draft.jpg", "image/jpeg", 64, 64)
        assertTrue(flow.startReading(request))
        flow.acceptImages(request, listOf(image))

        auth.state.value = AuthState.SignedIn("account-a")
        runCurrent()
        assertEquals("real-place", vm.detailPlace?.id)
        assertEquals("Elevador", flow.state!!.category)
        assertEquals("Painel em braille", flow.state!!.caption)
        assertEquals(listOf(image), flow.state!!.pendingImages)

        auth.state.value = AuthState.SignedOut
        runCurrent()
        assertFalse(vm.canReceivePhotoResults)
        assertNull(flow.state)
        assertNull(vm.detailPlace)
    }

    @Test fun photoUploadFailureAllowsRetryWithSameIdsAndOnlyConfirmsAfterServer() = runTest {
        val repo = Repo().apply { failPhotoUpload = true }
        val vm = MainViewModel(repo, Auth())
        runCurrent()
        vm.openEstablishment("real-place")
        vm.openPhotos()
        val flow = vm.photoFlow
        val request = flow.beginRequest(PhotoSource.CAMERA, PhotoCaptureTarget("content://camera/photo", "/camera.jpg"))!!
        assertTrue(flow.startReading(request))
        flow.acceptImages(request, listOf(LocalPhotoImage("/draft.jpg", "image/jpeg", 64, 64)))
        flow.usePhoto()
        val storage = object : TemporaryPhotoStorage {
            override fun importImage(uri: String): LocalPhotoImage = error("Unused")
            override fun createCapture(): PhotoCaptureTarget = error("Unused")
            override fun releaseCapture(target: PhotoCaptureTarget) = Unit
            override fun release(image: LocalPhotoImage) = Unit
            override fun isReadable(image: LocalPhotoImage) = true
            override fun bytes(image: LocalPhotoImage) = byteArrayOf(1)
            override fun clear() = Unit
        }
        vm.sendPhotos(flow.startConfirmation()!!, storage)
        assertNull(flow.startConfirmation())
        runCurrent()
        assertNotNull(flow.state!!.error)
        assertNull(flow.state!!.completedBatch)
        assertTrue(flow.state!!.canConfirm)

        repo.failPhotoUpload = false
        vm.sendPhotos(flow.startConfirmation()!!, storage)
        assertNull(flow.startConfirmation())
        runCurrent()
        assertEquals(2, repo.photoAttempts.size)
        assertEquals(repo.photoAttempts.first(), repo.photoAttempts.last())
        assertEquals(PhotoSendState.PUBLISHED, flow.state!!.completedBatch!!.sendState)
        assertEquals(0, vm.profile.totalPoints)
        assertEquals(1, flow.completedBatches.size)
        assertNull(flow.startConfirmation())
    }

    @Test fun realModeDoesNotShowMocksWhileLoadingAndClearsPrivateDataOnLogout()=runTest {
        val store=ViewModelStore(); val repo=Repo(); val auth=Auth(); repo.loadGate=CompletableDeferred()
        try {
            val vm=vm(repo,auth,store); runCurrent()
            assertTrue(vm.establishments.isEmpty()); assertTrue(vm.profile.name.isEmpty()); assertTrue(vm.loadingData)
            assertTrue(vm.recentSearches.isEmpty())
            repo.loadGate!!.complete(Unit); advanceUntilIdle()
            assertEquals("Pessoa Real",vm.profile.name); assertEquals(listOf("real-place"),vm.establishments.map { it.id })
            auth.state.value=AuthState.SignedOut; advanceUntilIdle()
            assertNull(vm.snapshot); assertTrue(vm.contributions.isEmpty()); assertTrue(vm.establishments.isEmpty())
        } finally { store.clear() }
    }

    @Test fun allNegativeRealChecklistCanBeSubmittedAndConfirmationUsesServerScore()=runTest {
        val store=ViewModelStore(); val repo=Repo()
        try {
            val vm=vm(repo,Auth(),store); advanceUntilIdle(); vm.openEstablishment("real-place"); vm.openChecklist(); advanceUntilIdle()
            assertTrue(vm.checklist!!.canComplete); assertTrue(vm.checklist!!.selectedCriteria.isEmpty())
            vm.completeChecklistLocally(); advanceUntilIdle()
            assertEquals(1,repo.commands.size); assertTrue(repo.commands.single().selected.isEmpty())
            assertEquals(25,vm.checklist!!.completedAssessment!!.score)
            assertEquals(AssessmentStatus.SAVED_REMOTE,vm.checklist!!.completedAssessment!!.status)
            assertTrue(vm.temporaryAssessments.isEmpty()); assertEquals(0,vm.profile.totalPoints)
        } finally { store.clear() }
    }

    @Test fun doubleTapCannotSendTwoCommandsAndNavigationWaitsForSubmission()=runTest {
        val store=ViewModelStore(); val repo=Repo(); repo.delaySubmit=true
        try {
            val vm=vm(repo,Auth(),store); advanceUntilIdle(); vm.openEstablishment("real-place"); vm.openChecklist(); advanceUntilIdle()
            vm.toggleCriterion("ramp"); vm.completeChecklistLocally(); vm.completeChecklistLocally(); vm.closeChecklist()
            assertTrue(vm.checklist!!.sending); advanceUntilIdle(); assertEquals(1,repo.commands.size)
        } finally { store.clear() }
    }

    @Test fun uncertainSubmissionFreezesPayloadAndRetryReusesExactIdAndContent()=runTest {
        val store=ViewModelStore(); val repo=Repo(); repo.failSubmit=true
        try {
            val vm=vm(repo,Auth(),store); advanceUntilIdle(); vm.openEstablishment("real-place"); vm.openChecklist(); advanceUntilIdle()
            vm.toggleCriterion("ramp"); vm.updateAssessmentNote("Original"); vm.completeChecklistLocally(); advanceUntilIdle()
            assertEquals(DataProblem.UNKNOWN_DELIVERY,vm.dataProblem); assertNull(vm.checklist!!.completedAssessment)
            vm.toggleCriterion("braille"); vm.updateAssessmentNote("Changed")
            vm.retryData(); advanceUntilIdle()
            assertEquals(2,repo.commands.size); assertEquals(repo.commands[0],repo.commands[1])
            assertEquals("Original",repo.commands[1].note); assertEquals(setOf("ramp"),repo.commands[1].selected)
        } finally { store.clear() }
    }

    @Test fun reopeningExistingAssessmentUsesRevisionRpcAndDoesNotCreditPointsLocally()=runTest {
        val store=ViewModelStore(); val repo=Repo()
        repo.saved=SavedAssessment("saved-id","real-place",setOf("ramp"),"Saved",4,8,1000)
        try {
            val vm=vm(repo,Auth(),store); advanceUntilIdle(); vm.openEstablishment("real-place"); vm.openChecklist(); advanceUntilIdle()
            assertEquals(setOf("ramp"),vm.checklist!!.selectedCriteria); vm.toggleCriterion("braille"); vm.completeChecklistLocally(); advanceUntilIdle()
            assertEquals("saved-id",repo.commands.single().id); assertEquals(4,repo.commands.single().expectedRevision)
            assertEquals(0,vm.checklist!!.completedAssessment!!.creditedPoints)
            assertEquals(0,vm.profile.totalPoints)
        } finally { store.clear() }
    }

    @Test fun conflictDoesNotConfirmOrSilentlyOverwriteAndReloadIsExplicit()=runTest {
        val store=ViewModelStore(); val repo=Repo(); repo.conflict=true
        try {
            val vm=vm(repo,Auth(),store); advanceUntilIdle(); vm.openEstablishment("real-place"); vm.openChecklist(); advanceUntilIdle()
            vm.completeChecklistLocally(); advanceUntilIdle()
            assertEquals(DataProblem.CONFLICT,vm.dataProblem); assertNull(vm.checklist!!.completedAssessment)
            repo.saved=SavedAssessment("remote-id","real-place",setOf("libras"),"Other device",3,8,1000)
            vm.retryData(); advanceUntilIdle()
            assertEquals("remote-id",vm.checklist!!.assessmentId); assertEquals(3,vm.checklist!!.revision)
            assertEquals(1,repo.commands.size)
        } finally { store.clear() }
    }

    @Test fun failedRefreshKeepsOnlyTheSameAccountsCachedDataAndSignalsOffline()=runTest {
        val store=ViewModelStore(); val repo=Repo(); val auth=Auth()
        try {
            val vm=vm(repo,auth,store); advanceUntilIdle(); repo.failLoad=true; vm.refreshData(); advanceUntilIdle()
            assertEquals("Pessoa Real",vm.profile.name); assertEquals(DataProblem.NETWORK,vm.dataProblem)
            auth.state.value=AuthState.SignedIn("account-b"); advanceUntilIdle()
            assertNull(vm.snapshot); assertTrue(vm.profile.name.isEmpty())
        } finally { store.clear() }
    }

    @Test fun profileSaveUsesRepositoryAndRefreshesWithoutChangingGamification()=runTest {
        val store=ViewModelStore(); val repo=Repo()
        try {
            val vm=vm(repo,Auth(),store); advanceUntilIdle(); vm.editingProfile=true
            vm.saveProfile(ProfileEdit("Novo Nome","@real",setOf(AccessibilityNeed.VISUAL))); advanceUntilIdle()
            assertEquals("Novo Nome",vm.profile.name); assertEquals(listOf(AccessibilityNeed.VISUAL),vm.profile.needs)
            assertFalse(vm.editingProfile); assertEquals(0,vm.profile.totalPoints)
        } finally { store.clear() }
    }

    @Test fun realSearchFiltersConfirmedFeaturesAndExcludesMissingData()=runTest {
        val store=ViewModelStore(); val repo=Repo()
        repo.current = repo.current.copy(establishments = listOf(
            place(),
            place().copy(id = "confirmed", features = mapOf("ramp" to true)),
            place().copy(id = "absent", features = mapOf("ramp" to false)),
        ))
        try {
            val vm=vm(repo,Auth(),store); advanceUntilIdle()
            vm.updateQuery("CENTRO"); assertEquals(3,vm.searchResults.size)
            vm.toggleFilter("ramp"); assertEquals(listOf("confirmed"),vm.searchResults.map { it.id })
            vm.toggleSearchCategory("food"); assertTrue(vm.searchResults.isEmpty())
            vm.toggleSearchCategory("food"); vm.updateQuery("biblioteca"); assertEquals(1,vm.searchResults.size)
        } finally { store.clear() }
    }

    @Test fun connectedPhotoFlowOpensButNeverPretendsAnUploadWasConfirmed()=runTest {
        val store=ViewModelStore()
        try {
            val vm=vm(Repo(),Auth(),store); advanceUntilIdle(); vm.openEstablishment("real-place"); vm.openPhotos()
            assertNotNull(vm.photoFlow.state)
            assertNull(vm.photoFlow.state!!.completedBatch)
            assertEquals(0,vm.profile.totalPoints)
        } finally { store.clear() }
    }

    @Test fun pointsAndRewardConfirmationComeFromServerLedgerReadback()=runTest {
        val store=ViewModelStore(); val repo=Repo(); repo.ledgerFixture=true
        try {
            val vm=vm(repo,Auth(),store); advanceUntilIdle(); vm.openEstablishment("real-place"); vm.openChecklist(); advanceUntilIdle()
            vm.completeChecklistLocally(); advanceUntilIdle()
            assertEquals(50,vm.profile.totalPoints); assertEquals(50,vm.checklist!!.completedAssessment!!.creditedPoints)
            assertEquals(1,vm.contributions.size)
        } finally { store.clear() }
    }

    @Test fun sessionErrorImmediatelyRemovesPrivateSnapshotAndDraft()=runTest {
        val store=ViewModelStore(); val repo=Repo()
        try {
            val vm=vm(repo,Auth(),store); advanceUntilIdle(); vm.openEstablishment("real-place"); vm.openChecklist(); advanceUntilIdle()
            repo.loadProblem=DataProblem.SESSION; vm.refreshData(); advanceUntilIdle()
            assertEquals(DataProblem.SESSION,vm.dataProblem); assertNull(vm.snapshot); assertNull(vm.checklist)
            assertTrue(vm.contributions.isEmpty()); assertTrue(vm.profile.name.isEmpty())
        } finally { store.clear() }
    }

    @Test fun partialProfileFailureDoesNotCompleteOnboardingOrClaimSuccess()=runTest {
        val store=ViewModelStore(); val repo=Repo(); repo.current=data(name=""); repo.failProfileAfterWrite=true
        try {
            val vm=vm(repo,Auth(),store); advanceUntilIdle(); assertEquals(true,vm.needsProfileSetup)
            vm.saveProfile(ProfileEdit("Nome salvo parcialmente","",emptySet())); advanceUntilIdle()
            assertEquals("Nome salvo parcialmente",vm.profile.name); assertEquals(true,vm.needsProfileSetup)
            assertEquals(DataProblem.UNKNOWN_DELIVERY,vm.dataProblem)
            repo.failProfileAfterWrite=false; vm.saveProfile(ProfileEdit("Nome salvo parcialmente","",emptySet())); advanceUntilIdle()
            assertEquals(false,vm.needsProfileSetup); assertNull(vm.dataProblem)
        } finally { store.clear() }
    }

    @Test fun delayedOldAccountResponseCannotReplaceNewAccountsData()=runTest {
        val store=ViewModelStore(); val repo=Repo(); val auth=Auth()
        try {
            val vm=vm(repo,auth,store); advanceUntilIdle()
            repo.loadGate=CompletableDeferred(); repo.delayOwner="account-a"; repo.ignoreCancellation=true
            vm.refreshData(); runCurrent()
            repo.current=data("account-b","Conta B")
            auth.state.value=AuthState.SignedIn("account-b"); runCurrent()
            assertEquals("Conta B",vm.profile.name)
            repo.loadGate!!.complete(Unit); advanceUntilIdle()
            assertEquals("account-b",vm.snapshot!!.account.userId); assertEquals("Conta B",vm.profile.name)
        } finally { store.clear() }
    }

    @Test fun lateChecklistLoadCannotAttachTheOldPlacesDraftAfterNavigation()=runTest {
        val store=ViewModelStore(); val repo=Repo()
        repo.current=repo.current.copy(establishments=listOf(place(),place().copy(id="other-place")))
        try {
            val vm=vm(repo,Auth(),store); advanceUntilIdle()
            repo.assessmentGate=CompletableDeferred()
            vm.openEstablishment("real-place"); vm.openChecklist(); runCurrent()
            vm.openEstablishment("other-place"); repo.assessmentGate!!.complete(Unit); advanceUntilIdle()
            assertNull(vm.checklist); assertEquals("other-place",vm.detailPlace!!.id)
            repo.assessmentGate=CompletableDeferred(); vm.openChecklist(); runCurrent()
            vm.selectTab(com.acessamogi.app.ui.main.MainTab.SEARCH)
            repo.assessmentGate!!.complete(Unit); advanceUntilIdle()
            assertNull(vm.checklist); assertNull(vm.detailPlace)
        } finally { store.clear() }
    }
}
