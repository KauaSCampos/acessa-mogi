package com.acessamogi.app.data.places

import java.util.Locale
import kotlin.math.*

/** Geographic distance only. No directions service, network or camera-origin fallback. */
object PlaceDistance {
    fun valid(point: GeoPoint?): Boolean = point!=null && point.latitude.isFinite() && point.longitude.isFinite() &&
        point.latitude in -90.0..90.0 && point.longitude in -180.0..180.0

    fun meters(origin: GeoPoint?, destination: GeoPoint?): Double? {
        if(!valid(origin) || !valid(destination)) return null
        val first=requireNotNull(origin); val second=requireNotNull(destination)
        val lat1=Math.toRadians(first.latitude); val lat2=Math.toRadians(second.latitude)
        val deltaLat=lat2-lat1
        val deltaLng=Math.toRadians(second.longitude-first.longitude)
        val a=(sin(deltaLat/2).pow(2)+cos(lat1)*cos(lat2)*sin(deltaLng/2).pow(2)).coerceIn(0.0,1.0)
        return 6371008.8 * 2 * atan2(sqrt(a),sqrt(1-a))
    }

    fun format(meters: Double?): String {
        if(meters==null || !meters.isFinite() || meters<0) return ""
        val value=if(meters<1000) "${meters.roundToInt().coerceAtMost(999)} m"
            else String.format(Locale.forLanguageTag("pt-BR"),"%.1f km",meters/1000)
        return "$value em linha reta"
    }
}
