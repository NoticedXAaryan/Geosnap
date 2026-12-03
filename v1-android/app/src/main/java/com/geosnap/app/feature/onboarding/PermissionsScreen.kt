package com.geosnap.app.feature.onboarding

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.geosnap.app.LocalApp
import com.geosnap.app.core.design.ButtonVariant
import com.geosnap.app.core.design.Geo
import com.geosnap.app.core.design.GeoButton
import com.geosnap.app.core.design.GeoIconView
import com.geosnap.app.core.design.Icons
import com.geosnap.app.core.design.Radius
import com.geosnap.app.core.design.Space
import com.geosnap.app.core.model.StartScreen
import com.geosnap.app.goHome

/** Second chance after onboarding, and Settings → Permissions. Refreshes when you come back from system settings. */
@Composable
fun PermissionsScreen(nav: NavHostController) {
    val app = LocalApp.current
    val context = LocalContext.current
    val c = Geo.c
    val t = Geo.t
    val prefs by app.prefs.prefs.collectAsStateWithLifecycle()
    var tick by remember { mutableIntStateOf(0) }
    val asked = remember { mutableStateMapOf<String, Boolean>() }
    var asking by remember { mutableStateOf<String?>(null) }
    val fromOnboarding = nav.previousBackStackEntry == null
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) { tick++; app.location.refreshPermission() } }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        asking?.let { asked[it] = true }
        asking = null
        tick++
        app.location.refreshPermission()
    }
    @Suppress("UNUSED_EXPRESSION") tick
    val status = PERMISSIONS.associate { it.key to context.granted(it) }
    val missing = PERMISSIONS.filter { it.critical && status[it.key] != true }
    val done = { if (fromOnboarding) nav.goHome(openCamera = prefs.startScreen == StartScreen.Camera) else nav.popBackStack() }

    Column(Modifier.fillMaxSize().background(c.background).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(Space.xl).testTag("permissions-screen"), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Text(if (missing.isNotEmpty()) "A couple more things" else "You're all set", style = t.display, modifier = Modifier.semantics { heading() })
            Text(
                if (missing.isNotEmpty()) "GeoSnap works best with these turned on. You can still continue without them and turn them on later in Settings."
                else "Everything GeoSnap needs is allowed. You can change this any time in Settings.",
                style = t.body.copy(color = c.textMuted),
            )
        }
        PERMISSIONS.forEach { p ->
            val ok = status[p.key] == true
            val activity = context as? Activity
            // Android stops showing the dialog after two refusals; then only Settings can turn it on.
            val blocked = !ok && asked[p.key] == true && activity != null && p.manifest.none { activity.shouldShowRequestPermissionRationale(it) }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.lg)).background(c.surface).border(1.5.dp, if (!ok && p.critical) c.primary else c.surface, RoundedCornerShape(Radius.lg)).padding(Space.lg).testTag("permission-${p.key}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(if (ok) c.primaryContainer else c.surfaceVariant), contentAlignment = Alignment.Center) {
                    GeoIconView(if (ok) Icons.check else p.icon, 22.dp, if (ok) c.onPrimaryContainer else c.text)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(p.title + if (p.critical) "" else "  · optional", style = t.label)
                    Text(p.why, style = t.caption)
                    Text(if (ok) "Allowed" else if (blocked) "Turned off in phone settings" else "Not allowed yet", style = t.caption.copy(color = if (ok) c.success else c.warning), modifier = Modifier.testTag("permission-${p.key}-status"))
                }
                if (!ok) GeoButton(
                    if (blocked) "Open settings" else "Allow",
                    { if (blocked) context.openAppSettings() else { asking = p.key; launcher.launch(p.manifest.toTypedArray()) } },
                    compact = true, variant = if (p.critical) ButtonVariant.Filled else ButtonVariant.Tonal, testTag = "permission-${p.key}-allow",
                )
            }
        }
        GeoButton(if (missing.isEmpty()) "Continue" else "Continue anyway", { done() }, arrow = true, variant = if (missing.isEmpty()) ButtonVariant.Filled else ButtonVariant.Outlined, modifier = Modifier.fillMaxWidth(), testTag = "permissions-continue")
    }
}
