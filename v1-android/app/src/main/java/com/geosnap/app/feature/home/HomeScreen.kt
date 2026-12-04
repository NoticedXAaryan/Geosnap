package com.geosnap.app.feature.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import com.geosnap.app.core.design.ProvideGlass
import com.geosnap.app.feature.gallery.PhotosScreen
import com.geosnap.app.feature.places.PlacesScreen
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.launch
import kotlin.math.hypot

/**
 * Photos · Places with the floating glass tab bar. One backdrop (the active screen's scrolling
 * content) feeds every glass surface on top of it. Opening the camera grows a dark disc from the
 * lens to fill the screen, then the camera fades in from it.
 */
@Composable
fun HomeScreen(nav: NavHostController, dayFilter: String?, placeFilter: String?) {
    val scope = rememberCoroutineScope()
    // Photos and Places sit side by side in a pager: swipe between them, or tap the bar.
    var savedPage by rememberSaveable { mutableStateOf(0) }
    val pager = androidx.compose.foundation.pager.rememberPagerState(initialPage = savedPage) { 2 }
    LaunchedEffect(pager.currentPage) { savedPage = pager.currentPage }
    val tab = if (pager.currentPage == 0) HomeTab.Photos else HomeTab.Places
    val haze = rememberHazeState()
    val disc = remember { Animatable(0f) }
    var discCentre by remember { mutableStateOf(Offset.Zero) }

    // Back on Places returns to Photos before leaving the app.
    BackHandler(enabled = tab != HomeTab.Photos) { scope.launch { pager.animateScrollToPage(0) } }
    // Reset the camera transition when we come back.
    LaunchedEffect(nav.currentBackStackEntry) { disc.snapTo(0f) }

    ProvideGlass(haze) {
        Box(Modifier.fillMaxSize()) {
            androidx.compose.foundation.pager.HorizontalPager(pager, Modifier.fillMaxSize(), key = { it }) { page ->
                if (page == 0) PhotosScreen(nav, dayFilter, placeFilter) else PlacesScreen(nav)
            }
            UpdateBanner(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 96.dp))
            GeoTabBar(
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
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 14.dp),
            )
            if (disc.value > 0f) {
                Canvas(Modifier.fillMaxSize()) {
                    val r = hypot(size.width, size.height) * disc.value * 1.05f
                    drawCircle(Color.Black, radius = r, center = discCentre)
                }
            }
        }
    }
}
