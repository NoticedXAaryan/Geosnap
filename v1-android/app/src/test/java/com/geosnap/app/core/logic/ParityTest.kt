package com.geosnap.app.core.logic

import com.geosnap.app.core.model.Capture
import com.geosnap.app.core.model.Category
import com.geosnap.app.core.model.CoordFormat
import com.geosnap.app.core.model.DistanceUnit
import com.geosnap.app.core.model.FixStatus
import com.geosnap.app.core.model.LocationFix
import com.geosnap.app.core.model.MapStyle
import com.geosnap.app.core.model.MediaKind
import com.geosnap.app.core.model.OverlayStyle
import com.geosnap.app.core.model.PlaceOverride
import com.geosnap.app.core.model.PlaceSource
import com.geosnap.app.core.model.ResolvedPlace
import com.geosnap.app.core.model.StampSize
import com.geosnap.app.core.model.TimeFormat
import com.geosnap.app.core.model.Weather
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale

/** JUnit ports of the v0 Jest suites in __tests__. */
class ParityTest {
    private val now = Instant.parse("2026-11-23T10:00:00.000Z")
    private val nowMs = now.toEpochMilli()
    private val us = Locale.US

    private fun fixAt(msAgo: Long, accuracy: Double? = 12.0, lat: Double = 18.5204, lng: Double = 73.8567) =
        LocationFix(lat, lng, accuracy, 560.0, Instant.ofEpochMilli(nowMs - msAgo).toString())

    private fun placeFor(lat: Double, lng: Double, label: String = "MG Road, Pune", address: String = "MG Road, Camp, Pune, Maharashtra, India", city: String? = null) =
        ResolvedPlace(label, address, city, null, null, PlaceSource.Nominatim, now.toString(), lat, lng)

    private fun cap(
        id: String = "c1",
        capturedAt: String = "2026-11-23T08:30:00.000Z",
        tz: Int = 330,
        kind: MediaKind = MediaKind.Photo,
        fix: LocationFix? = LocationFix(18.5204, 73.8567, 10.0, null, "2026-11-23T08:30:00.000Z"),
        fixStatus: FixStatus = FixStatus.Fresh,
        place: ResolvedPlace? = ResolvedPlace("MG Road, Pune", "MG Road, Camp, Pune", null, null, null, PlaceSource.Nominatim, "2026-11-23T08:30:01.000Z", 18.5204, 73.8567),
        override: PlaceOverride? = null,
        note: String = "",
        category: String? = null,
    ) = Capture(id = id, kind = kind, uri = "file:///doc/$id.jpg", capturedAt = capturedAt, tzOffsetMinutes = tz, fix = fix, fixStatus = fixStatus, fixAgeMs = 1000, place = place, override = override, note = note, category = category)

    /* ---------- fix.test.ts ---------- */

    @Test fun classifyFix() {
        assertEquals(FixRules.FixClass.Fresh, FixRules.classifyFix(fixAt(14_000), nowMs))
        assertEquals(FixRules.FixClass.Stale, FixRules.classifyFix(fixAt(60_000), nowMs))
        assertEquals(FixRules.FixClass.Expired, FixRules.classifyFix(fixAt(600_000), nowMs))
        assertEquals(FixRules.FixClass.None, FixRules.classifyFix(null, nowMs))
        assertEquals(FixRules.FixClass.None, FixRules.classifyFix(fixAt(0, lat = 200.0), nowMs))
    }

    @Test fun snapshotFreshAndStale() {
        val s = snapshotAtShutter(fixAt(3_000), placeFor(18.5204, 73.8567), PermissionState.Granted, now, ZoneOffset.UTC)
        assertEquals(FixStatus.Fresh, s.fixStatus)
        assertEquals(3_000L, s.fixAgeMs)
        assertEquals("MG Road, Pune", s.place?.label)
        assertEquals(now.toString(), s.capturedAt)
        val st = snapshotAtShutter(fixAt(90_000), null, PermissionState.Granted, now, ZoneOffset.UTC)
        assertEquals(FixStatus.Stale, st.fixStatus)
        assertEquals(90_000L, st.fixAgeMs)
    }

