package com.acessamogi.app.ui.main

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.acessamogi.app.data.decodePhotoPreview
import com.acessamogi.app.model.*
import com.acessamogi.app.ui.theme.MogiColors
import com.acessamogi.app.ui.theme.Roboto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

// Explicit stage-specific brand color requested for this flow; existing screens are untouched.
private val PhotoBlue = Color(0xFF0062AF)

@Composable
internal fun PhotoUploadScreen(
    place: Establishment, state: PhotoFlowState,
    onAdd: () -> Unit, onGallery: () -> Unit, onCamera: () -> Unit,
    onCategory: (String) -> Unit, onCaption: (String) -> Unit,
    onUse: () -> Unit, onCancelEditor: () -> Unit, onRemove: (String) -> Unit,
    onConfirm: () -> Unit, onBack: () -> Unit, onConfirmationFinished: (String) -> Unit,
) {
    val completed = state.completedBatch
    if (completed != null) {
        LaunchedEffect(completed.id) { delay(2000); onConfirmationFinished(completed.id) }
        PhotoConfirmation(completed)
        return
    }
    val interactive = !state.busy && !state.uploadStarted && state.request == null
    Column(Modifier.fillMaxSize().background(MogiColors.Background)) {
        Row(Modifier.fillMaxWidth().shadow(2.dp).background(Color.White).padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundAction("ChevronLeft", "Voltar", color = MogiColors.Text, iconSize = 22.dp, onClick = onBack)
            Column(Modifier.weight(1f)) {
                Label("Adicionar fotos", 11, MogiColors.SecondaryText, FontWeight.Medium)
                Label(place.name, 16, weight = FontWeight.Bold)
            }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item(key = "editor") {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White)
                    .border(1.5.dp, hex("#E8E8E8"), RoundedCornerShape(16.dp))) {
                    if (state.showEditor) {
                        PhotoEditor(state, interactive, onGallery, onCamera, onCategory, onCaption, onUse, onCancelEditor)
                    } else {
                        Column(Modifier.fillMaxWidth().clickable(enabled = interactive, role = Role.Button, onClick = onAdd)
                            .semantics { contentDescription = "Adicionar nova foto" }.padding(horizontal = 16.dp, vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.size(64.dp).background(MogiColors.PaleBlue, CircleShape), contentAlignment = Alignment.Center) {
                                MainIcon("ImagePlus", PhotoBlue, 30.dp)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Label("Adicionar foto", 15, weight = FontWeight.SemiBold)
                                Label("Fotografe rampas, banheiros, elevadores e mais", 13, MogiColors.SecondaryText,
                                    modifier = Modifier.padding(top = 2.dp), align = TextAlign.Center)
                            }
                        }
                    }
                }
            }
            if (state.busy || state.request != null) item(key = "loading") {
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(24.dp), color = PhotoBlue, strokeWidth = 2.dp)
                    Label(if(state.busy && state.uploadStarted) "Enviando fotografias..." else if (state.busy) "Verificando fotografias..." else "Aguardando seleção de fotografia...", 13, MogiColors.SecondaryText)
                }
            }
            state.error?.let { error -> item(key = "error") {
                Label(error, 13, hex("#C5221F"), modifier = Modifier.fillMaxWidth()
                    .background(hex("#FCE8E6"), RoundedCornerShape(12.dp)).padding(12.dp))
            } }
            if (state.photos.isNotEmpty()) {
                item(key = "count") { Label("Fotos adicionadas (${state.photos.size})", 15, weight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp)) }
                items(state.photos.chunked(2), key = { row -> row.joinToString { it.id } }) { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { photo -> PhotoTile(photo, interactive, { onRemove(photo.id) }, Modifier.weight(1f)) }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().background(Color.White)) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(MogiColors.Border))
            Column(Modifier.padding(horizontal = 16.dp).padding(top = 12.dp, bottom = 16.dp)) {
                Label("${PhotoCategories.pointsPerPhoto} pontos por foto publicada.",
                    11, MogiColors.SecondaryText, modifier = Modifier.padding(bottom = 8.dp))
                PhotoAction("Enviar ${if (state.photos.isEmpty()) "fotos" else "${state.photos.size} foto${if (state.photos.size != 1) "s" else ""}"}",
                    state.canConfirm, onConfirm, Modifier.fillMaxWidth().height(56.dp), icon = "Upload", description = "Enviar fotos")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhotoEditor(state: PhotoFlowState, enabled: Boolean,
                        onGallery: () -> Unit, onCamera: () -> Unit, onCategory: (String) -> Unit,
                        onCaption: (String) -> Unit, onUse: () -> Unit, onCancel: () -> Unit) {
    val image = state.pendingImages.firstOrNull()
    Box(Modifier.fillMaxWidth().height(200.dp).background(hex("#1C1B1F")), contentAlignment = Alignment.Center) {
        if (image != null) LocalPhotoPreview(image, "Prévia da fotografia selecionada", Modifier.fillMaxSize(), 1024)
        else {
            Box(Modifier.fillMaxSize().padding(20.dp).border(2.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(12.dp)))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                MainIcon("Camera", Color.White.copy(alpha = 0.4f), 40.dp)
                Label("Mire para o recurso de acessibilidade", 13, Color.White.copy(alpha = 0.6f), modifier = Modifier.padding(top = 8.dp))
            }
        }
        if (state.pendingImages.size > 1) Label("${state.pendingImages.size} fotos para categorizar", 11, Color.White,
            modifier = Modifier.align(Alignment.BottomStart).padding(8.dp).background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(6.dp)).padding(6.dp))
    }
    Column(Modifier.padding(16.dp)) {
        if (image == null) {
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PhotoAction("Galeria", enabled, onGallery, Modifier.weight(1f).height(44.dp), icon = "ImagePlus")
                PhotoAction("Câmera", enabled, onCamera, Modifier.weight(1f).height(44.dp), icon = "Camera")
            }
        }
        Label("CATEGORIA", 13, MogiColors.SecondaryText, FontWeight.SemiBold, Modifier.padding(bottom = 6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PhotoCategories.all.forEach { category ->
                val selected = state.category == category
                Box(Modifier.heightIn(min = 30.dp).clip(CircleShape).background(if (selected) MogiColors.PaleBlue else Color.White)
                    .border(1.5.dp, if (selected) PhotoBlue else MogiColors.Border, CircleShape)
                    .clickable(enabled = enabled, role = Role.RadioButton) { onCategory(category) }
                    .semantics { this.selected = selected }.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Label(category, 12, if (selected) PhotoBlue else MogiColors.SecondaryText, if (selected) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }
        BasicTextField(state.caption, onCaption, Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 12.dp)
            .heightIn(min = 44.dp).background(MogiColors.Muted, RoundedCornerShape(10.dp))
            .semantics { contentDescription = "Legenda (opcional)" }.padding(horizontal = 14.dp, vertical = 12.dp),
            enabled = enabled, singleLine = true,
            textStyle = TextStyle(fontFamily = Roboto, fontSize = 14.sp, color = MogiColors.Text),
            decorationBox = { inner -> Box { if (state.caption.isEmpty()) Label("Legenda (opcional)", 14, MogiColors.DisabledText); inner() } })
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PhotoAction("Cancelar", enabled, onCancel, Modifier.weight(1f).height(44.dp), secondary = true)
            PhotoAction("Usar foto", enabled && image != null, onUse, Modifier.weight(1f).height(44.dp))
        }
    }
}

