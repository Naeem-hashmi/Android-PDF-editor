package com.naeemhashmi.pdfeditor.ui.scan

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.os.Bundle
import android.util.Size
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.naeemhashmi.pdfeditor.PdfEditorApp
import com.naeemhashmi.pdfeditor.core.image.DocumentDetector
import com.naeemhashmi.pdfeditor.core.pdf.ImageDecoder
import com.naeemhashmi.pdfeditor.ui.components.rememberDragReadyVibration
import com.naeemhashmi.pdfeditor.ui.theme.PdfEditorTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.abs

/**
 * The built-in document camera. The shutter is manual by default; auto capture is an option the
 * user can switch on. A live outline shows the detected page, and a spoken status line tells
 * TalkBack users whether a page is in view. Returns the photos; the page is flattened later from
 * the detected corners (and can be adjusted).
 */
class CameraActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val maxPages = intent.getIntExtra(EXTRA_MAX_PAGES, 100)
        setContent {
            PdfEditorTheme(darkTheme = true, dynamicColor = false) {
                CameraScreen(
                    maxPages = maxPages,
                    onDone = { files, fromGallery ->
                        setResult(
                            RESULT_OK,
                            Intent().putStringArrayListExtra(EXTRA_URIS, ArrayList(files.map { Uri.fromFile(it).toString() }))
                                .putStringArrayListExtra(EXTRA_GALLERY, ArrayList(files.filter { it in fromGallery }.map { Uri.fromFile(it).toString() })),
                        )
                        finish()
                    },
                    onCancel = { setResult(RESULT_CANCELED); finish() },
                )
            }
        }
    }

    /** Photos in page order; [fromGallery] were picked from the gallery rather than taken. */
    data class Result(val uris: List<Uri>, val fromGallery: Set<Uri>)

    /** Input: the most pages to take (1 for a retake). */
    class Contract : ActivityResultContract<Int, Result>() {
        override fun createIntent(context: Context, input: Int) = Intent(context, CameraActivity::class.java).putExtra(EXTRA_MAX_PAGES, input)
        override fun parseResult(resultCode: Int, intent: Intent?): Result =
            if (resultCode != Activity.RESULT_OK) Result(emptyList(), emptySet())
            else Result(
                intent?.getStringArrayListExtra(EXTRA_URIS).orEmpty().map(Uri::parse),
                intent?.getStringArrayListExtra(EXTRA_GALLERY).orEmpty().map(Uri::parse).toSet(),
            )
    }

    companion object {
        private const val EXTRA_MAX_PAGES = "max_pages"
        private const val EXTRA_URIS = "uris"
        private const val EXTRA_GALLERY = "gallery"
    }
}

private enum class FrameStatus(val message: String) {
    STARTING("Starting the camera"),
    SEARCHING("Looking for a page. Hold the phone above it, with some table around the edges."),
    FOUND("Page found. Hold steady and take the photo."),
    STEADY("Page found and steady."),
}