    @Test fun snapshotNoneExpiredDenied() {
        snapshotAtShutter(null, null, PermissionState.Granted, now).let { assertNull(it.fix); assertEquals(FixStatus.None, it.fixStatus) }
        assertNull(snapshotAtShutter(fixAt(20 * 60_000), null, PermissionState.Granted, now).fix)
        snapshotAtShutter(fixAt(0), null, PermissionState.Denied, now).let { assertNull(it.fix); assertEquals(FixStatus.Denied, it.fixStatus) }
    }

    @Test fun snapshotRejectsDistantPlaceAndKeepsNullAccuracy() {
        val s = snapshotAtShutter(fixAt(0), placeFor(18.5304, 73.8567), PermissionState.Granted, now)
        assertNotNull(s.fix)
        assertNull(s.place)
        assertNull(snapshotAtShutter(fixAt(0, accuracy = null), null, PermissionState.Granted, now).fix?.accuracy)
    }

    @Test fun placeMatchesFix() {
        assertTrue(FixRules.placeMatchesFix(placeFor(18.5206, 73.8567), fixAt(0)))
        assertFalse(FixRules.placeMatchesFix(placeFor(18.5224, 73.8567), fixAt(0, accuracy = 300.0)))
        assertFalse(FixRules.placeMatchesFix(placeFor(18.5224, 73.8567), fixAt(0)))
    }

    @Test fun lookupGateThrottles() {
        val g = LookupGate(4_000, 30.0)
        assertFalse(g.shouldLookup(18.5204, 73.8567, 0))
        assertTrue(g.shouldLookup(18.5204, 73.8567, 5_000))
        g.markStarted(18.5204, 73.8567, 5_000); g.markResult(true)
        assertFalse(g.shouldLookup(18.522, 73.8567, 6_000))
        assertFalse(g.shouldLookup(18.52045, 73.8567, 20_000))
        assertTrue(g.shouldLookup(18.522, 73.8567, 20_000))
    }

    @Test fun lookupGateBacksOff() {
        val g = LookupGate(4_000, 30.0)
        g.markStarted(18.5204, 73.8567, 10_000); g.markResult(false); g.markResult(false)
        assertFalse(g.shouldLookup(18.5204, 73.8567, 20_000))
        assertTrue(g.shouldLookup(18.5204, 73.8567, 27_000))
    }

    @Test fun latestOnly() {
        val seq = LatestOnly(); val first = seq.next(); val second = seq.next()
        assertTrue(seq.isCurrent(second)); assertFalse(seq.isCurrent(first))
    }

    @Test fun betterFix() {
        fun at(s: Long, acc: Double?) = LocationFix(18.59, 73.73, acc, null, Instant.ofEpochMilli(1_800_000_000_000 + s * 1000).toString())
        assertTrue(FixRules.isBetterFix(null, at(0, 40.0)))
        assertTrue(FixRules.isBetterFix(at(0, 40.0), at(1, 8.0)))
        assertFalse(FixRules.isBetterFix(at(0, 8.0), at(2, 900.0)))
        assertTrue(FixRules.isBetterFix(at(0, 8.0), at(9, 60.0)))
    }

    /* ---------- place-stamp.test.ts ---------- */

    private val pFix = fixAt(2000)
    private val pPlace = placeFor(18.5204, 73.8567)
    private val base = StampInput(pFix, FixStatus.Fresh, pPlace, null, "2026-11-23T08:30:00.000Z", 330)
    private val pill = StampOptions(OverlayStyle.Pill, DistanceUnit.Metric, showCoordinates = true, showTime = true, locale = us)
    private fun pi(s: StampInput) = PlaceInput(s.fix, s.fixStatus, s.place, s.override)

    @Test fun geo() {
        assertTrue(Geo.isValidCoordinates(18.5, 73.8))
        assertFalse(Geo.isValidCoordinates(91.0, 0.0))
        assertFalse(Geo.isValidCoordinates(Double.NaN, 0.0))
        val d = Geo.haversineMeters(18.5204, 73.8567, 19.076, 72.8777)
        assertTrue(d in 115_000.0..125_000.0)
        assertEquals("33.87° S, 151.21° W", Geo.formatLatLng(-33.8688, -151.2093, 2))
        assertEquals("±12 m", Geo.formatAccuracy(12.0))
        assertEquals("±98 ft", Geo.formatAccuracy(30.0, DistanceUnit.Imperial))
        assertNull(Geo.formatAccuracy(null))
    }

