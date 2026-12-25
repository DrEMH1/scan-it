package com.example.docscan.ui.camera

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.docscan.ui.common.fitRect
import java.util.concurrent.Executors

private const val MAX_GALLERY_PICK = 20

@Composable
fun CameraScreen(
    onAutoCropped: (pageId: String) -> Unit,
    onOpenManualCrop: (Uri) -> Unit,
    onGalleryPicked: (List<Uri>) -> Unit,
    onOpenPages: () -> Unit,
    onClose: () -> Unit,
    viewModel: CameraViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val detection by viewModel.detection.collectAsStateWithLifecycle()
    val autoCrop by viewModel.autoCropEnabled.collectAsStateWithLifecycle()
    val isProcessing by viewModel.isProcessing.collectAsStateWithLifecycle()
    val pages by viewModel.pageCount.collectAsStateWithLifecycle()

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasPermission = granted }

    val galleryPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(MAX_GALLERY_PICK)
    ) { uris -> if (uris.isNotEmpty()) onGalleryPicked(uris) }

    LaunchedEffect(Unit) {
        if (!hasPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    if (!hasPermission) {
        Box(
            Modifier.fillMaxSize().background(Color.Black).navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    "Camera permission is required to scan documents.",
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium
                )
                Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                    Text("Grant Camera Permission")
                }
                Surface(
                    onClick = {
                        galleryPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    shape = RoundedCornerShape(24.dp),
                    color = Color.White.copy(alpha = 0.16f)
                ) {
                    Text(
                        "Import from Gallery instead",
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                    )
                }
            }
        }
        return
    }

    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var torchOn by remember { mutableStateOf(false) }
    var captureError by remember { mutableStateOf<String?>(null) }

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FIT_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .build()
    }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val imageAnalysis = remember {
        ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setTargetResolution(Size(640, 480))
            .build()
            .also { analysis ->
                analysis.setAnalyzer(analysisExecutor) { frame -> viewModel.onFrame(frame) }
            }
    }

    DisposableEffect(Unit) {
        onDispose { analysisExecutor.shutdown() }
    }

    DisposableEffect(lifecycleOwner) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            val provider = future.get()
            val preview = Preview.Builder().build().also {
                it.surfaceProvider = previewView.surfaceProvider
            }
            provider.unbindAll()
            cameraRef = provider.bindToLifecycle(
                lifecycleOwner,
                CameraSelector.DEFAULT_BACK_CAMERA,
                preview,
                imageCapture,
                imageAnalysis
            )
        }, ContextCompat.getMainExecutor(context))
        onDispose { }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        LiveQuadOverlay(detection = detection, modifier = Modifier.fillMaxSize())

        // Top translucent bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
            ) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
            }

            // Auto-crop pill toggle
            Surface(
                onClick = viewModel::toggleAutoCrop,
                shape = RoundedCornerShape(24.dp),
                color = if (autoCrop) Color(0xFF0F766E) else Color.Black.copy(alpha = 0.55f)
            ) {
                Text(
                    text = if (autoCrop) "Auto Crop: ON" else "Auto Crop: OFF",
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            // Torch toggle
            Surface(
                onClick = {
                    val cam = cameraRef ?: return@Surface
                    if (cam.cameraInfo.hasFlashUnit()) {
                        torchOn = !torchOn
                        cam.cameraControl.enableTorch(torchOn)
                    }
                },
                shape = RoundedCornerShape(24.dp),
                color = if (torchOn) Color(0xFFF59E0B) else Color.Black.copy(alpha = 0.45f)
            ) {
                Text(
                    text = if (torchOn) "Flash ON" else "Flash",
                    color = if (torchOn) Color.Black else Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        // Bottom control bar with navigationBarsPadding so gesture bar never covers controls
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.55f))
                .navigationBarsPadding()
                .padding(top = 12.dp, bottom = 20.dp, start = 20.dp, end = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val statusText = when {
                isProcessing -> "Auto-cropping document…"
                captureError != null -> captureError!!
                detection.quad != null -> "Page detected — tap shutter"
                else -> "Hold steady over the document"
            }
            Text(
                text = statusText,
                color = if (detection.quad != null) Color(0xFF5EEAD4) else Color.White.copy(alpha = 0.85f),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Gallery button
                Surface(
                    onClick = {
                        galleryPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    shape = RoundedCornerShape(20.dp),
                    color = Color.White.copy(alpha = 0.16f)
                ) {
                    Text(
                        "Gallery",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                    )
                }

                // Big shutter button
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .border(4.dp, Color.White, CircleShape)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(if (detection.quad != null) Color(0xFF14B8A6) else Color.White)
                        .clickable(enabled = !isProcessing) {
                            captureError = null
                            viewModel.capture(
                                imageCapture = imageCapture,
                                onAutoCropped = onAutoCropped,
                                onOpenManualCrop = onOpenManualCrop,
                                onFailure = { captureError = it }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (isProcessing) {
                        CircularProgressIndicator(
                            color = Color(0xFF042F2E),
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                // Pages count shortcut
                Surface(
                    onClick = onOpenPages,
                    enabled = pages.isNotEmpty(),
                    shape = RoundedCornerShape(20.dp),
                    color = if (pages.isNotEmpty()) Color(0xFF0F766E) else Color.White.copy(alpha = 0.12f)
                ) {
                    Text(
                        if (pages.isEmpty()) "Pages" else "Pages (${pages.size})",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveQuadOverlay(detection: LiveDetection, modifier: Modifier) {
    Canvas(modifier) {
        val quad = detection.quad ?: return@Canvas
        if (detection.aspect <= 0f) return@Canvas
        val fit = fitRect(size.width, size.height, detection.aspect)
        val points = quad.corners.map { fit.toPixel(it) }

        val path = Path().apply {
            moveTo(points[0].x, points[0].y)
            points.drop(1).forEach { lineTo(it.x, it.y) }
            close()
        }
        // Soft translucent fill + crisp teal outline
        drawPath(path, color = Color(0x3314B8A6))
        drawPath(path, color = Color(0xFF2DD4BF), style = Stroke(width = 3.dp.toPx()))
        points.forEach { p ->
            drawCircle(color = Color.White, radius = 6.dp.toPx(), center = p)
            drawCircle(color = Color(0xFF0F766E), radius = 6.dp.toPx(), center = p, style = Stroke(2.dp.toPx()))
        }
    }
}
