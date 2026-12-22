package com.geosnap.app.feature.onboarding

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.geosnap.app.LocalApp
import com.geosnap.app.R
import com.geosnap.app.Routes
import com.geosnap.app.core.design.Brand
import com.geosnap.app.core.design.Geo
import com.geosnap.app.core.design.GeoButton
import com.geosnap.app.core.design.GeoIcon
import com.geosnap.app.core.design.GeoIconView
import com.geosnap.app.core.design.Icons
import com.geosnap.app.core.design.LogoMark
import com.geosnap.app.core.design.Manrope
import com.geosnap.app.core.design.Radius
import com.geosnap.app.core.design.Motion
import com.geosnap.app.core.design.Sora
import com.geosnap.app.core.design.Space
import com.geosnap.app.core.logic.StampContent
import com.geosnap.app.core.logic.StampPoint
import com.geosnap.app.core.model.OverlayPosition
import com.geosnap.app.core.model.OverlayStyle
import com.geosnap.app.core.model.StartScreen
import com.geosnap.app.core.model.Weather
import com.geosnap.app.goHome
import kotlinx.coroutines.launch

private data class Page(val key: String, val title: String, val body: String)

private val PAGES = listOf(
    Page("stamp", "Every photo knows where it was taken.", "Address, coordinates, time and a map, stamped the moment you press the shutter."),
    Page("shoot", "Shoot first. Sort it out later.", "Shots save instantly, so you can take three and keep the best one. Notes are optional."),
    Page("access", "Choose how GeoSnap opens.", "Choose Photos or Camera, then review permissions. You can change these choices in Settings."),
)

data class Perm(val key: String, val title: String, val why: String, val icon: GeoIcon, val critical: Boolean, val manifest: List<String>)

val PERMISSIONS = listOf(
    Perm("camera", "Camera", "Take photos and videos.", Icons.camera, true, listOf(Manifest.permission.CAMERA)),
    Perm("location", "Location", "Stamp each shot with where it was taken. Used only while the camera is open.", Icons.pin, true, listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)),
    Perm("microphone", "Microphone", "Record sound with videos.", Icons.mic, false, listOf(Manifest.permission.RECORD_AUDIO)),
)

fun Context.granted(p: Perm) = p.manifest.any { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
fun Context.openAppSettings() = startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))

private val EXAMPLE = StampContent(
    title = "Hinjewadi Phase 1, Pune, Maharashtra, India",
    lines = listOf("Lat 18.591300° Long 73.738900°", "Today 10:42 AM GMT +05:30"),
    map = StampPoint(18.5913, 73.7389),
    weather = Weather(28, 62, 9, 1),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(nav: NavHostController) {
    val app = LocalApp.current
    val context = LocalContext.current
    val prefs by app.prefs.prefs.collectAsStateWithLifecycle()
    val pager = rememberPagerState { PAGES.size }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val last = pager.currentPage == PAGES.lastIndex

    val finish = { openPermissionsIfMissing: Boolean ->
        app.prefs.update { it.copy(onboardingComplete = true) }
        app.location.refreshPermission()
        val missing = PERMISSIONS.any { it.critical && !context.granted(it) }
        if (openPermissionsIfMissing && missing) nav.navigate(Routes.PERMISSIONS) { popUpTo(0) { inclusive = true } }
        else nav.goHome(openCamera = prefs.startScreen == StartScreen.Camera)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        busy = false
        app.location.onPermissionResult(r.filterKeys { it.contains("LOCATION") }.values.any { it } || context.granted(PERMISSIONS[1]))
        finish(true)
    }

    // The card is as tall as its words need (up to 64%); the picture gets everything that's left.
    val cardMax = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp * 0.64f
    Column(Modifier.fillMaxSize().background(Brand.Ink).safeDrawingPadding().testTag("onboarding-screen")) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Space.xl, vertical = Space.md), verticalAlignment = Alignment.CenterVertically) {
            LogoMark(30.dp)
            Spacer(Modifier.width(Space.sm))
            Text("GeoSnap", style = Geo.t.heading.copy(fontFamily = Sora, fontSize = 20.sp, letterSpacing = (-0.4).sp, color = Brand.Bone), modifier = Modifier.weight(1f).testTag("onboarding-brand"))
            Text("Skip", style = Geo.t.label.copy(color = Color(0xB3F2EFE9)), modifier = Modifier.clickable(enabled = !busy) { finish(false) }.padding(Space.sm).testTag("onboarding-skip"))
        }
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val art = minOf(maxHeight - 20.dp, maxWidth - Space.xl * 2, 380.dp).coerceAtLeast(0.dp)
            HorizontalPager(pager, Modifier.fillMaxSize()) { i ->
                Box(Modifier.fillMaxSize().padding(horizontal = Space.xl), contentAlignment = Alignment.Center) {
                    when (PAGES[i].key) {
                        "stamp" -> ExamplePhoto(Modifier.widthIn(max = 420.dp).fillMaxSize().padding(vertical = Space.sm))
                        "shoot" -> Image(painterResource(R.drawable.onboarding_capture), "Stack of instant photos", Modifier.size(art).softEdges())
                        else -> Image(painterResource(R.drawable.onboarding_permissions), "Phone with a map pin", Modifier.size(art).softEdges())
                    }
                }
            }
        }
        Column(
            Modifier.heightIn(max = cardMax).fillMaxWidth().padding(Space.md).clip(RoundedCornerShape(36.dp)).background(Color(0xFF18181B))
                .animateContentSize(Motion.sheet()).padding(Space.xl),
            verticalArrangement = Arrangement.spacedBy(Space.md, Alignment.Bottom),
        ) {
          Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            AnimatedContent(pager.currentPage, transitionSpec = { (slideInHorizontally { it / 4 } + fadeIn()) togetherWith fadeOut() }, label = "page") { i ->
                Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
                    Text(PAGES[i].title, style = Geo.t.display.copy(fontFamily = Sora, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-1.1).sp, color = Brand.Bone), modifier = Modifier.semantics { heading() })
                    Text(PAGES[i].body, style = Geo.t.body.copy(fontFamily = Manrope, fontSize = 16.sp, lineHeight = 23.sp, color = Color(0xA8F2EFE9)))
                }
            }
            if (last) {
                Text("Open GeoSnap to", style = Geo.t.overline.copy(color = Color(0xA8F2EFE9)))
                Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    StartChoice("Photos", Icons.gallery, prefs.startScreen == StartScreen.Photos, Modifier.weight(1f), "start-photos") { app.prefs.update { it.copy(startScreen = StartScreen.Photos, openCameraOnLaunch = false) } }
                    StartChoice("Camera", Icons.camera, prefs.startScreen == StartScreen.Camera, Modifier.weight(1f), "start-camera") { app.prefs.update { it.copy(startScreen = StartScreen.Camera, openCameraOnLaunch = true) } }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    PERMISSIONS.forEach { p ->
                        Row(Modifier.clip(RoundedCornerShape(50)).background(Color(0xFF232327)).padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            GeoIconView(p.icon, 15.dp, if (p.critical) Brand.SurveyYellow else Color(0xB3F2EFE9))
                            Text(p.title, style = Geo.t.label.copy(fontSize = 13.sp, color = Brand.Bone))
                        }
                    }
                }
            }
          }
            com.geosnap.app.core.design.BarText { Row(Modifier.fillMaxWidth().padding(top = Space.xs), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics { contentDescription = "Page ${pager.currentPage + 1} of ${PAGES.size}" }) {
                    PAGES.indices.forEach { i ->
                        val w by animateDpAsState(if (i == pager.currentPage) 24.dp else 8.dp, label = "dot")
                        Box(Modifier.size(w, 8.dp).clip(RoundedCornerShape(4.dp)).background(if (i == pager.currentPage) Brand.Coral else Color(0xFF3A3A41)).clickable { scope.launch { pager.animateScrollToPage(i) } })
                    }
                }
                if (last) GeoButton("Get started", {
                    busy = true
                    launcher.launch(PERMISSIONS.flatMap { it.manifest }.toTypedArray())
                }, arrow = true, loading = busy, modifier = Modifier.widthIn(min = 160.dp), testTag = "onboarding-enable-location")
                else GeoButton("Next", { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }, arrow = true, modifier = Modifier.widthIn(min = 160.dp), testTag = "onboarding-next")
            } }
        }
    }
}

