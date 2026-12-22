package com.geosnap.app.feature.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import coil3.compose.AsyncImage
import com.geosnap.app.LocalApp
import com.geosnap.app.Routes
import com.geosnap.app.core.data.CaptureRepository
import com.geosnap.app.core.design.ButtonVariant
import com.geosnap.app.core.design.Geo
import com.geosnap.app.core.design.GeoButton
import com.geosnap.app.core.design.GeoIconButton
import com.geosnap.app.core.design.IconButtonVariant
import com.geosnap.app.core.design.Icons
import com.geosnap.app.core.design.Manrope
import com.geosnap.app.core.design.Radius
import com.geosnap.app.core.design.Space
import com.geosnap.app.core.logic.Captures
import com.geosnap.app.core.model.MediaKind
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

private val WEEKDAYS = listOf("M", "T", "W", "T", "F", "S", "S")
private val GAP = 6.dp

/** Calendar: from your first photo to this month; days with captures show their photo. Opens on this month. */
@Composable
fun CalendarScreen(nav: NavHostController) {
    val app = LocalApp.current
    val c = Geo.c
    val t = Geo.t
    val captures by app.captures.captures.collectAsStateWithLifecycle()
    val today = LocalDate.now()
    val todayKey = today.toString()
    val currentKey = YearMonth.now().toString()
    val months = remember(captures) { Captures.buildCalendar(captures, Captures.monthRange(captures)) }
    val start = remember(months) { months.indexOfFirst { it.key == currentKey }.coerceAtLeast(0) }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = start)
    val scope = rememberCoroutineScope()
    val away by remember { derivedStateOf { list.layoutInfo.visibleItemsInfo.let { v -> v.isNotEmpty() && v.none { it.key == currentKey } } } }
    val close: () -> Unit = { if (!nav.popBackStack()) nav.navigate(Routes.HOME) }

    Column(Modifier.fillMaxSize().background(c.background).safeDrawingPadding().testTag("calendar-screen")) {
        Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = Space.lg, vertical = Space.sm), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Calendar", style = t.display, modifier = Modifier.semantics { heading() })
                Text(if (captures.isNotEmpty()) "Tap a day with a photo to open it" else "Days you shoot on light up here", style = t.caption)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.CenterVertically) {
                if (away) GeoButton("Today", { scope.launch { list.animateScrollToItem(start) } }, variant = ButtonVariant.Tonal, compact = true, testTag = "calendar-today")
                GeoIconButton(Icons.close, "Close calendar", close, variant = IconButtonVariant.Raised, testTag = "calendar-close")
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            val contentW = minOf(maxWidth, 640.dp) - Space.lg * 2
            val cell = (contentW - GAP * 6) / 7
            Column(Modifier.widthIn(max = contentW + Space.lg * 2).padding(horizontal = Space.lg)) {
                Row(Modifier.padding(bottom = Space.sm), horizontalArrangement = Arrangement.spacedBy(GAP)) {
                    WEEKDAYS.forEachIndexed { i, w -> Text(w, style = t.overline.copy(color = if (i >= 5) c.textFaint else c.textMuted), textAlign = TextAlign.Center, modifier = Modifier.size(cell, 18.dp)) }
                }
                LazyColumn(state = list, contentPadding = PaddingValues(bottom = Space.xxl)) {
                    items(months, key = { it.key }) { m ->
                        Column(Modifier.padding(bottom = 28.dp).testTag("calendar-month-${m.key}")) {
                            val n = remember(m) { m.days.sumOf { it.count } }
                            Row(Modifier.fillMaxWidth().heightIn(min = 30.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(m.title, style = t.heading.copy(color = if (m.key == currentKey) c.highlight else c.text), modifier = Modifier.weight(1f))
                                if (n > 0) Text("$n ${if (n == 1) "item" else "items"}", style = t.caption)
                            }
                            Spacer(Modifier.height(Space.sm))
                            val cells: List<Captures.CalendarDay?> = List(m.leading) { null } + m.days
                            cells.chunked(7).forEach { row ->
                                Row(Modifier.padding(bottom = GAP), horizontalArrangement = Arrangement.spacedBy(GAP)) {
                                    row.forEach { d ->
                                        if (d == null) Spacer(Modifier.size(cell))
                                        else DayCell(d, cell, isToday = d.key == todayKey, future = d.key > todayKey, monthTitle = m.title) {
                                            nav.navigate(Routes.home(day = d.key)) { popUpTo(Routes.HOME_PATTERN) { inclusive = true } }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(d: Captures.CalendarDay, cell: androidx.compose.ui.unit.Dp, isToday: Boolean, future: Boolean, monthTitle: String, onOpen: () -> Unit) {
    val c = Geo.c
    val shape = RoundedCornerShape(Radius.md)
    Box(
        Modifier.size(cell).clip(shape)
            .background(if (d.count > 0) c.surfaceVariant else if (future) Color.Transparent else c.surface)
            .then(if (isToday) Modifier.border(2.dp, c.highlight, shape) else if (future) Modifier.border(1.dp, c.border, shape) else Modifier)
            .clickable(enabled = d.count > 0, onClick = onOpen)
            .testTag("calendar-day-${d.key}")
            .semantics { contentDescription = "$monthTitle ${d.day}: ${if (d.count > 0) "${d.count} ${if (d.count == 1) "capture" else "captures"}" else "nothing"}" },
        contentAlignment = if (d.count > 0) Alignment.BottomCenter else Alignment.Center,
    ) {
        val cover = d.cover
        val f = cover?.let { it.thumbUri ?: if (it.kind == MediaKind.Photo) it.uri else null }?.let { CaptureRepository.fileOf(it) }
        if (f != null) AsyncImage(f, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Text(
            "${d.day}",
            style = Geo.t.body.copy(
                fontFamily = Manrope,
                fontWeight = if (d.count > 0 || isToday) FontWeight.SemiBold else FontWeight.Normal,
                fontSize = 12.5.sp,
                color = if (d.count > 0) Color.White else if (isToday) c.highlight else c.textFaint,
                shadow = if (d.count > 0) Shadow(Color(0xD9000000), blurRadius = 6f) else null,
            ),
            modifier = Modifier.padding(bottom = if (d.count > 0) 3.dp else 0.dp),
        )
    }
}
