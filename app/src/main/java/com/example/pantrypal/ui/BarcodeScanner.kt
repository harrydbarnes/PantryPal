package com.example.pantrypal.ui

import androidx.camera.core.CameraSelector
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.max

private val VIEWFINDER_CORNER_RADIUS = 16.dp
private val VIEWFINDER_STROKE_WIDTH = 4.dp
private val VIEWFINDER_PADDING = 32.dp
private val VIEWFINDER_ASPECT_RATIO = 0.6f
private val VIEWFINDER_CENTER_Y_PERCENT = 0.3f

// Helper class to pass data to analyzer
private data class ScannerConfig(
    val viewSize: Size = Size.Zero,
    val viewfinderRect: Rect = Rect.Zero
)

@Composable
fun BarcodeScanner(
    modifier: Modifier = Modifier,
    viewfinderAspectRatio: Float = VIEWFINDER_ASPECT_RATIO,
    onBarcodeDetected: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val cameraProviderFuture = remember(context) { ProcessCameraProvider.getInstance(context) }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val scannerConfig = remember { AtomicReference(ScannerConfig()) }
    val disposed = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    val providerRef = remember { AtomicReference<ProcessCameraProvider?>(null) }
    val previewRef = remember { AtomicReference<Preview?>(null) }
    val analysisRef = remember { AtomicReference<ImageAnalysis?>(null) }
    val scanner = remember { BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS).build()) }
    val currentOnBarcode by rememberUpdatedState(onBarcodeDetected)
    var cameraError by remember { mutableStateOf<String?>(null) }
    var starting by remember { mutableStateOf(true) }

    DisposableEffect(Unit) {
        onDispose {
            disposed.set(true)
            analysisRef.get()?.clearAnalyzer()
            val owned = listOfNotNull(previewRef.get(), analysisRef.get()).toTypedArray()
            if (owned.isNotEmpty()) providerRef.get()?.unbind(*owned)
            scanner.close()
            cameraExecutor.shutdown()
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val previewView = PreviewView(ctx)

                cameraProviderFuture.addListener({
                    if (disposed.get()) return@addListener
                    val cameraProvider = try { cameraProviderFuture.get() } catch (error: Exception) {
                        starting = false
                        cameraError = "Camera unavailable. Return and try again, or use manual entry."
                        return@addListener
                    }
                    providerRef.set(cameraProvider)
                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }

                    val imageAnalysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also {
                            it.setAnalyzer(cameraExecutor) { imageProxy ->
                                processImageProxy(scanner, imageProxy, { if (!disposed.get()) currentOnBarcode(it) }, scannerConfig.get())
                            }
                        }

                    try {
                        previewRef.set(preview)
                        analysisRef.set(imageAnalysis)
                        cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            imageAnalysis
                        )
                        starting = false
                    } catch (exc: Exception) {
                        starting = false
                        cameraError = "Camera could not start. Return and try again, or use manual entry."
                        android.util.Log.e("BarcodeScanner", "Use case binding failed", exc)
                    }
                }, ContextCompat.getMainExecutor(ctx))
                previewView
            }
        )

        if (starting) androidx.compose.material3.CircularProgressIndicator()
        cameraError?.let { androidx.compose.material3.Text(it, color = androidx.compose.ui.graphics.Color.White) }

        // Viewfinder overlay
        Canvas(modifier = Modifier.fillMaxSize()) {
            val width = size.width
            val height = size.height

            // Calculate viewfinder rect (wider and rectangular)
            val padding = VIEWFINDER_PADDING.toPx()
            // Use min of width/height to ensure it fits on screen (e.g. tablet landscape)
            val minDim = kotlin.math.min(width, height)
            val rectWidth = minDim - (padding * 2)
            val rectHeight = rectWidth * viewfinderAspectRatio
            val left = (width - rectWidth) / 2
            val top = (height * VIEWFINDER_CENTER_Y_PERCENT) - (rectHeight / 2)
            val rect = Rect(left, top, left + rectWidth, top + rectHeight)

            // Update config for analyzer
            scannerConfig.set(ScannerConfig(Size(width, height), rect))

            // Draw dimmed background
            val path = Path().apply {
                addRect(Rect(0f, 0f, width, height))
            }
            val holePath = Path().apply {
                addRoundRect(RoundRect(rect, CornerRadius(VIEWFINDER_CORNER_RADIUS.toPx())))
            }
            val difference = Path.combine(PathOperation.Difference, path, holePath)

            // Fixed high-contrast colours are intentional over unpredictable camera content.
            drawPath(difference, Color.Black.copy(alpha = 0.5f))

            drawRoundRect(
                color = Color.White,
                topLeft = Offset(left, top),
                size = Size(rectWidth, rectHeight),
                cornerRadius = CornerRadius(VIEWFINDER_CORNER_RADIUS.toPx()),
                style = Stroke(width = VIEWFINDER_STROKE_WIDTH.toPx())
            )
        }
    }
}

