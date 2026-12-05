package com.acessamogi.app

import com.acessamogi.app.data.places.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlacePhotosTest {
    @Test fun firstCoverIsStableAcrossNearbyAndDetailsResponses() {
        val catalog=PhotoCatalog<String>()
        val response=mutableListOf("cover","second","third")
        catalog.register("a",response); response.clear()
        catalog.register("a",listOf("second","cover"))
        assertEquals("cover",catalog.photos("a")!!.first())
        assertEquals(3,catalog.photos("a")!!.size)
        catalog.register("b",listOf("another"))
        assertEquals("another",catalog.photos("b")!!.first())
    }
    @Test fun absentNearbyFieldIsPreservedAndTriggersExactlyOneDetailsFetch()=runTest {
        val catalog=PhotoCatalog<String>(); var calls=0
        catalog.register("a",null)
        assertNull(catalog.photos("a"))
        assertEquals(listOf("real-photo"),catalog.resolve("a") { calls++; listOf("real-photo") })
        assertEquals(listOf("real-photo"),catalog.resolve("a") { calls++; error("Unexpected repeat") })
        assertEquals(1,calls)
    }
    @Test fun emptyNearbyMustNotSuppressGoogleDetailsFallback()=runTest {
        val catalog=PhotoCatalog<String>(); var calls=0
        catalog.register("a",emptyList())
        assertEquals(listOf("details-cover"),catalog.resolve("a") { calls++; listOf("details-cover") })
        assertEquals(listOf("details-cover"),catalog.photos("a")); assertEquals(1,calls)
    }
    @Test fun nearbyPhotosAvoidAnyAdditionalDetailsLookup()=runTest {
        val catalog=PhotoCatalog<String>(); catalog.register("a",listOf("cover","second"))
        assertEquals(listOf("cover","second"),catalog.resolve("a") { error("Must reuse Nearby") })
    }
    @Test fun laterDetailsCanUpgradeIncompleteNearbyWithoutLosingCover()=runTest {
        val catalog=PhotoCatalog<String>(); catalog.register("a",emptyList())
        catalog.register("a",listOf("first","second"),details=true)
        catalog.register("a",null); catalog.register("a",listOf("changed"),details=true)
        assertEquals(listOf("first","second"),catalog.resolve("a") { error("Unexpected fetch") })
    }
    @Test fun missingDetailsFieldIsAnUnknownMetadataErrorNotNoPhoto()=runTest {
        val catalog=PhotoCatalog<String>(); var calls=0; catalog.register("a",null)
        repeat(2) {
            try { catalog.resolve("a") { calls++; null }; fail("Must retain absence") }
            catch(e: PhotoLoadFailure) { assertEquals("metadata_absent",e.reason) }
        }
        assertEquals(1,calls)
    }
    @Test fun explicitEmptyDetailsIsReportedOnceAndNotRetried()=runTest {
        val catalog=PhotoCatalog<String>(); var calls=0; catalog.register("a",emptyList())
        repeat(2) { assertTrue(catalog.resolve("a") { calls++; emptyList() }.isEmpty()) }
        assertEquals(1,calls)
    }
    @Test fun detailsErrorPropagatesAndIsNeverConvertedToEmptyMetadata()=runTest {
        val catalog=PhotoCatalog<String>(); catalog.register("a",emptyList()); var calls=0
        try { catalog.resolve("a") { calls++; throw PhotoLoadFailure("sdk_9011",PhotoFailureKind.API,9011) }; fail() }
        catch(e: PhotoLoadFailure) { assertEquals(9011,e.code); assertEquals("sdk_9011",e.reason) }
        try { catalog.resolve("a") { calls++; emptyList() }; fail() }
        catch(e: PhotoLoadFailure) { assertEquals("metadata_lookup_already_attempted",e.reason) }
        assertEquals(1,calls)
    }
    @Test fun nearbyCannotDowngradeDetailsButCanSupplyPreviouslyUnavailablePhoto()=runTest {
        val catalog=PhotoCatalog<String>(); catalog.register("a",null,details=true)
        catalog.register("a",emptyList()); assertNull(catalog.photos("a"))
        catalog.register("a",listOf("now-available"))
        assertEquals(listOf("now-available"),catalog.resolve("a") { error("Unexpected fetch") })
    }
    @Test fun metadataLookupUsesSameIdentityAndResetsOnlyAfterDiscardingResults()=runTest {
        val catalog=PhotoCatalog<String>(); var a=0; var b=0
        catalog.register("a",emptyList()); catalog.register("b",null)
        assertEquals("A",catalog.resolve("a") { a++; listOf("A") }.first())
        assertEquals("B",catalog.resolve("b") { b++; listOf("B") }.first())
        catalog.retain(setOf("b")); catalog.resolve("a") { a++; listOf("fresh-A") }
        assertEquals(2,a); assertEquals(1,b); assertEquals(listOf("B"),catalog.photos("b"))
    }
    @Test fun emptyNearbyCanReachSuccessThroughOneDetailsLookupWithoutCommunity()=runTest {
        val catalog=PhotoCatalog<String>(); catalog.register("a",emptyList())
        var details=0; var community=0
        val source=object: PlacePhotoSource {
            override val enabled=true
            override suspend fun cover(id: String): PlacePhotoImage? = catalog.resolve(id) {
                details++; listOf("actual-cover")
            }.firstOrNull()?.let { PlacePhotoImage(it) }
        }
        val photos=PlacePhotos(this,source) { community++; null }
        photos.show(listOf("a")); photos.visible("a"); advanceUntilIdle()
        photos.show(listOf("a")); advanceUntilIdle()
        assertEquals(PhotoStatus.SUCCESS,photos.states.value.getValue("a").status)
        assertEquals("actual-cover",photos.states.value.getValue("a").image!!.image)
        assertEquals(1,details); assertEquals(0,community)
    }
    @Test fun missingDetailsAndEmptyCommunityRemainErrorWithSafeFallbackReason()=runTest {
        val catalog=PhotoCatalog<String>(); catalog.register("a",null)
        val events=mutableListOf<PhotoEvent>()
        val source=object: PlacePhotoSource {
            override val enabled=true
            override suspend fun cover(id: String): PlacePhotoImage? {
                catalog.resolve(id) { null }; return null
            }
            override fun diagnostic(id: String,event: PhotoEvent) { events.add(event) }
        }
        val photos=PlacePhotos(this,source)
        photos.show(listOf("a")); advanceUntilIdle()
        assertEquals(PhotoStatus.ERROR,photos.states.value.getValue("a").status)
        assertEquals("metadata_absent",photos.states.value.getValue("a").error)
        assertTrue(events.any { it.reason==PhotoReason.METADATA_ABSENT })
        assertTrue(events.any { it.stage==PhotoStage.FALLBACK_RESULT && it.reason==PhotoReason.COMMUNITY_NO_IMAGE })
    }
    @Test fun emptyPhotoMetadataDoesNotInventCover() {
        val catalog=PhotoCatalog<String>(); catalog.register("a",emptyList())
        assertNull(catalog.photos("a")!!.firstOrNull()); assertNull(catalog.photos("unknown"))
    }
    @Test fun metadataIsDiscardedWhenPlaceLeavesDisplayedResults() {
        val catalog=PhotoCatalog<String>(); catalog.register("a",listOf("old")); catalog.register("b",listOf("keep"))
        catalog.retain(setOf("b")); assertNull(catalog.photos("a")); assertEquals(listOf("keep"),catalog.photos("b"))
        catalog.register("a",listOf("fresh")); assertEquals("fresh",catalog.photos("a")!!.first())
    }
    private class Source: PlacePhotoSource {
        override var enabled=true
        val calls=mutableListOf<String>()
        var retained=emptySet<String>()
        var gate: CompletableDeferred<Unit>?=null
        var error: Exception?=null
        var empty=false
        var active=0; var maximum=0; var cancelled=0
        val events=mutableListOf<PhotoEvent>()
        override fun diagnostic(id: String, event: PhotoEvent) { events.add(event) }
        override fun retain(ids: Set<String>) { retained=ids }
        override suspend fun cover(id: String): PlacePhotoImage? {
            calls.add(id); active++; maximum=maxOf(maximum,active)
            try {
                gate?.await(); error?.let { throw it }
                return if(empty) null else PlacePhotoImage("cover:$id","Author $id")
            } catch(e: CancellationException) { cancelled++; throw e }
            finally { active-- }
        }
    }
    @Test fun visiblePhotosHavePriorityOverProgressiveQueue()=runTest {
        val source=Source().apply { gate=CompletableDeferred() }; val photos=PlacePhotos(this,source)
        photos.show(listOf("a","b","c")); photos.visible("c"); advanceTimeBy(101); runCurrent()
        assertEquals(listOf("c","a"),source.calls)
        source.gate!!.complete(Unit); advanceUntilIdle()
        assertEquals(setOf("a","b","c"),photos.states.value.keys)
    }
    @Test fun onlyOneProgressiveRequestLeavesCapacityForVisiblePhoto()=runTest {
        val source=Source().apply { gate=CompletableDeferred() }; val photos=PlacePhotos(this,source)
        photos.show(listOf("a","b","c")); advanceTimeBy(101); runCurrent()
        assertEquals(listOf("a"),source.calls)
        photos.visible("c"); advanceTimeBy(101); runCurrent()
        assertEquals(listOf("a","c"),source.calls)
        assertEquals(2,source.maximum)
        source.gate!!.complete(Unit); advanceUntilIdle(); assertTrue(source.maximum<=2)
    }
    @Test fun repeatsAndMultipleConsumersReuseSameCoverInMemory()=runTest {
        val source=Source(); val photos=PlacePhotos(this,source)
        photos.show(listOf("a","a")); val release=photos.visible("a"); photos.visible("a")
        advanceUntilIdle(); val frame=photos.states.value.getValue("a").image
        repeat(5) { photos.show(listOf("a")) }; release(); advanceUntilIdle()
        assertEquals(listOf("a"),source.calls); assertSame(frame,photos.states.value.getValue("a").image)
    }
    @Test fun googleCoverWinsOverCommunityFallback()=runTest {
        var fallbackCalls=0; val photos=PlacePhotos(this,Source()) { fallbackCalls++; PlacePhotoImage("community",google=false) }
        photos.show(listOf("a")); advanceUntilIdle()
        assertTrue(photos.states.value.getValue("a").image!!.google); assertEquals(0,fallbackCalls)
    }
    @Test fun missingGoogleUsesCommunityPhoto()=runTest {
        val photos=PlacePhotos(this,Source().apply { empty=true }) { PlacePhotoImage("community:$it",google=false) }
        photos.show(listOf("a")); advanceUntilIdle()
        assertEquals("community:a",photos.states.value.getValue("a").image!!.image)
        assertFalse(photos.states.value.getValue("a").image!!.google)
    }
    @Test fun disabledIntegrationNeverCallsGoogleButAllowsFallback()=runTest {
        val source=Source().apply { enabled=false }
        val photos=PlacePhotos(this,source) { PlacePhotoImage("local",google=false) }
        photos.show(listOf("a","b")); advanceUntilIdle()
        assertTrue(source.calls.isEmpty()); assertEquals(2,photos.states.value.size)
    }
    @Test fun noGoogleOrCommunityProducesTerminalPlaceholder()=runTest {
        val photos=PlacePhotos(this,Source().apply { empty=true })
        photos.show(listOf("a")); advanceUntilIdle()
        assertFalse(photos.states.value.getValue("a").loading); assertNull(photos.states.value.getValue("a").image)
    }
    @Test fun quotaOrAuthorizationBlocksFurtherGoogleRequests()=runTest {
        val source=Source().apply { error=PhotoAccessBlocked("sdk_9010") }
        val photos=PlacePhotos(this,source)
        photos.show(listOf("a","b","c")); advanceUntilIdle()
        assertEquals(listOf("a"),source.calls)
        assertEquals("sdk_9010",photos.states.value.getValue("c").error)
        photos.clear(); photos.show(listOf("d")); advanceUntilIdle()
        assertEquals(listOf("a"),source.calls)
    }
    @Test fun leavingAreaCancelsUnneededRequests()=runTest {
        val source=Source().apply { gate=CompletableDeferred() }; val photos=PlacePhotos(this,source)
        photos.show(listOf("a","b")); advanceTimeBy(101); runCurrent()
        photos.show(listOf("c")); runCurrent()
        assertEquals(1,source.cancelled)
        source.gate!!.complete(Unit); advanceUntilIdle()
        assertEquals(setOf("c"),photos.states.value.keys); assertEquals(setOf("c"),source.retained)
    }
    @Test fun clearCancelsAndDropsTransientImages()=runTest {
        val source=Source().apply { gate=CompletableDeferred() }; val photos=PlacePhotos(this,source)
        photos.show(listOf("a")); advanceTimeBy(101); runCurrent(); photos.clear(); advanceUntilIdle()
        assertEquals(1,source.cancelled); assertTrue(photos.states.value.isEmpty()); assertTrue(source.retained.isEmpty())
    }
    @Test fun retainedPlacesSurviveResultReorderingWithoutReload()=runTest {
        val source=Source(); val photos=PlacePhotos(this,source)
        photos.show(listOf("a","b")); advanceUntilIdle()
        val cover=photos.states.value.getValue("b").image
        photos.show(listOf("b","c")); advanceUntilIdle()
        assertSame(cover,photos.states.value.getValue("b").image)
        assertEquals(listOf("a","b","c"),source.calls); assertFalse("a" in photos.states.value)
    }
    @Test fun resumedScreenKeepsVisiblePriorityAfterClearingImageState()=runTest {
        val source=Source(); val photos=PlacePhotos(this,source)
        photos.show(listOf("a","b")); photos.visible("b"); advanceUntilIdle()
        photos.clear(); source.calls.clear(); source.gate=CompletableDeferred()
        photos.show(listOf("a","b")); advanceTimeBy(101); runCurrent()
        assertEquals("b",source.calls.first())
        source.gate!!.complete(Unit); advanceUntilIdle()
    }
    @Test fun transientErrorDoesNotLoopOrExposeExceptionText()=runTest {
        val source=Source().apply { error=java.io.IOException("sensitive-url-or-token") }; val photos=PlacePhotos(this,source)
        photos.show(listOf("a")); advanceUntilIdle()
        repeat(5) { photos.show(listOf("a")) }; advanceUntilIdle()
        assertEquals(1,source.calls.size); assertEquals("network_or_image",photos.states.value.getValue("a").error)
    }
    @Test fun fallbackFailureStillCompletesWithoutRetryLoop()=runTest {
        val source=Source().apply { empty=true }; var attempts=0
        val photos=PlacePhotos(this,source) { attempts++; throw java.io.IOException() }
        photos.show(listOf("a")); advanceUntilIdle(); photos.show(listOf("a")); advanceUntilIdle()
        assertEquals(1,attempts); assertFalse(photos.states.value.getValue("a").loading)
    }
    @Test fun successAndAbsenceHaveDifferentExplicitFinalStates()=runTest {
        val source=Source(); val photos=PlacePhotos(this,source)
        photos.show(listOf("a")); advanceUntilIdle()
        assertEquals(PhotoStatus.SUCCESS,photos.states.value.getValue("a").status)
        assertTrue(source.events.any { it.stage==PhotoStage.FINAL && it.state==PhotoStatus.SUCCESS })
        source.empty=true; photos.show(listOf("b")); advanceUntilIdle()
        assertEquals(PhotoStatus.NO_PHOTO,photos.states.value.getValue("b").status)
    }
    @Test fun sdkFailureIsErrorRatherThanNoPhoto()=runTest {
        val source=Source().apply { error=PhotoLoadFailure("sdk_7",PhotoFailureKind.NETWORK) }
        val photos=PlacePhotos(this,source); photos.show(listOf("a")); advanceUntilIdle()
        assertEquals(PhotoStatus.ERROR,photos.states.value.getValue("a").status)
        assertEquals("sdk_7",photos.states.value.getValue("a").error)
        assertTrue(source.events.any { it.stage==PhotoStage.FAILURE && it.kind==PhotoFailureKind.NETWORK })
    }
    @Test fun cancelledSdkTaskCannotLeaveWantedPhotoLoadingOrRetryForever()=runTest {
        val source=Source().apply { error=CancellationException("private diagnostic") }
        val photos=PlacePhotos(this,source); photos.show(listOf("a","b")); advanceUntilIdle()
        assertEquals(2,source.calls.size)
        assertTrue(photos.states.value.values.all { it.status==PhotoStatus.ERROR && it.error=="cancelled" })
        photos.show(listOf("a","b")); advanceUntilIdle(); assertEquals(2,source.calls.size)
    }
    @Test fun sourceTimeoutEndsLoadingAndCancelsWork()=runTest {
        val source=Source().apply { gate=CompletableDeferred() }
        val photos=PlacePhotos(this,source,requestTimeoutMs=500,queueTimeoutMs=2000)
        photos.show(listOf("a")); advanceUntilIdle()
        assertEquals(PhotoStatus.ERROR,photos.states.value.getValue("a").status)
        assertEquals("timeout",photos.states.value.getValue("a").error)
        assertEquals(1,source.cancelled)
    }
    @Test fun hangingFallbackAlsoHasFiniteDeadline()=runTest {
        val source=Source().apply { empty=true }
        val gate=CompletableDeferred<Unit>()
        val photos=PlacePhotos(this,source) { gate.await(); null }
        photos.show(listOf("a")); advanceUntilIdle()
        assertEquals(PhotoStatus.ERROR,photos.states.value.getValue("a").status)
        assertEquals("fallback_timeout",photos.states.value.getValue("a").error)
    }
    @Test fun queuedPhotosExpireWithoutIssuingUnnecessaryRequests()=runTest {
        val source=Source().apply { gate=CompletableDeferred() }
        val photos=PlacePhotos(this,source,requestTimeoutMs=1000,queueTimeoutMs=200)
        photos.show(listOf("a","b","c")); advanceUntilIdle()
        assertEquals(listOf("a"),source.calls)
        assertTrue(photos.states.value.values.all { it.status==PhotoStatus.ERROR && it.error=="queue_timeout" })
    }
    @Test fun timedOutRequestReleasesSlotForNextPhoto()=runTest {
        val calls=mutableListOf<String>(); val gate=CompletableDeferred<Unit>()
        val source=object: PlacePhotoSource {
            override val enabled=true
            override suspend fun cover(id: String): PlacePhotoImage {
                calls.add(id); if(id=="a") gate.await(); return PlacePhotoImage(id)
            }
        }
        val photos=PlacePhotos(this,source,requestTimeoutMs=500,queueTimeoutMs=2000)
        photos.show(listOf("a","b")); advanceUntilIdle()
        assertEquals(listOf("a","b"),calls)
        assertEquals(PhotoStatus.ERROR,photos.states.value.getValue("a").status)
        assertEquals(PhotoStatus.SUCCESS,photos.states.value.getValue("b").status)
    }
    @Test fun immediateDispatcherAlsoFinishesAndDrainsQueue()=runTest {
        val immediate=CoroutineScope(SupervisorJob()+UnconfinedTestDispatcher(testScheduler))
        try {
            val source=Source(); val photos=PlacePhotos(immediate,source)
            photos.show(listOf("a","b","c","d")); advanceUntilIdle()
            assertEquals(4,source.calls.size)
            assertTrue(photos.states.value.values.all { it.status==PhotoStatus.SUCCESS })
        } finally { immediate.cancel() }
    }
    @Test fun lateCancelledResultCannotOverwriteNewScreenState()=runTest {
        val gate=CompletableDeferred<Unit>(); var calls=0
        val source=object: PlacePhotoSource {
            override val enabled=true
            override suspend fun cover(id: String): PlacePhotoImage {
                calls++
                if(calls==1) { withContext(NonCancellable) { gate.await() }; return PlacePhotoImage("old") }
                return PlacePhotoImage("new")
            }
        }
        val photos=PlacePhotos(this,source)
        photos.show(listOf("a")); advanceTimeBy(101); runCurrent()
        photos.clear(); photos.show(listOf("a")); advanceTimeBy(101); runCurrent()
        gate.complete(Unit); advanceUntilIdle()
        assertEquals("new",photos.states.value.getValue("a").image!!.image)
        assertEquals(PhotoStatus.SUCCESS,photos.states.value.getValue("a").status)
    }
}
