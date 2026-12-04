package com.geosnap.app.core.logic

import com.geosnap.app.core.data.semverNewer
import com.geosnap.app.core.geo.Venue
import com.geosnap.app.core.geo.VenuePick
import com.geosnap.app.core.model.Weather
import com.geosnap.app.feature.camera.ZoomStops
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccuracyAndCameraTest {
    // Standing inside the Taj Mahal Palace hotel lobby, Mumbai.
    private val lat = 18.92170
    private val lng = 72.83330

    private fun at(dNorthM: Double) = lat + dNorthM / 111_320.0

    @Test fun hotelBeatsTheRoadOutside() {
        val venues = listOf(
            Venue("Apollo Bunder Road", null, at(15.0), lng, listOf("route")),
            Venue("The Taj Mahal Palace", "Apollo Bunder", at(45.0), lng, listOf("lodging", "hotel", "point_of_interest")),
            Venue("Sea Lounge Cafe", null, at(70.0), lng, listOf("cafe")),
        )
        assertEquals("The Taj Mahal Palace", VenuePick.choose(venues, lat, lng, 15.0)?.name)
    }

    @Test fun nearestSmallVenueWinsWhenItIsWhereYouStand() {
        val venues = listOf(
            Venue("Famous Landmark", null, at(60.0), lng, listOf("tourist_attraction")),
            Venue("Corner Bookshop", null, at(4.0), lng, listOf("book_store")),
        )
        assertEquals("Corner Bookshop", VenuePick.choose(venues, lat, lng, 8.0)?.name)
    }

    @Test fun nothingWithinAccuracyMeansNoVenue() {
        val venues = listOf(Venue("Far Cafe", null, at(400.0), lng, listOf("cafe")))
        assertNull(VenuePick.choose(venues, lat, lng, 10.0))
    }

    @Test fun searchRadiusGrowsWithUncertainty() {
        assertEquals(30.0, VenuePick.searchRadius(5.0), 0.01)
        assertEquals(150.0, VenuePick.searchRadius(500.0), 0.01)
    }

    @Test fun parsesPlacesNearbyResponse() {
        val json = Json.parseToJsonElement(
            """{"places":[{"displayName":{"text":"The Taj Mahal Palace"},"shortFormattedAddress":"Apollo Bunder, Colaba","location":{"latitude":18.9217,"longitude":72.8330},"types":["lodging"]}]}""",
        )
        val v = VenuePick.parse(json).single()
        assertEquals("The Taj Mahal Palace", v.name)
        assertEquals("Apollo Bunder, Colaba", v.address)
    }

    @Test fun nominatimNamesTheVenueNotTheRoad() {
        val json = Json.parseToJsonElement(
            """{"category":"tourism","name":"The Taj Mahal Palace","display_name":"The Taj Mahal Palace, Apollo Bunder Road, Colaba, Mumbai","address":{"road":"Apollo Bunder Road","suburb":"Colaba","city":"Mumbai"}}""",
        )
        assertEquals("The Taj Mahal Palace, Mumbai", GeocodeParse.parseNominatim(json, lat, lng)?.label)
    }

    @Test fun nominatimRoadResultStillUsesTheRoad() {
        val json = Json.parseToJsonElement(
            """{"category":"highway","name":"Apollo Bunder Road","display_name":"Apollo Bunder Road, Colaba, Mumbai","address":{"road":"Apollo Bunder Road","city":"Mumbai"}}""",
        )
        assertEquals("Apollo Bunder Road, Mumbai", GeocodeParse.parseNominatim(json, lat, lng)?.label)
    }

    @Test fun zoomStopsComeFromRealLenses() {
        // Main 24 mm, ultra-wide 13 mm, tele 72 mm (3x).
        val optical = ZoomStops.optical(24f, listOf(24f, 13f, 72f), 0.55f, 30f)
        assertEquals(listOf(0.55f, 1f, 3f), optical)
        assertEquals(listOf(0.55f, 1f, 2f, 3f, 10f), ZoomStops.presets(optical, 0.55f, 30f, front = false))
    }

    @Test fun zoomStopsWithoutPhysicalLensInfo() {
        val optical = ZoomStops.optical(null, emptyList(), 0.6f, 8f)
        assertEquals(listOf(0.6f, 1f), optical)
        assertEquals(listOf(1f, 2f, 5f), ZoomStops.presets(optical, 1f, 8f, front = true))
    }

    @Test fun versionComparison() {
        assertTrue(semverNewer("1.2.10", "1.2.9"))
        assertFalse(semverNewer("1.0.0", "1.0.0"))
        assertFalse(semverNewer("0.9.9", "1.0.0"))
    }

    @Test fun weatherLineHonoursToggles() {
        val w = Weather(tempC = 27, humidity = 60, windKmh = 12, code = 0)
        assertEquals("27°C · Wind 12 km/h", weatherLine(w, WeatherFields(temperature = true, condition = false, wind = true, humidity = false)))
        assertNull(weatherLine(w, WeatherFields(false, false, false, false)))
    }

    @Test fun osmHotelOutranksShopInItsArcade() {
        // Photon response shape. The Taj's point is ~45 m away; a shop in its arcade ~12 m; the road ~5 m.
        val json = Json.parseToJsonElement(
            """{"features":[
              {"geometry":{"coordinates":[$lng,${at(45.0)}]},"properties":{"name":"Taj Mahal Palace","osm_key":"tourism","osm_value":"hotel"}},
              {"geometry":{"coordinates":[$lng,${at(12.0)}]},"properties":{"name":"Ravissant","osm_key":"shop","osm_value":"bag"}},
              {"geometry":{"coordinates":[$lng,${at(5.0)}]},"properties":{"name":"Prem J. Ramchandani Road","osm_key":"highway","osm_value":"tertiary"}},
              {"geometry":{"coordinates":[$lng,${at(50.0)}]},"properties":{"name":"The Taj Mahal Palace","osm_key":"landuse","osm_value":"commercial"}}
            ]}""",
        )
        val venues = com.geosnap.app.core.geo.OsmVenues.parse(json, lat, lng)
        assertEquals(listOf("Prem J. Ramchandani Road", "Ravissant", "Taj Mahal Palace"), venues.map { it.name })
        assertEquals("Taj Mahal Palace", VenuePick.choose(venues, lat, lng, 15.0)?.name)
    }

    @Test fun nominatimAddressIsShort() {
        val json = Json.parseToJsonElement(
            """{"category":"shop","name":"Ravissant","display_name":"Ravissant, Prem J. Ramchandani Road, Apollo Bandar, Koli Nagar, A Ward, Mumbai Zone 1, Mumbai, Mumbai City District, Maharashtra, 400001, India","address":{"road":"Prem J. Ramchandani Road","suburb":"Colaba","city":"Mumbai","postcode":"400001","state":"Maharashtra"}}""",
        )
        assertEquals("Ravissant, Prem J. Ramchandani Road, Colaba, Mumbai 400001", GeocodeParse.parseNominatim(json, lat, lng)?.address)
    }
}