@OptIn(ExperimentalGetImage::class)
private fun processImageProxy(
    scanner: com.google.mlkit.vision.barcode.BarcodeScanner,
    imageProxy: ImageProxy,
    onBarcodeDetected: (String) -> Unit,
    config: ScannerConfig
) {
    val mediaImage = imageProxy.image
    if (mediaImage != null) {
        val task = try {
            scanner.process(InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees))
        } catch (error: RuntimeException) {
            imageProxy.close()
            android.util.Log.w("BarcodeScanner", "Could not analyse frame", error)
            return
        }
        task
            .addOnSuccessListener { barcodes ->
                for (barcode in barcodes) {
                    if (isBarcodeInViewfinder(barcode, imageProxy, config)) {
                        barcode.rawValue?.let {
                            onBarcodeDetected(it)
                            return@addOnSuccessListener
                        }
                    }
                }
            }
            .addOnFailureListener { e ->
                android.util.Log.e("BarcodeScanner", "Barcode processing failed", e)
            }
            .addOnCompleteListener {
                imageProxy.close()
            }
    } else {
        imageProxy.close()
    }
}

private fun isBarcodeInViewfinder(barcode: Barcode, imageProxy: ImageProxy, config: ScannerConfig): Boolean {
    val box = barcode.boundingBox ?: return false
    if (config.viewSize == Size.Zero) return true // default allow if UI not ready

    // Map box to View coordinates
    // 1. Get rotated image dimensions
    val rotation = imageProxy.imageInfo.rotationDegrees
    val imgW = imageProxy.width.toFloat()
    val imgH = imageProxy.height.toFloat()
    val (rotatedW, rotatedH) = if (rotation == 90 || rotation == 270) {
        imgH to imgW
    } else {
        imgW to imgH
    }

    // 2. Calculate Scale and Offset for FILL_VIEWPORT (CenterCrop)
    val viewW = config.viewSize.width
    val viewH = config.viewSize.height
    val scale = max(viewW / rotatedW, viewH / rotatedH)
    val scaledW = rotatedW * scale
    val scaledH = rotatedH * scale
    val offsetX = (viewW - scaledW) / 2
    val offsetY = (viewH - scaledH) / 2

    // 3. Map the barcode bounding box to view coordinates
    val transformPoint: (Float, Float) -> Offset = { x, y ->
        val (rotatedX, rotatedY) = rotatePoint(x, y, rotation, imgW, imgH)
        Offset(
            x = rotatedX * scale + offsetX,
            y = rotatedY * scale + offsetY
        )
    }

    val corners = barcode.cornerPoints
    if (corners.isNullOrEmpty()) {
        // Fallback to center point check if corner points are not available
        val centerInView = transformPoint(box.centerX().toFloat(), box.centerY().toFloat())
        return config.viewfinderRect.contains(centerInView)
    }

    val mappedCorners = corners.map { point ->
        transformPoint(point.x.toFloat(), point.y.toFloat())
    }

    val mappedBoundingBox = Rect(
        left = mappedCorners.minOf { it.x },
        top = mappedCorners.minOf { it.y },
        right = mappedCorners.maxOf { it.x },
        bottom = mappedCorners.maxOf { it.y }
    )

    // 4. Check if the center of the mapped bounding box is inside the viewfinder
    return config.viewfinderRect.contains(mappedBoundingBox.center)
}

private fun rotatePoint(x: Float, y: Float, rotation: Int, width: Float, height: Float): Pair<Float, Float> {
    return when (rotation) {
        90 -> (height - y) to x
        180 -> (width - x) to (height - y)
        270 -> y to (width - x)
        else -> x to y
    }
}
