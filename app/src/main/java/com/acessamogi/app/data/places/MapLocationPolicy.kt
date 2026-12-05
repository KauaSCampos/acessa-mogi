package com.acessamogi.app.data.places

object MapLocationPolicy {
    fun center(authorized: Boolean, point: GeoPoint?): GeoPoint =
        if(authorized && point!=null && point.latitude in -90.0..90.0 && point.longitude in -180.0..180.0) point else GeoPoint.MOGI
}
