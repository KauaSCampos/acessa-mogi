package com.acessamogi.app.ui.main

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.acessamogi.app.data.AndroidTemporaryPhotoStorage
import com.acessamogi.app.model.*
import kotlinx.coroutines.*

internal class PhotoActions(val gallery: () -> Unit, val camera: () -> Unit, val confirm: () -> Unit)

internal class PhotoCaptureContract : ActivityResultContracts.TakePicture() {
    override fun createIntent(context: Context, input: Uri): Intent = super.createIntent(context, input).apply {
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        clipData = ClipData.newRawUri("Fotografia", input)
    }
}

@Composable
internal fun rememberPhotoActions(viewModel: MainViewModel): PhotoActions {
    val context = LocalContext.current.applicationContext
    val flow = viewModel.photoFlow
    fun storage() = runCatching { viewModel.photoStorage { AndroidTemporaryPhotoStorage(context) } }.getOrNull()

    fun readImages(request: PhotoRequest, uris: List<String>) {
        val storage = storage()
        if (storage == null) { flow.cancelRequest(request, "Armazenamento temporário indisponível."); return }
        if (uris.isEmpty()) { flow.cancelRequest(request); return }
        if (!flow.startReading(request)) return
        // Owned by the ViewModel: rotation must not strand a reading operation.
        viewModel.photoWorkScope.launch {
            val loaded = mutableListOf<LocalPhotoImage>()
            var transferred = false
            var failures = 0
            try {
                withContext(Dispatchers.IO) {
                    uris.distinct().forEach { uri ->
                        ensureActive()
                        try { loaded += storage.importImage(uri) }
                        catch (error: CancellationException) { throw error }
                        catch (_: Exception) { failures++ }
                    }
                }
                flow.acceptImages(request, loaded.toList(), failures)
                transferred = true
            } finally {
                if (!transferred) withContext(NonCancellable) {
                    withContext(Dispatchers.IO) { loaded.forEach(storage::release) }
                    flow.cancelRequest(request, "A leitura das imagens foi interrompida. Tente novamente.")
                }
            }
        }
    }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        val request = flow.state?.request
        if (request?.source == PhotoSource.GALLERY) readImages(request, uris.map { it.toString() })
    }
    val captureContract = remember { PhotoCaptureContract() }
    val camera = rememberLauncherForActivityResult(captureContract) { success ->
        val request = flow.state?.request
        if (com.acessamogi.app.BuildConfig.DEBUG) android.util.Log.d("AcessaMogiPhoto", "Camera result: success=$success, pending=${request?.source == PhotoSource.CAMERA}")
        if (request?.source == PhotoSource.CAMERA) {
            val uri = request.captureTarget?.uri
            when {
                !success -> flow.cancelRequest(request)
                uri != null -> readImages(request, listOf(uri))
                else -> flow.cancelRequest(request, "Não foi possível recuperar a fotografia. Tire outra foto.")
            }
        }
    }

    fun selectFromGallery() {
        val storage = storage()
        if (storage == null) { flow.showError("Armazenamento temporário indisponível."); return }
        val request = flow.beginRequest(PhotoSource.GALLERY) ?: return
        try { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
        catch (_: Exception) { flow.cancelRequest(request, "Não foi possível abrir a galeria. Tente novamente.") }
    }
    fun takePhoto() {
        val storage = storage()
        if (storage == null) { flow.showError("Armazenamento temporário indisponível."); return }
        val target = try { storage.createCapture() }
        catch (_: Exception) { flow.showError("Não foi possível preparar a câmera. Tente novamente."); return }
        val request = flow.beginRequest(PhotoSource.CAMERA, target) ?: return
        if (com.acessamogi.app.BuildConfig.DEBUG) android.util.Log.d("AcessaMogiPhoto", "Launching camera with pending request")
        try { camera.launch(Uri.parse(target.uri)) }
        catch (_: Exception) { flow.cancelRequest(request, "Não foi possível abrir a câmera. Verifique se há um aplicativo de câmera disponível.") }
    }
    fun confirmLocally() {
        val storage = storage()
        if (storage == null) { flow.showError("Armazenamento temporário indisponível."); return }
        val snapshot = flow.startConfirmation() ?: return
        viewModel.photoWorkScope.launch {
            val validIds = withContext(Dispatchers.IO) {
                snapshot.photos.filter { storage.isReadable(it.image) }.map { it.id }.toSet()
            }
            if(validIds!=snapshot.photos.map { it.id }.toSet() && snapshot.uploadStarted)
                flow.failConfirmation(snapshot.sessionId,"As cópias locais não estão mais disponíveis. Retorne e prepare um novo envio; o lote incompleto não é público.")
            else if(validIds!=snapshot.photos.map { it.id }.toSet()) flow.confirmReadablePhotos(snapshot.sessionId, validIds)
            else viewModel.sendPhotos(snapshot,storage)
        }
    }
    return PhotoActions(::selectFromGallery, ::takePhoto, ::confirmLocally)
}

@Composable
internal fun PhotoRoute(viewModel: MainViewModel, place: Establishment, state: PhotoFlowState, actions: PhotoActions) {
    val flow = viewModel.photoFlow
    PhotoUploadScreen(place, state, flow::openEditor, actions.gallery, actions.camera,
        flow::selectCategory, flow::updateCaption, flow::usePhoto, flow::cancelEditor,
        flow::removePhoto, actions.confirm, viewModel::closePhotos, flow::finishConfirmation)
}
