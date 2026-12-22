package com.geosnap.app.core.logic

import com.geosnap.app.core.model.Capture
import com.geosnap.app.core.model.Category
import com.geosnap.app.core.model.MediaKind
import com.geosnap.app.core.model.Trip
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.random.Random

/** Port of v0 lib/captures.ts: ids, filters, day sections, calendar, place albums. */
object Captures {
    fun newId(now: Long = System.currentTimeMillis()): String {
        val rnd = buildString { repeat(6) { append("0123456789abcdefghijklmnopqrstuvwxyz"[Random.nextInt(36)]) } }
        return "cap_${now.toString(36)}_$rnd"
    }

    /** Keep valid records, drop duplicates and ones without a file, newest first. */
    fun normalize(list: List<Capture>): List<Capture> {
        val seen = HashSet<String>()
        return list.filter { it.uri.isNotEmpty() && seen.add(it.id) }.sortedByDescending { it.capturedAt }
    }

    /** Days a deleted capture can still be brought back. */
    const val TRASH_DAYS = 30L

    fun trashDaysLeft(c: Capture, now: Instant = Instant.now()): Long {
        val at = c.deletedAt?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return TRASH_DAYS
        return (TRASH_DAYS - java.time.Duration.between(at, now).toDays()).coerceIn(0, TRASH_DAYS)
    }

    fun expiredTrash(trash: List<Capture>, now: Instant = Instant.now()): Set<String> =
        trash.filter { it.deletedAt != null && trashDaysLeft(it, now) == 0L }.map { it.id }.toSet()

    fun dayKey(c: Capture) = captureDayKey(c.capturedAt, c.tzOffsetMinutes)

    /* ---------- Filters ---------- */

    sealed interface CategoryFilter {
        data object All : CategoryFilter
        data object Uncategorized : CategoryFilter
        data class Only(val category: Category) : CategoryFilter
    }

    data class Filter(
        val query: String? = null,
        val day: String? = null,
        val place: String? = null,
        val category: CategoryFilter = CategoryFilter.All,
        val kind: MediaKind? = null,
        val favorites: Boolean = false,
        /** Null: any trip. Empty: not in a trip. */
        val trip: String? = null,
    )

