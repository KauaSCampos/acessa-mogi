package com.acessamogi.app.ui.main

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.acessamogi.app.model.*
import java.util.UUID

// Pure session logic; Android image IO and native contracts stay in PhotoRoute/storage.
class PhotoFlowController(
    private val releaseImage: (LocalPhotoImage) -> Unit = {},
    private val releaseCapture: (PhotoCaptureTarget) -> Unit = {},
) {
    var state by mutableStateOf<PhotoFlowState?>(null)
        private set
    var completedBatches by mutableStateOf<List<LocalPhotoBatch>>(emptyList())
        private set

    internal fun restore(draft: PhotoFlowState) {
        state = if (draft.busy) {
            draft.request?.captureTarget?.let(releaseCapture)
            draft.copy(busy = false, request = null, error = "A operação foi interrompida. Tente novamente.")
        } else draft
        draft.completedBatch?.let { completedBatches = completedBatches + it }
    }

    fun open(establishmentId: String) {
        close()
        state = PhotoFlowState(UUID.randomUUID().toString(), establishmentId)
    }
    fun openEditor() { edit { it.copy(showEditor = true, error = null) } }
    fun selectCategory(category: String) {
        if (category in PhotoCategories.all) edit { it.copy(category = category) }
    }
    fun updateCaption(caption: String) { edit { it.copy(caption = caption) } }
    fun showError(message: String) { state = state?.copy(error = message) }
    private fun edit(update: (PhotoFlowState) -> PhotoFlowState) {
        val current = state ?: return
        if (current.completedBatch == null && !current.busy && !current.uploadStarted && current.request == null) state = update(current)
    }
    fun beginRequest(source: PhotoSource, capture: PhotoCaptureTarget? = null): PhotoRequest? {
        val current = state
        if (current == null || current.completedBatch != null || current.busy || current.uploadStarted || current.request != null || current.pendingImages.isNotEmpty()) {
            capture?.let(releaseCapture)
            return null
        }
        val request = PhotoRequest(UUID.randomUUID().toString(), current.sessionId, source, capture)
        state = current.copy(request = request, showEditor = true, error = null)
        return request
    }
    fun startReading(request: PhotoRequest): Boolean {
        val current = state ?: return false
        if (current.request != request || current.busy) return false
        state = current.copy(busy = true)
        return true
    }
    fun cancelRequest(request: PhotoRequest, error: String? = null) {
        val current = state ?: return
        if (current.request != request) return
        request.captureTarget?.let(releaseCapture)
        state = current.copy(request = null, busy = false, error = error)
    }
    // Ownership of every imported image transfers here, including stale/duplicate results.
    fun acceptImages(request: PhotoRequest, images: List<LocalPhotoImage>, failed: Int = 0) {
        val current = state
        if (current == null || current.request != request) {
            images.forEach(releaseImage)
            return
        }
        val known = (current.photos.map { it.image.reference } + current.pendingImages.map { it.reference }).toMutableSet()
        val accepted = images.filter { image ->
            if (known.add(image.reference)) true else { releaseImage(image); false }
        }
        request.captureTarget?.let(releaseCapture)
        state = current.copy(pendingImages = current.pendingImages + accepted, busy = false, request = null,
            error = if (failed > 0) "Não foi possível ler $failed imagem(ns). Selecione fotografias válidas novamente." else null)
    }
    fun usePhoto() {
        val current = state ?: return
        if (current.busy || current.uploadStarted || current.request != null || current.completedBatch != null) return
        val image = current.pendingImages.firstOrNull() ?: return
        val photo = EstablishmentPhoto(UUID.randomUUID().toString(), current.establishmentId, image,
            current.category, current.caption.ifEmpty { current.category })
        val remaining = current.pendingImages.drop(1)
        state = current.copy(photos = current.photos + photo, pendingImages = remaining,
            caption = "", showEditor = remaining.isNotEmpty(), error = null)
    }
    fun cancelEditor() {
        val current = state ?: return
        if (current.busy || current.request != null || current.completedBatch != null) return
        current.pendingImages.forEach(releaseImage)
        state = current.copy(pendingImages = emptyList(), showEditor = false, error = null)
    }
    fun removePhoto(id: String) {
        edit { current ->
            current.photos.find { it.id == id }?.let { releaseImage(it.image) }
            current.copy(photos = current.photos.filterNot { it.id == id }, error = null)
        }
    }
    fun startConfirmation(): PhotoFlowState? {
        val current = state ?: return null
        if (!current.canConfirm) return null
        state = current.copy(busy = true, error = null)
        return current
    }
    fun markUploadStarted(sessionId: String): Boolean {
        val current=state ?: return false
        if(current.sessionId!=sessionId || !current.busy || current.completedBatch!=null) return false
        state=current.copy(uploadStarted=true)
        return true
    }
    fun failConfirmation(sessionId: String, message: String) {
        val current=state ?: return
        if(current.sessionId==sessionId && current.completedBatch==null) state=current.copy(busy=false,error=message)
    }
    fun confirmRemote(sessionId: String, reviews: List<PhotoReview>) {
        val current=state ?: return
        if(current.sessionId!=sessionId || !current.busy || !current.uploadStarted || current.completedBatch!=null) return
        if(reviews.map { it.id }.toSet()!=current.photos.map { it.id }.toSet() || reviews.size!=current.photos.size ||
            reviews.any { it.status != PhotoSendState.PUBLISHED }) {
            failConfirmation(sessionId,"O servidor não confirmou o lote completo. Tente novamente."); return
        }
        val statuses=reviews.associate { it.id to it.status }
        val batch=LocalPhotoBatch(current.sessionId,current.establishmentId,current.photos.map { it.copy(sendState=statuses.getValue(it.id)) },System.currentTimeMillis())
        completedBatches=completedBatches+batch
        state=current.copy(photos=batch.photos,busy=false,completedBatch=batch)
    }
    fun confirmReadablePhotos(sessionId: String, validIds: Set<String>) {
        val current = state ?: return
        if (current.sessionId != sessionId || !current.busy || current.request != null || current.completedBatch != null) return
        val valid = current.photos.filter { it.id in validIds }
        val invalid = current.photos.filterNot { it.id in validIds }
        invalid.forEach { releaseImage(it.image) }
        if (invalid.isNotEmpty()) {
            // Return to review after a failed revalidation; never silently change the submitted count.
            state = current.copy(photos = valid, busy = false, error = "Uma ou mais fotos não podem ser lidas e foram removidas. Confira as fotos antes de confirmar novamente.")
            return
        }
        if (valid.isEmpty()) { state = current.copy(busy = false); return }
        val batch = LocalPhotoBatch(UUID.randomUUID().toString(), current.establishmentId,
            valid.map { it.copy(sendState = PhotoSendState.TEMPORARY_LOCAL) }, System.currentTimeMillis())
        completedBatches = completedBatches + batch
        state = current.copy(photos = batch.photos, busy = false, completedBatch = batch)
    }
    fun finishConfirmation(batchId: String) {
        if (state?.completedBatch?.id == batchId) close()
    }
    fun close() {
        state?.let { current ->
            current.request?.captureTarget?.let(releaseCapture)
            current.pendingImages.forEach(releaseImage)
            if (current.completedBatch == null) current.photos.forEach { releaseImage(it.image) }
        }
        state = null
    }
    fun clear() {
        close()
        completedBatches.flatMap { it.photos }.forEach { releaseImage(it.image) }
        completedBatches = emptyList()
    }
}
