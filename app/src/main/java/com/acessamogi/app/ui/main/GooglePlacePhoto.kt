package com.acessamogi.app.ui.main

import android.graphics.drawable.BitmapDrawable
import android.text.Html
import android.text.method.LinkMovementMethod
import android.widget.TextView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.acessamogi.app.data.places.PlacePhotos
import com.acessamogi.app.data.places.PhotoStatus
import com.acessamogi.app.ui.theme.MogiColors

private val LocalPlacePhotos=staticCompositionLocalOf<PlacePhotos?> { null }

@Composable
internal fun PlacePhotosHost(vm: MainViewModel, content: @Composable () -> Unit) {
    val photos=vm.placePhotos
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    val active=vm.uiState.detailPlaceId!=null || vm.uiState.tab==MainTab.MAP || vm.uiState.tab==MainTab.SEARCH
    val ids=if(active) vm.establishments.filter { it.remote || it.googlePlaceId!=null }.map { it.googlePlaceId ?: it.id } else emptyList()
    val latestIds by rememberUpdatedState(ids)
    LaunchedEffect(photos,ids) {
        if(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) photos?.show(ids)
    }
    DisposableEffect(photos,lifecycle) {
        val observer=LifecycleEventObserver { _,event ->
            if(event==Lifecycle.Event.ON_START) photos?.show(latestIds)
            if(event==Lifecycle.Event.ON_STOP) photos?.clear()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); photos?.clear() }
    }
    CompositionLocalProvider(LocalPlacePhotos provides photos,content=content)
}

/** Fixed image bounds. Only transient UI image state; no image URL or disk cache. */
@Composable
internal fun GooglePlacePhoto(id: String, name: String, modifier: Modifier, bottomInset: Dp = 0.dp) {
    val photos=LocalPlacePhotos.current
    val states=photos?.states?.collectAsState()?.value.orEmpty()
    val state=states[id]
    var visible by remember(id) { mutableStateOf(false) }
    DisposableEffect(photos,id,visible) {
        val release=if(visible) photos?.visible(id) else null
        onDispose { release?.invoke() }
    }
    val frame=state?.image
    val bitmap=(frame?.image as? BitmapDrawable)?.bitmap
    LaunchedEffect(photos,id,state?.status) {
        state?.status?.let { photos?.displayed(id,it) }
    }
    Box(modifier.background(MogiColors.Muted).onGloballyPositioned { visible=!it.boundsInWindow().isEmpty }) {
        if(bitmap!=null) Image(bitmap.asImageBitmap(),name,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
        else Label(if(state?.status==PhotoStatus.LOADING) "Carregando imagem…" else "Sem imagem",11,
            MogiColors.SecondaryText,modifier=Modifier.align(Alignment.Center))
        if(bitmap!=null && frame.google) {
            Row(Modifier.align(Alignment.BottomStart).padding(bottom=bottomInset).fillMaxWidth()
                .background(Color.White.copy(alpha=0.95f)).padding(horizontal=4.dp,vertical=2.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                Image(painterResource(com.google.android.libraries.places.R.drawable.googlemaps_logo_withdarkoutline),
                    "Google Maps",Modifier.height(16.dp))
                if(frame.attributionHtml.isNotBlank()) AndroidView(
                    factory={ TextView(it).apply {
                        textSize=10f; setTextColor(android.graphics.Color.DKGRAY)
                        movementMethod=LinkMovementMethod.getInstance()
                        isVerticalScrollBarEnabled=true
                    } },
                    update={ it.text=Html.fromHtml(frame.attributionHtml,Html.FROM_HTML_MODE_LEGACY) },
                    modifier=Modifier.weight(1f).height(32.dp))
            }
        }
    }
}
