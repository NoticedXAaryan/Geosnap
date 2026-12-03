package com.geosnap.app.feature.camera

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.location.Location
import android.media.MediaActionSound
import android.util.Range
import android.util.Rational
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import kotlinx.coroutines.CancellationException
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.MeteringPoint
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.geosnap.app.core.model.FlashMode
import com.geosnap.app.core.model.LocationFix
import com.geosnap.app.core.model.PhotoQuality
import com.geosnap.app.core.model.Stabilization
import com.geosnap.app.core.model.VideoQuality
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/** What the current lens can really do (from CameraCharacteristics). The pro panel only shows these. */
enum class PhotoProcessing(val mode: Int, val title: String) {
    Standard(ExtensionMode.NONE, "Standard"), Hdr(ExtensionMode.HDR, "HDR"), Night(ExtensionMode.NIGHT, "Night")
}

data class CameraCaps(
    val processingModes: List<PhotoProcessing> = emptyList(),
    val processing: PhotoProcessing = PhotoProcessing.Standard,
    val minZoom: Float = 1f,
    val maxZoom: Float = 1f,
    val hasFlash: Boolean = false,
    val evRange: IntRange = 0..0,
    val evStep: Float = 0f,
    val manualSensor: Boolean = false,
    val isoRange: IntRange? = null,
    val exposureRangeNs: LongRange? = null,
    /** Diopters; 0 means fixed focus. */
    val minFocusDistance: Float = 0f,
    val awbModes: List<Int> = emptyList(),
)

/** Manual settings; null = automatic. */
data class ProSettings(
    val iso: Int? = null,
    val exposureNs: Long? = null,
    val focusDiopters: Float? = null,
    val awbMode: Int = CameraMetadata.CONTROL_AWB_MODE_AUTO,
    val ev: Int = 0,
)

enum class CamMode { Photo, Video }

/**
 * CameraX wrapper. Photo mode binds Preview + ImageCapture, video mode Preview + VideoCapture
 * (supported on every device class). A shared ViewPort crops the saved file to exactly the frame
 * the user sees (3:4, 9:16 or 1:1).
 */
@OptIn(ExperimentalCamera2Interop::class)
class CameraEngine(private val context: Context) {
    private var provider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var recording: Recording? = null
    private val sound = MediaActionSound().apply { runCatching { load(MediaActionSound.SHUTTER_CLICK) } }

    private val _caps = MutableStateFlow(CameraCaps())
    val caps: StateFlow<CameraCaps> = _caps.asStateFlow()
    private val _zoom = MutableStateFlow(1f)
    val zoom: StateFlow<Float> = _zoom.asStateFlow()
    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    var front = false
        private set
    private var pro = ProSettings()

