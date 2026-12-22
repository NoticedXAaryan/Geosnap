package com.geosnap.app.core.logic

import com.geosnap.app.core.media.Share
import com.geosnap.app.core.model.*
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class LibraryTest {
    private fun cap(
        id: String, at: String = "2026-12-01T10:00:00Z", lat: Double? = 18.5, lng: Double = 73.8, city: String? = "Pune", note: String = "",
        trip: String? = null, favorite: Boolean = false, override: PlaceOverride? = null, deletedAt: String? = null, kind: MediaKind = MediaKind.Photo,
        stamped: String? = null, pending: Boolean = false,
    ) = Capture(
        id = id, kind = kind, uri = "file:///$id.jpg", stampedUri = stamped, pendingStamp = pending, capturedAt = at, tzOffsetMinutes = 0,
        fix = lat?.let { LocationFix(it, lng, 5.0, null, at) }, fixStatus = if (lat == null) FixStatus.None else FixStatus.Fresh,
        place = city?.takeIf { lat != null }?.let { ResolvedPlace("MG Road, $it", "MG Road, $it", it, null, null, PlaceSource.Device, at, lat!!, lng) },
        note = note, tripId = trip, favorite = favorite, override = override, deletedAt = deletedAt,
    )
    private val hidden = PlaceOverride(PlaceOverride.HIDDEN, null, "x")

    @Test fun trashExpiresAfterThirtyDays() {
        val now = Instant.parse("2026-12-31T12:00:00Z")
        val old = cap("old", deletedAt = "2026-12-01T11:00:00Z"); val recent = cap("recent", deletedAt = "2026-12-30T12:00:00Z")
        assertEquals(setOf("old"), Captures.expiredTrash(listOf(old, recent, cap("live")), now))
        assertEquals(29L, Captures.trashDaysLeft(recent, now))
        // A phone clock that jumped backwards must not delete anything early.
        assertEquals(30L, Captures.trashDaysLeft(cap("future", deletedAt = "2027-06-01T00:00:00Z"), now))
    }

    @Test fun filtersByFavouriteAndTrip() {
        val list = listOf(cap("a", favorite = true, trip = "t"), cap("b", trip = "t"), cap("c"))
        fun ids(f: Captures.Filter) = Captures.filter(list, f).map { it.id }
        assertEquals(listOf("a"), ids(Captures.Filter(favorites = true)))
        assertEquals(listOf("a", "b"), ids(Captures.Filter(trip = "t")))
        assertEquals(listOf("c"), ids(Captures.Filter(trip = "")))
    }

    @Test fun searchFindsTripsAndDates() {
        val list = listOf(cap("a", trip = "t"), cap("b", at = "2026-03-05T10:00:00Z"))
        fun find(q: String) = Captures.filter(list, Captures.Filter(query = q), mapOf("t" to "Site visits")).map { it.id }
        assertEquals(listOf("a"), find("site visits"))
        assertEquals(listOf("b"), find("march 2026"))
        assertEquals(listOf("a", "b"), find("pune"))
    }

    @Test fun searchCannotRevealAHiddenAddress() =
        assertTrue(Captures.filter(listOf(cap("a", override = hidden)), Captures.Filter(query = "pune")).isEmpty())

    @Test fun tripSummaryAddsUpVisibleLocationsOnly() {
        val s = Captures.summarizeTrips(
            listOf(Trip("empty", "Empty"), Trip("t", "Trip")),
            listOf(cap("a", trip = "t"), cap("b", at = "2026-12-02T10:00:00Z", lat = 19.5, city = "Nashik", trip = "t"), cap("secret", at = "2026-12-03T10:00:00Z", lat = 50.0, trip = "t", override = hidden)),
        )
        assertEquals(listOf("t", "empty"), s.map { it.trip.id })
        assertEquals(3, s[0].items.size); assertEquals(2, s[0].places)
        assertEquals(111_195.0, s[0].distanceM, 50.0)
        assertEquals(0.0, s[1].distanceM, 0.0); assertNull(s[1].cover)
    }

    @Test fun mapFilesLeaveOutHiddenAndEscapeText() {
        val points = GeoExport.points(listOf(cap("b", at = "2026-12-02T10:00:00Z", note = "a < b & \"c\"\u0001"), cap("a"), cap("h", override = hidden), cap("n", lat = null)))
        assertEquals(listOf("2026-12-01T10:00:00Z", "2026-12-02T10:00:00Z"), points.map { it.time })
        for (format in GeoExport.Format.entries) {
            val text = GeoExport.write(points, format)
            assertTrue(text.contains("a &lt; b &amp; &quot;c&quot;")); assertFalse(text.contains('\u0001'))
            javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(text.byteInputStream())
        }
        assertTrue(GeoExport.write(points, GeoExport.Format.Kml).contains("<coordinates>73.800000,18.500000</coordinates>"))
        assertTrue(GeoExport.write(points, GeoExport.Format.Gpx).contains("lat=\"18.500000\" lon=\"73.800000\""))
    }

    @Test fun sharingAHiddenLocationIsSafeOnlyForAFinishedStampedPhoto() {
        assertFalse(Share.mayLeakLocation(cap("a")))
        assertTrue(Share.mayLeakLocation(cap("a", override = hidden)))
        assertFalse(Share.mayLeakLocation(cap("a", override = hidden, stamped = "file:///s.jpg")))
        assertTrue(Share.mayLeakLocation(cap("a", override = hidden, stamped = "file:///s.jpg", pending = true)))
        assertTrue(Share.mayLeakLocation(cap("a", override = hidden, stamped = "file:///s.jpg"), stamped = false))
        assertTrue(Share.mayLeakLocation(cap("a", override = hidden, stamped = "file:///s.mp4", kind = MediaKind.Video)))
    }

    @Test fun everyMosaicRowIsFull() {
        for (n in 1..60) {
            val spans = Captures.mosaicSpans(n)
            assertEquals(n, spans.size)
            var row = 0
            for (s in spans) { row += s; assertTrue("day of $n overflows", row <= 6); if (row == 6) row = 0 }
            assertEquals("day of $n leaves a gap", 0, row)
        }
    }

    @Test fun calendarCoversACaptureFromAFastClock() {
        val now = Instant.parse("2026-11-29T10:00:00Z")
        assertEquals("2027-02", Captures.monthRange(listOf(cap("ahead", "2027-02-03T10:00:00Z")), now, ZoneId.of("UTC")).to)
    }

    @Test fun calendarUsesTheLocalMonth() {
        // 1 January in India is still 31 December in UTC.
        val now = Instant.parse("2026-12-31T20:00:00Z")
        assertEquals("2027-01", Captures.monthRange(emptyList(), now, ZoneId.of("Asia/Kolkata")).to)
    }

    @Test fun csvNamesTheTrip() {
        val lines = Csv.export(listOf(cap("a", trip = "t")), mapOf("t" to "Site visits")).split("\r\n")
        assertTrue(lines[0].endsWith(",note,trip")); assertTrue(lines[1].endsWith(",Site visits"))
    }
}
