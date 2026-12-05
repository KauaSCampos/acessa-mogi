package com.acessamogi.app

import com.acessamogi.app.model.*
import com.acessamogi.app.ui.main.*
import org.junit.Assert.*
import org.junit.Test

class PhotoFlowTest {
    @Test fun googlePhotoRequestsAreSuspendedForMvp() { assertFalse(BuildConfig.GOOGLE_PLACE_PHOTOS_ENABLED) }
    @get:org.junit.Rule val mainDispatcher = MainDispatcherRule()
    private fun image(id: String) = LocalPhotoImage("/temporary/$id.jpg", "image/jpeg", 640, 480)
    private fun stage(flow: PhotoFlowController, vararg images: LocalPhotoImage) {
        val request = flow.beginRequest(PhotoSource.GALLERY)!!
        assertTrue(flow.startReading(request))
        flow.acceptImages(request, images.toList())
    }
    private fun confirm(flow: PhotoFlowController) {
        val snapshot = flow.startConfirmation()!!
        flow.confirmReadablePhotos(snapshot.sessionId, snapshot.photos.map { it.id }.toSet())
    }
    @Test fun remoteSubmissionOnlyCompletesAfterServerConfirmationAndGrantsNoLocalPoints() {
        val flow=PhotoFlowController().apply { open("place") }
        stage(flow,image("remote")); flow.usePhoto()
        val snapshot=flow.startConfirmation()!!
        assertTrue(flow.markUploadStarted(snapshot.sessionId)); assertNull(flow.state!!.completedBatch)
        val photo=flow.state!!.photos.single()
        flow.confirmRemote(snapshot.sessionId,listOf(PhotoReview(photo.id,PhotoSendState.PUBLISHED,photo.category,photo.caption)))
        assertEquals(PhotoSendState.PUBLISHED,flow.state!!.completedBatch!!.sendState)
        assertEquals(0,flow.state!!.completedBatch!!.creditedPoints)
    }
    @Test fun partialUploadRetryFreezesManifestAndReusesSessionAndPhotoIds() {
        val flow=PhotoFlowController().apply { open("place") }
        stage(flow,image("retry")); flow.usePhoto()
        val snapshot=flow.startConfirmation()!!; flow.markUploadStarted(snapshot.sessionId)
        val ids=snapshot.photos.map { it.id }
        flow.failConfirmation(snapshot.sessionId,"Retry")
        flow.removePhoto(ids.single()); flow.selectCategory("Outro"); flow.updateCaption("changed")
        assertNull(flow.beginRequest(PhotoSource.GALLERY))
        val retry=flow.startConfirmation()!!
        assertEquals(snapshot.sessionId,retry.sessionId); assertEquals(snapshot.photos,retry.photos)
        assertTrue(retry.uploadStarted); assertNull(retry.completedBatch)
    }
    @Test fun incompleteOrForgedServerStatusesCannotConfirmRemoteUpload() {
        val flow=PhotoFlowController().apply { open("place") }
        stage(flow,image("invalid")); flow.usePhoto()
        val snapshot=flow.startConfirmation()!!; flow.markUploadStarted(snapshot.sessionId)
        flow.confirmRemote(snapshot.sessionId,emptyList())
        assertNull(flow.state!!.completedBatch); assertFalse(flow.state!!.busy); assertNotNull(flow.state!!.error)
        flow.startConfirmation()
        val photo=flow.state!!.photos.single()
        flow.confirmRemote(snapshot.sessionId,listOf(PhotoReview(photo.id,PhotoSendState.TEMPORARY_LOCAL,"Outro","")))
        assertNull(flow.state!!.completedBatch)
    }
    @Test fun categoriesExactlyMatchPrototypeAndFlowStartsEmpty() {
        val flow = PhotoFlowController().apply { open("1") }
        assertEquals(listOf("Entrada / Rampa", "Elevador", "Banheiro", "Estacionamento", "Piso Tátil", "Corredor", "Sinalização", "Outro"), PhotoCategories.all)
        assertEquals("Entrada / Rampa", flow.state?.category)
        assertTrue(flow.state!!.photos.isEmpty())
        assertFalse(flow.state!!.canConfirm)
        assertEquals(0, flow.state?.expectedRewardPoints)
    }
    @Test fun oneRealImageReferenceIsKeptWithCategoryAndCaption() {
        val flow = PhotoFlowController().apply { open("2") }
        stage(flow, image("a"))
        flow.selectCategory("Elevador")
        flow.updateCaption("Painel em braille")
        flow.usePhoto()
        val photo = flow.state!!.photos.single()
        assertEquals(image("a"), photo.image)
        assertEquals("2", photo.establishmentId)
        assertEquals("Elevador", photo.category)
        assertEquals("Painel em braille", photo.caption)
        assertEquals(PhotoSendState.LOCAL_DRAFT, photo.sendState)
        assertTrue(photo.id.isNotBlank())
        assertEquals(10, flow.state?.expectedRewardPoints)
    }
    @Test fun multipleSelectionsCanBeCategorizedIndividuallyWithoutAnAppLimit() {
        val flow = PhotoFlowController().apply { open("1") }
        stage(flow, *(1..8).map { image("$it") }.toTypedArray())
        PhotoCategories.all.forEach { category ->
            flow.selectCategory(category)
            flow.updateCaption("Foto de $category")
            flow.usePhoto()
        }
        assertEquals(8, flow.state?.photos?.size)
        assertEquals(PhotoCategories.all, flow.state?.photos?.map { it.category })
        assertEquals(PhotoCategories.all.map { "Foto de $it" }, flow.state?.photos?.map { it.caption })
        assertTrue(flow.state!!.pendingImages.isEmpty())
        assertEquals(8, flow.state!!.photos.map { it.id }.distinct().size)
    }
    @Test fun emptyCaptionFallsBackToCategoryAndInvalidCategoryIsIgnored() {
        val flow = PhotoFlowController().apply { open("1") }
        stage(flow, image("a"), image("b"))
        flow.selectCategory("Banheiro")
        flow.selectCategory("Inventada")
        flow.usePhoto()
        assertEquals("Banheiro", flow.state!!.photos.single().caption)
        flow.updateCaption("segunda")
        flow.usePhoto()
        assertEquals("", flow.state?.caption)
        assertEquals("Banheiro", flow.state?.category)
    }
    @Test fun removalReleasesCopyAndSubtractsReward() {
        val released = mutableListOf<LocalPhotoImage>()
        val flow = PhotoFlowController(released::add).apply { open("1") }
        stage(flow, image("a"), image("b"))
        flow.usePhoto(); flow.usePhoto()
        flow.removePhoto(flow.state!!.photos.first().id)
        assertEquals(listOf(image("a")), released)
        assertEquals(10, flow.state?.expectedRewardPoints)
        flow.removePhoto(flow.state!!.photos.single().id)
        assertFalse(flow.state!!.canConfirm)
        assertEquals(0, flow.state?.expectedRewardPoints)
    }
    @Test fun cancelEditorDiscardsOnlyUnacceptedImages() {
        val released = mutableListOf<LocalPhotoImage>()
        val flow = PhotoFlowController(released::add).apply { open("1") }
        stage(flow, image("a"), image("b"), image("c"))
        flow.usePhoto()
        flow.cancelEditor()
        assertEquals(listOf(image("b"), image("c")), released)
        assertEquals(listOf(image("a")), flow.state!!.photos.map { it.image })
        assertEquals(10, flow.state?.expectedRewardPoints)
        assertFalse(flow.state!!.showEditor)
    }
    @Test fun cancelWholeFlowReleasesAllUnconfirmedCopiesAndCameraTarget() {
        val released = mutableListOf<LocalPhotoImage>()
        val captures = mutableListOf<PhotoCaptureTarget>()
        val flow = PhotoFlowController(released::add, captures::add).apply { open("1") }
        stage(flow, image("a"), image("b"))
        flow.usePhoto()
        flow.close()
        assertEquals(setOf(image("a"), image("b")), released.toSet())
        assertNull(flow.state)
        assertTrue(flow.completedBatches.isEmpty())
        flow.open("2")
        val target = PhotoCaptureTarget("content://capture", "/temporary/capture.jpg")
        flow.beginRequest(PhotoSource.CAMERA, target)
        flow.close()
        assertEquals(listOf(target), captures)
    }
    @Test fun canceledNativeSelectionAddsNoPhotosAndCanBeRetried() {
        val flow = PhotoFlowController().apply { open("1") }
        val request = flow.beginRequest(PhotoSource.GALLERY)!!
        flow.cancelRequest(request)
        assertTrue(flow.state!!.photos.isEmpty())
        assertTrue(flow.state!!.pendingImages.isEmpty())
        assertNull(flow.state?.request)
        assertNotNull(flow.beginRequest(PhotoSource.GALLERY))
    }
    @Test fun stalePickerResultsCannotAttachToAnotherEstablishment() {
        val released = mutableListOf<LocalPhotoImage>()
        val flow = PhotoFlowController(released::add).apply { open("1") }
        val request = flow.beginRequest(PhotoSource.GALLERY)!!
        flow.open("2")
        flow.acceptImages(request, listOf(image("a")))
        assertEquals(listOf(image("a")), released)
        assertTrue(flow.state!!.photos.isEmpty())
        stage(flow, image("b")); flow.usePhoto(); confirm(flow)
        assertEquals("2", flow.completedBatches.single().establishmentId)
        assertEquals("2", flow.completedBatches.single().photos.single().establishmentId)
    }
    @Test fun duplicateCopiesAndFailedReadsDoNotIncreaseReward() {
        val released = mutableListOf<LocalPhotoImage>()
        val flow = PhotoFlowController(released::add).apply { open("1") }
        val request = flow.beginRequest(PhotoSource.GALLERY)!!
        flow.acceptImages(request, listOf(image("a"), image("a")), failed = 1)
        assertEquals(listOf(image("a")), released)
        assertNotNull(flow.state?.error)
        flow.usePhoto()
        assertEquals(10, flow.state?.expectedRewardPoints)
    }
    @Test fun rewardMatchesOneTwoThreeAndFiveValidPhotosWithoutCreditingPoints() {
        listOf(1 to 10, 2 to 20, 3 to 30, 5 to 50).forEach { (count, points) ->
            val flow = PhotoFlowController().apply { open("4") }
            stage(flow, *(1..count).map { image("$it") }.toTypedArray())
            repeat(count) { flow.usePhoto() }
            confirm(flow)
            val batch = flow.completedBatches.single()
            assertEquals(points, batch.expectedRewardPoints)
            assertEquals(0, batch.creditedPoints)
            assertEquals(PhotoSendState.TEMPORARY_LOCAL, batch.sendState)
            assertTrue(batch.photos.all { it.sendState == PhotoSendState.TEMPORARY_LOCAL })
        }
    }
    @Test fun unreadableImagesAreExcludedAndRequireReviewBeforeConfirmation() {
        val released = mutableListOf<LocalPhotoImage>()
        val flow = PhotoFlowController(released::add).apply { open("1") }
        stage(flow, image("a"), image("b")); flow.usePhoto(); flow.usePhoto()
        val snapshot = flow.startConfirmation()!!
        flow.confirmReadablePhotos(snapshot.sessionId, setOf(snapshot.photos.first().id))
        assertTrue(flow.completedBatches.isEmpty())
        assertEquals(listOf(image("b")), released)
        assertEquals(10, flow.state?.expectedRewardPoints)
        assertNotNull(flow.state?.error)
        confirm(flow)
        assertEquals(10, flow.completedBatches.single().expectedRewardPoints)
    }
    @Test fun repeatConfirmationCannotDuplicateBatchOrCreditPoints() {
        val flow = PhotoFlowController().apply { open("1") }
        stage(flow, image("a")); flow.usePhoto()
        val snapshot = flow.startConfirmation()!!
        assertNull(flow.startConfirmation())
        flow.confirmReadablePhotos(snapshot.sessionId, snapshot.photos.map { it.id }.toSet())
        flow.confirmReadablePhotos(snapshot.sessionId, snapshot.photos.map { it.id }.toSet())
        assertEquals(1, flow.completedBatches.size)
        assertNull(flow.startConfirmation())
        flow.removePhoto(snapshot.photos.single().id)
        assertEquals(1, flow.state?.photos?.size)
    }
    @Test fun confirmationRetainsCopiesUntilSessionEndsAndStaleTimerCannotCloseNewFlow() {
        val released = mutableListOf<LocalPhotoImage>()
        val flow = PhotoFlowController(released::add).apply { open("1") }
        stage(flow, image("a")); flow.usePhoto(); confirm(flow)
        val id = flow.completedBatches.single().id
        flow.finishConfirmation(id)
        assertNull(flow.state)
        assertTrue(released.isEmpty())
        flow.open("2")
        flow.finishConfirmation(id)
        assertEquals("2", flow.state?.establishmentId)
        flow.clear()
        assertEquals(listOf(image("a")), released)
        assertTrue(flow.completedBatches.isEmpty())
    }
    @Test fun backRestoresSearchAndExistingProfileHistoryAndChecklistArePreserved() {
        val model = MainViewModel()
        model.selectTab(MainTab.SEARCH); model.updateQuery("Banco"); model.toggleSearchCategory("bank"); model.toggleFilter("ramp")
        val before = model.uiState
        val profile = model.profile
        val history = model.contributions
        model.openEstablishment("4"); model.openPhotos()
        stage(model.photoFlow, image("a")); model.photoFlow.usePhoto(); confirm(model.photoFlow)
        model.navigateBack()
        assertNull(model.photoFlow.state)
        assertEquals("4", model.detailPlace?.id)
        model.openChecklist(); model.toggleCriterion("ramp")
        assertEquals(8, model.checklist?.score)
        model.navigateBack(); model.navigateBack()
        assertEquals(before, model.uiState)
        assertEquals(profile, model.profile)
        assertEquals(history, model.contributions)
        assertEquals(740, model.profile.totalPoints)
    }
    @Test fun changingPlaceOrTabClosesPhotosAndMapSelectionIsPreservedOnReturn() {
        val model = MainViewModel()
        model.selectMapCategory("shopping"); model.selectPin("1")
        val before = model.uiState
        model.openEstablishment("1"); model.openPhotos(); model.navigateBack(); model.navigateBack()
        assertEquals(before, model.uiState)
        model.openEstablishment("1"); model.openPhotos(); model.openEstablishment("2")
        assertNull(model.photoFlow.state)
        model.openPhotos(); model.selectTab(MainTab.PROFILE)
        assertNull(model.photoFlow.state)
        assertNull(model.detailPlace)
    }
}
