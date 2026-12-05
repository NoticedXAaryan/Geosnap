package com.geosnap.app

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.geosnap.app.core.design.Geo
import com.geosnap.app.core.design.GeoSnapTheme
import com.geosnap.app.core.design.Motion
import com.geosnap.app.core.model.Appearance
import com.geosnap.app.core.model.StartScreen
import com.geosnap.app.feature.calendar.CalendarScreen
import com.geosnap.app.feature.camera.CameraScreen
import com.geosnap.app.feature.home.HomeScreen
import com.geosnap.app.feature.onboarding.OnboardingScreen
import com.geosnap.app.feature.onboarding.PermissionsScreen
import com.geosnap.app.feature.settings.SettingsScreen
import com.geosnap.app.feature.settings.SupportScreen
import com.geosnap.app.feature.viewer.ViewerScreen
import com.geosnap.app.core.design.Appearance as ThemeAppearance

val LocalApp = staticCompositionLocalOf<AppContainer> { error("No AppContainer") }

object Routes {
    const val HOME = "home"
    const val HOME_PATTERN = "home?day={day}&place={place}"
    const val CAMERA = "camera"
    const val VIEWER = "media/{id}"
    const val SETTINGS = "settings"
    const val SUPPORT = "support"
    const val CALENDAR = "calendar"
    const val ONBOARDING = "onboarding"
    const val PERMISSIONS = "permissions"
    fun viewer(id: String) = "media/$id"
    fun home(day: String? = null, place: String? = null) = buildString {
        append("home")
        val q = listOfNotNull(day?.let { "day=$it" }, place?.let { "place=${android.net.Uri.encode(it)}" })
        if (q.isNotEmpty()) append("?").append(q.joinToString("&"))
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun GeoSnapApp(app: AppContainer) {
    LaunchedEffect(app) { app.updates.check() }
    val prefs by app.prefs.prefs.collectAsStateWithLifecycle()
    val appearance = when (prefs.appearance) { Appearance.System -> ThemeAppearance.System; Appearance.Light -> ThemeAppearance.Light; Appearance.Dark -> ThemeAppearance.Dark }
    androidx.compose.runtime.CompositionLocalProvider(LocalApp provides app) {
        GeoSnapTheme(appearance) {
            val nav = rememberNavController()
            // Decided once per launch: first run goes to onboarding; otherwise the screen the user chose.
            val start = remember { if (prefs.onboardingComplete) Routes.HOME_PATTERN else Routes.ONBOARDING }
            val openCamera = remember { prefs.onboardingComplete && (prefs.startScreen == StartScreen.Camera || prefs.openCameraOnLaunch) }
            LaunchedEffect(Unit) { if (openCamera) nav.navigate(Routes.CAMERA) }
            Box(Modifier.fillMaxSize().background(Geo.c.background).semantics { testTagsAsResourceId = true }) {
                AppNavHost(nav, start)
            }
        }
    }
}

@Composable
private fun AppNavHost(nav: NavHostController, start: String) {
    val push = tween<androidx.compose.ui.unit.IntOffset>(Motion.SCREEN, easing = Motion.EaseInOut)
    NavHost(
        navController = nav,
        startDestination = start,
        enterTransition = { slideInHorizontally(push) { it } + fadeIn(tween(Motion.SCREEN)) },
        exitTransition = { slideOutHorizontally(push) { -it / 4 } + fadeOut(tween(Motion.SCREEN)) },
        popEnterTransition = { slideInHorizontally(push) { -it / 4 } + fadeIn(tween(Motion.SCREEN)) },
        popExitTransition = { slideOutHorizontally(push) { it } + fadeOut(tween(Motion.SCREEN)) },
    ) {
        composable(
            Routes.HOME_PATTERN,
            arguments = listOf(
                navArgument("day") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("place") { type = NavType.StringType; nullable = true; defaultValue = null },
            ),
            enterTransition = { fadeIn(tween(260)) },
            popEnterTransition = { fadeIn(tween(260)) },
        ) { entry ->
            HomeScreen(
                nav = nav,
                dayFilter = entry.arguments?.getString("day"),
                placeFilter = entry.arguments?.getString("place"),
            )
        }
        composable(
            Routes.CAMERA,
            enterTransition = { fadeIn(tween(260)) },
            exitTransition = { fadeOut(tween(220)) },
            popEnterTransition = { fadeIn(tween(260)) },
            popExitTransition = { fadeOut(tween(220)) },
        ) { CameraScreen(nav) }
        composable(
            Routes.VIEWER,
            arguments = listOf(navArgument("id") { type = NavType.StringType }),
            enterTransition = { fadeIn(tween(Motion.COMPONENT)) },
            popExitTransition = { fadeOut(tween(Motion.COMPONENT)) },
        ) { entry -> ViewerScreen(nav, entry.arguments?.getString("id").orEmpty()) }
        composable(Routes.SETTINGS) { SettingsScreen(nav) }
        composable("${Routes.SETTINGS}/{page}") { e ->
            val page = com.geosnap.app.feature.settings.SettingsPage.of(e.arguments?.getString("page"))
            if (page != null) com.geosnap.app.feature.settings.SettingsPageScreen(nav, page) else SettingsScreen(nav)
        }
        composable(Routes.SUPPORT) { SupportScreen(nav) }
        composable(
            Routes.CALENDAR,
            enterTransition = { slideInVertically(tween(Motion.SCREEN, easing = Motion.EaseOut)) { it } },
            popExitTransition = { slideOutVertically(tween(Motion.SCREEN, easing = Motion.EaseInOut)) { it } },
        ) { CalendarScreen(nav) }
        composable(Routes.ONBOARDING, enterTransition = { fadeIn() }, exitTransition = { fadeOut() }) { OnboardingScreen(nav) }
        composable(Routes.PERMISSIONS) { PermissionsScreen(nav) }
    }
}

/** Leave onboarding/permissions for the home screen (and open the camera first if the user chose that). */
fun NavHostController.goHome(openCamera: Boolean) {
    navigate(Routes.HOME) { popUpTo(0) { inclusive = true } }
    if (openCamera) navigate(Routes.CAMERA)
}