    @Test fun describePlaceCases() {
        describePlace(pi(base)).let { assertEquals(PlaceKind.Matched, it.kind); assertEquals("MG Road, Pune", it.primary) }
        assertEquals("Near MG Road, Pune", describePlace(pi(base.copy(fix = pFix.copy(accuracy = 80.0)))).primary)
        assertEquals(PlaceKind.Near, describePlace(pi(base.copy(fix = pFix.copy(accuracy = null)))).kind)
        assertEquals(PlaceKind.Near, describePlace(pi(base.copy(fixStatus = FixStatus.Stale))).kind)
        describePlace(pi(base.copy(override = PlaceOverride("custom", "Site B gate", "x")))).let {
            assertEquals(PlaceKind.Edited, it.kind); assertEquals("Site B gate", it.primary); assertEquals(base.place!!.address, it.secondary)
        }
        assertEquals("18.52040° N, 73.85670° E", describePlace(pi(base.copy(override = PlaceOverride("coordinates", null, "x")))).primary)
        describePlace(pi(base.copy(override = PlaceOverride("hidden", null, "x")))).let { assertEquals(PlaceKind.Hidden, it.kind); assertFalse(it.locationVisible) }
        assertEquals(PlaceKind.Coordinates, describePlace(pi(base.copy(place = null))).kind)
        assertTrue(describePlace(pi(base.copy(fix = null, place = null, fixStatus = FixStatus.Denied))).secondary.contains("permission", ignoreCase = true))
        // A label without an address keeps the coordinates underneath.
        assertTrue(describePlace(pi(base.copy(place = null, override = PlaceOverride("custom", "Site B gate", "x")))).secondary.contains("18.52040"))
        // A chosen venue shows its full address.
        val chosen = base.place!!.copy(label = "Cafe Goodluck, Pune", address = "Cafe Goodluck, FC Road, Pune, Maharashtra 411004")
        describePlace(pi(base.copy(override = PlaceOverride("venue", chosen.label, "x", chosen)))).let {
            assertEquals(PlaceKind.Matched, it.kind); assertEquals("Cafe Goodluck, Pune", it.primary); assertTrue(it.secondary.endsWith("411004"))
        }
    }

    @Test fun buildStampPill() {
        val s = buildStamp(base, pill)
        assertEquals("MG Road, Pune", s.title)
        assertTrue(s.lines[0].contains("±12 m"))
        assertTrue(s.lines[1], Regex("14:00|2:00").containsMatchIn(s.lines[1]))
        val hidden = buildStamp(base.copy(override = PlaceOverride("hidden", null, "x")), pill)
        assertFalse(Regex("18\\.52|73\\.85|MG Road").containsMatchIn((listOf(hidden.title) + hidden.lines).joinToString(" ")))
        assertEquals(StampContent("MG Road, Pune", emptyList()), buildStamp(base, pill.copy(showCoordinates = false, showTime = false)))
        val compact = buildStamp(base, pill.copy(style = OverlayStyle.Compact))
        assertTrue(compact.lines.isEmpty())
        assertEquals(3, compact.title.split(" · ").size)
    }

    @Test fun cameraChip() {
        fun chip(fix: LocationFix? = pFix, place: ResolvedPlace? = pPlace, perm: PermissionState = PermissionState.Granted) =
            buildCameraChip(perm, fix, place, null, DistanceUnit.Metric, nowMs)
        assertEquals(CameraChip(ChipStatus.Ready, "MG Road, Pune · ±12 m"), chip())
        assertEquals(ChipStatus.Getting, chip(fix = null).status)
        assertEquals("Location off · Tap to allow", chip(perm = PermissionState.Denied).label)
        assertEquals(ChipStatus.Stale, chip(fix = fixAt(60_000)).status)
        assertEquals("GPS updated 1 min ago", chip(fix = fixAt(60_000)).label)
        assertEquals("Finding address… · ±12 m", chip(place = null).label)
    }

