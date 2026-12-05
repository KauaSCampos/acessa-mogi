package com.acessamogi.app.ui.main

import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.acessamogi.app.data.PublishedPhoto
import com.acessamogi.app.model.Establishment
import com.acessamogi.app.ui.theme.MogiColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

@Composable
internal fun EstablishmentGallery(model: MainViewModel, place: Establishment) {
    val photos by produceState(emptyList<PublishedPhoto>(), place.id, place.internalId) {
        value = emptyList()
        value = loadGalleryItem { model.galleryPhotos(place) }.orEmpty()
    }
    if (photos.isEmpty()) return
    Label("Fotos do estabelecimento", 15, weight = FontWeight.Bold,
        modifier = Modifier.padding(top = 20.dp, bottom = 10.dp))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(photos, key = { it.id }) { photo ->
            val image by produceState<BitmapDrawable?>(null, photo.id) {
                value = loadGalleryItem { model.galleryPhoto(photo)?.image as? BitmapDrawable }
            }
            Box(Modifier.size(116.dp).clip(RoundedCornerShape(12.dp)).background(MogiColors.Muted),
                contentAlignment = Alignment.Center) {
                image?.let {
                    Image(it.bitmap.asImageBitmap(), photo.caption.ifBlank { "Foto do estabelecimento" },
                        Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } ?: Label("Sem imagem", 11, MogiColors.SecondaryText)
            }
        }
    }
}

private suspend fun <T> loadGalleryItem(load: suspend () -> T): T? = try {
    withTimeoutOrNull(12000) { load() }
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    null
}
