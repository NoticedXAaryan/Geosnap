package com.geosnap.app.feature.camera

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Rational
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import coil3.compose.AsyncImage
import com.geosnap.app.LocalApp
import com.geosnap.app.R
import com.geosnap.app.Routes
import com.geosnap.app.core.data.CaptureRepository
import com.geosnap.app.core.design.Brand
import com.geosnap.app.core.design.ButtonVariant
import com.geosnap.app.core.design.CameraColors
import com.geosnap.app.core.design.EmptyState
import com.geosnap.app.core.design.Geo
import com.geosnap.app.core.design.GeoButton
import com.geosnap.app.core.design.GeoIcon
import com.geosnap.app.core.design.GeoIconButton
import com.geosnap.app.core.design.GeoIconView
import com.geosnap.app.core.design.GeoSheet
import com.geosnap.app.core.design.IconButtonVariant
import com.geosnap.app.core.design.Icons
import com.geosnap.app.core.design.Manrope
import com.geosnap.app.core.design.Motion
import com.geosnap.app.core.design.Radius
import com.geosnap.app.core.design.Sora
import com.geosnap.app.core.design.Space
import com.geosnap.app.core.design.SpaceMono
import com.geosnap.app.core.design.springPress
import com.geosnap.app.core.logic.Captures
import com.geosnap.app.core.logic.ChipStatus
import com.geosnap.app.core.logic.FixRules
import com.geosnap.app.core.logic.Geo as GeoMath
import com.geosnap.app.core.logic.PermissionState
import com.geosnap.app.core.logic.StampInput
import com.geosnap.app.core.logic.StampOptions
import com.geosnap.app.core.logic.Tiles
import com.geosnap.app.core.logic.buildCameraChip
import com.geosnap.app.core.logic.buildStamp
import com.geosnap.app.core.logic.describePlace
import com.geosnap.app.core.logic.snapshotAtShutter
import com.geosnap.app.core.media.CaptureSaver
import com.geosnap.app.core.model.CameraAspect
import com.geosnap.app.core.model.CaptureMode
import com.geosnap.app.core.model.FlashMode
import com.geosnap.app.core.model.MediaKind
import com.geosnap.app.core.model.OverlayStyle
import com.geosnap.app.core.model.PhotoQuality
import com.geosnap.app.core.model.Stabilization
import com.geosnap.app.core.model.VideoQuality
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

private val TOP_H = 118.dp
private val BOTTOM_H = 236.dp

private fun dotColor(s: ChipStatus) = when (s) {
    ChipStatus.Ready -> Brand.Fern
    ChipStatus.Near, ChipStatus.Coords -> Color(0xFFF2E6B8)
    ChipStatus.Getting, ChipStatus.Stale -> Color(0xFFF4C15D)
    ChipStatus.Off -> Color(0x80FFFFFF)
    ChipStatus.Unavailable -> Color(0xFFFF8A6E)
}

@Composable
fun CameraScreen(nav: NavHostController) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var asked by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it; asked = true }
    val close: () -> Unit = { if (!nav.popBackStack()) nav.navigate(Routes.HOME) }
    LaunchedEffect(Unit) { if (!granted) launcher.launch(Manifest.permission.CAMERA) }
    if (!granted) {
        val activity = context as? Activity
        val blocked = asked && activity != null && !activity.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)
        CameraPermissionGate(
            blocked = blocked,
            onAllow = {
                if (blocked) context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                else launcher.launch(Manifest.permission.CAMERA)
            },
            onAll = { nav.navigate(Routes.PERMISSIONS) },
            onClose = close,
        )
        return
    }
    CameraLive(nav, close)
}

