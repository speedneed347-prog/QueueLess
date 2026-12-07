package com.example

import com.example.core.location.GeoPointData
import com.example.core.location.LocationHelper
import com.example.domain.model.Business
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationHelperTest {

    @Test
    fun parseGoogleMapsLocation_prefersExact3d4dPlacePinOverViewport() {
        val url = "https://www.google.com/maps/place/Test+Clinic/@22.5800,88.3700,17z/data=!3m1!4b1!4m6!3m5!1s0x0:0x0!8m2!3d22.572645!4d88.363892!16s"
        val point = LocationHelper.parseGoogleMapsLocation(url)
        assertNotNull(point)
        assertEquals(22.572645, point!!.latitude, 0.00001)
        assertEquals(88.363892, point.longitude, 0.00001)
    }

    @Test
    fun parseGoogleMapsLocation_parsesStandardFormats() {
        val atPoint = LocationHelper.parseGoogleMapsLocation("https://www.google.com/maps/@23.7461,90.3742,16z")
        assertNotNull(atPoint)
        assertEquals(23.7461, atPoint!!.latitude, 0.0001)
        assertEquals(90.3742, atPoint.longitude, 0.0001)

        val queryPoint = LocationHelper.parseGoogleMapsLocation("https://www.google.com/maps/search/?api=1&query=22.5726%2C88.3639")
        assertNotNull(queryPoint)
        assertEquals(22.5726, queryPoint!!.latitude, 0.0001)
        assertEquals(88.3639, queryPoint.longitude, 0.0001)

        val geoPoint = LocationHelper.parseGoogleMapsLocation("geo:22.5726,88.3639?q=Shop")
        assertNotNull(geoPoint)
        assertEquals(22.5726, geoPoint!!.latitude, 0.0001)

        val plainPoint = LocationHelper.parseGoogleMapsLocation("22.5726, 88.3639")
        assertNotNull(plainPoint)
        assertEquals(88.3639, plainPoint!!.longitude, 0.0001)
    }

    @Test
    fun parseGoogleMapsLocation_rejectsInvalidOrOutOfRange() {
        assertNull(LocationHelper.parseGoogleMapsLocation("not a location"))
        assertNull(LocationHelper.parseGoogleMapsLocation("120.5, 88.3"))
        assertNull(LocationHelper.parseGoogleMapsLocation("22.5, -210.0"))
        assertNull(LocationHelper.parseGoogleMapsLocation("0.0, 0.0"))
    }

    @Test
    fun haversineDistance_andFormattingAreAccurate() {
        // Same point -> 0 km
        assertEquals(0.0, LocationHelper.distanceKm(22.5726, 88.3639, 22.5726, 88.3639), 0.001)

        // Kolkata to Dhaka (~248 km)
        val kolkataToDhaka = LocationHelper.distanceKm(22.5726, 88.3639, 23.8103, 90.4125)
        assertTrue("Expected ~240-260 km, got $kolkataToDhaka", kolkataToDhaka in 240.0..260.0)

        assertEquals("350 m away", LocationHelper.formatDistance(0.35, isBengali = false))
        assertEquals("৩৫০ মিটার দূরে", LocationHelper.formatDistance(0.35, isBengali = true))
        assertEquals("2.4 km away", LocationHelper.formatDistance(2.42, isBengali = false))
        assertEquals("২.৪ কিমি দূরে", LocationHelper.formatDistance(2.42, isBengali = true))
    }

    @Test
    fun buildDirectionsUrl_usesCoordinatesWhenBusinessHasPin() {
        val biz = Business(
            id = "b1",
            name = "City Clinic",
            address = "12 Park Street",
            city = "Kolkata",
            latitude = 22.5535,
            longitude = 88.3520
        )
        val url = LocationHelper.buildDirectionsUrl(biz)
        assertEquals(
            "https://www.google.com/maps/dir/?api=1&destination=22.553500,88.352000&travelmode=driving",
            url
        )

        val dist = LocationHelper.distanceToBusinessKm(GeoPointData(22.5535, 88.3520), biz)
        assertNotNull(dist)
        assertEquals(0.0, dist!!, 0.001)
    }
}