/** The artwork's own background is a shade off the screen's; fading its rim hides the square it sits in. */
private fun Modifier.softEdges() = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val rim = arrayOf(0f to Color.Transparent, 0.07f to Color.Black, 0.93f to Color.Black, 1f to Color.Transparent)
    drawRect(Brush.horizontalGradient(*rim), blendMode = BlendMode.DstIn)
    drawRect(Brush.verticalGradient(*rim), blendMode = BlendMode.DstIn)
}

@Composable
private fun StartChoice(label: String, icon: GeoIcon, selected: Boolean, modifier: Modifier, tag: String, onClick: () -> Unit) {
    Row(
        modifier.heightIn(min = 52.dp).clip(RoundedCornerShape(Radius.lg)).background(if (selected) Brand.Bone else Color(0xFF232327))
            .border(1.dp, if (selected) Brand.Bone else Color(0xFF3A3A41), RoundedCornerShape(Radius.lg))
            .clickable(role = Role.RadioButton, onClick = onClick).padding(horizontal = Space.lg).testTag(tag)
            .semantics { stateDescription = if (selected) "Selected" else "" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.CenterHorizontally),
    ) {
        GeoIconView(icon, 18.dp, if (selected) Brand.Ink else Brand.Bone, filled = selected)
        Text(label, style = Geo.t.label.copy(color = if (selected) Brand.Ink else Brand.Bone))
    }
}

/** Example photo with the map-card stamp, drawn by the real renderer. */
@Composable
private fun ExamplePhoto(modifier: Modifier) {
    val app = LocalApp.current
    var tiles by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(Unit) { tiles = app.saver.renderer.loadTiles(app.http, 18.5913, 73.7389, com.geosnap.app.core.model.MapStyle.Standard) }
    Box(modifier.clip(RoundedCornerShape(Radius.xl)).background(Color(0xFF1D1D21))) {
        Image(painterResource(R.drawable.onboarding_hero), "Example photo of a workshop", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Canvas(Modifier.fillMaxSize().testTag("onboarding-stamp")) {
            drawIntoCanvas { app.saver.renderer.draw(it.nativeCanvas, size.width, size.height, EXAMPLE, OverlayStyle.Map, OverlayPosition.Left, tiles) }
        }
        Text("Example", style = Geo.t.label.copy(fontSize = 11.sp, color = Color.White), modifier = Modifier.padding(12.dp).clip(CircleShape).background(Color(0x8C000000)).padding(horizontal = 10.dp, vertical = 4.dp))
    }
}