@Composable
private fun CameraLive(nav: NavHostController, close: () -> Unit) {
    val app = LocalApp.current
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val feedback = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val p by app.prefs.prefs.collectAsStateWithLifecycle()
    val captures by app.captures.captures.collectAsStateWithLifecycle()
    val permission by app.location.permission.collectAsStateWithLifecycle()
    val fix by app.location.fix.collectAsStateWithLifecycle()
    val place by app.location.place.collectAsStateWithLifecycle()
    val locError by app.location.error.collectAsStateWithLifecycle()
    val refreshing by app.location.refreshing.collectAsStateWithLifecycle()
    val engine = remember { CameraEngine(context) }
    val caps by engine.caps.collectAsStateWithLifecycle()
    val zoom by engine.zoom.collectAsStateWithLifecycle()
    val ready by engine.ready.collectAsStateWithLifecycle()
    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER; implementationMode = PreviewView.ImplementationMode.COMPATIBLE } }

    var mode by remember { mutableStateOf(if (p.defaultMode == CaptureMode.Video) CamMode.Video else CamMode.Photo) }
    var front by remember { mutableStateOf(false) }
    var recordingStart by remember { mutableLongStateOf(0L) }
    var recording by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var countdown by remember { mutableStateOf<Int?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var panelOpen by remember { mutableStateOf(false) }
    var drawerOpen by remember { mutableStateOf(false) }
    var captureKey by remember { mutableIntStateOf(0) }
    var blink by remember { mutableStateOf(false) }
    var savedPulse by remember { mutableIntStateOf(0) }
    var focusAt by remember { mutableStateOf<Offset?>(null) }
    var proSettings by remember { mutableStateOf(ProSettings()) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var audioPermissionResult by remember { mutableStateOf<Boolean?>(null) }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        audioPermissionResult = allowed
    }
    val locLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        app.location.onPermissionResult(r.values.any { it })
    }

    var previewStreaming by remember { mutableStateOf(false) }
    DisposableEffect(previewView, owner) {
        val observer = androidx.lifecycle.Observer<PreviewView.StreamState> {
            previewStreaming = it == PreviewView.StreamState.STREAMING
        }
        previewView.previewStreamState.observe(owner, observer)
        onDispose { previewView.previewStreamState.removeObserver(observer) }
    }

    // Live location while the camera is open.
    DisposableEffect(Unit) {
        app.location.onlineLookup = p.onlineLookup
        app.location.setWatching("camera", true)
        onDispose { app.location.setWatching("camera", false); engine.release() }
    }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000) } }
    LaunchedEffect(Unit) { app.saver.saved.collect { savedPulse++ } }
    LaunchedEffect(error) { if (error != null) { delay(4500); error = null } }

    val aspect = when {
        mode == CamMode.Video -> CameraAspect.Wide
        else -> p.cameraAspect
    }
    val ratio = when (aspect) { CameraAspect.Full -> 4f / 3f; CameraAspect.Wide -> 16f / 9f; CameraAspect.Square -> 1f }
    val rational = when (aspect) { CameraAspect.Full -> Rational(3, 4); CameraAspect.Wide -> Rational(9, 16); CameraAspect.Square -> Rational(1, 1) }

    LaunchedEffect(mode, front, aspect, p.photoQuality, p.photoProcessing, p.videoQuality, p.stabilization) {
        runCatching {
            engine.bind(owner, previewView, mode, front, rational, p.photoQuality, p.photoProcessing, p.videoQuality, p.stabilization, p.flashMode)
            proSettings = ProSettings()
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; error = "Camera could not start. Close other camera apps and try again." }
    }
    LaunchedEffect(p.flashMode, mode, ready) { if (ready) engine.setFlash(p.flashMode, mode) }

    fun takePhoto() {
        if (busy) return
        val tripId = p.activeTripId
        val snap = snapshotAtShutter(fix, place, permission)
        val id = CaptureSaver.newCaptureId()
        val file = app.saver.newFile(id, MediaKind.Photo)
        busy = true
        blink = true
        captureKey++
        scope.launch {
            delay(110); blink = false
        }
        scope.launch {
            val ok = engine.takePhoto(file, snap.fix, p.mirrorFront, p.shutterSound)
            busy = false
            if (ok) {
                if (p.haptics) feedback.performHapticFeedback(HapticFeedbackType.Confirm)
                app.saver.onCaptured(id, MediaKind.Photo, file, snap, tripId = tripId)
            } else error = "Capture failed. Try again."
        }
    }

    fun startVideo(withAudio: Boolean) {
        val tripId = p.activeTripId
        val snap = snapshotAtShutter(fix, place, permission)
        val id = CaptureSaver.newCaptureId()
        val file = app.saver.newFile(id, MediaKind.Video)
        val started = runCatching {
            engine.startRecording(file, snap.fix, withAudio) { ok, duration ->
                recording = false
                busy = false
                if (ok) {
                    app.saver.onCaptured(id, MediaKind.Video, file, snap, duration, tripId)
                } else {
                    file.delete()
                    error = "Recording could not be saved."
                }
            }
        }.getOrDefault(false)
        if (started) {
            recording = true
            recordingStart = System.currentTimeMillis()
            captureKey++
        } else {
            file.delete()
            error = "Recording could not start. Try again."
        }
    }

    fun stopVideo() {
        if (!recording || busy) return
        busy = true
        engine.stopRecording()
    }

    fun toggleRecording() {
        if (recording) return stopVideo()
        if (p.recordAudio && ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            busy = true
            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
        } else {
            startVideo(p.recordAudio)
        }
    }

    LaunchedEffect(audioPermissionResult) {
        val granted = audioPermissionResult ?: return@LaunchedEffect
        audioPermissionResult = null
        busy = false
        if (mode == CamMode.Video) {
            if (!granted) {
                app.prefs.update { it.copy(recordAudio = false) }
                error = "Recording without sound."
            }
            startVideo(withAudio = granted)
        }
    }

    androidx.activity.compose.BackHandler(enabled = recording || busy) {
        if (recording) stopVideo()
    }

    fun autoPhoto() {
        val automatic = ProSettings()
        proSettings = automatic
        engine.setPro(automatic)
        engine.setZoomRatio(1f)
        app.prefs.update { it.copy(photoQuality = PhotoQuality.Max, flashMode = FlashMode.Auto, cameraTimer = 0, photoProcessing = PhotoProcessing.Standard.name) }
        panelOpen = false
    }

    fun onShutter() {
        if (!ready || busy || (!previewStreaming && !recording)) return
        error = null
        panelOpen = false
        if (mode == CamMode.Video) return toggleRecording()
        if (countdown != null) { countdown = null; return }
        if (p.cameraTimer == 0) return takePhoto()
        scope.launch {
            var left = p.cameraTimer
            countdown = left
            while (left > 0) {
                delay(1000)
                if (countdown == null) return@launch
                left -= 1
                countdown = if (left > 0) left else null
            }
            takePhoto()
        }
    }

    val chip = buildCameraChip(permission, fix, place, locError, p.units, now)
    val stamp = remember(fix, place, permission, now / 1000, p) {
        val snap = snapshotAtShutter(fix, place, permission)
        buildStamp(StampInput(snap.fix, snap.fixStatus, snap.place, null, snap.capturedAt, snap.tzOffsetMinutes), StampOptions.from(p))
    }
    // Map card tiles for the live preview, refetched only when the tile under you changes.
    val tileKey = fix?.let { Tiles.tileFor(it.latitude, it.longitude, 15).let { t -> t.x to t.y } }
    var tiles by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(tileKey, p.overlayStyle, p.mapStyle, p.onlineLookup) {
        val f = fix
        tiles = if (f != null && p.overlayStyle == OverlayStyle.Map && p.onlineLookup) app.saver.renderer.loadTiles(app.http, f.latitude, f.longitude, p.mapStyle) else null
    }

    val insetsTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val insetsBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    BoxWithConstraints(Modifier.fillMaxSize().background(CameraColors.bg).testTag("camera-screen")) {
        val W = maxWidth
        val H = maxHeight
        val topH = insetsTop + TOP_H
        val bottomH = BOTTOM_H + insetsBottom
        val free = H - topH - bottomH
        val fitW = minOf(W - 16.dp, free / ratio)
        val fullBleed = fitW < W * 0.8f
        val vfW = if (fullBleed) W else fitW
        val vfH = if (fullBleed) minOf(W * ratio, H) else vfW * ratio
        val vfTop = if (fullBleed) maxOf(0.dp, (H - vfH) / 2) else topH + maxOf(0.dp, (free - vfH) / 2)
        val bottomInset = if (fullBleed) maxOf(0.dp, vfTop + vfH - (H - bottomH)) else 0.dp

        // Viewfinder: exactly the saved frame, stamp included.
        Box(
            Modifier.offset(x = (W - vfW) / 2, y = vfTop).size(vfW, vfH)
                .then(if (!fullBleed) Modifier.clip(RoundedCornerShape(26.dp)).border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(26.dp)) else Modifier)
                .background(Color(0xFF111111))
                .pointerInput(ready) {
                    detectTransformGestures { _, _, gestureZoom, _ -> if (gestureZoom != 1f) engine.setZoomRatio(engine.zoom.value * gestureZoom) }
                }
                .pointerInput(ready) {
                    detectTapGestures { o ->
                        panelOpen = false
                        engine.focusAt(previewView.meteringPointFactory.createPoint(o.x, o.y))
                        focusAt = o
                    }
                },
        ) {
            AndroidView({ previewView }, Modifier.fillMaxSize())
            if (!previewStreaming && error == null) {
                Text("Starting camera…", color = Color.White, style = Geo.t.caption, modifier = Modifier.align(Alignment.Center))
            }
            if (p.cameraGrid) Canvas(Modifier.fillMaxSize()) {
                val w = size.width; val h = size.height
                for (i in 1..2) {
                    drawLine(Color(0x73FFFFFF), Offset(w * i / 3, 0f), Offset(w * i / 3, h), 1f)
                    drawLine(Color(0x73FFFFFF), Offset(0f, h * i / 3), Offset(w, h * i / 3), 1f)
                }
            }
            if (p.cameraShowStamp) Canvas(Modifier.fillMaxSize().padding(bottom = bottomInset)) {
                drawIntoCanvas { app.saver.renderer.draw(it.nativeCanvas, size.width, size.height, stamp, p.overlayStyle, p.overlayPosition, tiles, p.mapStyle) }
            }
            focusAt?.let { FocusRing(it) { focusAt = null } }
            countdown?.let {
                Text("$it", style = Geo.t.hero.copy(fontFamily = Sora, fontSize = 120.sp, color = Color.White), modifier = Modifier.align(Alignment.Center).semantics { liveRegion = LiveRegionMode.Assertive })
            }
            if (blink) Box(Modifier.fillMaxSize().background(Color.Black))
        }

        // Top: status row + quick settings; the chevron opens the pro panel.
        Column(
            Modifier.fillMaxWidth().then(if (fullBleed) Modifier.background(CameraColors.scrim) else Modifier).padding(top = insetsTop + 8.dp).padding(horizontal = Space.md),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                GeoIconButton(Icons.close, "Close camera", close, variant = IconButtonVariant.Camera, enabled = !recording && !busy, testTag = "camera-close")
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    when {
                        recording && busy -> Text("Saving video…", color = Color.White, style = Geo.t.caption)
                        recording -> RecPill(recordingStart, now)
                        else -> LocationChip(
                            label = when {
                                permission == PermissionState.Unknown -> "Tap to turn on location"
                                // The stamp preview already shows the place; keep the chip short so location appears once.
                                p.cameraShowStamp && fix != null && chip.status != ChipStatus.Stale -> GeoMath.formatAccuracy(fix?.accuracy, p.units)?.let { "GPS $it" } ?: "GPS"
                                else -> chip.label
                            },
                            dot = dotColor(chip.status),
                            refreshing = refreshing,
                            onClick = {
                                when (permission) {
                                    PermissionState.Granted -> { feedback.performHapticFeedback(HapticFeedbackType.SegmentTick); app.location.refresh() }
                                    else -> locLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                                }
                            },
                        )
                    }
                    SavedBlink(savedPulse)
                }
                if (mode == CamMode.Photo) {
                    GeoButton("Auto", ::autoPhoto, variant = ButtonVariant.Tonal, compact = true, enabled = ready && !busy && countdown == null, testTag = "camera-auto")
                }
                ChevronButton(panelOpen) { panelOpen = !panelOpen }
            }
            Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = Space.xs), horizontalArrangement = Arrangement.SpaceBetween) {
                val flashIcon = when (p.flashMode) { FlashMode.Off -> Icons.flashOff; FlashMode.Auto -> Icons.flashAuto; FlashMode.On -> Icons.flashOn; FlashMode.Torch -> Icons.torchOn }
                val flashLabel = when (p.flashMode) { FlashMode.Off -> "Off"; FlashMode.Auto -> "Auto"; FlashMode.On -> "On"; FlashMode.Torch -> "Light" }
                Quick(flashIcon, flashLabel, p.flashMode != FlashMode.Off, "Flash", enabled = caps.hasFlash || !ready, testTag = "flash-button") {
                    val order = if (mode == CamMode.Video) listOf(FlashMode.Off, FlashMode.Torch) else listOf(FlashMode.Off, FlashMode.Auto, FlashMode.On, FlashMode.Torch)
                    val i = order.indexOf(p.flashMode)
                    app.prefs.update { it.copy(flashMode = order[(i + 1) % order.size]) }
                }
                if (mode == CamMode.Photo) {
                    val label = when (p.cameraAspect) { CameraAspect.Full -> "3:4"; CameraAspect.Wide -> "9:16"; CameraAspect.Square -> "1:1" }
                    Quick(Icons.aspect, label, true, "Photo shape", testTag = "pro-ratio") {
                        app.prefs.update { it.copy(cameraAspect = when (it.cameraAspect) { CameraAspect.Full -> CameraAspect.Wide; CameraAspect.Wide -> CameraAspect.Square; CameraAspect.Square -> CameraAspect.Full }) }
                    }
                    Quick(Icons.timer, if (p.cameraTimer > 0) "${p.cameraTimer}s" else "Off", p.cameraTimer > 0, "Self-timer", testTag = "pro-timer") {
                        app.prefs.update { it.copy(cameraTimer = when (it.cameraTimer) { 0 -> 3; 3 -> 10; else -> 0 }) }
                    }
                } else {
                    val label = when (p.videoQuality) { VideoQuality.HD -> "720p"; VideoQuality.FHD -> "1080p"; VideoQuality.UHD -> "4K" }
                    Quick(Icons.video, label, true, "Video resolution", enabled = !recording && !busy, testTag = "video-quality") {
                        app.prefs.update { it.copy(videoQuality = when (it.videoQuality) { VideoQuality.HD -> VideoQuality.FHD; VideoQuality.FHD -> VideoQuality.UHD; VideoQuality.UHD -> VideoQuality.HD }) }
                    }
                    Quick(Icons.mic, if (p.recordAudio) "Sound" else "Muted", p.recordAudio, "Record sound", enabled = !recording && !busy, testTag = "record-audio") {
                        app.prefs.update { it.copy(recordAudio = !it.recordAudio) }
                    }
                }
                Quick(Icons.grid, "Grid", p.cameraGrid, "Grid lines", testTag = "pro-grid") { app.prefs.update { it.copy(cameraGrid = !it.cameraGrid) } }
                Quick(if (p.cameraShowStamp) Icons.stamp else Icons.stampOff, "Stamp", p.cameraShowStamp, "Stamp preview", testTag = "stamp-preview") { app.prefs.update { it.copy(cameraShowStamp = !it.cameraShowStamp) } }
            }
        }

        AnimatedVisibility(
            panelOpen,
            modifier = Modifier.padding(top = topH - 4.dp).padding(horizontal = Space.md),
            enter = fadeIn(tween(160)) + slideInVertically(Motion.sheet()) { -it / 6 },
            exit = fadeOut(tween(140)) + slideOutVertically(tween(140)) { -it / 8 },
        ) {
            ProPanel(
                mode = mode, caps = caps, zoom = zoom, pro = proSettings,
                onLinearZoom = engine::setLinearZoom,
                onPro = { proSettings = it; engine.setPro(it) },
                maxHeight = (H * 0.27f).coerceAtMost(190.dp),
                onAllSettings = { panelOpen = false; nav.navigate(Routes.SETTINGS) },
            )
        }

        error?.let { msg ->
            Text(
                msg,
                style = Geo.t.body.copy(fontSize = 13.sp, color = Color.White, textAlign = TextAlign.Center),
                modifier = Modifier.padding(top = topH + 8.dp).padding(horizontal = Space.lg).fillMaxWidth().clip(RoundedCornerShape(Radius.lg)).background(CameraColors.scrimStrong)
                    .clickable { error = null }.padding(Space.md).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }

        // Bottom: zoom steps, photo/video, shutter row, pull tab to recent photos.
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(bottomH).then(if (fullBleed) Modifier.background(CameraColors.scrim) else Modifier).padding(bottom = insetsBottom + 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.Bottom),
        ) {
            ZoomRow(caps, zoom, front) { r -> if (p.haptics) feedback.performHapticFeedback(HapticFeedbackType.SegmentTick); engine.setZoomRatio(r) }
            ModeSwitch(mode, enabled = !recording && !busy && countdown == null) { m ->
                if (m != mode) { feedback.performHapticFeedback(HapticFeedbackType.SegmentTick); mode = m }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = Space.xxl), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                LastThumb(captures.firstOrNull(), savedPulse, enabled = !recording) {
                    val last = captures.firstOrNull()
                    if (last != null) nav.navigate(Routes.viewer(last.id)) else drawerOpen = true
                }
                Shutter(
                    state = when {
                        mode == CamMode.Photo && countdown != null -> ShutterState.Countdown
                        mode == CamMode.Photo -> ShutterState.Photo
                        recording -> ShutterState.Recording
                        else -> ShutterState.Video
                    },
                    busy = busy, enabled = ready && !busy && (previewStreaming || recording), captureKey = captureKey,
                    label = when {
                        mode == CamMode.Photo && countdown != null -> "Cancel timer"
                        mode == CamMode.Photo && p.cameraTimer > 0 -> "Take photo in ${p.cameraTimer} seconds"
                        mode == CamMode.Photo -> "Take photo"
                        recording && busy -> "Saving video"
                        recording -> "Stop recording"
                        else -> "Start recording"
                    },
                    onClick = ::onShutter,
                )
                Box(
                    Modifier.size(54.dp).springPress(onClick = { front = !front }, scaleTo = Motion.SCALE_ICON, enabled = !recording && !busy, label = "Switch camera")
                        .clip(CircleShape).background(CameraColors.glass).border(0.5.dp, CameraColors.glassBorder, CircleShape).testTag("flip-camera"),
                    contentAlignment = Alignment.Center,
                ) { GeoIconView(Icons.flip, 24.dp, Color.White, contentDescription = "Switch camera") }
            }
            Column(
                Modifier.width(96.dp).height(30.dp).springPress(onClick = { drawerOpen = true }, enabled = !recording && !busy, label = "Show recent photos").testTag("camera-back-tab"),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Box(Modifier.size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x59FFFFFF)))
                GeoIconView(Icons.chevronUp, 18.dp, Color(0xCCFFFFFF))
            }
        }
    }

    if (drawerOpen) RecentDrawer(captures, onClose = { drawerOpen = false }, onOpen = { drawerOpen = false; nav.navigate(Routes.viewer(it)) }, onAll = { drawerOpen = false; close() })
}