@Composable
private fun PhotoAction(text: String, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier,
                        secondary: Boolean = false, icon: String? = null, description: String? = null) {
    val foreground = if (!enabled) MogiColors.DisabledText else if (secondary) MogiColors.SecondaryText else Color.White
    Row(modifier.clip(if (icon == "Upload") RoundedCornerShape(16.dp) else CircleShape).background(if (!enabled) MogiColors.Border else if (secondary) MogiColors.Muted else PhotoBlue)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        icon?.let { MainIcon(it, foreground, 18.dp) }
        Label(text, if (icon == "Upload") 16 else 14, foreground, FontWeight.SemiBold)
    }
}

@Composable
private fun PhotoTile(photo: EstablishmentPhoto, enabled: Boolean, onRemove: () -> Unit, modifier: Modifier) {
    Box(modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(MogiColors.Border)) {
        LocalPhotoPreview(photo.image, photo.caption, Modifier.fillMaxSize())
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f))))
            .padding(horizontal = 8.dp).padding(top = 20.dp, bottom = 8.dp)) {
            Label(photo.category, 10, Color.White, FontWeight.SemiBold,
                Modifier.background(PhotoBlue.copy(alpha = 0.8f), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp))
            Label(photo.caption, 10, Color.White.copy(alpha = 0.85f), modifier = Modifier.padding(top = 2.dp))
        }
        Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(28.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onRemove)
            .semantics { contentDescription = "Remover foto ${photo.caption}" }, contentAlignment = Alignment.Center) { MainIcon("X", Color.White, 14.dp) }
    }
}

@Composable
internal fun LocalPhotoPreview(image: LocalPhotoImage, description: String, modifier: Modifier, targetSize: Int = 512) {
    val preview by key(image.reference, targetSize) {
        produceState<Pair<Boolean, ImageBitmap?>>(true to null) {
            val bitmap = withContext(Dispatchers.IO) { runCatching { decodePhotoPreview(image.reference, targetSize)?.asImageBitmap() }.getOrNull() }
            value = false to bitmap
        }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        preview.second?.let { Image(it, description, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            ?: Label(if (preview.first) "Carregando prévia..." else "Não foi possível carregar a prévia.",
                11, MogiColors.SecondaryText, align = TextAlign.Center)
    }
}

@Composable
private fun PhotoConfirmation(batch: LocalPhotoBatch) {
    var visible by remember(batch.id) { mutableStateOf(false) }
    LaunchedEffect(batch.id) { visible = true }
    LazyColumn(Modifier.fillMaxSize().background(Color.White), contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        item {
            AnimatedVisibility(visible, enter = scaleIn(spring(dampingRatio = 0.58f, stiffness = 300f))) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.padding(bottom = 20.dp).size(96.dp).background(MogiColors.PaleGreen, CircleShape), contentAlignment = Alignment.Center) { MainIcon("Check", MogiColors.Green, 52.dp, stroke = 3f) }
                    Label("Publicação confirmada", 22, weight = FontWeight.Bold, align = TextAlign.Center)
                    Label("${batch.photos.size} foto(s) publicada(s).", 15, MogiColors.SecondaryText,
                        modifier = Modifier.padding(top = 8.dp), align = TextAlign.Center)
                    Label("O servidor credita 10 pontos por foto publicada.", 13, MogiColors.Green, FontWeight.SemiBold, Modifier.padding(top = 12.dp), TextAlign.Center)
                }
            }
        }
    }
}
