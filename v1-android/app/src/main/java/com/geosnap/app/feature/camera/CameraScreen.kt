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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.draw.blur
import androidx.activity.result.IntentSenderRequest
import android.view.OrientationEventListener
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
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
private val BOTTOM_H_COMPACT = 180.dp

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
    val livePlace by app.location.place.collectAsStateWithLifecycle()
    val pinned by app.location.pinned.collectAsStateWithLifecycle()
    var placeSheet by remember { mutableStateOf(false) }
    val fixNow by app.location.fix.collectAsStateWithLifecycle()
    @Suppress("UNUSED_VARIABLE") val pinTick = pinned
    val place = app.location.pinnedFor(fixNow) ?: livePlace
    val locError by app.location.error.collectAsStateWithLifecycle()
    val refreshing by app.location.refreshing.collectAsStateWithLifecycle()
    val engine = remember { CameraEngine(context) }
    val caps by engine.caps.collectAsStateWithLifecycle()
    val zoom by engine.zoom.collectAsStateWithLifecycle()
    val ready by engine.ready.collectAsStateWithLifecycle()
    // "Tap the red button" shows briefly on entering video, then the location chip returns.
    var videoHint by remember { mutableStateOf(false) }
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
    var locked by remember { mutableStateOf(false) }
    var evPulse by remember { mutableIntStateOf(0) }
    var evAnchor by remember { mutableStateOf<Offset?>(null) }
    var lastTapAt by remember { mutableLongStateOf(0L) }
    var lastTapPos by remember { mutableStateOf(Offset.Zero) }
    var frozen by remember { mutableStateOf<ImageBitmap?>(null) }
    var askedServices by remember { mutableStateOf(false) }
    val recordedMs by engine.recordedMs.collectAsStateWithLifecycle()
    val recPaused by engine.paused.collectAsStateWithLifecycle()
    val servicesOn by app.location.servicesOn.collectAsStateWithLifecycle()
    val precise by app.location.precise.collectAsStateWithLifecycle()
    // Device orientation with the UI locked to portrait: saved photos/videos follow how the phone is held.
    var deviceRotation by remember { mutableIntStateOf(0) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var audioPermissionResult by remember { mutableStateOf<Boolean?>(null) }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        audioPermissionResult = allowed
    }
    val locLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        app.location.onPermissionResult(r.values.any { it })
    }
    val servicesLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        app.location.refreshPermission()
    }
    fun turnOnLocation() {
        scope.launch {
            val prompt = app.location.enableServicesPrompt()
            if (prompt != null) servicesLauncher.launch(IntentSenderRequest.Builder(prompt).build())
            else if (!app.location.servicesOn.value) context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        }
    }
    fun onLocationChip() {
        when {
            permission != PermissionState.Granted ->
                locLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            !servicesOn -> turnOnLocation()
            !precise -> locLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            else -> { feedback.performHapticFeedback(HapticFeedbackType.SegmentTick); placeSheet = true }
        }
    }
    // Location switched off on the phone: offer the one-tap "turn on" dialog once per camera session.
    LaunchedEffect(permission, servicesOn) {
        if (permission == PermissionState.Granted && !servicesOn && !askedServices) { askedServices = true; delay(600); turnOnLocation() }
    }
    DisposableEffect(Unit) {
        val listener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(o: Int) {
                if (o == ORIENTATION_UNKNOWN) return
                // Hysteresis: only switch when clearly past 45 degrees from the current quadrant.
                val cur = deviceRotation
                val diff = ((o - cur + 540) % 360) - 180
                if (kotlin.math.abs(diff) < 60) return
                deviceRotation = ((o + 45) / 90 % 4) * 90
            }
        }
        if (listener.canDetectOrientation()) listener.enable()
        onDispose { listener.disable() }
    }
    LaunchedEffect(deviceRotation, ready) { if (ready) engine.setDeviceRotation(deviceRotation) }
    val iconTurn by animateFloatAsState(-deviceRotation.let { if (it == 270) -90 else it }.toFloat(), Motion.snappy(), label = "iconTurn")
    fun switchCamera(nextMode: CamMode = mode, nextFront: Boolean = front) {
        if (nextMode == mode && nextFront == front) return
        if (recording || busy || countdown != null) return
        // Hold the last frame (softened) while the camera rebinds, instead of flashing to black.
        frozen = runCatching { previewView.bitmap?.asImageBitmap() }.getOrNull()
        feedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
        mode = nextMode
        front = nextFront
    }

    var previewStreaming by remember { mutableStateOf(false) }
    DisposableEffect(previewView, owner) {
        val observer = androidx.lifecycle.Observer<PreviewView.StreamState> {
            previewStreaming = it == PreviewView.StreamState.STREAMING
        }
        previewView.previewStreamState.observe(owner, observer)
        onDispose { previewView.previewStreamState.removeObserver(observer) }
    }
    LaunchedEffect(previewStreaming) { if (previewStreaming) { delay(120); frozen = null } }

    // Live location while the camera is open.
    DisposableEffect(Unit) {
        app.location.onlineLookup = p.onlineLookup
        app.location.setWatching("camera", true)
        onDispose { app.location.setWatching("camera", false); engine.release() }
    }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000) } }
    LaunchedEffect(Unit) { app.saver.saved.collect { savedPulse++ } }
    LaunchedEffect(error) { if (error != null) { delay(4500); error = null } }
    LaunchedEffect(mode) { videoHint = mode == CamMode.Video; if (videoHint) { delay(3000); videoHint = false } }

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
            delay(70); blink = false
        }
        scope.launch {
            // Free the shutter the moment the sensor has the frame; saving continues in the background.
            val ok = engine.takePhoto(file, snap.fix, p.mirrorFront, p.shutterSound) {
                busy = false
                if (p.haptics) feedback.performHapticFeedback(HapticFeedbackType.Confirm)
            }
            busy = false
            if (ok) app.saver.onCaptured(id, MediaKind.Photo, file, snap, tripId = tripId)
            else error = "Capture failed. Try again."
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

    val chip = buildCameraChip(permission, fix, place, locError, p.units, now, servicesOn, precise).let { c -> if (pinned != null && app.location.pinnedFor(fix) != null) c.copy(status = ChipStatus.Ready, label = "Here: ${pinned!!.place.venue ?: pinned!!.place.label}") else c }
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

    LocalIconTurn.value = iconTurn
    BoxWithConstraints(Modifier.fillMaxSize().background(CameraColors.bg).testTag("camera-screen")) {
        val W = maxWidth
        val H = maxHeight
        // Video (9:16) is tall: the zoom buttons share the Photo/Video row and the idle caption goes, so the
        // controls take less height and the frame grows wider. Nothing ever sits on top of the frame.
        val compactBottom = mode == CamMode.Video && !recording
        val topH = insetsTop + TOP_H
        val bottomH = (if (compactBottom) BOTTOM_H_COMPACT else BOTTOM_H) + insetsBottom
        val free = H - topH - bottomH
        val fitW = minOf(W - 16.dp, free / ratio)
        // Always fit the whole frame between the top bar and the controls, so nothing (stamp, chip,
        // buttons) overlaps what will be recorded. 9:16 video becomes narrower instead of edge-to-edge.
        val fullBleed = false
        val vfW = if (fullBleed) W else fitW
        val vfH = if (fullBleed) minOf(W * ratio, H) else vfW * ratio
        val vfTop = if (fullBleed) maxOf(0.dp, (H - vfH) / 2) else topH + maxOf(0.dp, (free - vfH) / 2)
        val bottomInset = if (fullBleed) maxOf(0.dp, vfTop + vfH - (H - bottomH)) else 0.dp

        // Viewfinder: exactly the saved frame, stamp included. Morphs smoothly between photo and video shapes.
        val aW by animateDpAsState(vfW, Motion.sheet(), label = "vfW")
        val aH by animateDpAsState(vfH, Motion.sheet(), label = "vfH")
        val aTop by animateDpAsState(vfTop, Motion.sheet(), label = "vfTop")
        Box(
            Modifier.offset(x = (W - aW) / 2, y = aTop).size(aW, aH)
                .then(if (!fullBleed) Modifier.clip(RoundedCornerShape(26.dp)).border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(26.dp)) else Modifier)
                .background(Color(0xFF111111))
                .pointerInput(ready, caps.evRange) {
                    // One recognizer for the whole viewfinder so gestures never fight:
                    // tap = focus · double-tap = switch lens · hold = AE/AF lock · drag up/down = exposure
                    // · swipe sideways = photo/video · pinch = zoom.
                    val slop = viewConfiguration.touchSlop
                    val holdMs = viewConfiguration.longPressTimeoutMillis
                    val doubleMs = viewConfiguration.doubleTapTimeoutMillis
                    val evSpan = (caps.evRange.last - caps.evRange.first).coerceAtLeast(0)
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val start = down.position
                        var kind = 0 // 0 undecided, 1 pinch, 2 exposure, 3 swipe, 4 hold
                        var total = Offset.Zero
                        val evStart = proSettings.ev
                        while (true) {
                            val ev = if (kind == 0) withTimeoutOrNull(holdMs) { awaitPointerEvent() } else awaitPointerEvent()
                            if (ev == null) {
                                kind = 4
                                panelOpen = false
                                engine.focusAt(previewView.meteringPointFactory.createPoint(start.x, start.y), lock = true)
                                focusAt = start; locked = true; evAnchor = start
                                feedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                continue
                            }
                            val pressed = ev.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            if (pressed.size >= 2) {
                                kind = 1
                                val z = ev.calculateZoom()
                                if (z != 1f) engine.setZoomRatio(engine.zoom.value * z)
                                ev.changes.forEach { it.consume() }
                                continue
                            }
                            if (kind == 1) continue
                            val ch = pressed.first()
                            val d = ch.positionChange()
                            total += d
                            if (kind == 0 && total.getDistance() > slop) kind = if (kotlin.math.abs(total.y) > kotlin.math.abs(total.x)) 2 else 3
                            if ((kind == 2 || kind == 4) && evSpan > 0 && kotlin.math.abs(total.y) > slop) {
                                // Full exposure range across ~60% of the viewfinder height; up = brighter.
                                val steps = (-total.y / (size.height * 0.6f) * evSpan).roundToInt()
                                val v = engine.setExposureIndex(evStart + steps)
                                if (v != proSettings.ev) { proSettings = proSettings.copy(ev = v); if (p.haptics) feedback.performHapticFeedback(HapticFeedbackType.SegmentTick) }
                                if (evAnchor == null) evAnchor = Offset(size.width / 2f, size.height / 2f)
                                evPulse++
                                ch.consume()
                            } else if (kind == 3) ch.consume()
                        }
                        when (kind) {
                            0 -> {
                                val t = down.uptimeMillis
                                if (t - lastTapAt < doubleMs && (start - lastTapPos).getDistance() < 120.dp.toPx()) {
                                    lastTapAt = 0L
                                    switchCamera(nextFront = !front)
                                } else {
                                    lastTapAt = t; lastTapPos = start
                                    panelOpen = false
                                    engine.focusAt(previewView.meteringPointFactory.createPoint(start.x, start.y))
                                    focusAt = start; locked = false; evAnchor = start; evPulse++
                                }
                            }
                            3 -> if (kotlin.math.abs(total.x) > 56.dp.toPx()) switchCamera(nextMode = if (total.x < 0) CamMode.Video else CamMode.Photo)
                            else -> Unit
                        }
                    }
                },
        ) {
            AndroidView({ previewView }, Modifier.fillMaxSize())
            AnimatedVisibility(frozen != null, Modifier.fillMaxSize(), enter = fadeIn(tween(60)), exit = fadeOut(tween(220))) {
                frozen?.let { Image(it, null, Modifier.fillMaxSize().blur(18.dp), contentScale = ContentScale.Crop) }
            }
            if (!previewStreaming && error == null && frozen == null) {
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
                drawIntoCanvas {
                    // Draw the stamp where it will land on the saved photo: along whichever edge is "down" right now.
                    val nc = it.nativeCanvas
                    val w = size.width; val h = size.height
                    nc.save()
                    when (deviceRotation) {
                        90 -> { nc.translate(0f, h); nc.rotate(-90f) }
                        270 -> { nc.translate(w, 0f); nc.rotate(90f) }
                        180 -> { nc.translate(w, h); nc.rotate(180f) }
                    }
                    val sideways = deviceRotation == 90 || deviceRotation == 270
                    app.saver.renderer.draw(nc, if (sideways) h else w, if (sideways) w else h, stamp, p.overlayStyle, p.overlayPosition, tiles, p.mapStyle)
                    nc.restore()
                }
            }
            focusAt?.let { FocusRing(it, hold = locked) { if (!locked) focusAt = null } }
            if (!p.cameraHintsSeen && ready) GestureTips(Modifier.align(Alignment.Center)) { app.prefs.update { it.copy(cameraHintsSeen = true) } }
            ExposureBar(evAnchor, proSettings.ev * caps.evStep, caps.evRange.last * caps.evStep, evPulse, keep = locked)
            // Unmistakable recording state: a pulsing red frame (amber when paused).
            if (recording) RecordingFrame(recPaused)
            if (locked) Text(
                "AE/AF LOCK",
                style = Geo.t.label.copy(fontSize = 11.sp, letterSpacing = 1.sp, color = Color(0xFF0C0C0E)),
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp).clip(RoundedCornerShape(6.dp)).background(CameraColors.selected).padding(horizontal = 8.dp, vertical = 3.dp).testTag("ae-af-lock"),
            )
            countdown?.let {
                Text("$it", style = Geo.t.hero.copy(fontFamily = Sora, fontSize = 120.sp, color = Color.White), modifier = Modifier.align(Alignment.Center).semantics { liveRegion = LiveRegionMode.Assertive })
            }
            if (blink) Box(Modifier.fillMaxSize().background(Color.Black))
        }

        // Top: status row + quick settings; the chevron opens the pro panel.
        Column(
            Modifier.fillMaxWidth()
                .padding(top = insetsTop + 8.dp).padding(horizontal = Space.md),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                GeoIconButton(Icons.close, "Close camera", close, variant = IconButtonVariant.Camera, enabled = !recording && !busy, testTag = "camera-close")
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    when {
                        recording && busy -> Text("Saving video…", color = Color.White, style = Geo.t.label.copy(fontSize = 15.sp))
                        recording -> RecPill(recordedMs, recPaused)
                        mode == CamMode.Video && videoHint -> Text(
                            "VIDEO · Tap the red button to record",
                            style = Geo.t.label.copy(fontSize = 13.sp, color = Color.White),
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0x99B3261E)).padding(horizontal = 12.dp, vertical = 7.dp).testTag("video-hint"),
                        )
                        else -> LocationChip(
                            label = when {
                                permission == PermissionState.Unknown -> "Tap to turn on location"
                                // The stamp preview already shows the place; keep the chip short so location appears once.
                                p.cameraShowStamp && fix != null && servicesOn && chip.status != ChipStatus.Stale -> GeoMath.formatAccuracy(fix?.accuracy, p.units)?.let { "GPS $it" } ?: "GPS"
                                else -> chip.label
                            },
                            dot = dotColor(chip.status),
                            refreshing = refreshing,
                            onClick = ::onLocationChip,
                        )
                    }
                    SavedBlink(savedPulse)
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
            if (compactBottom) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ZoomRow(caps, zoom, front) { r -> if (p.haptics) feedback.performHapticFeedback(HapticFeedbackType.SegmentTick); engine.setZoomRatio(r) }
                ModeSwitch(mode, enabled = !recording && !busy && countdown == null) { m -> switchCamera(nextMode = m) }
            } else {
                ZoomRow(caps, zoom, front) { r -> if (p.haptics) feedback.performHapticFeedback(HapticFeedbackType.SegmentTick); engine.setZoomRatio(r) }
                ModeSwitch(mode, enabled = !recording && !busy && countdown == null) { m -> switchCamera(nextMode = m) }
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
                if (recording) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(
                            Modifier.size(54.dp).springPress(onClick = { if (recPaused) engine.resumeRecording() else engine.pauseRecording() }, scaleTo = Motion.SCALE_ICON, enabled = !busy, label = if (recPaused) "Resume recording" else "Pause recording")
                                .clip(CircleShape).background(if (recPaused) Color(0xFFF4C15D) else CameraColors.glass).border(0.5.dp, CameraColors.glassBorder, CircleShape).testTag("pause-recording"),
                            contentAlignment = Alignment.Center,
                        ) { GeoIconView(if (recPaused) Icons.play else Icons.pause, 24.dp, if (recPaused) Color(0xFF1A1406) else Color.White, filled = true) }
                        Text(if (recPaused) "Resume" else "Pause", style = Geo.t.label.copy(fontSize = 12.sp, color = Color.White))
                    }
                } else Box(
                    Modifier.size(54.dp).graphicsLayer { rotationZ = iconTurn }.springPress(onClick = { switchCamera(nextFront = !front) }, scaleTo = Motion.SCALE_ICON, enabled = !busy, label = "Switch camera")
                        .clip(CircleShape).background(CameraColors.glass).border(0.5.dp, CameraColors.glassBorder, CircleShape).testTag("flip-camera"),
                    contentAlignment = Alignment.Center,
                ) { GeoIconView(Icons.flip, 24.dp, Color.White, contentDescription = "Switch camera") }
            }
            if (mode == CamMode.Video && recording) Text(
                when { recording && busy -> "Saving…"; recording && recPaused -> "Paused · tap the square to finish"; recording -> "Recording · tap the square to stop"; else -> "Tap to start recording" },
                style = Geo.t.label.copy(fontSize = 13.sp, color = if (recording && !recPaused) Color(0xFFFF6B5E) else Color(0xCCFFFFFF)),
                modifier = Modifier.testTag("shutter-caption"),
            )
            if (!recording) Column(
                Modifier.width(96.dp).height(30.dp).springPress(onClick = { drawerOpen = true }, enabled = !recording && !busy, label = "Show recent photos").testTag("camera-back-tab"),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Box(Modifier.size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x59FFFFFF)))
                GeoIconView(Icons.chevronUp, 18.dp, Color(0xCCFFFFFF))
            }
        }
        // Docked at the bottom, where the thumb already is; the viewfinder stays visible above it.
        if (panelOpen) Box(Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { panelOpen = false })
        AnimatedVisibility(
            panelOpen,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = insetsBottom + 8.dp).padding(horizontal = Space.sm),
            enter = fadeIn(tween(160)) + slideInVertically(Motion.sheet()) { it / 3 },
            exit = fadeOut(tween(140)) + slideOutVertically(tween(140)) { it / 3 },
        ) {
            ProPanel(
                mode = mode, caps = caps, zoom = zoom, pro = proSettings,
                onLinearZoom = engine::setLinearZoom,
                onPro = { proSettings = it; engine.setPro(it) },
                maxHeight = (H * 0.62f).coerceAtMost(560.dp),
                onAllSettings = { panelOpen = false; nav.navigate(Routes.SETTINGS) },
                onClose = { panelOpen = false },
                onReset = { val auto = ProSettings(); proSettings = auto; engine.setPro(auto); engine.setExposureIndex(0); engine.setZoomRatio(1f); locked = false },
            )
        }
    }

    if (placeSheet) {
        val f = fix
        GeoSheet("Where are you?", onClose = { placeSheet = false }, testTag = "camera-place-sheet") {
            GeoButton("Refresh GPS", { app.location.refresh() }, icon = Icons.refresh, variant = ButtonVariant.Text, compact = true, testTag = "camera-place-refresh")
            if (f == null) Text("Waiting for a GPS fix…", style = Geo.t.caption)
            else com.geosnap.app.feature.place.PlacePicker(
                latitude = f.latitude, longitude = f.longitude, accuracyM = f.accuracy,
                base = livePlace,
                selected = when { pinned?.venue != null -> com.geosnap.app.feature.place.PickerSelected.Venue; pinned != null -> com.geosnap.app.feature.place.PickerSelected.Street; else -> com.geosnap.app.feature.place.PickerSelected.Automatic },
                selectedVenue = pinned?.venue?.name, live = true, allowHideAndCoordinates = false, allowOwnLabel = false, currentLabel = null,
            ) { choice ->
                when (choice) {
                    is com.geosnap.app.feature.place.PlaceChoice.AtVenue -> app.location.pin(com.geosnap.app.core.location.LocationRepository.PinnedPlace(choice.venue, choice.place, f.latitude, f.longitude))
                    is com.geosnap.app.feature.place.PlaceChoice.Street -> app.location.pin(com.geosnap.app.core.location.LocationRepository.PinnedPlace(null, choice.place, f.latitude, f.longitude))
                    else -> app.location.pin(null)
                }
                placeSheet = false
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
private fun RecPill(recordedMs: Long, paused: Boolean) {
    val s = (recordedMs / 1000).coerceAtLeast(0)
    val a by rememberInfiniteTransition(label = "rec").animateFloat(1f, 0.15f, infiniteRepeatable(tween(560), RepeatMode.Reverse), label = "a")
    Row(
        Modifier.height(40.dp).clip(RoundedCornerShape(50)).background(if (paused) Color(0xFFF4C15D) else Color(0xFFD7263D)).padding(horizontal = 16.dp)
            .testTag("rec-banner").semantics { liveRegion = LiveRegionMode.Polite; contentDescription = if (paused) "Recording paused at $s seconds" else "Recording, $s seconds" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        val fg = if (paused) Color(0xFF1A1406) else Color.White
        Box(Modifier.size(12.dp).alpha(if (paused) 1f else a).clip(CircleShape).background(fg))
        Text(if (paused) "PAUSED" else "RECORDING", style = Geo.t.label.copy(fontSize = 15.sp, color = fg, letterSpacing = 1.sp))
        Text("%02d:%02d".format(s / 60, s % 60), style = Geo.t.meta.copy(fontFamily = SpaceMono, fontSize = 16.sp, color = fg))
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
        Modifier.height(44.dp).widthIn(min = 150.dp).clip(RoundedCornerShape(50)).background(Color(0xFF12301A)).padding(horizontal = 16.dp).semantics { liveRegion = LiveRegionMode.Polite; contentDescription = "Saved" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(Modifier.size(10.dp).alpha(a.value.coerceAtLeast(0.4f)).clip(CircleShape).background(Color(0xFF34C759)))
        Text("Saved", style = Geo.t.label.copy(fontSize = 15.sp, color = Color.White))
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
        Modifier.weight(1f).fillMaxSize().graphicsLayer { rotationZ = LocalIconTurn.value }.springPress(onClick = onClick, scaleTo = Motion.SCALE_ICON, enabled = enabled, label = "$a11y: $label")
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
private fun FocusRing(at: Offset, hold: Boolean = false, onDone: () -> Unit) {
    val s = remember(at) { Animatable(1.4f) }
    val a = remember(at) { Animatable(1f) }
    LaunchedEffect(at, hold) {
        a.snapTo(1f)
        s.animateTo(1f, Motion.snappy())
        if (hold) return@LaunchedEffect
        delay(1400)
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
    val steps = ZoomStops.presets(caps.opticalStops, caps.minZoom, caps.maxZoom, front)
    Row(Modifier.clip(RoundedCornerShape(50)).background(Color(0x14FFFFFF)).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        steps.forEachIndexed { i, r ->
            val next = steps.getOrNull(i + 1) ?: Float.MAX_VALUE
            val active = zoom >= r - 0.05f && zoom < next - 0.05f
            val base = formatZoom(r).removeSuffix("×")
            val label = if (active && kotlin.math.abs(zoom - r) > 0.05f) formatZoom(zoom) else "$base${if (active) "×" else ""}"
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
private fun ProPanel(mode: CamMode, caps: CameraCaps, zoom: Float, pro: ProSettings, onLinearZoom: (Float) -> Unit, onPro: (ProSettings) -> Unit, maxHeight: Dp, onAllSettings: () -> Unit, onClose: () -> Unit, onReset: () -> Unit) {
    val app = LocalApp.current
    val p by app.prefs.prefs.collectAsStateWithLifecycle()
    var group by remember { mutableStateOf("basics") }
    Column(
        Modifier.fillMaxWidth().shadow(18.dp, RoundedCornerShape(28.dp)).clip(RoundedCornerShape(28.dp)).background(Color(0xFF141417))
            .border(0.5.dp, CameraColors.glassBorder, RoundedCornerShape(28.dp))
            .heightIn(max = maxHeight).padding(horizontal = Space.lg, vertical = Space.md).testTag("camera-pro-panel"),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Camera settings", style = Geo.t.heading.copy(fontSize = 17.sp, color = Color.White), modifier = Modifier.weight(1f))
            Text(
                "Reset all", style = Geo.t.label.copy(fontSize = 13.sp, color = CameraColors.selected),
                modifier = Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onReset).padding(horizontal = 12.dp, vertical = 8.dp).testTag("pro-reset"),
            )
            GeoIconButton(Icons.close, "Close camera settings", onClose, size = 40.dp, color = Color.White, testTag = "pro-close")
        }
        Seg(listOf("basics" to "Basics", "light" to "Light", "focus" to "Focus & zoom"), group, testTag = "pro-group", tall = true) { group = it }
        androidx.compose.runtime.key(group) {
          Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.md)) {
        if (group == "basics") {
            val styles = listOf(OverlayStyle.Map to "Map card", OverlayStyle.Pill to "Pill", OverlayStyle.Card to "Card", OverlayStyle.Bold to "Bold", OverlayStyle.Compact to "Compact", OverlayStyle.Minimal to "Minimal")
            PanelRow("Stamp style") {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    styles.forEach { (v, l) -> CamChip(l, p.overlayStyle == v, "stamp-style-${v.name.lowercase()}") { app.prefs.update { it.copy(overlayStyle = v) } } }
                }
            }
            PanelRow("File new captures under") {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CamChip("Unfiled", p.activeTripId == null, "trip-none") { app.prefs.update { it.copy(activeTripId = null) } }
                    p.trips.forEach { t -> CamChip(t.title, p.activeTripId == t.id, "trip-${t.id}") { app.prefs.update { it.copy(activeTripId = t.id) } } }
                }
            }
        }
        if (group == "basics" && mode == CamMode.Photo && caps.processingModes.size > 1) PanelRow("Camera processing") {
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
        if (group == "basics") {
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
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0x0FFFFFFF)).padding(horizontal = Space.md, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = Geo.t.label.copy(fontSize = 15.sp, color = Color.White))
            if (value != null) Text(value, style = Geo.t.meta.copy(fontSize = 14.sp, color = CameraColors.selected))
        }
        content()
    }
}

@Composable
private fun AutoOr(manual: Boolean, onAuto: () -> Unit, onManual: () -> Unit, slider: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // One clear switch: "Automatic" on by default; turn it off to set the value yourself.
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Switch) { if (manual) onAuto() else onManual() }.padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(if (manual) "Manual — drag to adjust" else "Automatic", style = Geo.t.body.copy(fontSize = 14.sp, color = Color(0xCCFFFFFF)), modifier = Modifier.weight(1f))
            androidx.compose.material3.Switch(
                checked = !manual, onCheckedChange = { if (it) onAuto() else onManual() },
                colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = CameraColors.selected, checkedThumbColor = Color(0xFF1A1406)),
            )
        }
        if (manual) slider()
    }
}

@Composable
private fun Seg(options: List<Pair<String, String>>, value: String, testTag: String? = null, tall: Boolean = false, onChange: (String) -> Unit) {
    val feedback = LocalHapticFeedback.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Color(0x14FFFFFF)).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        options.forEach { (v, l) ->
            val on = v == value
            Box(
                Modifier.weight(1f).height(if (tall) 42.dp else 36.dp).clip(RoundedCornerShape(50)).background(if (on) Color(0x2EFFFFFF) else Color.Transparent)
                    .clickable(role = Role.RadioButton) { if (!on) feedback.performHapticFeedback(HapticFeedbackType.SegmentTick); onChange(v) }
                    .then(if (testTag != null) Modifier.testTag("$testTag-$v") else Modifier).padding(horizontal = 6.dp)
                    .semantics { stateDescription = if (on) "Selected" else "" },
                contentAlignment = Alignment.Center,
            ) { Text(l, style = Geo.t.label.copy(fontSize = if (tall) 14.sp else 13.sp, color = if (on) CameraColors.selected else Color(0xB3FFFFFF)), maxLines = 1) }
        }
    }
}