/* ---------- Pieces ---------- */

@Composable
private fun LocationChip(label: String, dot: Color, refreshing: Boolean, onClick: () -> Unit) {
    val spin by rememberInfiniteTransition(label = "spin").animateFloat(0f, 360f, infiniteRepeatable(tween(900)), label = "r")
    Row(
        Modifier.heightIn(min = 40.dp).widthIn(max = 260.dp).clip(RoundedCornerShape(50)).background(Color(0x14FFFFFF))
            .clickable(onClickLabel = "Refresh location", onClick = onClick).padding(horizontal = Space.md)
            .testTag("location-status-chip").semantics { contentDescription = "Location: $label. Tap to refresh." },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        GeoIconView(Icons.pin, 14.dp, dot, filled = true)
        Text(label, style = Geo.t.label.copy(fontSize = 13.sp, color = Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        GeoIconView(Icons.refresh, 13.dp, Color(0xB3FFFFFF), modifier = Modifier.rotate(if (refreshing) spin else 0f))
    }
}

/** Small recording indicator: blinking red dot and the elapsed time. */
@Composable
private fun RecPill(start: Long, now: Long) {
    val s = ((now - start) / 1000).coerceAtLeast(0)
    val a by rememberInfiniteTransition(label = "rec").animateFloat(1f, 0.15f, infiniteRepeatable(tween(560), RepeatMode.Reverse), label = "a")
    Row(
        Modifier.height(30.dp).clip(RoundedCornerShape(50)).background(Color(0x99000000)).padding(horizontal = 12.dp).semantics { liveRegion = LiveRegionMode.Polite; contentDescription = "Recording, $s seconds" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(Modifier.size(9.dp).alpha(a).clip(CircleShape).background(CameraColors.record))
        Text("REC", style = Geo.t.label.copy(fontSize = 11.sp, color = Color.White, letterSpacing = 1.sp))
        Text("%02d:%02d".format(s / 60, s % 60), style = Geo.t.meta.copy(fontFamily = SpaceMono, fontSize = 13.sp, color = Color.White))
    }
}

/** Green blink when a capture is safely saved. */
@Composable
private fun SavedBlink(pulse: Int) {
    var visible by remember { mutableStateOf(false) }
    val a = remember { Animatable(0f) }
    LaunchedEffect(pulse) {
        if (pulse == 0) return@LaunchedEffect
        visible = true
        repeat(2) { a.animateTo(1f, tween(140)); a.animateTo(0.25f, tween(160)) }
        a.animateTo(1f, tween(120)); delay(500); a.animateTo(0f, tween(200))
        visible = false
    }
    if (visible) Row(
        Modifier.height(30.dp).clip(RoundedCornerShape(50)).background(Color(0xE6101A12)).padding(horizontal = 12.dp).alpha(a.value.coerceAtLeast(0.6f)).semantics { liveRegion = LiveRegionMode.Polite; contentDescription = "Saved" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(Modifier.size(9.dp).alpha(a.value).clip(CircleShape).background(Color(0xFF34C759)))
        Text("Saved", style = Geo.t.label.copy(fontSize = 12.sp, color = Color.White))
    }
}

@Composable
private fun ChevronButton(open: Boolean, onClick: () -> Unit) {
    val turn by animateFloatAsState(if (open) 180f else 0f, Motion.snappy(), label = "chev")
    Box(
        Modifier.size(44.dp).springPress(onClick = onClick, scaleTo = Motion.SCALE_ICON, label = if (open) "Fewer camera settings" else "More camera settings")
            .clip(CircleShape).background(CameraColors.glass).border(0.5.dp, CameraColors.glassBorder, CircleShape).testTag("camera-settings")
            .semantics { stateDescription = if (open) "Expanded" else "Collapsed" },
        contentAlignment = Alignment.Center,
    ) { GeoIconView(Icons.chevronDown, 20.dp, Color.White, modifier = Modifier.rotate(turn)) }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Quick(icon: GeoIcon, label: String, active: Boolean, a11y: String, enabled: Boolean = true, testTag: String? = null, onClick: () -> Unit) {
    val tint by animateColorAsState(if (active) CameraColors.selected else Color.White, label = "q")
    Column(
        Modifier.weight(1f).fillMaxSize().springPress(onClick = onClick, scaleTo = Motion.SCALE_ICON, enabled = enabled, label = "$a11y: $label")
            .alpha(if (enabled) 1f else 0.35f).then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .semantics { contentDescription = "$a11y: $label" },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        GeoIconView(icon, 20.dp, tint)
        Text(label, style = Geo.t.label.copy(fontSize = 11.sp, color = if (active) CameraColors.selected else Color(0xBFFFFFFF)), maxLines = 1)
    }
}

@Composable
private fun FocusRing(at: Offset, onDone: () -> Unit) {
    val s = remember(at) { Animatable(1.4f) }
    val a = remember(at) { Animatable(1f) }
    LaunchedEffect(at) {
        s.animateTo(1f, Motion.snappy())
        delay(700)
        a.animateTo(0f, tween(250))
        onDone()
    }
    val px = with(LocalDensity.current) { 70.dp.toPx() }
    Canvas(Modifier.fillMaxSize()) {
        drawCircle(CameraColors.selected.copy(alpha = a.value), radius = px / 2 * s.value, center = at, style = Stroke(2.dp.toPx()))
    }
}

private fun formatZoom(r: Float): String {
    val v = (r * 10).roundToInt() / 10f
    return if (v < 1f) ".${(v * 10).roundToInt()}×" else if (v % 1f == 0f) "${v.toInt()}×" else "$v×"
}

/** Real zoom presets for this lens: .5 (when the phone has an ultra-wide), 1, 2, 5 (when it reaches). */
@Composable
private fun ZoomRow(caps: CameraCaps, zoom: Float, front: Boolean, onZoom: (Float) -> Unit) {
    val steps = buildList {
        if (!front && caps.minZoom <= 0.6f) add(caps.minZoom.coerceAtLeast(0.5f))
        add(1f)
        if (caps.maxZoom >= 2f) add(2f)
        if (caps.maxZoom >= 5f) add(5f) else if (caps.maxZoom >= 3f) add(3f)
    }
    Row(Modifier.clip(RoundedCornerShape(50)).background(Color(0x14FFFFFF)).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        steps.forEachIndexed { i, r ->
            val next = steps.getOrNull(i + 1) ?: Float.MAX_VALUE
            val active = zoom >= r - 0.05f && zoom < next - 0.05f
            val label = if (active && kotlin.math.abs(zoom - r) > 0.05f) formatZoom(zoom) else if (r < 1f) ".5" else "${r.toInt()}${if (active) "×" else ""}"
            Box(
                Modifier.widthIn(min = 38.dp).height(34.dp).clip(RoundedCornerShape(17.dp)).background(if (active) Color(0x2EFFFFFF) else Color.Transparent)
                    .clickable(role = Role.RadioButton) { onZoom(r) }.padding(horizontal = 6.dp)
                    .testTag(if (r == 1f) "zoom-reset" else "zoom-$r").semantics { contentDescription = "Zoom $r×"; stateDescription = if (active) "Selected" else "" },
                contentAlignment = Alignment.Center,
            ) { Text(label, style = Geo.t.label.copy(fontSize = if (active) 13.sp else 12.sp, color = if (active) CameraColors.selected else Color.White)) }
        }
    }
}

@Composable
private fun ModeSwitch(mode: CamMode, enabled: Boolean, onMode: (CamMode) -> Unit) {
    val modeW = 88.dp
    val x by animateDpAsState(if (mode == CamMode.Video) modeW else 0.dp, Motion.snappy(), label = "mode")
    Box(Modifier.clip(RoundedCornerShape(50)).background(CameraColors.glass).border(0.5.dp, CameraColors.glassBorder, RoundedCornerShape(50)).padding(3.dp)) {
        Box(Modifier.offset(x = x).size(modeW, 34.dp).clip(RoundedCornerShape(50)).background(Color(0x24FFFFFF)))
        Row {
            CamMode.entries.forEach { m ->
                Box(
                    Modifier.size(modeW, 34.dp).clip(RoundedCornerShape(50)).clickable(enabled = enabled, role = Role.RadioButton) { onMode(m) }
                        .testTag("mode-${m.name.lowercase()}").semantics { stateDescription = if (mode == m) "Selected" else "" },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(if (m == CamMode.Photo) "PHOTO" else "VIDEO", style = Geo.t.label.copy(fontSize = 13.sp, letterSpacing = 1.sp, color = if (mode == m) CameraColors.selected else Color(0x99FFFFFF)))
                }
            }
        }
    }
}

@Composable
private fun LastThumb(last: com.geosnap.app.core.model.Capture?, savedPulse: Int, enabled: Boolean, onClick: () -> Unit) {
    val pop = remember { Animatable(1f) }
    LaunchedEffect(last?.id) { if (last != null) { pop.animateTo(1.16f, tween(Motion.MICRO)); pop.animateTo(1f, Motion.release()) } }
    val ring by animateColorAsState(if (savedPulse > 0 && last?.pendingStamp == false) Color(0xB3FFFFFF) else Color(0xB3FFFFFF), label = "ring")
    Box(
        Modifier.size(54.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }
            .springPress(onClick = onClick, scaleTo = Motion.SCALE_ICON, enabled = enabled, label = if (last != null) "Open the last photo" else "Recent photos")
            .clip(RoundedCornerShape(14.dp)).background(Color(0xFF1A1A1D)).border(1.5.dp, ring, RoundedCornerShape(14.dp)).testTag("last-capture"),
        contentAlignment = Alignment.Center,
    ) {
        val f = last?.let { it.thumbUri ?: if (it.kind == MediaKind.Photo) it.uri else null }?.let { CaptureRepository.fileOf(it) }
        if (f != null) AsyncImage(f, "Last photo", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else GeoIconView(if (last != null) Icons.video else Icons.gallery, 22.dp, Color.White)
    }
}

/* ---------- Pro panel ---------- */

private val SHUTTER_SPEEDS = listOf(1 / 8000.0, 1 / 4000.0, 1 / 2000.0, 1 / 1000.0, 1 / 500.0, 1 / 250.0, 1 / 125.0, 1 / 60.0, 1 / 30.0, 1 / 15.0, 1 / 8.0, 1 / 4.0, 1 / 2.0, 1.0)
private fun shutterLabel(s: Double) = if (s >= 1) "${s.toInt()}s" else "1/${(1 / s).roundToInt()}"

@Composable
private fun ProPanel(mode: CamMode, caps: CameraCaps, zoom: Float, pro: ProSettings, onLinearZoom: (Float) -> Unit, onPro: (ProSettings) -> Unit, maxHeight: Dp, onAllSettings: () -> Unit) {
    val app = LocalApp.current
    val p by app.prefs.prefs.collectAsStateWithLifecycle()
    var group by remember { mutableStateOf("light") }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color(0xEB16161A))
            .border(0.5.dp, CameraColors.glassBorder, RoundedCornerShape(24.dp))
            .heightIn(max = maxHeight).padding(horizontal = Space.md, vertical = Space.sm).testTag("camera-pro-panel"),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        Seg(listOf("light" to "Light", "focus" to "Focus", "format" to "Format"), group, testTag = "pro-group") { group = it }
        androidx.compose.runtime.key(group) {
          Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.md)) {
        if (group == "format" && mode == CamMode.Photo && caps.processingModes.size > 1) PanelRow("Camera processing") {
            Seg(caps.processingModes.map { it.name to it.title }, caps.processing.name, testTag = "camera-processing") { choice ->
                app.prefs.update { it.copy(photoProcessing = choice) }
            }
        }
        val linear = if (caps.maxZoom > caps.minZoom) ((zoom - caps.minZoom) / (caps.maxZoom - caps.minZoom)).coerceIn(0f, 1f) else 0f
        if (group == "focus") PanelRow("Zoom", formatZoom(zoom)) { CamSlider(linear, onLinearZoom, testTag = "zoom-slider") }
        if (group == "light" && caps.evRange.last > caps.evRange.first) {
            val ev = pro.ev * caps.evStep
            PanelRow("Exposure", (if (ev > 0) "+" else "") + "%.1f EV".format(ev)) {
                CamSlider((pro.ev - caps.evRange.first).toFloat() / (caps.evRange.last - caps.evRange.first), { v ->
                    onPro(pro.copy(ev = (caps.evRange.first + v * (caps.evRange.last - caps.evRange.first)).roundToInt()))
                }, testTag = "ev-slider")
            }
        }
        if (group == "light" && caps.processing == PhotoProcessing.Standard && caps.manualSensor && caps.isoRange != null) {
            val r = caps.isoRange
            PanelRow("ISO", pro.iso?.toString() ?: "Auto") {
                AutoOr(pro.iso != null, onAuto = { onPro(pro.copy(iso = null)) }, onManual = { onPro(pro.copy(iso = (r.first * 2).coerceIn(r.first, r.last))) }) {
                    val lo = ln(r.first.toDouble()); val hi = ln(r.last.toDouble())
                    CamSlider(((ln((pro.iso ?: r.first).toDouble()) - lo) / (hi - lo)).toFloat(), { v -> onPro(pro.copy(iso = kotlin.math.exp(lo + v * (hi - lo)).roundToInt())) }, testTag = "iso-slider")
                }
            }
        }
        if (group == "light" && caps.processing == PhotoProcessing.Standard && caps.manualSensor && caps.exposureRangeNs != null) {
            val speeds = SHUTTER_SPEEDS.filter { (it * 1e9).toLong() in caps.exposureRangeNs }
            if (speeds.size > 1) {
                val current = pro.exposureNs?.let { ns -> speeds.minBy { kotlin.math.abs(it * 1e9 - ns) } }
                PanelRow("Shutter", current?.let { shutterLabel(it) } ?: "Auto") {
                    AutoOr(pro.exposureNs != null, onAuto = { onPro(pro.copy(exposureNs = null)) }, onManual = { onPro(pro.copy(exposureNs = (speeds[speeds.size / 2] * 1e9).toLong())) }) {
                        val i = current?.let { speeds.indexOf(it) } ?: 0
                        CamSlider(i.toFloat() / (speeds.size - 1), { v -> onPro(pro.copy(exposureNs = (speeds[(v * (speeds.size - 1)).roundToInt()] * 1e9).toLong())) }, steps = speeds.size - 2, testTag = "shutter-slider")
                    }
                }
            }
        }
        if (group == "focus" && caps.processing == PhotoProcessing.Standard && caps.minFocusDistance > 0f) {
            PanelRow("Focus", pro.focusDiopters?.let { if (it < 0.05f) "∞" else "%.2f m".format(1f / it) } ?: "Auto") {
                AutoOr(pro.focusDiopters != null, onAuto = { onPro(pro.copy(focusDiopters = null)) }, onManual = { onPro(pro.copy(focusDiopters = 0f)) }) {
                    // Left = near, right = far (infinity).
                    CamSlider(1f - ((pro.focusDiopters ?: 0f) / caps.minFocusDistance), { v -> onPro(pro.copy(focusDiopters = (1f - v) * caps.minFocusDistance)) }, testTag = "focus-slider")
                }
            }
        }
        val wb = listOf(
            android.hardware.camera2.CameraMetadata.CONTROL_AWB_MODE_AUTO to "Auto",
            android.hardware.camera2.CameraMetadata.CONTROL_AWB_MODE_DAYLIGHT to "Sun",
            android.hardware.camera2.CameraMetadata.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT to "Cloud",
            android.hardware.camera2.CameraMetadata.CONTROL_AWB_MODE_INCANDESCENT to "Bulb",
            android.hardware.camera2.CameraMetadata.CONTROL_AWB_MODE_FLUORESCENT to "Tube",
        ).filter { it.first in caps.awbModes }
        if (group == "light" && caps.processing == PhotoProcessing.Standard && wb.size > 1) PanelRow("White balance") { Seg(wb.map { it.first.toString() to it.second }, pro.awbMode.toString(), testTag = "wb") { onPro(pro.copy(awbMode = it.toInt())) } }
        if (group == "format") {
        if (mode == CamMode.Photo) {
            PanelRow("Quality") { Seg(listOf("max" to "Best", "balanced" to "Smaller files"), if (p.photoQuality == PhotoQuality.Max) "max" else "balanced", testTag = "photo-quality") { v -> app.prefs.update { it.copy(photoQuality = if (v == "max") PhotoQuality.Max else PhotoQuality.Balanced) } } }
        } else {
            PanelRow("Resolution") { Seg(listOf("720p" to "720p", "1080p" to "1080p", "2160p" to "4K"), when (p.videoQuality) { VideoQuality.HD -> "720p"; VideoQuality.FHD -> "1080p"; VideoQuality.UHD -> "2160p" }, testTag = "video-res") { v -> app.prefs.update { it.copy(videoQuality = when (v) { "720p" -> VideoQuality.HD; "2160p" -> VideoQuality.UHD; else -> VideoQuality.FHD }) } } }
            PanelRow("Stabilise") { Seg(listOf("off" to "Off", "on" to "On"), if (p.stabilization == Stabilization.Off) "off" else "on", testTag = "stabilization") { v -> app.prefs.update { it.copy(stabilization = if (v == "off") Stabilization.Off else Stabilization.Auto) } } }
        }
        PanelRow("Shutter sound") { Seg(listOf("on" to "On", "off" to "Off"), if (p.shutterSound) "on" else "off", testTag = "shutter-sound") { v -> app.prefs.update { it.copy(shutterSound = v == "on") } } }
        GeoButton("All settings", onAllSettings, variant = ButtonVariant.Tonal, compact = true, icon = Icons.settings, testTag = "camera-all-settings")
        }
        if (group == "focus" && caps.minFocusDistance == 0f) Text("Tap the viewfinder to focus.", color = Color.White, style = Geo.t.caption)
          }
        }
    }
}

@Composable
private fun PanelRow(label: String, value: String? = null, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = Geo.t.label.copy(fontSize = 12.sp, letterSpacing = 0.4.sp, color = Color(0xA6FFFFFF)))
            if (value != null) Text(value, style = Geo.t.meta.copy(fontSize = 12.sp, color = CameraColors.selected))
        }
        content()
    }
}

