package com.acessamogi.app.ui.main

import android.Manifest
import android.content.pm.PackageManager
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.acessamogi.app.data.places.GeoPoint
import com.google.android.gms.location.*

/** Foreground GPS updates for labels only: never moves the map or calls Places. */
@Composable
internal fun UserDistanceLocation(vm: MainViewModel) {
    val context=LocalContext.current
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    val allowed=vm.distancePermissionGranted
    DisposableEffect(lifecycle,allowed,vm) {
        val client=LocationServices.getFusedLocationProviderClient(context)
        var listening=false
        var disposed=false
        fun permitted()=ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED
        val callback=object: LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                if(disposed || !listening) return
                val granted=permitted()
                vm.setDistancePermission(granted)
                val location=result.lastLocation
                vm.updateUserLocation(if(granted && location!=null) GeoPoint(location.latitude,location.longitude) else null)
            }
        }
        fun stop() {
            if(listening) client.removeLocationUpdates(callback)
            listening=false
        }
        fun start() {
            val granted=permitted()
            vm.setDistancePermission(granted)
            if(!granted || !allowed || listening) return
            try {
                val request=LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY,30000)
                    .setMinUpdateIntervalMillis(15000).setMinUpdateDistanceMeters(10f)
                    .setMaxUpdateAgeMillis(0).setGranularity(Granularity.GRANULARITY_PERMISSION_LEVEL).build()
                listening=true
                client.requestLocationUpdates(request,callback,Looper.getMainLooper()).addOnSuccessListener {
                    if(disposed || !listening) client.removeLocationUpdates(callback)
                }.addOnFailureListener {
                    if(!disposed) listening=false
                }
            } catch(_: SecurityException) {
                listening=false; vm.setDistancePermission(permitted())
            } catch(_: Exception) {
                listening=false
            }
        }
        val observer=LifecycleEventObserver { _,event ->
            when(event) {
                Lifecycle.Event.ON_RESUME -> start()
                Lifecycle.Event.ON_PAUSE -> stop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { disposed=true; lifecycle.removeObserver(observer); stop() }
    }
}