    suspend fun bind(
        owner: LifecycleOwner,
        view: PreviewView,
        mode: CamMode,
        front: Boolean,
        aspect: Rational,
        quality: PhotoQuality,
        processing: String,
        videoQuality: VideoQuality,
        stabilization: Stabilization,
        flash: FlashMode,
    ) {
        _ready.value = false
        this.front = front
        val p = provider ?: suspendCancellableCoroutine { cont ->
            val f = ProcessCameraProvider.getInstance(context)
            f.addListener({ cont.resume(f.get()) }, ContextCompat.getMainExecutor(context))
        }.also { provider = it }
        p.unbindAll()
        val selector = if (front && p.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        // 9:16 frames come from the 16:9 sensor mode; 3:4 and 1:1 from the full 4:3 sensor.
        val wide = aspect.toFloat() < 0.7f
        val aspectStrategy = if (wide) AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY else AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
        val res = ResolutionSelector.Builder()
            .setAspectRatioStrategy(aspectStrategy)
            .apply {
                if (quality == PhotoQuality.Max) {
                    setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                    setAllowedResolutionMode(ResolutionSelector.PREFER_HIGHER_RESOLUTION_OVER_CAPTURE_RATE)
                }
            }
            .build()
        val preview = Preview.Builder().setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(aspectStrategy).build()).build().also { it.surfaceProvider = view.surfaceProvider }
        val rotation = view.display?.rotation ?: android.view.Surface.ROTATION_0
        val group = UseCaseGroup.Builder().addUseCase(preview)
        if (mode == CamMode.Photo) {
            val ic = ImageCapture.Builder()
                .setResolutionSelector(res)
                .setCaptureMode(if (quality == PhotoQuality.Max) ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY else ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .setJpegQuality(if (quality == PhotoQuality.Max) 97 else 85)
                .setTargetRotation(rotation)
                .build()
            imageCapture = ic
            videoCapture = null
            group.addUseCase(ic)
        } else {
            val q = when (videoQuality) { VideoQuality.HD -> Quality.HD; VideoQuality.FHD -> Quality.FHD; VideoQuality.UHD -> Quality.UHD }
            val recorder = Recorder.Builder().setQualitySelector(QualitySelector.from(q, FallbackStrategy.lowerQualityOrHigherThan(Quality.SD))).build()
            val vc = VideoCapture.Builder(recorder)
                .setVideoStabilizationEnabled(stabilization != Stabilization.Off)
                .setMirrorMode(if (front) androidx.camera.core.MirrorMode.MIRROR_MODE_ON_FRONT_ONLY else androidx.camera.core.MirrorMode.MIRROR_MODE_OFF)
                .setTargetRotation(rotation)
                .build()
            videoCapture = vc
            imageCapture = null
            group.addUseCase(vc)
        }
        group.setViewPort(ViewPort.Builder(aspect, rotation).setScaleType(ViewPort.FILL_CENTER).build())
        val useCases = group.build()
        val manager = if (mode == CamMode.Photo) try {
            ExtensionsManager.getInstance(context, p)
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { null } else null
        val modes = PhotoProcessing.entries.filter {
            it == PhotoProcessing.Standard || manager?.isExtensionAvailable(selector, it.mode) == true
        }
        val requested = modes.find { it.name == processing } ?: PhotoProcessing.Standard
        val enhanced = if (requested == PhotoProcessing.Standard || manager == null) null else runCatching {
            p.bindToLifecycle(owner, manager.getExtensionEnabledCameraSelector(selector, requested.mode), useCases)
        }.getOrNull()
        val cam = enhanced ?: runCatching { p.bindToLifecycle(owner, selector, useCases) }.getOrElse {
            // Some phones can't do the high-res combination; retry with defaults.
            p.unbindAll()
            p.bindToLifecycle(owner, selector, preview, *listOfNotNull(imageCapture, videoCapture).toTypedArray())
        }
        camera = cam
        readCaps(cam)
        _caps.value = _caps.value.copy(processingModes = modes, processing = if (enhanced != null) requested else PhotoProcessing.Standard)
        cam.cameraInfo.zoomState.observe(owner) { _zoom.value = it.zoomRatio }
        setFlash(flash, mode)
        pro = ProSettings()
        _ready.value = true
    }

    private fun readCaps(cam: Camera) {
        val info = Camera2CameraInfo.from(cam.cameraInfo)
        val zs = cam.cameraInfo.zoomState.value
        val ex = cam.cameraInfo.exposureState
        val capsList = info.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)?.toList().orEmpty()
        val manual = CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR in capsList
        val iso: Range<Int>? = info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
        val exp: Range<Long>? = info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
        _caps.value = CameraCaps(
            minZoom = zs?.minZoomRatio ?: 1f,
            maxZoom = zs?.maxZoomRatio ?: 1f,
            hasFlash = cam.cameraInfo.hasFlashUnit(),
            evRange = if (ex.isExposureCompensationSupported) ex.exposureCompensationRange.lower..ex.exposureCompensationRange.upper else 0..0,
            evStep = ex.exposureCompensationStep.toFloat(),
            manualSensor = manual && iso != null && exp != null,
            isoRange = iso?.let { it.lower..it.upper },
            // Cap manual shutter at 1 s so the preview stays usable.
            exposureRangeNs = exp?.let { it.lower..minOf(it.upper, 1_000_000_000L) },
            minFocusDistance = if (manual) info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f else 0f,
            awbModes = info.getCameraCharacteristic(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES)?.toList().orEmpty(),
        )
    }

    /** One flash control: off / auto / on for photos; torch keeps the light on (also for video). */
    fun setFlash(mode: FlashMode, camMode: CamMode) {
        val cam = camera ?: return
        val torch = mode == FlashMode.Torch || (camMode == CamMode.Video && mode == FlashMode.On)
        if (cam.cameraInfo.hasFlashUnit()) cam.cameraControl.enableTorch(torch)
        imageCapture?.flashMode = when (mode) {
            FlashMode.Auto -> ImageCapture.FLASH_MODE_AUTO
            FlashMode.On -> ImageCapture.FLASH_MODE_ON
            else -> ImageCapture.FLASH_MODE_OFF
        }
    }

    fun setZoomRatio(r: Float) {
        val c = _caps.value
        camera?.cameraControl?.setZoomRatio(r.coerceIn(c.minZoom, c.maxZoom))
    }

    /** Linear 0..1 across the lens's zoom range. */
    fun setLinearZoom(v: Float) { camera?.cameraControl?.setLinearZoom(v.coerceIn(0f, 1f)) }

    fun focusAt(point: MeteringPoint) {
        val cam = camera ?: return
        if (pro.focusDiopters != null) return
        cam.cameraControl.startFocusAndMetering(
            FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE).setAutoCancelDuration(4, TimeUnit.SECONDS).build(),
        )
    }

