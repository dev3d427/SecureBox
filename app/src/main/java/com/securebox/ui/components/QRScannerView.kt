package com.securebox.ui.components

import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.securebox.logging.LogManager
import com.securebox.ui.theme.AccentCyan
import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer
import java.util.concurrent.Executors

private const val TAG = "QRScannerView"

@Composable
fun QRScannerView(
    onQRCodeScanned: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var lastScannedCode by remember { mutableStateOf<String?>(null) }

    // Animated scan line
    val infiniteTransition = rememberInfiniteTransition(label = "scanLine")
    val scanLineOffset by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scanLineOffset"
    )

    Box(modifier = modifier) {
        AndroidView(
            factory = { ctx ->
                LogManager.d(TAG, "Initializing QR scanner camera")
                val previewView = PreviewView(ctx).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                }

                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                cameraProviderFuture.addListener({
                    LogManager.d(TAG, "Camera provider ready")
                    val cameraProvider = cameraProviderFuture.get()

                    val preview = Preview.Builder()
                        .build()
                        .also { it.setSurfaceProvider(previewView.surfaceProvider) }

                    val imageAnalysis = ImageAnalysis.Builder()
                        .setTargetResolution(Size(1280, 720))
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also { analysis ->
                            analysis.setAnalyzer(
                                Executors.newSingleThreadExecutor(),
                                QRCodeAnalyzer { result ->
                                    if (result != lastScannedCode) {
                                        LogManager.i(TAG, "QR code detected: ${result.take(50)}${if (result.length > 50) "..." else ""}")
                                        lastScannedCode = result
                                        onQRCodeScanned(result)
                                    }
                                }
                            )
                        }

                    val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

                    try {
                        cameraProvider.unbindAll()
                        cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            cameraSelector,
                            preview,
                            imageAnalysis
                        )
                        LogManager.i(TAG, "Camera bound to lifecycle successfully")
                    } catch (e: Exception) {
                        LogManager.e(TAG, "Failed to bind camera to lifecycle", e)
                    }
                }, ContextCompat.getMainExecutor(ctx))

                previewView
            },
            modifier = Modifier.fillMaxSize()
        )

        // Overlay with scan frame
        ScanOverlay(
            scanLineOffset = scanLineOffset,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun ScanOverlay(
    scanLineOffset: Float,
    modifier: Modifier = Modifier
) {
    val overlayColor = Color.Black.copy(alpha = 0.6f)
    val frameColor = AccentCyan
    val scanLineColor = AccentCyan.copy(alpha = 0.8f)

    Canvas(modifier = modifier) {
        val canvasWidth = size.width
        val canvasHeight = size.height

        // Scan frame size and position
        val frameSize = minOf(canvasWidth, canvasHeight) * 0.7f
        val frameLeft = (canvasWidth - frameSize) / 2
        val frameTop = (canvasHeight - frameSize) / 2
        val cornerRadius = 16.dp.toPx()

        // Create path for the scan frame cutout
        val framePath = Path().apply {
            addRoundRect(
                RoundRect(
                    rect = Rect(frameLeft, frameTop, frameLeft + frameSize, frameTop + frameSize),
                    cornerRadius = CornerRadius(cornerRadius)
                )
            )
        }

        // Draw dark overlay with cutout
        clipPath(framePath, clipOp = ClipOp.Difference) {
            drawRect(overlayColor)
        }

        // Draw frame border
        drawRoundRect(
            color = frameColor,
            topLeft = Offset(frameLeft, frameTop),
            size = androidx.compose.ui.geometry.Size(frameSize, frameSize),
            cornerRadius = CornerRadius(cornerRadius),
            style = Stroke(width = 3.dp.toPx())
        )

        // Draw corner accents
        val cornerLength = 30.dp.toPx()
        val cornerWidth = 4.dp.toPx()

        // Top-left corner
        drawLine(
            color = frameColor,
            start = Offset(frameLeft, frameTop + cornerRadius),
            end = Offset(frameLeft, frameTop + cornerLength),
            strokeWidth = cornerWidth
        )
        drawLine(
            color = frameColor,
            start = Offset(frameLeft + cornerRadius, frameTop),
            end = Offset(frameLeft + cornerLength, frameTop),
            strokeWidth = cornerWidth
        )

        // Top-right corner
        drawLine(
            color = frameColor,
            start = Offset(frameLeft + frameSize, frameTop + cornerRadius),
            end = Offset(frameLeft + frameSize, frameTop + cornerLength),
            strokeWidth = cornerWidth
        )
        drawLine(
            color = frameColor,
            start = Offset(frameLeft + frameSize - cornerRadius, frameTop),
            end = Offset(frameLeft + frameSize - cornerLength, frameTop),
            strokeWidth = cornerWidth
        )

        // Bottom-left corner
        drawLine(
            color = frameColor,
            start = Offset(frameLeft, frameTop + frameSize - cornerRadius),
            end = Offset(frameLeft, frameTop + frameSize - cornerLength),
            strokeWidth = cornerWidth
        )
        drawLine(
            color = frameColor,
            start = Offset(frameLeft + cornerRadius, frameTop + frameSize),
            end = Offset(frameLeft + cornerLength, frameTop + frameSize),
            strokeWidth = cornerWidth
        )

        // Bottom-right corner
        drawLine(
            color = frameColor,
            start = Offset(frameLeft + frameSize, frameTop + frameSize - cornerRadius),
            end = Offset(frameLeft + frameSize, frameTop + frameSize - cornerLength),
            strokeWidth = cornerWidth
        )
        drawLine(
            color = frameColor,
            start = Offset(frameLeft + frameSize - cornerRadius, frameTop + frameSize),
            end = Offset(frameLeft + frameSize - cornerLength, frameTop + frameSize),
            strokeWidth = cornerWidth
        )

        // Animated scan line
        val scanLineY = frameTop + cornerRadius + (frameSize - 2 * cornerRadius) * scanLineOffset
        drawLine(
            color = scanLineColor,
            start = Offset(frameLeft + cornerRadius, scanLineY),
            end = Offset(frameLeft + frameSize - cornerRadius, scanLineY),
            strokeWidth = 2.dp.toPx()
        )
    }
}

private class QRCodeAnalyzer(
    private val onQRCodeDetected: (String) -> Unit
) : ImageAnalysis.Analyzer {

    private val reader = MultiFormatReader().apply {
        setHints(
            mapOf(
                DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
                DecodeHintType.TRY_HARDER to true
            )
        )
    }

    @androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        val mediaImage = imageProxy.image
        if (mediaImage != null) {
            val buffer = mediaImage.planes[0].buffer
            val bytes = ByteArray(buffer.remaining())
            buffer.get(bytes)

            val width = mediaImage.width
            val height = mediaImage.height

            val source = PlanarYUVLuminanceSource(
                bytes,
                width,
                height,
                0,
                0,
                width,
                height,
                false
            )

            val binaryBitmap = BinaryBitmap(HybridBinarizer(source))

            try {
                val result = reader.decode(binaryBitmap)
                onQRCodeDetected(result.text)
            } catch (e: NotFoundException) {
                // No QR code found, continue scanning
            } catch (e: Exception) {
                LogManager.w(TAG, "Error analyzing image for QR code: ${e.message}")
            }
        }

        imageProxy.close()
    }
}
