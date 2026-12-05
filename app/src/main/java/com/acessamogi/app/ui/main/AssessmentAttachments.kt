package com.acessamogi.app.ui.main

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.acessamogi.app.data.AndroidTemporaryPhotoStorage
import com.acessamogi.app.model.ChecklistUiState
import com.acessamogi.app.model.MAX_ASSESSMENT_ATTACHMENTS
import com.acessamogi.app.ui.theme.MogiColors
import kotlinx.coroutines.CancellationException

internal class AssessmentPhotoActions(val gallery: () -> Unit, val camera: () -> Unit)

@Composable
internal fun rememberAssessmentPhotoActions(vm: MainViewModel): AssessmentPhotoActions {
    val app = LocalContext.current.applicationContext
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_ASSESSMENT_ATTACHMENTS)) {
        vm.importAssessmentPhotos(it.map(Uri::toString))
    }
    val capture = remember { PhotoCaptureContract() }
    val camera = rememberLauncherForActivityResult(capture, vm::finishAssessmentCapture)
    return AssessmentPhotoActions(
        gallery = {
            try {
                vm.assessmentPhotoStorage { AndroidTemporaryPhotoStorage(app) }
                gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            } catch (_: Exception) {
                vm.notice = "Não foi possível abrir a galeria."
            }
        },
        camera = {
            try {
                val storage = vm.assessmentPhotoStorage { AndroidTemporaryPhotoStorage(app) }
                camera.launch(Uri.parse(vm.beginAssessmentCapture(storage).uri))
            } catch (_: Exception) {
                vm.finishAssessmentCapture(false)
                vm.notice = "Não foi possível abrir a câmera."
            }
        },
    )
}

@Composable
internal fun AssessmentAttachments(vm: MainViewModel, state: ChecklistUiState, actions: AssessmentPhotoActions) {
    val assessmentId = state.assessmentId ?: return
    val count = state.savedAttachments.size + state.newAttachments.size
    val editable = !state.loading && !state.locked && !state.importingAttachments
    val shape = RoundedCornerShape(16.dp)
    Column(Modifier.fillMaxWidth().background(Color.White, shape).border(1.5.dp, hex("#E8E8E8"), shape).padding(16.dp)) {
        Label("FOTOS DA AVALIAÇÃO", 13, MogiColors.SecondaryText, FontWeight.SemiBold)
        Label("Opcional · $count de $MAX_ASSESSMENT_ATTACHMENTS fotos", 12, MogiColors.SecondaryText)
        if (count > 0) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.savedAttachments.forEachIndexed { index, digest ->
                    key(digest) {
                        var bytes by remember { mutableStateOf<ByteArray?>(null) }
                        var unavailable by remember { mutableStateOf(false) }
                        LaunchedEffect(assessmentId, digest) {
                            try { bytes = vm.loadAssessmentPhoto(assessmentId, digest) }
                            catch (e: CancellationException) { throw e }
                            catch (_: Exception) { bytes = null }
                            unavailable = bytes == null
                        }
                        Box(Modifier.size(84.dp).clip(RoundedCornerShape(12.dp)).background(MogiColors.Muted), contentAlignment = Alignment.Center) {
                            val context = LocalContext.current
                            val model = remember(bytes) {
                                ImageRequest.Builder(context).data(bytes).size(256).memoryCachePolicy(CachePolicy.DISABLED)
                                    .diskCachePolicy(CachePolicy.DISABLED).build()
                            }
                            AsyncImage(model, "Foto salva ${index + 1}", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            if (unavailable) Label("Indisponível", 11)
                        }
                    }
                }
                state.newAttachments.forEachIndexed { index, image ->
                    key(image.reference) {
                        Box(Modifier.size(84.dp).clip(RoundedCornerShape(12.dp))) {
                            LocalPhotoPreview(image, "Novo anexo ${index + 1}", Modifier.fillMaxSize(), 256)
                            if (editable) Box(Modifier.align(Alignment.TopEnd)) {
                                RoundAction("X", "Remover anexo ${index + 1}", 36.dp, Color.White, MogiColors.Text, 16.dp) {
                                    vm.removeAssessmentPhoto(image)
                                }
                            }
                        }
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = actions.gallery, enabled = editable && count < MAX_ASSESSMENT_ATTACHMENTS) { Text("Galeria") }
            TextButton(onClick = actions.camera, enabled = editable && count < MAX_ASSESSMENT_ATTACHMENTS) { Text("Câmera") }
        }
        if (state.importingAttachments) Label("Preparando fotos…", 12, MogiColors.SecondaryText)
    }
}
