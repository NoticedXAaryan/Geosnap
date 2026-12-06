package com.geosnap.app

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.crossfade
import coil3.video.VideoFrameDecoder
import com.geosnap.app.core.data.CaptureRepository
import com.geosnap.app.core.data.PreferencesRepository
import com.geosnap.app.core.geo.Http
import com.geosnap.app.core.geo.PlaceLookup
import com.geosnap.app.core.geo.WeatherClient
import com.geosnap.app.core.location.LocationRepository
import com.geosnap.app.core.logic.Tiles
import com.geosnap.app.core.media.CaptureSaver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration
import java.io.File

/** Manual dependency container: one instance of each service for the whole app. */
class AppContainer(app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val http = Http(app)
    val updates = com.geosnap.app.core.data.AndroidUpdates(http)
    val prefs = PreferencesRepository(app, scope)
    val captures = CaptureRepository(app, scope)
    val placeLookup = PlaceLookup(app, http)
    val weather = WeatherClient(http)
    val location = LocationRepository(app, scope, placeLookup)
    val saver = CaptureSaver(app, scope, captures, prefs, location, weather, http)
    val logos = com.geosnap.app.core.media.LogoStore(app).also { store ->
        scope.launch { saver.renderer.logo = store.load() }
    }
}

class GeoSnapApplication : Application(), SingletonImageLoader.Factory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        Configuration.getInstance().apply {
            userAgentValue = Tiles.USER_AGENT
            osmdroidBasePath = File(cacheDir, "osmdroid")
            osmdroidTileCache = File(cacheDir, "osmdroid/tiles")
            tileFileSystemCacheMaxBytes = 120L * 1024 * 1024
        }
        container = AppContainer(this)
        container.saver.resumePending()
        // Warm up CameraX while the home screen draws, so opening the camera only has to bind.
        androidx.camera.lifecycle.ProcessCameraProvider.getInstance(this)
    }

    /** Thumbnails fade in instead of popping; video files decode a poster frame. */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .crossfade(180)
            .components { add(VideoFrameDecoder.Factory()) }
            .build()
}
