package com.geosnap.app.feature.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.geosnap.app.LocalApp
import com.geosnap.app.core.design.Brand
import com.geosnap.app.core.design.Geo
import com.geosnap.app.core.design.Space
import kotlinx.coroutines.delay

/** "Deleted · Undo", on top of whichever screen comes next. Goes away by itself; the item stays in Recently deleted. */
@Composable
fun UndoBar(modifier: Modifier = Modifier) {
    val app = LocalApp.current
    val ids by app.undo.collectAsStateWithLifecycle()
    // Keeps the wording steady while the bar slides away.
    var shown by remember { mutableIntStateOf(0) }
    LaunchedEffect(ids) {
        if (ids.isEmpty()) return@LaunchedEffect
        shown = ids.size
        delay(6_000)
        app.undo.compareAndSet(ids, emptySet())
    }
    AnimatedVisibility(ids.isNotEmpty(), modifier, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
        Row(
            Modifier.navigationBarsPadding().padding(horizontal = Space.lg).padding(bottom = 104.dp).widthIn(max = 480.dp).fillMaxWidth()
                .shadow(10.dp, RoundedCornerShape(18.dp)).clip(RoundedCornerShape(18.dp)).background(Color(0xFF2A2A2F))
                .heightIn(min = 52.dp).padding(start = Space.lg, end = Space.xs).testTag("undo-bar").semantics { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            Text(if (shown == 1) "Moved to Recently deleted" else "$shown moved to Recently deleted", style = Geo.t.label.copy(color = Color.White), modifier = Modifier.weight(1f))
            TextButton({ app.saver.restoreDeleted(ids); app.undo.value = emptySet() }, Modifier.testTag("undo-delete")) { Text("Undo", style = Geo.t.label.copy(color = Brand.SurveyYellow)) }
        }
    }
}