@Composable
private fun AutoOr(manual: Boolean, onAuto: () -> Unit, onManual: () -> Unit, slider: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Seg(listOf("auto" to "Auto", "manual" to "Manual"), if (manual) "manual" else "auto") { if (it == "auto") onAuto() else onManual() }
        if (manual) slider()
    }
}

@Composable
private fun Seg(options: List<Pair<String, String>>, value: String, testTag: String? = null, onChange: (String) -> Unit) {
    val feedback = LocalHapticFeedback.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Color(0x14FFFFFF)).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        options.forEach { (v, l) ->
            val on = v == value
            Box(
                Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(50)).background(if (on) Color(0x2EFFFFFF) else Color.Transparent)
                    .clickable(role = Role.RadioButton) { if (!on) feedback.performHapticFeedback(HapticFeedbackType.SegmentTick); onChange(v) }
                    .then(if (testTag != null) Modifier.testTag("$testTag-$v") else Modifier).padding(horizontal = 6.dp)
                    .semantics { stateDescription = if (on) "Selected" else "" },
                contentAlignment = Alignment.Center,
            ) { Text(l, style = Geo.t.label.copy(fontSize = 12.5.sp, color = if (on) CameraColors.selected else Color(0xB3FFFFFF)), maxLines = 1) }
        }
    }
}