    fun setPro(next: ProSettings) {
        val cam = camera ?: return
        if (next.ev != pro.ev) cam.cameraControl.setExposureCompensationIndex(next.ev)
        pro = next
        val b = CaptureRequestOptions.Builder()
        val manualExposure = next.iso != null || next.exposureNs != null
        if (manualExposure) {
            val c = _caps.value
            b.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_OFF)
            b.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, next.iso ?: c.isoRange?.let { (it.first + it.last) / 4 } ?: 200)
            b.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, next.exposureNs ?: 16_666_666L)
        }
        if (next.focusDiopters != null) {
            b.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CameraMetadata.CONTROL_AF_MODE_OFF)
            b.setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, next.focusDiopters)
        }
        b.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, next.awbMode)
        Camera2CameraControl.from(cam.cameraControl).setCaptureRequestOptions(b.build())
    }

    /** Take the photo straight into [file]. GPS goes into the EXIF via the capture metadata. */
    suspend fun takePhoto(file: File, fix: LocationFix?, mirror: Boolean, shutterSound: Boolean): Boolean {
        val ic = imageCapture ?: return false
        val meta = ImageCapture.Metadata().apply {
            location = fix?.toLocation()
            isReversedHorizontal = front && mirror
        }
        if (shutterSound) runCatching { sound.play(MediaActionSound.SHUTTER_CLICK) }
        return suspendCancellableCoroutine { cont ->
            ic.takePicture(
                ImageCapture.OutputFileOptions.Builder(file).setMetadata(meta).build(),
                ContextCompat.getMainExecutor(context),
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(output: ImageCapture.OutputFileResults) { if (cont.isActive) cont.resume(true) }
                    override fun onError(exception: ImageCaptureException) { if (cont.isActive) cont.resume(false) }
                },
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun startRecording(file: File, fix: LocationFix?, audio: Boolean, onFinalized: (ok: Boolean, durationMs: Long) -> Unit): Boolean {
        val vc = videoCapture ?: return false
        val opts = FileOutputOptions.Builder(file).apply { fix?.toLocation()?.let { setLocation(it) } }.build()
        var pending = vc.output.prepareRecording(context, opts)
        if (audio && ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) pending = pending.withAudioEnabled()
        runCatching { sound.play(MediaActionSound.START_VIDEO_RECORDING) }
        recording = pending.start(ContextCompat.getMainExecutor(context)) { e ->
            if (e is VideoRecordEvent.Finalize) {
                recording = null
                val ok = !e.hasError() || e.error == VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE || e.error == VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED
                onFinalized(ok && file.length() > 0, TimeUnit.NANOSECONDS.toMillis(e.recordingStats.recordedDurationNanos))
            }
        }
        return true
    }

    fun stopRecording() {
        recording?.stop()
        runCatching { sound.play(MediaActionSound.STOP_VIDEO_RECORDING) }
    }

    val isRecording get() = recording != null

    fun release() {
        recording?.stop()
        provider?.unbindAll()
        camera = null
        runCatching { sound.release() }
    }
}

fun LocationFix.toLocation() = Location("gps").also {
    it.latitude = latitude
    it.longitude = longitude
    accuracy?.let { a -> it.accuracy = a.toFloat() }
    altitude?.let { a -> it.altitude = a }
    it.time = runCatching { java.time.Instant.parse(timestamp).toEpochMilli() }.getOrDefault(System.currentTimeMillis())
}
