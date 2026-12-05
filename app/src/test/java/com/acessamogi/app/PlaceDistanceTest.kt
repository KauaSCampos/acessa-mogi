package com.acessamogi.app

import com.acessamogi.app.data.places.*
import org.junit.Assert.*
import org.junit.Test

class PlaceDistanceTest {
    @Test fun sameCoordinatesHaveZeroDistance() {
        assertEquals(0.0,PlaceDistance.meters(GeoPoint.MOGI,GeoPoint.MOGI)!!,0.0001)
    }
    @Test fun oneDegreeAtEquatorIsAbout111195Meters() {
        assertEquals(111195.08,PlaceDistance.meters(GeoPoint(0.0,0.0),GeoPoint(0.0,1.0))!!,0.1)
    }
    @Test fun distanceIsSymmetric() {
        val a=GeoPoint.MOGI; val b=GeoPoint(-23.55,-46.63)
        assertEquals(PlaceDistance.meters(a,b)!!,PlaceDistance.meters(b,a)!!,0.0001)
    }
    @Test fun antimeridianUsesShortArc() {
        assertEquals(222390.16,PlaceDistance.meters(GeoPoint(0.0,179.0),GeoPoint(0.0,-179.0))!!,0.2)
    }
    @Test fun antipodesDoNotProduceNan() {
        val distance=PlaceDistance.meters(GeoPoint(90.0,0.0),GeoPoint(-90.0,0.0))!!
        assertTrue(distance.isFinite()); assertEquals(20015114.44,distance,1.0)
    }
    @Test fun unknownLocationNeverUsesMogiAsUserOrigin() {
        assertNull(PlaceDistance.meters(null,GeoPoint.MOGI))
        assertNull(PlaceDistance.meters(GeoPoint.MOGI,null))
    }
    @Test fun invalidCoordinatesAreRejected() {
        listOf(GeoPoint(Double.NaN,0.0),GeoPoint(0.0,Double.POSITIVE_INFINITY),GeoPoint(91.0,0.0),GeoPoint(0.0,-181.0))
            .forEach { assertNull(PlaceDistance.meters(it,GeoPoint.MOGI)) }
    }
    @Test fun metersBelowOneKilometerAreFormattedWithoutStreetDistanceClaim() {
        assertEquals("450 m em linha reta",PlaceDistance.format(450.3))
        assertEquals("0 m em linha reta",PlaceDistance.format(0.0))
        assertEquals("999 m em linha reta",PlaceDistance.format(999.9))
    }
    @Test fun kilometersUsePortugueseDecimalComma() {
        assertEquals("1,0 km em linha reta",PlaceDistance.format(1000.0))
        assertEquals("1,5 km em linha reta",PlaceDistance.format(1500.0))
        assertEquals("12,3 km em linha reta",PlaceDistance.format(12300.0))
    }
    @Test fun invalidDistancesRemainUnavailable() {
        listOf(null,Double.NaN,Double.POSITIVE_INFINITY,-1.0).forEach { assertEquals("",PlaceDistance.format(it)) }
    }
}
