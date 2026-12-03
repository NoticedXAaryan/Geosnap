package com.geosnap.app.core.logic

import com.geosnap.app.core.model.Capture
import com.geosnap.app.core.model.Category
import com.geosnap.app.core.model.MediaKind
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
    )

    fun searchableText(c: Capture): String {
        val p = describePlace(c)
        return listOf(p.primary, p.secondary, c.note, c.category ?: "", c.place?.address ?: "").joinToString(" ").lowercase()
    }

    fun filter(list: List<Capture>, f: Filter): List<Capture> {
        val terms = f.query?.trim()?.lowercase()?.split(Regex("\\s+"))?.filter { it.isNotEmpty() }.orEmpty()
        return list.filter { c ->
            if (f.day != null && dayKey(c) != f.day) return@filter false
            if (f.place != null && placeAlbumName(c) != f.place) return@filter false
            if (f.kind != null && c.kind != f.kind) return@filter false
            when (val cat = f.category) {
                CategoryFilter.All -> Unit
                CategoryFilter.Uncategorized -> if (c.category != null) return@filter false
                is CategoryFilter.Only -> if (c.category != cat.category.key) return@filter false
            }
            if (terms.isNotEmpty()) {
                val text = searchableText(c)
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

    fun <T> chunk(list: List<T>, n: Int): List<List<T>> = list.chunked(n)

    /* ---------- Calendar ---------- */

    data class CalendarDay(val key: String, val day: Int, val count: Int, val cover: Capture?)
    data class CalendarMonth(val key: String, val title: String, val leading: Int, val days: List<CalendarDay>)
    data class MonthRange(val from: String, val to: String)

    private fun addMonths(key: String, n: Long) = YearMonth.parse(key).plusMonths(n).toString()

    /** 12 months back (or the first capture, if older) to 3 months ahead. */
    fun monthRange(list: List<Capture>, now: Instant = Instant.now()): MonthRange {
        val current = now.toString().take(7)
        var from = addMonths(current, -12)
        for (c in list) {
            val k = dayKey(c).take(7)
            if (k < from) from = k
        }
        return MonthRange(from, addMonths(current, 3))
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
}