@Composable
private fun CameraScreen(maxPages: Int, onDone: (List<File>, Set<File>) -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val settings = (context.applicationContext as PdfEditorApp).settings
    val autoCapture by settings.autoCapture.collectAsState()
    val buzz = rememberDragReadyVibration()

    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) askPermission.launch(Manifest.permission.CAMERA) }

    val shots = remember { mutableStateListOf<File>() }
    val fromGallery = remember { mutableSetOf<File>() }
    val scope = rememberCoroutineScope()
    fun finishWith() = onDone(shots.toList(), fromGallery.toSet())
    // Gallery photos are copied in right away, so they stay readable after this screen closes.
    val gallery = rememberLauncherForActivityResult(
        if (maxPages > 1) ActivityResultContracts.PickMultipleVisualMedia(maxPages) else ActivityResultContracts.PickMultipleVisualMedia(2),
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val dir = File(context.cacheDir, "camera").apply { mkdirs() }
            val copies = withContext(Dispatchers.IO) {
                uris.take(maxPages - shots.size).mapIndexedNotNull { i, uri ->
                    runCatching {
                        val file = File(dir, "gallery_${System.currentTimeMillis()}_$i.jpg")
                        context.contentResolver.openInputStream(uri)!!.use { input -> file.outputStream().use { input.copyTo(it) } }
                        file
                    }.getOrNull()
                }
            }
            shots += copies
            fromGallery += copies
            if (shots.size >= maxPages) finishWith()
        }
    }
    var corners by remember { mutableStateOf<List<Float>?>(null) }
    var status by remember { mutableStateOf(FrameStatus.STARTING) }
    var torch by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var askDiscard by remember { mutableStateOf(false) }
    val capture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            // The sharpest page the camera can take: its highest 4:3 resolution, near-lossless JPEG.
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                    .build(),
            )
            .setJpegQuality(95)
            .build()
    }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) { onDispose { analysisExecutor.shutdown() } }

    fun cancel() { if (shots.isEmpty()) onCancel() else askDiscard = true }

    fun takePhoto() {
        if (busy || shots.size >= maxPages) return
        busy = true
        val file = File(File(context.cacheDir, "camera").apply { mkdirs() }, "page_${System.currentTimeMillis()}.jpg")
        capture.takePicture(
            ImageCapture.OutputFileOptions.Builder(file).build(),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    busy = false
                    buzz()
                    shots += file
                    if (shots.size >= maxPages) finishWith()
                }
                override fun onError(exception: ImageCaptureException) { busy = false }
            },
        )
    }

    // Auto capture: shoot once the outline has held still for a moment, then wait for the next page.
    val auto = remember { AutoShutter() }
    LaunchedEffect(corners, autoCapture) {
        if (autoCapture && auto.shouldShoot(corners) && !busy) takePhoto()
    }
    LaunchedEffect(corners) {
        status = when {
            camera == null -> FrameStatus.STARTING
            corners == null -> FrameStatus.SEARCHING
            auto.isSteady -> FrameStatus.STEADY
            else -> FrameStatus.FOUND
        }
    }

    BackHandler { cancel() }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            // Top bar: close, flash, auto capture.
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = ::cancel) { Icon(Icons.Filled.Close, "Close camera", tint = Color.White) }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { torch = !torch; camera?.cameraControl?.enableTorch(torch) }) {
                    Icon(if (torch) Icons.Outlined.FlashOn else Icons.Outlined.FlashOff, if (torch) "Turn light off" else "Turn light on", tint = Color.White)
                }
                Row(
                    Modifier.clip(RoundedCornerShape(20.dp)).clickable(role = Role.Switch) { settings.setAutoCapture(!autoCapture) }
                        .semantics(mergeDescendants = true) { stateDescription = if (autoCapture) "On" else "Off" }
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Auto capture", color = Color.White, style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.width(6.dp))
                    Switch(checked = autoCapture, onCheckedChange = null)
                }
            }

            // Preview with the detected page outline.
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (!granted) {
                    Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Pagewell needs the camera to scan pages. Photos stay on your phone.", color = Color.White)
                        Button(onClick = { askPermission.launch(Manifest.permission.CAMERA) }) { Text("Allow camera") }
                    }
                } else {
                    Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f)) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize().semantics { contentDescription = "Camera view" },
                            factory = { ctx ->
                                PreviewView(ctx).apply {
                                    scaleType = PreviewView.ScaleType.FIT_CENTER
                                    bindCamera(ctx, lifecycleOwner, this, capture, analysisExecutor, onCamera = { camera = it }) { found ->
                                        auto.observe(found)
                                        corners = found
                                    }
                                }
                            },
                        )
                        corners?.let { c ->
                            Canvas(Modifier.fillMaxSize()) {
                                val path = Path().apply {
                                    moveTo(c[0] * size.width, c[1] * size.height)
                                    for (k in 1 until 4) lineTo(c[k * 2] * size.width, c[k * 2 + 1] * size.height)
                                    close()
                                }
                                drawPath(path, Color(0x3300E676))
                                drawPath(path, Color(0xFF00E676), style = Stroke(width = 3.dp.toPx()))
                                for (k in 0 until 4) drawCircle(Color.White, 6.dp.toPx(), Offset(c[k * 2] * size.width, c[k * 2 + 1] * size.height))
                            }
                        }
                    }
                }
            }

            Text(
                if (shots.isNotEmpty() && status != FrameStatus.STARTING) "${status.message} ${shots.size} taken." else status.message,
                color = Color.White, style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )

            // Bottom bar: last photo, shutter, done.
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        enabled = shots.size < maxPages,
                    ) { Icon(Icons.Outlined.PhotoLibrary, "Add photos from gallery", tint = Color.White) }
                    shots.lastOrNull()?.let { LastShot(it, shots.size) }
                }
                Surface(
                    shape = CircleShape, color = Color.White,
                    modifier = Modifier.size(80.dp).border(4.dp, Color(0xFFC62828), CircleShape)
                        .clickable(enabled = granted && !busy, role = Role.Button, onClickLabel = "Take photo") { takePhoto() }
                        .semantics { contentDescription = "Take photo of page ${shots.size + 1}" },
                ) {
                    Box(contentAlignment = Alignment.Center) { if (busy) CircularProgressIndicator(Modifier.size(32.dp), color = Color(0xFFC62828)) }
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    Button(
                        onClick = { finishWith() }, enabled = shots.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828), contentColor = Color.White),
                    ) { Text(if (shots.isEmpty()) "Done" else "Done · ${shots.size}") }
                }
            }
        }
    }

    if (askDiscard) {
        AlertDialog(
            onDismissRequest = { askDiscard = false },
            title = { Text("Discard ${shots.size} photo${if (shots.size == 1) "" else "s"}?") },
            text = { Text("Tap Keep to use the photos you have taken.") },
            confirmButton = { TextButton(onClick = { askDiscard = false; finishWith() }) { Text("Keep") } },
            dismissButton = { TextButton(onClick = { askDiscard = false; onCancel() }) { Text("Discard") } },
        )
    }
}

