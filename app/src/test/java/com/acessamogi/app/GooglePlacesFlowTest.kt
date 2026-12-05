package com.acessamogi.app

import androidx.lifecycle.ViewModelStore
import com.acessamogi.app.data.places.*
import com.acessamogi.app.model.*
import com.acessamogi.app.ui.main.*
import kotlinx.coroutines.test.*
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class GooglePlacesFlowTest {
    @get:Rule val main=MainDispatcherRule()
    private fun place(id: String="google-id")=Establishment(id,"Local real","food","Restaurante","Rua A","","",0,0,false,
        emptyMap(),MapPosition(0,0),"","","","",remote=true,scoreKnown=false,googlePlaceId=id,latitude=-23.52,longitude=-46.18)
    private inner class Places : PlacesRepository {
        override var configured=true
        var nearbyCalls=0; var searches=mutableListOf<String>(); var category=""; var fail=false
        var nearbyGate: CompletableDeferred<Unit>?=null
        var results: List<Establishment>?=null
        override suspend fun nearby(center: GeoPoint, category: String): List<Establishment> {
            nearbyCalls++; this.category=category
            nearbyGate?.await()
            if(fail) throw java.io.IOException()
            return results ?: listOf(place(),place())
        }
        override suspend fun suggest(query: String,center: GeoPoint,category: String): List<PlaceSuggestion> {
            searches+=query; this.category=category
            if(fail) throw java.io.IOException()
            return listOf(PlaceSuggestion("google-id","Local real"))
        }
        override suspend fun details(id: String)=place(id)
    }
    private fun create(p: Places, store: ViewModelStore)=MainViewModel(placesRepository=p).also { store.put("vm",it) }
    @Test fun startsInMogiWithoutDemoResults()=runTest {
        val store=ViewModelStore(); val vm=create(Places(),store)
        assertEquals(GeoPoint.MOGI,vm.center); assertTrue(vm.establishments.isEmpty()); store.clear()
    }
    @Test fun nearbyDeduplicatesAndSuppressesRepeatedArea()=runTest {
        val store=ViewModelStore(); val p=Places(); val vm=create(p,store)
        vm.moveMap(GeoPoint.MOGI); advanceUntilIdle(); vm.moveMap(GeoPoint.MOGI); advanceUntilIdle()
        assertEquals(1,p.nearbyCalls); assertEquals(1,vm.visibleMapPlaces.size); store.clear()
    }
    @Test fun movingMapAndCategoryProduceNewQueries()=runTest {
        val store=ViewModelStore(); val p=Places(); val vm=create(p,store)
        vm.moveMap(GeoPoint.MOGI); advanceUntilIdle(); vm.selectMapCategory("food"); advanceUntilIdle()
        vm.moveMap(GeoPoint(-23.6,-46.2)); advanceUntilIdle()
        assertEquals(3,p.nearbyCalls); assertEquals("food",p.category); store.clear()
    }
    @Test fun cameraIdleDoesNotRestartAnIdenticalPendingNearbyRequest()=runTest {
        val store=ViewModelStore(); val p=Places(); val vm=create(p,store)
        try {
            p.nearbyGate=CompletableDeferred()
            vm.moveMap(GeoPoint.MOGI); advanceTimeBy(801); runCurrent()
            assertEquals(1,p.nearbyCalls)
            vm.moveMap(GeoPoint.MOGI); runCurrent()
            p.nearbyGate!!.complete(Unit); advanceUntilIdle()
            assertEquals(1,p.nearbyCalls)
        } finally { store.clear() }
    }
    @Test fun typingDebouncesAndIgnoresShortQueries()=runTest {
        val store=ViewModelStore(); val p=Places(); val vm=create(p,store)
        vm.updateQuery("Lo"); advanceUntilIdle(); assertTrue(p.searches.isEmpty())
        vm.updateQuery("Loc"); advanceTimeBy(200); vm.updateQuery("Local"); advanceUntilIdle()
        assertEquals(listOf("Local"),p.searches); assertEquals(1,vm.suggestions.size); store.clear()
    }
    @Test fun suggestionCentersMapAndSelectsMarker()=runTest {
        val store=ViewModelStore(); val vm=create(Places(),store)
        vm.chooseSuggestion("google-id"); advanceUntilIdle()
        assertEquals("google-id",vm.uiState.selectedPlaceId); assertEquals(-23.52,vm.center.latitude,0.0001)
        vm.openEstablishment("google-id"); assertEquals("google-id",vm.detailPlace?.googlePlaceId)
        assertFalse(vm.detailPlace!!.scoreKnown); assertEquals(0,vm.detailPlace!!.totalRatings); store.clear()
    }
    @Test fun searchSuggestionOpensDetail()=runTest {
        val store=ViewModelStore(); val vm=create(Places(),store)
        vm.selectTab(MainTab.SEARCH); vm.chooseSuggestion("google-id"); advanceUntilIdle()
        assertNotNull(vm.detailPlace); store.clear()
    }
    @Test fun missingApiDoesNotCallProviderOrFallback()=runTest {
        val store=ViewModelStore(); val p=Places().apply { configured=false }; val vm=create(p,store)
        vm.moveMap(GeoPoint.MOGI); vm.updateQuery("Local"); advanceUntilIdle()
        assertEquals(0,p.nearbyCalls); assertTrue(p.searches.isEmpty()); assertTrue(vm.establishments.isEmpty())
        assertTrue(vm.placesMessage!!.contains("configurada")); store.clear()
    }
    @Test fun failedNearbyRemovesStaleResultsAndNeverUsesDemo()=runTest {
        val store=ViewModelStore(); val p=Places(); val vm=create(p,store)
        vm.moveMap(GeoPoint.MOGI); advanceUntilIdle(); p.fail=true
        vm.moveMap(GeoPoint(-24.0,-46.0)); advanceUntilIdle()
        assertTrue(vm.establishments.isEmpty()); assertTrue(vm.placesMessage!!.contains("internet")); store.clear()
    }
    @Test fun nearbyFailureWhileCameraIsOpenKeepsPhotoDestinationAndRequest() = runTest {
        val store = ViewModelStore()
        val places = Places()
        val vm = create(places, store)
        try {
            vm.chooseSuggestion("google-id")
            advanceUntilIdle()
            vm.openEstablishment("google-id")
            vm.openPhotos()
            val target = PhotoCaptureTarget("content://camera/photo", "/temporary/photo.jpg")
            val request = vm.photoFlow.beginRequest(PhotoSource.CAMERA, target)
            assertNotNull(request)

            places.fail = true
            vm.moveMap(GeoPoint.MOGI)
            advanceUntilIdle()
            assertTrue(vm.establishments.isEmpty())
            assertEquals("google-id", vm.detailPlace?.id)
            assertEquals(request, vm.photoFlow.state?.request)
        } finally { store.clear() }
    }

    @Test fun failedSearchHasExplicitError()=runTest {
        val store=ViewModelStore(); val vm=create(Places().apply { fail=true },store)
        vm.updateQuery("Local"); advanceUntilIdle(); assertTrue(vm.suggestions.isEmpty())
        assertTrue(vm.placesMessage!!.contains("internet")); store.clear()
    }
    @Test fun categoryMappingUsesExistingIds() {
        assertEquals("pharmacy",GoogleCategories.category(listOf("pharmacy")))
        assertEquals("shopping",GoogleCategories.category(listOf("supermarket")))
        assertEquals("health",GoogleCategories.category(listOf("hospital")))
    }
    @Test fun pharmacyAndBankRunSeparateQueriesAndRetainMultiTypeResults()=runTest {
        val store=ViewModelStore(); val p=Places(); val vm=create(p,store)
        try {
            vm.moveMap(GeoPoint.MOGI); advanceUntilIdle()
            p.results=listOf(place("pharmacy").copy(category="shopping",googleTypes=setOf("store","pharmacy")))
            vm.selectMapCategory("pharmacy"); advanceUntilIdle()
            assertEquals("pharmacy",p.category); assertEquals(listOf("pharmacy"),vm.visibleMapPlaces.map { it.id })
            vm.selectMapCategory("pharmacy"); advanceUntilIdle(); assertEquals(2,p.nearbyCalls)
            p.results=listOf(place("atm").copy(category="shopping",googleTypes=setOf("atm","store")))
            vm.selectMapCategory("bank"); advanceUntilIdle()
            assertEquals("bank",p.category); assertEquals(listOf("atm"),vm.visibleMapPlaces.map { it.id })
            assertEquals(3,p.nearbyCalls)
        } finally { store.clear() }
    }
    @Test fun apiFailureAndEmptyResultsHaveDifferentStatesAndFailuresCanRetry()=runTest {
        val store=ViewModelStore(); val p=Places(); val vm=create(p,store)
        try {
            p.results=emptyList(); vm.moveMap(GeoPoint.MOGI); advanceUntilIdle()
            assertEquals(NearbyLoadState.EMPTY,vm.nearbyState)
            p.fail=true; vm.selectMapCategory("bank"); advanceUntilIdle()
            assertEquals(NearbyLoadState.ERROR,vm.nearbyState)
            p.fail=false; p.results=listOf(place("bank").copy(category="bank"))
            vm.selectMapCategory("bank"); advanceUntilIdle()
            assertEquals(NearbyLoadState.RESULTS,vm.nearbyState)
            assertEquals(3,p.nearbyCalls)
        } finally { store.clear() }
    }
    @Test fun distanceUsesUserLocationAndDoesNotFollowMapCamera()=runTest {
        val store=ViewModelStore(); val p=Places(); val vm=create(p,store)
        try {
            vm.chooseSuggestion("google-id"); advanceUntilIdle()
            assertEquals("",vm.establishments.single().distance)
            vm.setDistancePermission(true); vm.updateUserLocation(GeoPoint(-23.52,-46.18))
            vm.openEstablishment("google-id")
            assertEquals("0 m em linha reta",vm.detailPlace!!.distance)
            vm.moveMap(GeoPoint(-24.0,-47.0)); advanceUntilIdle()
            assertEquals("0 m em linha reta",vm.detailPlace!!.distance)
            val calls=p.nearbyCalls
            vm.updateUserLocation(GeoPoint(-23.53,-46.18)); advanceUntilIdle()
            assertTrue(vm.detailPlace!!.distance.contains("km em linha reta"))
            assertEquals(calls,p.nearbyCalls)
            vm.setDistancePermission(false); assertEquals("",vm.detailPlace!!.distance)
        } finally { store.clear() }
    }
    @Test fun invalidOrUnavailableUserFixDoesNotProduceDistance()=runTest {
        val store=ViewModelStore(); val vm=create(Places(),store)
        try {
            vm.chooseSuggestion("google-id"); advanceUntilIdle()
            vm.setDistancePermission(true); vm.updateUserLocation(GeoPoint(100.0,0.0))
            assertEquals("",vm.establishments.single().distance)
            vm.updateUserLocation(GeoPoint.MOGI); assertTrue(vm.establishments.single().distance.isNotBlank())
            val distance=vm.establishments.single().distance
            vm.updateUserLocation(null); assertEquals(distance,vm.establishments.single().distance)
            vm.updateUserLocation(GeoPoint(Double.NaN,0.0)); assertEquals(distance,vm.establishments.single().distance)
            vm.setDistancePermission(false); assertEquals("",vm.establishments.single().distance)
        } finally { store.clear() }
    }
    @Test fun authorizedLocationCentersOnDevice() {
        val point=GeoPoint(-23.5,-46.2)
        assertEquals(point,MapLocationPolicy.center(true,point))
    }

    @Test fun nearbyReplacementCategoriesTabsAndEmptyResponsesRetainRealOrigin()=runTest {
        val store=ViewModelStore(); val p=Places(); val vm=create(p,store)
        try {
            val origin=GeoPoint(-23.53,-46.18)
            vm.setDistancePermission(true); vm.updateUserLocation(origin)
            vm.moveMap(GeoPoint.MOGI); advanceUntilIdle()
            val distance=vm.establishments.single().distance
            assertTrue(distance.isNotBlank())
            p.results=listOf(place("replacement").copy(category="pharmacy"))
            vm.selectMapCategory("pharmacy"); advanceUntilIdle()
            assertEquals(distance,vm.establishments.single().distance)
            vm.selectTab(MainTab.SEARCH); vm.selectTab(MainTab.MAP)
            assertEquals(origin,vm.userLocation)
            vm.updateUserLocation(null)
            p.results=emptyList(); vm.moveMap(GeoPoint(-24.0,-47.0)); advanceUntilIdle()
            assertEquals(origin,vm.userLocation)
            p.results=listOf(place("returned")); vm.moveMap(GeoPoint.MOGI); advanceUntilIdle()
            assertEquals(distance,vm.establishments.single().distance)
        } finally { store.clear() }
    }

    @Test fun delayedNearbyCannotEraseNewerGpsFixAndRevocationRequiresFreshFix()=runTest {
        val store=ViewModelStore(); val p=Places(); val vm=create(p,store)
        try {
            vm.setDistancePermission(true); vm.updateUserLocation(GeoPoint.MOGI)
            p.nearbyGate=CompletableDeferred()
            vm.moveMap(GeoPoint.MOGI); advanceTimeBy(801); runCurrent()
            val newer=GeoPoint(-23.52,-46.18)
            vm.updateUserLocation(newer)
            p.nearbyGate!!.complete(Unit); advanceUntilIdle()
            assertEquals(newer,vm.userLocation)
            assertEquals("0 m em linha reta",vm.establishments.single().distance)
            vm.setDistancePermission(false)
            vm.updateUserLocation(newer) // Late callback after revocation.
            assertNull(vm.userLocation)
            vm.setDistancePermission(true)
            assertEquals("",vm.establishments.single().distance)
            vm.updateUserLocation(newer)
            assertEquals("0 m em linha reta",vm.establishments.single().distance)
        } finally { store.clear() }
    }
    @Test fun deniedOrUnavailableLocationUsesMogi() {
        assertEquals(GeoPoint.MOGI,MapLocationPolicy.center(false,GeoPoint(-24.0,-47.0)))
        assertEquals(GeoPoint.MOGI,MapLocationPolicy.center(true,null))
    }
}
