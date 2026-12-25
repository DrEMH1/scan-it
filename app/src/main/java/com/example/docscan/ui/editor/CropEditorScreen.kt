package com.example.docscan.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.docscan.core.imaging.NormalizedPoint
import com.example.docscan.core.imaging.Quad
import com.example.docscan.ui.common.FitRect
import com.example.docscan.ui.common.fitRect
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CropEditorScreen(
    onPageCropped: (String) -> Unit,
    onBack: () -> Unit,
    viewModel: CropEditorViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = Color(0xFF0B1214),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF0B1214),
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                ),
                title = { Text("Adjust Crop") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                color = Color(0xFF131D20),
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = viewModel::autoDetect,
                        enabled = state.preview != null && !state.isDetecting && !state.isSaving
                    ) { Text("Auto") }
                    OutlinedButton(
                        onClick = viewModel::resetCrop,
                        enabled = state.quad != null && !state.isSaving
                    ) { Text("Reset") }
                    Button(
                        onClick = { viewModel.confirmCrop(onPageCropped) },
                        enabled = state.quad != null && !state.isSaving,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (state.isSaving) "Cropping…" else "Crop & Continue")
                    }
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0B1214))
                .padding(padding)
                .padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            val preview = state.preview
            val quad = state.quad
            val errorMessage = state.error

            when {
                errorMessage != null -> Text(errorMessage, color = Color.White)
                preview == null || quad == null -> CircularProgressIndicator(color = Color(0xFF2DD4BF))
                else -> {
                    val image = remember(preview) { preview.asImageBitmap() }
                    CropCanvas(
                        image = image,
                        quad = quad,
                        onCornerDrag = viewModel::moveCorner,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            if (state.isDetecting || state.isSaving) {
                CircularProgressIndicator(color = Color(0xFF2DD4BF))
            }
        }
    }
}

@Composable
private fun CropCanvas(
    image: ImageBitmap,
    quad: Quad,
    onCornerDrag: (index: Int, delta: NormalizedPoint) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = Color(0xFF2DD4BF)
    val touchRadiusPx = with(LocalDensity.current) { 38.dp.toPx() }
    val handleRadiusPx = with(LocalDensity.current) { 12.dp.toPx() }
    val strokePx = with(LocalDensity.current) { 2.5.dp.toPx() }

    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    val fit: FitRect = fitRect(
        containerSize.width.toFloat(),
        containerSize.height.toFloat(),
        image.width.toFloat() / image.height
    )

    val currentQuad by rememberUpdatedState(quad)
    val currentFit by rememberUpdatedState(fit)
    val currentOnDrag by rememberUpdatedState(onCornerDrag)

    Canvas(
        modifier = modifier
            .onSizeChanged { containerSize = it }
            .pointerInput(Unit) {
                var activeCorner = -1
                detectDragGestures(
                    onDragStart = { touch ->
                        activeCorner = nearestCorner(
                            quad = currentQuad,
                            fit = currentFit,
                            touch = touch,
                            radius = touchRadiusPx
                        )
                    },
                    onDragEnd = { activeCorner = -1 },
                    onDragCancel = { activeCorner = -1 },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val f = currentFit
                        if (activeCorner >= 0 && f.width > 0f && f.height > 0f) {
                            currentOnDrag(
                                activeCorner,
                                NormalizedPoint(
                                    x = dragAmount.x / f.width,
                                    y = dragAmount.y / f.height
                                )
                            )
                        }
                    }
                )
            }
    ) {
        drawImage(
            image = image,
            dstOffset = IntOffset(fit.left.roundToInt(), fit.top.roundToInt()),
            dstSize = IntSize(fit.width.roundToInt(), fit.height.roundToInt())
        )

        val points = quad.corners.map { fit.toPixel(it) }

        // Darken everything outside the selected quad so the page pops
        val scrim = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(androidx.compose.ui.geometry.Rect(fit.left, fit.top, fit.left + fit.width, fit.top + fit.height))
            moveTo(points[0].x, points[0].y)
            points.drop(1).forEach { lineTo(it.x, it.y) }
            close()
        }
        drawPath(scrim, color = Color.Black.copy(alpha = 0.45f))

        val outline = Path().apply {
            moveTo(points[0].x, points[0].y)
            points.drop(1).forEach { lineTo(it.x, it.y) }
            close()
        }
        drawPath(outline, color = accent, style = Stroke(width = strokePx))

        points.forEach { p ->
            drawCircle(color = Color.White, radius = handleRadiusPx, center = p)
            drawCircle(
                color = accent,
                radius = handleRadiusPx,
                center = p,
                style = Stroke(width = strokePx)
            )
        }
    }
}

private fun nearestCorner(quad: Quad, fit: FitRect, touch: Offset, radius: Float): Int {
    var best = -1
    var bestDistance = radius
    quad.corners.forEachIndexed { index, corner ->
        val distance = (fit.toPixel(corner) - touch).getDistance()
        if (distance <= bestDistance) {
            best = index
            bestDistance = distance
        }
    }
    return best
}