    @Test fun timeZones() {
        assertEquals("2026-11-24T01:30:00+05:30", toLocalIso("2026-11-23T20:00:00.000Z", 330))
        assertEquals("2026-11-22T21:00:00-05:00", toLocalIso("2026-11-23T02:00:00.000Z", -300))
        assertEquals("2026-11-24", captureDayKey("2026-11-23T20:00:00.000Z", 330))
    }

    @Test fun describeFixCases() {
        assertEquals("±12 m · fix age unknown", describeFix(pFix, FixStatus.Stale, null, DistanceUnit.Metric))
        assertEquals("±12 m · fix 2 min old", describeFix(pFix, FixStatus.Stale, 90_000, DistanceUnit.Metric))
        assertEquals("±12 m · fresh fix", describeFix(pFix, FixStatus.Fresh, 1000, DistanceUnit.Metric))
    }

    /* ---------- map-stamp.test.ts ---------- */

    @Test fun tiles() {
        Tiles.tileFor(0.0, 0.0, 1).let { assertEquals(1, it.x); assertEquals(1, it.y); assertEquals(0.0, it.fx, 1e-6); assertEquals(0.0, it.fy, 1e-6) }
        val t = Tiles.tileFor(18.5913, 73.7389, 15)
        assertEquals(23095, t.x); assertEquals(14661, t.y)
        val g = Tiles.tileGrid(18.5913, 73.7389, 15, 96.0)
        assertEquals(9, g.tiles.size)
        assertEquals("https://tile.openstreetmap.org/15/23095/14661.png", g.tiles[4].url)
        assertEquals(48 - (1 + t.fx) * 96, g.offsetX, 1e-6)
        assertEquals(48 - (1 + t.fy) * 96, g.offsetY, 1e-6)
        assertEquals("https://tile.opentopomap.org/15/23095/14661.png", Tiles.tileUrl(15, 23095, 14661, MapStyle.Topo))
        assertEquals("https://tile.openstreetmap.org/15/23095/14661.png", Tiles.tileUrl(15, 23095, 14661, MapStyle.Satellite))
        assertEquals("https://tile.opentopomap.org/17/0/0.png", Tiles.tileUrl(19, 1, 1, MapStyle.Topo))
    }

    @Test fun weather() {
        val w = WeatherLogic.parseOpenMeteo(Json.parseToJsonElement("""{"current":{"time":"2026-11-29T10:00","temperature_2m":27.6,"relative_humidity_2m":61,"wind_speed_10m":9.4,"weather_code":2}}"""))
        assertEquals(Weather(28, 61, 9, 2), w)
        assertNull(WeatherLogic.parseOpenMeteo(Json.parseToJsonElement("{}")))
        assertNull(WeatherLogic.parseOpenMeteo(Json.parseToJsonElement("""{"current":{"temperature_2m":"x"}}""")))
        assertEquals("Clear", WeatherLogic.describe(0).label)
        assertEquals("partlySunny", WeatherLogic.describe(2).iconKey)
        assertEquals("rain", WeatherLogic.describe(63).iconKey)
        assertEquals("Thunderstorm", WeatherLogic.describe(95).label)
        assertEquals("Weather", WeatherLogic.describe(999).label)
    }

    private val mapBase = StampInput(
        LocationFix(18.5913, 73.7389, 9.0, null, "2026-11-29T05:12:00.000Z"), FixStatus.Fresh,
        ResolvedPlace("Hinjewadi Phase 1, Pune", "Hinjewadi Phase 1, Pune, Maharashtra, India", null, null, null, PlaceSource.Nominatim, "2026-11-29T05:12:00.000Z", 18.5913, 73.7389),
        null, "2026-11-29T05:12:00.000Z", 330, Weather(28, 61, 9, 2),
    )
    private val mapOpts = StampOptions(OverlayStyle.Map, DistanceUnit.Metric, showCoordinates = true, showTime = true, locale = us)