@Composable
private fun CamSlider(value: Float, onChange: (Float) -> Unit, steps: Int = 0, testTag: String? = null) {
    Slider(
        value = value.coerceIn(0f, 1f),
        onValueChange = onChange,
        steps = steps.coerceAtLeast(0),
        modifier = Modifier.fillMaxWidth().height(40.dp).then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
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

/** Current rotation for camera icons, so they turn upright when the phone is held sideways. */
private val LocalIconTurn = androidx.compose.runtime.mutableFloatStateOf(0f)

/** Sun slider beside the focus point while exposure is being dragged. */
@Composable
private fun ExposureBar(anchor: Offset?, ev: Float, maxEv: Float, pulse: Int, keep: Boolean) {
    if (anchor == null || maxEv <= 0f) return
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(pulse, keep) {
        if (pulse == 0) return@LaunchedEffect
        visible = true
        if (!keep) { delay(1600); visible = false }
    }
    val alpha by animateFloatAsState(if (visible) 1f else 0f, tween(180), label = "evA")
    if (alpha == 0f) return
    val density = LocalDensity.current
    val half = with(density) { 64.dp.toPx() }
    val gap = with(density) { 52.dp.toPx() }
    BoxWithConstraints(Modifier.fillMaxSize().alpha(alpha)) {
        val w = with(density) { maxWidth.toPx() }
        val x = if (anchor.x + gap + 30 > w) anchor.x - gap else anchor.x + gap
        val y = anchor.y - (ev / maxEv).coerceIn(-1f, 1f) * half
        Canvas(Modifier.fillMaxSize()) {
            val line = CameraColors.selected.copy(alpha = 0.85f)
            drawLine(line, Offset(x, anchor.y - half), Offset(x, y - 16f), 2.5f)
            drawLine(line, Offset(x, y + 16f), Offset(x, anchor.y + half), 2.5f)
        }
        GeoIconView(Icons.sun, 22.dp, CameraColors.selected, filled = true, modifier = Modifier.offset(with(density) { (x - 11.dp.toPx()).toDp() }, with(density) { (y - 11.dp.toPx()).toDp() }))
        if (kotlin.math.abs(ev) > 0.01f) Text(
            (if (ev > 0) "+" else "") + "%.1f".format(ev),
            style = Geo.t.meta.copy(fontSize = 12.sp, color = CameraColors.selected),
            modifier = Modifier.offset(with(density) { (x + 16.dp.toPx()).toDp() }, with(density) { (y - 9.dp.toPx()).toDp() }),
        )
    }
}

/** Thick red border that pulses while recording (steady amber when paused) — readable at a glance. */
@Composable
private fun RecordingFrame(paused: Boolean) {
    val pulse by rememberInfiniteTransition(label = "recFrame").animateFloat(1f, 0.45f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "p")
    val color = if (paused) Color(0xFFF4C15D) else CameraColors.record
    Box(Modifier.fillMaxSize().border(5.dp, color.copy(alpha = if (paused) 1f else pulse)).testTag("recording-frame"))
}

@Composable
private fun CamChip(label: String, on: Boolean, tag: String, onClick: () -> Unit) {
    Text(
        label,
        style = Geo.t.label.copy(fontSize = 14.sp, color = if (on) Color(0xFF1A1406) else Color.White),
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) CameraColors.selected else Color(0x1FFFFFFF))
            .clickable(role = Role.RadioButton, onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp).testTag(tag)
            .semantics { stateDescription = if (on) "Selected" else "" },
    )
}

/** Shown once: the gestures a "normal" camera has, spelled out in plain words. */
@Composable
private fun GestureTips(modifier: Modifier, onDone: () -> Unit) {
    Column(
        modifier.padding(Space.lg).clip(RoundedCornerShape(24.dp)).background(Color(0xE6101012)).padding(Space.lg).testTag("camera-tips"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Camera tips", style = Geo.t.heading.copy(fontSize = 18.sp, color = Color.White))
        listOf(
            "Tap" to "focus on that spot",
            "Drag up or down" to "make it brighter or darker",
            "Hold" to "lock focus and brightness",
            "Swipe left or right" to "switch between photo and video",
            "Double-tap" to "switch to the selfie camera",
            "Pinch" to "zoom in or out",
        ).forEach { (g, what) ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(g, style = Geo.t.label.copy(fontSize = 15.sp, color = CameraColors.selected))
                Text(what, style = Geo.t.body.copy(fontSize = 15.sp, color = Color.White))
            }
        }
        GeoButton("Got it", onDone, modifier = Modifier.fillMaxWidth(), testTag = "camera-tips-done")
    }
}
