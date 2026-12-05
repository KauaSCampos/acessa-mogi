package com.acessamogi.app.ui.main

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import com.acessamogi.app.ui.theme.MogiColors
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.acessamogi.app.BuildConfig
import com.acessamogi.app.data.places.GeoPoint
import com.acessamogi.app.data.places.MapLocationCoordinator.Action
import com.acessamogi.app.data.places.MapLocationPolicy
import com.acessamogi.app.model.unratedLabel
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.Granularity
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.*
import com.google.maps.android.compose.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

@Composable
internal fun RealCityMap(vm: MainViewModel) {
    val context=LocalContext.current
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    val scope=rememberCoroutineScope()
    val coordinator=vm.mapLocation
    val visit=vm.mapVisit
    val preferences=remember(context) { context.applicationContext.getSharedPreferences("map-location-permission",0) }
    fun hasPermission() = ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED
    val camera=rememberCameraPositionState { position=CameraPosition.fromLatLngZoom(LatLng(vm.center.latitude,vm.center.longitude),15f) }
    var locationMessage by remember { mutableStateOf<String?>(null) }
    var granted by remember { mutableStateOf(hasPermission()) }
    SideEffect { vm.setDistancePermission(granted) }
    var ready by remember { mutableStateOf(false) }
    var pendingTarget by remember { mutableStateOf<GeoPoint?>(null) }
    var locationJob by remember { mutableStateOf<Job?>(null) }
    fun manualControl() {
        coordinator.gesture()
        locationJob?.cancel()
        pendingTarget=null
        ready=true
    }

    fun settle(token: Int, point: GeoPoint, message: String?) {
        if(!coordinator.accepts(token) || (camera.isMoving && camera.cameraMoveStartedReason==CameraMoveStartedReason.GESTURE)) return
        locationMessage=message
        pendingTarget=point
        camera.position=CameraPosition.builder(camera.position)
            .target(LatLng(point.latitude,point.longitude)).build()
        coordinator.resolved(token)
        ready=true
    }
    fun fallback() {
        vm.setDistancePermission(false)
        locationJob?.cancel()
        val token=coordinator.beginLocation()
        settle(token,GeoPoint.MOGI,"Localização não autorizada. Use Minha localização para autorizar pelo Android.")
    }
    fun locate() {
        if(locationJob?.isActive==true) return
        granted=hasPermission()
        vm.setDistancePermission(granted)
        if(!granted) { fallback(); return }
        ready=false
        locationMessage=null
        val token=coordinator.beginLocation()
        locationJob=scope.launch {
            val cancellation=CancellationTokenSource()
            try {
                val request=CurrentLocationRequest.Builder()
                    .setPriority(Priority.PRIORITY_BALANCED_POWER_ACCURACY)
                    .setGranularity(Granularity.GRANULARITY_PERMISSION_LEVEL)
                    .setMaxUpdateAgeMillis(0).setDurationMillis(10000).build()
                val location=withTimeoutOrNull(12000) {
                    LocationServices.getFusedLocationProviderClient(context)
                        .getCurrentLocation(request,cancellation.token).await()
                }
                val point=location?.let { GeoPoint(it.latitude,it.longitude) }
                if(coordinator.accepts(token)) vm.updateUserLocation(point)
                settle(token,MapLocationPolicy.center(true,point),
                    if(point==null) "Localização indisponível. Verifique a localização/GPS do aparelho. Exibindo Mogi das Cruzes." else null)
            } catch(e: CancellationException) {
                throw e
            } catch(_: SecurityException) {
                granted=hasPermission()
                vm.setDistancePermission(granted)
                vm.updateUserLocation(null)
                settle(token,GeoPoint.MOGI,"Permissão de localização indisponível. Exibindo Mogi das Cruzes.")
            } catch(_: Exception) {
                vm.updateUserLocation(null)
                settle(token,GeoPoint.MOGI,"Não foi possível obter a localização. Exibindo Mogi das Cruzes.")
            } finally { cancellation.cancel() }
        }
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted=hasPermission()
        vm.setDistancePermission(granted)
        when(coordinator.permissionResult(granted)) {
            Action.LOCATE -> locate()
            Action.USE_MOGI -> fallback()
            Action.KEEP_AREA -> ready=true
            else -> Unit
        }
    }
    fun requestPermission() {
        coordinator.requestPermission()
        ready=false
        preferences.edit().putBoolean("requested",true).apply()
        permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION))
    }
    LaunchedEffect(visit) {
        granted=hasPermission()
        when(coordinator.enter(visit,granted,preferences.getBoolean("requested",false))) {
            Action.REQUEST_PERMISSION -> requestPermission()
            Action.LOCATE -> locate()
            Action.USE_MOGI -> fallback()
            Action.KEEP_AREA -> ready=true
            Action.WAIT -> Unit
        }
    }
    DisposableEffect(lifecycle,coordinator) {
        val observer=LifecycleEventObserver { _,event ->
            if(event==Lifecycle.Event.ON_RESUME) {
                val nowGranted=hasPermission()
                val newlyGranted=nowGranted && !granted
                val revoked=!nowGranted && granted
                granted=nowGranted
                if(newlyGranted && !coordinator.permissionPending) locate()
                if(revoked) {
                    locationJob?.cancel()
                    when(coordinator.permissionResult(false)) {
                        Action.USE_MOGI -> fallback()
                        Action.KEEP_AREA -> ready=true
                        else -> Unit
                    }
                }
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); coordinator.leave(); locationJob?.cancel() }
    }
    var previousCenter by remember { mutableStateOf(vm.center) }
    LaunchedEffect(vm.center) {
        val changed=previousCenter!=vm.center
        previousCenter=vm.center
        val target=LatLng(vm.center.latitude,vm.center.longitude)
        if(changed && camera.position.target!=target) {
            manualControl()
            camera.animate(CameraUpdateFactory.newLatLng(target))
        }
    }
    LaunchedEffect(camera) {
        var previousPosition=camera.position.target
        var previousReason=camera.cameraMoveStartedReason
        snapshotFlow { Triple(camera.isMoving,camera.position.target,ready) to camera.cameraMoveStartedReason }
            .collect { (state,reason) ->
                val gesture=reason==CameraMoveStartedReason.GESTURE &&
                    (state.first || state.second!=previousPosition || reason!=previousReason)
                previousPosition=state.second
                previousReason=reason
                if(gesture) {
                    manualControl()
                }
                if(!state.first && ready) {
                    val target=pendingTarget
                    if(target==null || (abs(state.second.latitude-target.latitude)<0.00001 && abs(state.second.longitude-target.longitude)<0.00001)) {
                        pendingTarget=null
                        vm.moveMap(GeoPoint(state.second.latitude,state.second.longitude))
                    }
                }
            }
    }
    if(BuildConfig.GOOGLE_MAPS_API_KEY.isBlank()) { Label("Google Maps não configurado."); return }
    Box(Modifier.fillMaxSize()) {
        GoogleMap(Modifier.fillMaxSize(),cameraPositionState=camera,
            properties=MapProperties(isMyLocationEnabled=granted),
            uiSettings=MapUiSettings(myLocationButtonEnabled=false),
            contentPadding=PaddingValues(bottom=70.dp),
            onPOIClick={manualControl(); vm.chooseSuggestion(it.placeId)}) {
            vm.visibleMapPlaces.forEach { place ->
                key(place.id) {
                val lat=place.latitude; val lng=place.longitude
                if(lat!=null && lng!=null) {
                val marker=rememberUpdatedMarkerState(LatLng(lat,lng))
                Marker(state=marker, title=place.name,
                    snippet=listOf(if(place.scoreKnown) "${place.score}% Acessa Mogi" else place.unratedLabel,place.distance)
                        .filter { it.isNotBlank() }.joinToString(" • "),
                    icon=BitmapDescriptorFactory.defaultMarker(when {
                        !place.scoreKnown -> BitmapDescriptorFactory.HUE_AZURE
                        place.score>=80 -> BitmapDescriptorFactory.HUE_GREEN
                        place.score>=60 -> BitmapDescriptorFactory.HUE_YELLOW
                        else -> BitmapDescriptorFactory.HUE_RED
                    }),
                    onClick={manualControl(); vm.selectPin(place.id); false}, onInfoWindowClick={vm.openEstablishment(place.id)})
                }
                }
            }
        }
        locationMessage?.let { Label(it,12) }
        Box(Modifier.align(Alignment.BottomEnd).padding(14.dp)) {
            RoundAction("Navigation","Minha localização",48.dp,Color.White,MogiColors.Blue,22.dp) {
                if(hasPermission()) locate() else {
                    val activity=context as? Activity
                    val blocked=preferences.getBoolean("requested",false) && activity!=null &&
                        !ActivityCompat.shouldShowRequestPermissionRationale(activity,Manifest.permission.ACCESS_COARSE_LOCATION) &&
                        !ActivityCompat.shouldShowRequestPermissionRationale(activity,Manifest.permission.ACCESS_FINE_LOCATION)
                    if(blocked) {
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:${context.packageName}")))
                    } else requestPermission()
                }
            }
        }
    }
}