    @Test fun mapCard() {
        assertEquals("GMT +05:30", formatGmtOffset(330))
        assertEquals("GMT -04:00", formatGmtOffset(-240))
        assertEquals("GMT +00:00", formatGmtOffset(0))
        val s = buildStamp(mapBase, mapOpts)
        assertEquals("Hinjewadi Phase 1, Pune, Maharashtra, India", s.title)
        assertEquals("Lat 18.591300° Long 73.738900°", s.lines[0])
        assertTrue(s.lines[1], Regex("10:42.*GMT \\+05:30$").containsMatchIn(s.lines[1]))
        assertEquals(StampPoint(18.5913, 73.7389), s.map)
        assertEquals(mapBase.weather, s.weather)
        val h = buildStamp(mapBase.copy(override = PlaceOverride("hidden", null, mapBase.capturedAt)), mapOpts)
        assertNull(h.map)
        assertFalse(h.lines.joinToString(" ").contains("18.59"))
        assertFalse(h.title.contains("Hinjewadi"))
    }

    @Test fun mapCardWithoutAddress() {
        val s = buildStamp(mapBase.copy(place = null, weather = null), mapOpts)
        val all = (listOf(s.title) + s.lines).joinToString(" | ")
        assertEquals(1, Regex("18\\.59").findAll(all).count())
        assertEquals(StampPoint(18.5913, 73.7389), s.map)
    }

    @Test fun stampCustomisation() {
        assertEquals("18°35'28.7\" N  73°44'20.0\" E", Geo.formatLatLngDms(18.5913, 73.7389))
        assertEquals("33°52'7.7\" S  151°12'33.5\" W", Geo.formatLatLngDms(-33.8688, -151.2093))
        val b = mapBase.copy(capturedAt = "2026-11-29T15:12:00.000Z", place = mapBase.place!!.copy(label = "Hinjewadi", address = "Hinjewadi, Pune"), weather = null)
        val s = buildStamp(b, mapOpts.copy(coordFormat = CoordFormat.Dms, timeFormat = TimeFormat.H24, stampSize = StampSize.Large))
        assertEquals("18°35'28.7\" N  73°44'20.0\" E", s.lines[0])
        assertTrue(s.lines[1].contains("20:42"))
        assertTrue((s.scale ?: 1f) > 1f)
        val d = buildStamp(b, mapOpts)
        assertEquals("Lat 18.591300° Long 73.738900°", d.lines[0])
        assertNull(d.scale)
    }

    /* ---------- calendar.test.ts ---------- */

    private fun cc(id: String, iso: String, tz: Int = 330) = cap(id = id, capturedAt = iso, tz = tz, fix = null, fixStatus = FixStatus.None, place = null)
    private val calList = listOf(
        cc("a", "2026-11-29T04:00:00.000Z"), cc("b", "2026-11-29T02:00:00.000Z"),
        cc("c", "2026-11-03T10:00:00.000Z"), cc("d", "2026-10-31T20:00:00.000Z"),
    )

    @Test fun calendar() {
        assertEquals("2026-11-01", Captures.dayKey(calList[3]))
        val months = Captures.buildCalendar(calList, locale = us)
        assertEquals(listOf("2026-11"), months.map { it.key })
        val nov = months[0]
        assertEquals(6, nov.leading)
        assertEquals(30, nov.days.size)
        assertEquals(29, nov.days[28].day); assertEquals(2, nov.days[28].count); assertEquals(calList[0], nov.days[28].cover)
        assertEquals(1, nov.days[0].count)
        assertEquals(0, nov.days[1].count); assertNull(nov.days[1].cover)
        assertEquals(listOf("a", "b"), Captures.filter(calList, Captures.Filter(day = "2026-11-29")).map { it.id })
    }

    @Test fun calendarRange() {
        val months = Captures.buildCalendar(emptyList(), Captures.MonthRange("2026-10", "2027-01"), us)
        assertEquals(listOf("2026-10", "2026-11", "2026-12", "2027-01"), months.map { it.key })
        assertTrue(months[2].days.all { it.count == 0 })
        val n = Instant.parse("2026-11-29T10:00:00Z")
        assertEquals(Captures.MonthRange("2025-11", "2027-02"), Captures.monthRange(emptyList(), n))
        assertEquals("2024-03", Captures.monthRange(listOf(cc("o", "2024-03-02T10:00:00.000Z", 0)), n).from)
    }

