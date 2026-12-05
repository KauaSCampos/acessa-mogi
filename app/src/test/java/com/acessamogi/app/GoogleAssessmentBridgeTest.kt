package com.acessamogi.app

import androidx.lifecycle.ViewModelStore
import com.acessamogi.app.auth.*
import com.acessamogi.app.data.*
import com.acessamogi.app.data.places.*
import com.acessamogi.app.model.*
import com.acessamogi.app.ui.main.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class GoogleAssessmentBridgeTest {
    @get:Rule val main=MainDispatcherRule()
    private class Auth : AuthRepository {
        override val state=MutableStateFlow<AuthState>(AuthState.SignedIn("user"))
        override suspend fun signIn(email: String,password: String)=AuthResult.Success
        override suspend fun signOut()=AuthResult.Success
        override suspend fun verifyCurrentUser()=AuthResult.Success
        override suspend fun refreshSession()=AuthResult.Success
    }
    private class Repo : AppRepository {
        var placeFeatures = emptyMap<String, Map<String, Boolean>>()
        override suspend fun googleFeatures(userId: String, placeIds: List<String>) =
            placeFeatures.filterKeys { it in placeIds }

        var saved: SavedAssessment?=null
        var command: AssessmentCommand?=null
        var lookup: String?=null
        var fail=false
        override suspend fun resolveGooglePlace(userId: String,placeId: String): String? {
            assertEquals("google-id",placeId)
            if(fail) throw DataException(DataProblem.NETWORK)
            return "internal-uuid"
        }
        override suspend fun googleAccessibility(userId: String,placeId: String)=saved?.let { it.score to 1 } ?: (null to 0)
        override suspend fun load(userId: String)=AppSnapshot(AccountData(userId,
            MockRepository.profile.copy(totalPoints=if(saved==null) 0 else 50),
            saved?.let { listOf(Contribution("contribution",ContributionType.CHECKLIST,"Local","Alimentação","",50,false,assessmentId=it.id)) }.orEmpty()),
            MockRepository.categories,emptyList())
        override suspend fun assessment(userId: String,establishmentId: String): SavedAssessment? { lookup=establishmentId; return saved }
        override suspend fun submit(userId: String,command: AssessmentCommand): SavedAssessment {
            this.command=command
            return SavedAssessment(command.id,command.establishmentId,command.selected,command.note,1,100,1).also { saved=it }
        }
        override suspend fun reviews(userId: String,establishmentId: String)=emptyList<CommunityReview>()
        override suspend fun saveProfile(userId: String,edit: ProfileEdit) {}
    }
    private class Places : PlacesRepository {
        override val configured=true
        var predictions = emptyList<PlaceSuggestion>()
        var nearbyResults = emptyList<Establishment>()
        override suspend fun nearby(center: GeoPoint,category: String) = nearbyResults
        override suspend fun suggest(query: String,center: GeoPoint,category: String) = predictions
        override suspend fun details(id: String): Establishment = if (id == "area") {
            details("google-id").copy(id = id, googlePlaceId = id, googleTypes = setOf("neighborhood"),
                latitude = -23.55, longitude = -46.23)
        } else Establishment(id,"Local real","food","Alimentação","Rua A","","",0,0,false,
            emptyMap(),MapPosition(0,0),"","","","",remote=true,scoreKnown=false,googlePlaceId=id)
    }
    @Test fun filteredSearchKeepsNeighborhoodNavigationAndRequiresConfirmedFeatures() = runTest {
        val store = ViewModelStore()
        val repo = Repo().apply {
            placeFeatures = mapOf("google-id" to mapOf("ramp" to true), "absent" to mapOf("ramp" to false))
        }
        val places = Places().apply {
            predictions = listOf(
                PlaceSuggestion("area", "César de Sousa", listOf("neighborhood")),
                PlaceSuggestion("google-id", "Local real"),
                PlaceSuggestion("absent", "Sem rampa"),
                PlaceSuggestion("unknown", "Sem dados"),
            )
        }
        val vm = MainViewModel(repo, Auth(), places).also { store.put("vm", it) }
        try {
            advanceUntilIdle()
            vm.selectTab(MainTab.SEARCH)
            advanceUntilIdle()
            vm.updateQuery("César")
            advanceUntilIdle()
            assertEquals(places.predictions, vm.visibleSuggestions)

            vm.toggleFilters()
            vm.toggleFilter("ramp")
            advanceUntilIdle()
            assertEquals(listOf("area", "google-id"), vm.visibleSuggestions.map { it.id })

            vm.updateQuery("César de Sousa")
            advanceUntilIdle()
            vm.chooseSuggestion("unknown")
            advanceUntilIdle()
            assertNull(vm.detailPlace)

            places.nearbyResults = listOf(places.details("google-id"), places.details("absent"))
            vm.chooseSuggestion("area")
            advanceUntilIdle()
            assertTrue(vm.uiState.browsingArea)
            assertEquals(setOf("ramp"), vm.uiState.selectedFilters)
            assertEquals(listOf("google-id"), vm.searchResults.map { it.id })

            vm.toggleFilter("ramp")
            assertEquals(listOf("google-id", "absent"), vm.searchResults.map { it.id })
            vm.openEstablishment(vm.searchResults.first().id)
            assertEquals("google-id", vm.detailPlace?.id)
        } finally { store.clear() }
    }
    @Test fun googlePlaceWithoutAssessmentUsesResolvedUuidForChecklistAndKeepsReward()=runTest {
        val store=ViewModelStore();val repo=Repo();val vm=MainViewModel(repo,Auth(),Places());store.put("vm",vm)
        try {
            advanceUntilIdle();vm.selectTab(MainTab.SEARCH);vm.chooseSuggestion("google-id");advanceUntilIdle()
            assertEquals("internal-uuid",vm.detailPlace?.internalId);assertFalse(vm.detailPlace!!.scoreKnown)
            vm.openChecklist();advanceUntilIdle();assertEquals("internal-uuid",repo.lookup)
            AccessibilityChecklist.criterionIds.forEach(vm::toggleCriterion)
            vm.completeChecklistLocally();advanceUntilIdle()
            assertEquals("internal-uuid",repo.command?.establishmentId)
            assertEquals(50,vm.checklist?.completedAssessment?.creditedPoints)
            assertEquals(50,vm.profile.totalPoints);assertEquals(50,vm.contributions.single().points)
            assertEquals(100,vm.detailPlace?.score);assertEquals(1,vm.detailPlace?.totalRatings)
            assertEquals("google-id",vm.checklist?.completedAssessment?.establishmentId)
        } finally { store.clear() }
    }
    @Test fun associationFailureNeverFallsBackToGoogleIdAsDatabaseUuid()=runTest {
        val store=ViewModelStore();val repo=Repo().apply { fail=true };val vm=MainViewModel(repo,Auth(),Places());store.put("vm",vm)
        try {
            advanceUntilIdle();vm.selectTab(MainTab.SEARCH);vm.chooseSuggestion("google-id");advanceUntilIdle()
            assertEquals(DataProblem.NETWORK,vm.dataProblem)
            vm.openChecklist();advanceUntilIdle();assertNull(vm.checklist);assertNull(repo.lookup);assertNull(repo.command)
        } finally { store.clear() }
    }
    @Test fun previouslyRatedPlaceShowsAcessaMogiScore()=runTest {
        val store=ViewModelStore();val repo=Repo().apply { saved=SavedAssessment("assessment","internal-uuid",emptySet(),"",1,75,1) }
        val vm=MainViewModel(repo,Auth(),Places());store.put("vm",vm)
        try {
            advanceUntilIdle();vm.selectTab(MainTab.SEARCH);vm.chooseSuggestion("google-id");advanceUntilIdle()
            assertTrue(vm.detailPlace!!.scoreKnown);assertEquals(75,vm.detailPlace?.score);assertEquals(1,vm.detailPlace?.totalRatings)
        } finally { store.clear() }
    }
}
