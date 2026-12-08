package com.zui.notes

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.File
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal enum class InAppCameraMode { PHOTO, VIDEO }

@Composable
internal fun InAppCameraDialog(
    mode: InAppCameraMode,
    outputFile: File,
    onPhotoCaptured: (File) -> Unit = {},
    onVideoCaptured: (File) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }
    val previewView = remember(context) { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER; implementationMode = PreviewView.ImplementationMode.COMPATIBLE } }
    var hasCameraPermission by remember(context) {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var cameraStatus by remember { mutableStateOf("Starting camera…") }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var videoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var activeRecording by remember { mutableStateOf<Recording?>(null) }
    var recording by remember { mutableStateOf(false) }
    var recordingSeconds by remember { mutableIntStateOf(0) }
    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var activeLensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPermission = granted
        cameraStatus = if (granted) "Starting camera…" else "Camera permission is required. Allow it in Android Settings, then try again."
    }
    LaunchedEffect(hasCameraPermission) {
        if (!hasCameraPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }
    LaunchedEffect(recording) {
        while (recording) {
            kotlinx.coroutines.delay(1000)
            recordingSeconds++
        }
    }
    LaunchedEffect(hasCameraPermission, mode, lensFacing, lifecycleOwner, previewView) {
        if (!hasCameraPermission) return@LaunchedEffect
        cameraStatus = "Starting camera…"
        imageCapture = null
        videoCapture = null
        try {
            val provider = context.awaitCameraProvider()
            cameraProvider = provider
            val requestedFacing = lensFacing
            val alternateFacing = if (requestedFacing == CameraSelector.LENS_FACING_BACK) CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
            val requestedSelector = CameraSelector.Builder().requireLensFacing(requestedFacing).build()
            val alternateSelector = CameraSelector.Builder().requireLensFacing(alternateFacing).build()
            val cameraCandidates = requestedSelector.filter(provider.availableCameraInfos).map { it to requestedFacing } +
                alternateSelector.filter(provider.availableCameraInfos).map { it to alternateFacing }
            val attempts = cameraCandidates.flatMap { (info, facing) ->
                val qualities = if (mode == InAppCameraMode.VIDEO) listOf(Quality.HD, Quality.SD) else listOf(Quality.HD)
                qualities.map { Triple(info, facing, it) }
            }
            var lastError: Exception? = null
            var bound = false
            for ((cameraInfo, attemptFacing, quality) in attempts) {
                try {
                    provider.unbindAll()
                    if (lastError != null) kotlinx.coroutines.delay(200)
                    val cameraId = Camera2CameraInfo.from(cameraInfo).cameraId
                    val selector = CameraSelector.Builder().addCameraFilter { infos ->
                        infos.filter { Camera2CameraInfo.from(it).cameraId == cameraId }
                    }.build()
                    check(provider.hasCamera(selector)) { "${if (attemptFacing == CameraSelector.LENS_FACING_BACK) "Back" else "Front"} camera is not available." }
                    val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                    when (mode) {
                        InAppCameraMode.PHOTO -> {
                            val capture = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
                            provider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
                            imageCapture = capture
                            videoCapture = null
                        }
                        InAppCameraMode.VIDEO -> {
                            val recorder = Recorder.Builder()
                                .setQualitySelector(QualitySelector.from(quality, FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)))
                                .build()
                            val capture = VideoCapture.withOutput(recorder)
                            provider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
                            videoCapture = capture
                            imageCapture = null
                        }
                    }
                    bound = true
                    activeLensFacing = attemptFacing
                    cameraStatus = if (attemptFacing == requestedFacing) "" else {
                        val reason = lastError?.localizedMessage?.takeIf { it.isNotBlank() } ?: "camera initialization failed"
                        "Could not start the requested ${if (requestedFacing == CameraSelector.LENS_FACING_BACK) "back" else "front"} camera ($reason); using the ${if (attemptFacing == CameraSelector.LENS_FACING_BACK) "back" else "front"} camera instead."
                    }
                    break
                } catch (e: Exception) {
                    lastError = e
                    provider.unbindAll()
                    imageCapture = null
                    videoCapture = null
                }
            }
            if (!bound) {
                val reason = lastError?.localizedMessage?.takeIf { it.isNotBlank() } ?: lastError?.javaClass?.simpleName ?: "unknown camera error"
                cameraStatus = "Could not start either camera ($reason). Check that the camera is available to other apps, then close and reopen this camera."
            }
        } catch (e: Exception) {
            cameraStatus = e.localizedMessage?.takeIf { it.isNotBlank() }?.take(160) ?: "Could not initialize the camera (${e.javaClass.simpleName})."
        }
    }
    DisposableEffect(cameraProvider) {
        onDispose {
            activeRecording?.stop()
            cameraProvider?.unbindAll()
        }
    }

    Dialog(
        onDismissRequest = { if (activeRecording == null) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = Color.Black) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().background(Color.Black).padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { if (activeRecording == null) onDismiss() }, enabled = activeRecording == null) { Icon(Icons.Default.Close, "Close camera", tint = Color.White) }
                    Text(if (mode == InAppCameraMode.PHOTO) "Take photo" else "Record study video", Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = {
                        lensFacing = if (activeLensFacing == CameraSelector.LENS_FACING_BACK) CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
                    }, enabled = hasCameraPermission && !recording) { Icon(Icons.Default.Cameraswitch, "Switch camera", tint = Color.White) }
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (hasCameraPermission) AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
                    if (cameraStatus.isNotBlank()) {
                        Surface(color = Color.Black.copy(alpha = .75f), shape = MaterialTheme.shapes.medium) {
                            Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(cameraStatus, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                                if (!hasCameraPermission) TextButton(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) { Text("Try camera permission again", color = Color.White) }
                            }
                        }
                    }
                }
                // Keep capture controls clear of Android's gesture/nav bar area.
                Row(
                    Modifier.fillMaxWidth().background(Color.Black).navigationBarsPadding().padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    if (mode == InAppCameraMode.PHOTO) {
                        FilledIconButton(
                            enabled = hasCameraPermission && imageCapture != null,
                            onClick = {
                                val capture = imageCapture ?: return@FilledIconButton
                                val parent = outputFile.parentFile
                                if (parent != null && !parent.exists()) parent.mkdirs()
                                capture.takePicture(
                                    ImageCapture.OutputFileOptions.Builder(outputFile).build(),
                                    mainExecutor,
                                    object : ImageCapture.OnImageSavedCallback {
                                        override fun onImageSaved(result: ImageCapture.OutputFileResults) = onPhotoCaptured(outputFile)
                                        override fun onError(exception: ImageCaptureException) { cameraStatus = exception.message ?: "Could not take the photo." }
                                    },
                                )
                            },
                            modifier = Modifier.size(68.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(containerColor = AppPalette.Accent),
                        ) { Icon(Icons.Default.PhotoCamera, "Take photo", tint = Color.White, modifier = Modifier.size(30.dp)) }
                    } else {
                        FilledIconButton(
                            enabled = hasCameraPermission && videoCapture != null,
                            onClick = {
                                val capture = videoCapture ?: return@FilledIconButton
                                if (activeRecording == null) {
                                    val parent = outputFile.parentFile
                                    if (parent != null && !parent.exists()) parent.mkdirs()
                                    try {
                                        activeRecording = capture.output.prepareRecording(context, FileOutputOptions.Builder(outputFile).build())
                                            .start(mainExecutor) { event ->
                                                when (event) {
                                                    is VideoRecordEvent.Start -> { recording = true; recordingSeconds = 0 }
                                                    is VideoRecordEvent.Finalize -> {
                                                        recording = false
                                                        activeRecording = null
                                                        if (event.hasError()) { outputFile.delete(); cameraStatus = "Video recording failed (${event.error}). Try again." }
                                                        else onVideoCaptured(outputFile)
                                                    }
                                                }
                                            }
                                    } catch (e: Exception) { cameraStatus = e.message ?: "Could not start video recording."; activeRecording = null }
                                } else {
                                    activeRecording?.stop()
                                }
                            },
                            modifier = Modifier.size(68.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(containerColor = if (recording) AppPalette.Danger else AppPalette.Accent),
                        ) {
                            if (recording) Icon(Icons.Default.Stop, "Stop recording", tint = Color.White, modifier = Modifier.size(30.dp))
                            else Icon(Icons.Default.Videocam, "Start recording", tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                    }
                }
                if (recording) Text("Recording · %02d:%02d".format(recordingSeconds / 60, recordingSeconds % 60), Modifier.fillMaxWidth().background(Color.Black).padding(bottom = 16.dp), color = Color.Red, style = MaterialTheme.typography.titleSmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

private suspend fun Context.awaitCameraProvider(): ProcessCameraProvider = suspendCancellableCoroutine { continuation ->
    val future = ProcessCameraProvider.getInstance(applicationContext)
    future.addListener({
        try {
            if (continuation.isActive) continuation.resume(future.get())
        } catch (e: Exception) {
            if (continuation.isActive) continuation.resumeWithException(e)
        }
    }, ContextCompat.getMainExecutor(this))
}