@Composable
private fun LastShot(file: File, count: Int) {
    val bitmap by produceState<Bitmap?>(null, file) {
        value = withContext(Dispatchers.IO) { runCatching { ImageDecoder.decode(file, 200) }.getOrNull() }
    }
    Box(Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)).background(Color.DarkGray).semantics { contentDescription = "$count taken" }) {
        bitmap?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        Surface(shape = CircleShape, color = Color(0xFFC62828), modifier = Modifier.align(Alignment.TopEnd).padding(2.dp)) {
            Text("$count", color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp))
        }
    }
}

/** Fires once when the page outline has stayed still for three frames, then waits for a new page. */
private class AutoShutter {
    private var last: List<Float>? = null
    private var stableFrames = 0
    private var armed = true
    private var shotAt: List<Float>? = null
    val isSteady get() = stableFrames >= 3

    fun observe(c: List<Float>?) {
        val prev = last
        stableFrames = if (c != null && prev != null && moved(c, prev) < 0.02f) stableFrames + 1 else 0
        last = c
        val shot = shotAt
        if (!armed && (c == null || (shot != null && moved(c, shot) > 0.1f))) { armed = true; shotAt = null }
    }

    fun shouldShoot(c: List<Float>?): Boolean {
        if (c == null || !armed || !isSteady) return false
        armed = false
        shotAt = c
        return true
    }

    private fun moved(a: List<Float>, b: List<Float>) = a.indices.maxOf { abs(a[it] - b[it]) }
}

/** Binds preview, photo capture and page detection to the screen's lifecycle. */
private fun bindCamera(
    context: Context,
    owner: androidx.lifecycle.LifecycleOwner,
    view: PreviewView,
    capture: ImageCapture,
    executor: java.util.concurrent.Executor,
    onCamera: (Camera) -> Unit,
    onCorners: (List<Float>?) -> Unit,
) {
    val providerFuture = ProcessCameraProvider.getInstance(context)
    providerFuture.addListener({
        val provider = providerFuture.get()
        val ratio = ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
        val preview = Preview.Builder().setResolutionSelector(ratio.build()).build().also { it.surfaceProvider = view.surfaceProvider }
        val analysis = ImageAnalysis.Builder()
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
                    .build(),
            )
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            .build()
        var lastRun = 0L
        val main = ContextCompat.getMainExecutor(context)
        analysis.setAnalyzer(executor) { proxy ->
            try {
                val now = System.currentTimeMillis()
                if (now - lastRun >= 250) {
                    lastRun = now
                    val frame = proxy.toBitmap()
                    val rotation = proxy.imageInfo.rotationDegrees
                    val upright = if (rotation == 0) frame else Bitmap.createBitmap(frame, 0, 0, frame.width, frame.height, Matrix().apply { postRotate(rotation.toFloat()) }, false)
                    val found = runCatching { DocumentDetector.detect(upright) }.getOrNull()
                    main.execute { onCorners(found) }
                }
            } finally {
                proxy.close()
            }
        }
        runCatching {
            provider.unbindAll()
            onCamera(provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture, analysis))
        }
    }, ContextCompat.getMainExecutor(context))
}