    @Test fun placeAlbums() {
        fun mk(id: String, iso: String, city: String?) = cap(
            id = id, capturedAt = iso, fix = LocationFix(18.5, 73.8, 10.0, null, iso),
            place = city?.let { ResolvedPlace(it, "$it, India", it, null, null, PlaceSource.Nominatim, iso, 18.5, 73.8) },
        )
        val list = listOf(mk("a", "2026-11-29T04:00:00.000Z", "Pune"), mk("b", "2026-11-20T04:00:00.000Z", "Pune"), mk("c", "2026-10-02T04:00:00.000Z", "Mumbai"), mk("d", "2026-10-01T04:00:00.000Z", null))
        val albums = Captures.groupByPlace(list)
        assertEquals(listOf("Pune" to 2, "Mumbai" to 1, "Unnamed spot" to 1), albums.map { it.name to it.items.size })
        assertEquals("a", albums[0].cover?.id)
        assertEquals("2026-11-20T04:00:00.000Z", albums[0].from)
        assertEquals("2026-11-29T04:00:00.000Z", albums[0].to)
        assertEquals(listOf("a", "b"), Captures.filter(list, Captures.Filter(place = "Pune")).map { it.id })
    }

    /* ---------- data.test.ts ---------- */

    @Test fun normalizeDedupes() {
        val a = cap(id = "x"); val b = cap(id = "x"); val c = cap(id = "y", capturedAt = "2026-11-24T00:00:00.000Z")
        assertEquals(listOf("y", "x"), Captures.normalize(listOf(a, b, c)).map { it.id })
    }

    @Test fun filterCaptures() {
        val list = listOf(
            cap(id = "a", note = "Broken pipe near gate", category = "site"),
            cap(id = "b", kind = MediaKind.Video, category = "meeting"),
            cap(id = "c", override = PlaceOverride("custom", "Hotel lobby", "x"), category = "travel"),
        )
        assertEquals(listOf("a"), Captures.filter(list, Captures.Filter(query = "pipe gate")).map { it.id })
        assertEquals(listOf("c"), Captures.filter(list, Captures.Filter(query = "hotel")).map { it.id })
        assertEquals(listOf("b"), Captures.filter(list, Captures.Filter(kind = MediaKind.Video)).map { it.id })
        assertEquals(listOf("c"), Captures.filter(list, Captures.Filter(category = Captures.CategoryFilter.Only(Category.Travel))).map { it.id })
        val many = List(1000) { cap(id = "x$it", note = if (it % 10 == 0) "receipt lunch" else "") }
        val t = System.currentTimeMillis()
        assertEquals(100, Captures.filter(many, Captures.Filter(query = "lunch")).size)
        assertTrue(System.currentTimeMillis() - t < 500)
    }