@Composable
private fun CamSlider(value: Float, onChange: (Float) -> Unit, steps: Int = 0, testTag: String? = null) {
    Slider(
        value = value.coerceIn(0f, 1f),
        onValueChange = onChange,
        steps = steps.coerceAtLeast(0),
        modifier = Modifier.fillMaxWidth().height(34.dp).then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = CameraColors.selected, inactiveTrackColor = Color(0x2EFFFFFF), activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
    )
}

/* ---------- Shutter ---------- */

enum class ShutterState { Photo, Video, Recording, Countdown }

/** Morphs between states: white disc → red disc → red rounded square → yellow disc; pulses on each capture. */
@Composable
private fun Shutter(state: ShutterState, busy: Boolean, enabled: Boolean, captureKey: Int, label: String, onClick: () -> Unit) {
    val recording = state == ShutterState.Recording
    val core by animateFloatAsState(if (recording) 0.48f else if (busy) 0.86f else 1f, Motion.snappy(), label = "core")
    val radius by animateDpAsState(if (recording) 8.dp else 32.dp, Motion.snappy(), label = "radius")
    val tone by animateColorAsState(when (state) { ShutterState.Photo -> Color.White; ShutterState.Countdown -> CameraColors.selected; else -> CameraColors.record }, tween(Motion.COMPONENT), label = "tone")
    val pulse = remember { Animatable(0f) }
    LaunchedEffect(captureKey) { if (captureKey > 0) { pulse.snapTo(0f); pulse.animateTo(1f, tween(Motion.ORGANIC, easing = Motion.EaseOut)); pulse.snapTo(0f) } }
    Box(
        Modifier.size(80.dp).springPress(onClick = onClick, scaleTo = Motion.SCALE_ORB, enabled = enabled, label = label).testTag("shutter-button").semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        if (pulse.value > 0f) Box(Modifier.size(80.dp).graphicsLayer { scaleX = 1 + pulse.value * 0.55f; scaleY = 1 + pulse.value * 0.55f; alpha = 0.6f * (1 - pulse.value) }.border(2.dp, Color(0xE6FFFFFF), CircleShape))
        Box(Modifier.size(80.dp).alpha(if (enabled) 1f else 0.5f).border(4.dp, Color(0xEBFFFFFF), CircleShape), contentAlignment = Alignment.Center) {
            Box(Modifier.size(64.dp).graphicsLayer { scaleX = core; scaleY = core }.clip(RoundedCornerShape(radius)).background(tone))
        }
    }
}