    private val searchDate = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.ENGLISH)

    /** Everything a person might type to find this capture: place, note, category, trip and date ("december", "2026"). */
    fun searchableText(c: Capture, tripTitle: String? = null): String {
        val p = describePlace(c)
        val address = if (p.kind == PlaceKind.Hidden) "" else c.place?.address.orEmpty()
        val date = runCatching { searchDate.format(LocalDate.parse(dayKey(c))) }.getOrDefault("")
        return listOf(p.primary, p.secondary, c.note, c.category.orEmpty(), address, tripTitle.orEmpty(), date).joinToString(" ").lowercase()
    }

    fun filter(list: List<Capture>, f: Filter, tripTitles: Map<String, String> = emptyMap()): List<Capture> {
        val terms = f.query?.trim()?.lowercase()?.split(Regex("\\s+"))?.filter { it.isNotEmpty() }.orEmpty()
        return list.filter { c ->
            if (f.day != null && dayKey(c) != f.day) return@filter false
            if (f.place != null && placeAlbumName(c) != f.place) return@filter false
            if (f.kind != null && c.kind != f.kind) return@filter false
            if (f.favorites && !c.favorite) return@filter false
            if (f.trip != null && c.tripId.orEmpty() != f.trip) return@filter false
            when (val cat = f.category) {
                CategoryFilter.All -> Unit
                CategoryFilter.Uncategorized -> if (c.category != null) return@filter false
                is CategoryFilter.Only -> if (c.category != cat.category.key) return@filter false
            }
            if (terms.isNotEmpty()) {
                val text = searchableText(c, c.tripId?.let { tripTitles[it] })
                terms.all { text.contains(it) }
            } else true
        }
    }

    /* ---------- Day sections ---------- */

    data class DaySection(val key: String, val title: String, val subtitle: String, val items: List<Capture>)

    private fun placeWord(c: Capture): String? {
        val p = describePlace(c)
        return when (p.kind) {
            PlaceKind.Hidden, PlaceKind.None, PlaceKind.Coordinates -> null
            PlaceKind.Edited -> p.primary
            else -> c.place?.city ?: c.place?.label
        }
    }

    fun groupByDay(list: List<Capture>, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.getDefault()): List<DaySection> {
        val today = now.atZone(zone).toLocalDate()
        val todayKey = today.toString()
        val yesterdayKey = today.minusDays(1).toString()
        val map = LinkedHashMap<String, MutableList<Capture>>()
        for (c in list) map.getOrPut(dayKey(c)) { mutableListOf() }.add(c)
        val fmtSame = DateTimeFormatter.ofPattern("EEE, d MMM", locale)
        val fmtOther = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", locale)
        return map.map { (key, items) ->
            val title = when (key) {
                todayKey -> "Today"
                yesterdayKey -> "Yesterday"
                else -> {
                    val d = LocalDate.parse(key)
                    if (d.year == today.year) fmtSame.format(d) else fmtOther.format(d)
                }
            }
            val counts = LinkedHashMap<String, Int>()
            for (c in items) placeWord(c)?.let { counts[it] = (counts[it] ?: 0) + 1 }
            val top = counts.entries.maxByOrNull { it.value }?.key
            val n = "${items.size} ${if (items.size == 1) "item" else "items"}"
            DaySection(key, title, if (top != null) "$top · $n" else n, items)
        }
    }

    /**
     * How wide each of a day's [n] photos is, in sixths of the screen, so every row is full: a lone photo gets
     * the whole width, a pair shares it, and longer days settle into thirds after one or two rows of halves.
     */
    fun mosaicSpans(n: Int): List<Int> {
        val halves = when { n == 1 -> return listOf(6); n % 3 == 0 -> 0; n % 3 == 1 -> 4; else -> 2 }
        return List(n) { if (it < halves) 3 else 2 }
    }

    fun <T> chunk(list: List<T>, n: Int): List<List<T>> = list.chunked(n)

    /* ---------- Calendar ---------- */

    data class CalendarDay(val key: String, val day: Int, val count: Int, val cover: Capture?)
    data class CalendarMonth(val key: String, val title: String, val leading: Int, val days: List<CalendarDay>)
    data class MonthRange(val from: String, val to: String)

    private fun addMonths(key: String, n: Long) = YearMonth.parse(key).plusMonths(n).toString()

    /** From the first capture to this month, or a later one if the phone's clock once ran ahead. */
    fun monthRange(list: List<Capture>, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): MonthRange {
        val current = YearMonth.from(now.atZone(zone)).toString()
        var from = current
        var to = current
        for (c in list) {
            val k = dayKey(c).take(7)
            if (k < from) from = k
            if (k > to) to = k
        }
        return MonthRange(from, to)
    }

    /** Without a range: months with captures, newest first. With one: every month oldest first. Weeks start Monday. */
    fun buildCalendar(list: List<Capture>, range: MonthRange? = null, locale: Locale = Locale.getDefault()): List<CalendarMonth> {
        val byDay = HashMap<String, MutableList<Capture>>()
        for (c in list) byDay.getOrPut(dayKey(c)) { mutableListOf() }.add(c)
        val months: List<String> = if (range != null) {
            buildList {
                var k = range.from
                while (k <= range.to && size < 600) { add(k); k = addMonths(k, 1) }
            }
        } else byDay.keys.map { it.take(7) }.distinct().sortedDescending()
        return months.map { mk ->
            val ym = YearMonth.parse(mk)
            val leading = ym.atDay(1).dayOfWeek.value - DayOfWeek.MONDAY.value
            val days = (1..ym.lengthOfMonth()).map { d ->
                val key = "$mk-${d.toString().padStart(2, '0')}"
                val items = byDay[key].orEmpty().sortedByDescending { it.capturedAt }
                CalendarDay(key, d, items.size, items.firstOrNull { it.kind == MediaKind.Photo } ?: items.firstOrNull())
            }
            val title = "${ym.month.getDisplayName(TextStyle.FULL_STANDALONE, locale)} ${ym.year}"
            CalendarMonth(mk, title, leading, days)
        }
    }

    /* ---------- Places as albums ---------- */

    data class PlaceAlbum(val name: String, val items: List<Capture>, val cover: Capture?, val from: String, val to: String)

    /** The name the user gave, else the city, else the place label. */
    fun placeAlbumName(c: Capture): String {
        val d = describePlace(c)
        if (d.kind == PlaceKind.Edited) return d.primary
        return c.place?.city ?: c.place?.label ?: "Unnamed spot"
    }

    fun groupByPlace(list: List<Capture>): List<PlaceAlbum> {
        val map = LinkedHashMap<String, MutableList<Capture>>()
        for (c in list) {
            val d = describePlace(c)
            if (!d.locationVisible && d.kind != PlaceKind.None) continue
            map.getOrPut(placeAlbumName(c)) { mutableListOf() }.add(c)
        }
        return map.map { (name, items) ->
            val sorted = items.sortedByDescending { it.capturedAt }
            PlaceAlbum(name, sorted, sorted.firstOrNull { it.kind == MediaKind.Photo } ?: sorted.first(), sorted.last().capturedAt, sorted.first().capturedAt)
        }.sortedWith(compareByDescending<PlaceAlbum> { it.items.size }.thenByDescending { it.to })
    }

    /* ---------- Trips ---------- */

    data class TripSummary(
        val trip: Trip, val items: List<Capture>, val cover: Capture?,
        /** Straight-line distance between consecutive visible locations. A lower bound on the route travelled. */
        val distanceM: Double,
        val places: Int,
    )

    /** One summary per trip, most recently used first; trips without photos come last, in creation order. */
    fun summarizeTrips(trips: List<Trip>, list: List<Capture>): List<TripSummary> {
        val byTrip = list.filter { it.tripId != null }.groupBy { it.tripId }
        return trips.map { trip ->
            val items = byTrip[trip.id].orEmpty().sortedByDescending { it.capturedAt }
            val located = items.filter { it.fix != null && describePlace(it).locationVisible }
            val distance = located.zipWithNext { a, b -> Geo.haversineMeters(a.fix!!.latitude, a.fix.longitude, b.fix!!.latitude, b.fix.longitude) }.sum()
            TripSummary(trip, items, items.firstOrNull { it.kind == MediaKind.Photo } ?: items.firstOrNull(), distance, located.map(::placeAlbumName).distinct().size)
        }.sortedByDescending { it.items.firstOrNull()?.capturedAt.orEmpty() }
    }
}
