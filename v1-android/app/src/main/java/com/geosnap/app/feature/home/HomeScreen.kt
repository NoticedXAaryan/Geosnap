package com.geosnap.app.feature.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.geosnap.app.Routes
import com.geosnap.app.core.design.Motion
import com.geosnap.app.feature.gallery.PhotosScreen
import com.geosnap.app.feature.places.PlacesScreen
import kotlinx.coroutines.launch
import kotlin.math.hypot

/**
 * Photos · Places with the floating tab bar. Opening the camera grows a dark disc from the
 * lens to fill the screen, then the camera fades in from it.
 */
@Composable
fun HomeScreen(nav: NavHostController, dayFilter: String?, placeFilter: String?, tripFilter: String?) {
    val scope = rememberCoroutineScope()
    // Photos and Places sit side by side in a pager: swipe between them, or tap the bar.
    var savedPage by rememberSaveable { mutableStateOf(0) }
    val pager = androidx.compose.foundation.pager.rememberPagerState(initialPage = savedPage) { 2 }
    LaunchedEffect(pager.currentPage) { savedPage = pager.currentPage }
    val tab = if (pager.currentPage == 0) HomeTab.Photos else HomeTab.Places
    val disc = remember { Animatable(0f) }
    var discCentre by remember { mutableStateOf(Offset.Zero) }
    // While photos are being selected their action bar takes the tab bar's place.
    var selecting by remember { mutableStateOf(false) }

    // Back on Places returns to Photos before leaving the app.
    BackHandler(enabled = tab != HomeTab.Photos) { scope.launch { pager.animateScrollToPage(0) } }
    // Reset the camera transition when we come back.
    LaunchedEffect(nav.currentBackStackEntry) { disc.snapTo(0f) }

    Box(Modifier.fillMaxSize()) {
        androidx.compose.foundation.pager.HorizontalPager(pager, Modifier.fillMaxSize(), key = { it }, userScrollEnabled = !selecting) { page ->
            if (page == 0) PhotosScreen(nav, dayFilter, placeFilter, tripFilter, onSelecting = { selecting = it }) else PlacesScreen(nav)
        }
        UpdateDialog()
        androidx.compose.animation.AnimatedVisibility(
            !selecting, Modifier.align(Alignment.BottomCenter),
            enter = androidx.compose.animation.slideInVertically { it } + fadeIn(), exit = androidx.compose.animation.slideOutVertically { it } + fadeOut(),
        ) { GeoTabBar(
            position = pager.currentPage + pager.currentPageOffsetFraction,
            onTab = { t -> scope.launch { pager.animateScrollToPage(if (t == HomeTab.Photos) 0 else 1) } },
            onCamera = { centre ->
                discCentre = centre
                scope.launch {
                    disc.snapTo(0.02f)
                    disc.animateTo(1f, tween(Motion.SCREEN, easing = Motion.EaseInOut))
                    nav.navigate(Routes.CAMERA) { launchSingleTop = true }
                }
            },
            // Room above for the raised lens, which this animation would otherwise clip.
            modifier = Modifier.navigationBarsPadding().padding(top = 24.dp, bottom = 14.dp),
        ) }
        if (disc.value > 0f) {
            Canvas(Modifier.fillMaxSize()) {
                val r = hypot(size.width, size.height) * disc.value * 1.05f
                drawCircle(Color.Black, radius = r, center = discCentre)
            }
        }
    }
}
