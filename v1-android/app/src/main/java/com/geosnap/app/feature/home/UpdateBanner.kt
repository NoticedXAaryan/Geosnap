package com.geosnap.app.feature.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.geosnap.app.LocalApp
import com.geosnap.app.core.data.UpdateProgress
import com.geosnap.app.core.design.ButtonVariant
import com.geosnap.app.core.design.Geo
import com.geosnap.app.core.design.GeoButton
import com.geosnap.app.core.design.GeoIconButton
import com.geosnap.app.core.design.Icons
import com.geosnap.app.core.design.Space
import kotlinx.coroutines.launch

/** Slim card above the tab bar when a newer GeoSnap is out: one tap downloads and installs it. */
@Composable
fun UpdateBanner(modifier: Modifier = Modifier) {
    val app = LocalApp.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val release by app.updates.available.collectAsStateWithLifecycle()
    val progress by app.updates.progress.collectAsStateWithLifecycle()
    var dismissed by rememberSaveable { mutableStateOf<String?>(null) }
    val r = release
    AnimatedVisibility(r != null && dismissed != r.versionName, modifier, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
        if (r == null) return@AnimatedVisibility
        Column(
            Modifier.padding(horizontal = Space.lg).fillMaxWidth().shadow(10.dp, RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp))
                .background(Geo.c.surface).padding(start = Space.lg, end = Space.xs, top = Space.xs, bottom = Space.xs).testTag("update-banner"),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                Column(Modifier.weight(1f)) {
                    Text("GeoSnap ${r.versionName} is ready", style = Geo.t.label)
                    Text(
                        when (val p = progress) {
                            is UpdateProgress.Downloading -> p.fraction?.let { "Downloading… ${(it * 100).toInt()}%" } ?: "Downloading…"
                            UpdateProgress.Installing -> "Opening installer…"
                            is UpdateProgress.Failed -> p.message
                            UpdateProgress.Idle -> "Your photos and trips stay as they are."
                        },
                        style = Geo.t.caption,
                    )
                }
                if (progress !is UpdateProgress.Downloading) {
                    GeoButton("Update", { app.updates.clearError(); scope.launch { app.updates.downloadAndInstall(context, r) } }, compact = true, variant = ButtonVariant.Filled, testTag = "update-now")
                    GeoIconButton(Icons.close, "Not now", { dismissed = r.versionName }, size = 36.dp, testTag = "update-dismiss")
                }
            }
            val p = progress
            if (p is UpdateProgress.Downloading) {
                val f = p.fraction
                if (f != null) LinearProgressIndicator({ f }, Modifier.fillMaxWidth().padding(end = Space.md).height(3.dp), color = Geo.c.highlight, trackColor = Color(0x22000000))
                else LinearProgressIndicator(Modifier.fillMaxWidth().padding(end = Space.md).height(3.dp), color = Geo.c.highlight, trackColor = Color(0x22000000))
            }
        }
    }
}