/* ---------- Drawer & permission ---------- */

@Composable
private fun RecentDrawer(items: List<com.geosnap.app.core.model.Capture>, onClose: () -> Unit, onOpen: (String) -> Unit, onAll: () -> Unit) {
    GeoSheet("Recent", onClose, testTag = "recent-drawer") {
        if (items.isEmpty()) Text("Photos you take appear here.", style = Geo.t.caption)
        else {
            items.take(30).chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { item ->
                        Box(
                            Modifier.weight(1f).aspectRatio(1f / 1.2f).springPress(onClick = { onOpen(item.id) }, scaleTo = 0.97f, label = "Open ${describePlace(item).primary}")
                                .clip(RoundedCornerShape(Radius.thumb)).background(Color(0xFF222222)).testTag("recent-${item.id}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            val f = (item.thumbUri ?: if (item.kind == MediaKind.Photo) item.uri else null)?.let { CaptureRepository.fileOf(it) }
                            if (f != null) AsyncImage(f, describePlace(item).primary, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            if (item.kind == MediaKind.Video) GeoIconView(Icons.play, 24.dp, Color.White, filled = true)
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        GeoButton("All photos", onAll, icon = Icons.gallery, modifier = Modifier.fillMaxWidth(), testTag = "recent-open-photos")
    }
}

@Composable
private fun CameraPermissionGate(blocked: Boolean, onAllow: () -> Unit, onAll: () -> Unit, onClose: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Geo.c.background).statusBarsPadding().testTag("camera-screen")) {
        Row(Modifier.fillMaxWidth().padding(Space.sm), horizontalArrangement = Arrangement.End) { GeoIconButton(Icons.close, "Close camera", onClose, testTag = "camera-close") }
        EmptyState(
            title = "Allow camera access",
            body = if (blocked) "Camera access is turned off for GeoSnap. Turn it on in your phone's settings, then come back." else "GeoSnap needs the camera to take photos and videos. Nothing leaves your phone unless you share it.",
            modifier = Modifier.weight(1f),
            image = { Image(painterResource(R.drawable.ill_capture_intro), "Camera illustration", Modifier.size(200.dp)) },
            action = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    GeoButton(if (blocked) "Open settings" else "Allow camera", onAllow, icon = Icons.camera, testTag = "camera-permission-button")
                    GeoButton("Review all permissions", onAll, variant = ButtonVariant.Text, testTag = "camera-all-permissions")
                    GeoButton("Go to Photos", onClose, variant = ButtonVariant.Text, testTag = "camera-open-photos")
                }
            },
        )
    }
}