    @Test fun csv() {
        assertEquals("\"a,b\"", Csv.cell("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", Csv.cell("say \"hi\""))
        assertEquals("\"line1\nline2\"", Csv.cell("line1\nline2"))
        assertEquals("\"'=HYPERLINK(\"\"http://x\"\")\"", Csv.cell("=HYPERLINK(\"http://x\")"))
        assertEquals("'+1", Csv.cell("+1"))
        assertEquals("'@SUM(A1)", Csv.cell("@SUM(A1)"))
        assertEquals("-5", Csv.cell(-5))
        val hidden = Csv.export(listOf(cap(override = PlaceOverride("hidden", null, "x"), note = "private"))).split("\r\n")[1]
        assertFalse(Regex("18\\.52|73\\.85|MG Road").containsMatchIn(hidden))
        assertTrue(hidden.contains("private"))
        val row = Csv.export(listOf(cap(category = "site"))).split("\r\n")[1]
        assertTrue(row.contains("2026-11-23T14:00:00+05:30"))
        assertTrue(row.contains("18.520400"))
        assertTrue(row.contains("Site"))
    }

    @Test fun geocodeParsers() {
        val p = GeocodeParse.parseNominatim(Json.parseToJsonElement("""{"display_name":"MG Road, Camp, Pune, Maharashtra, 411001, India","address":{"road":"MG Road","suburb":"Camp","city":"Pune","state":"Maharashtra","country":"India"}}"""), 18.5204, 73.8567)!!
        assertEquals("MG Road, Pune", p.label); assertEquals("Pune", p.city); assertEquals(PlaceSource.Nominatim, p.source); assertEquals(18.5204, p.forLatitude, 0.0)
        assertEquals("शिवाजी नगर, पुणे", GeocodeParse.parseNominatim(Json.parseToJsonElement("""{"display_name":"शिवाजी नगर, पुणे","address":{"suburb":"शिवाजी नगर","city":"पुणे"}}"""), 0.0, 0.0)?.label)
        assertNull(GeocodeParse.parseNominatim(Json.parseToJsonElement("""{"error":"Unable to geocode"}"""), 0.0, 0.0))
        assertEquals("FC Road, Pune", GeocodeParse.parseDevice(GeocodeParse.DeviceAddress(street = "FC Road", city = "Pune", region = "MH"), 0.0, 0.0)?.label)
        assertNull(GeocodeParse.parseDevice(GeocodeParse.DeviceAddress(), 0.0, 0.0))
    }

    @Test fun groupByDay() {
        val n = Instant.parse("2026-11-23T12:00:00.000Z")
        val list = listOf(
            cap(id = "a", capturedAt = "2026-11-23T08:00:00.000Z"),
            cap(id = "b", capturedAt = "2026-11-23T07:00:00.000Z", override = PlaceOverride("hidden", null, "x")),
            cap(id = "c", capturedAt = "2026-11-20T08:00:00.000Z", place = null),
        )
        val s = Captures.groupByDay(list, n, ZoneOffset.UTC, us)
        assertEquals(listOf(listOf("a", "b"), listOf("c")), s.map { sec -> sec.items.map { it.id } })
        assertEquals("MG Road, Pune · 2 items", s[0].subtitle)
        assertEquals("1 item", s[1].subtitle)
        assertEquals("Today", s[0].title)
        assertEquals("2026-11-23", Captures.groupByDay(listOf(cap(capturedAt = "2026-11-22T20:00:00.000Z")), n, ZoneOffset.UTC, us)[0].key)
        assertEquals(listOf(listOf(1, 2, 3), listOf(4, 5)), Captures.chunk(listOf(1, 2, 3, 4, 5), 3))
    }

    /* ---------- v1 additions ---------- */

    @Test fun fileNames() {
        assertEquals("Hinjewadi_2026-11-29_16-05-12.jpg", FileNames.forCapture("Hinjewadi, Pune", "2026-11-29T10:35:12.000Z", 330, MediaKind.Photo))
        assertEquals("MGRoad_2026-11-23_14-00-00.mp4", FileNames.forCapture("Near MG Road, Pune", "2026-11-23T08:30:00.000Z", 330, MediaKind.Video))
        assertEquals("GeoSnap", FileNames.shortPlace(null))
        assertEquals("GeoSnap", FileNames.shortPlace("शिवाजी नगर"))
        assertEquals("Sao Paulo".replace(" ", ""), FileNames.shortPlace("São Paulo, Brazil"))
    }

    @Test fun modelJsonMatchesV0() {
        val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
        val v0 = """{"schema":2,"id":"cap_1","kind":"photo","uri":"file:///a.jpg","stampedUri":null,"capturedAt":"2026-11-23T08:30:00.000Z","tzOffsetMinutes":330,"fix":{"latitude":18.5,"longitude":73.8,"accuracy":null,"altitude":null,"timestamp":"2026-11-23T08:30:00.000Z"},"fixStatus":"fresh","fixAgeMs":null,"place":null,"override":{"kind":"hidden","editedAt":"x"},"note":"","category":"site","albumAssetId":null}"""
        val c = json.decodeFromString(Capture.serializer(), v0)
        assertEquals(MediaKind.Photo, c.kind); assertEquals("hidden", c.override?.kind); assertEquals("site", c.category)
        assertEquals(PlaceKind.Hidden, describePlace(c).kind)
    }
}
