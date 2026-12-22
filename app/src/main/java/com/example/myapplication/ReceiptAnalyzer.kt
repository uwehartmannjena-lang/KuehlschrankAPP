// FIX: ML Kit Decisions API als lokaler Schärfe-Check vor dem Kassenbon-Scan integriert
package com.example.myapplication

import android.media.Image
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.example.myapplication.data.MlKitHelper
import com.example.myapplication.data.ReceiptSharpnessChecker
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/**
 * ImageAnalyzer für CameraX, der vor der ML Kit Text Recognition V2 einen schnellen lokalen
 * Schärfe- & Lesbarkeits-Check über die ML Kit Decisions API (AICore / Gemini Nano) ausführt.
 * Auf nicht unterstützten Geräten greift nahtlos der bestehende Scan-Ablauf als Fallback.
 */
class ReceiptAnalyzer(
    private val onVisionTextDetected: (Text) -> Unit,
    private val onSharpnessStatusChanged: ((isSharp: Boolean, confidence: Float, hint: String?) -> Unit)? = null,
    private val sharpnessChecker: ReceiptSharpnessChecker = ReceiptSharpnessChecker()
) : ImageAnalysis.Analyzer {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val isProcessingFrame = AtomicBoolean(false)
    private val isClosed = AtomicBoolean(false) // FIX: Secure close against race conditions

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        if (isClosed.get()) {
            imageProxy.close()
            return
        }

        val mediaImage = imageProxy.image
        if (mediaImage == null || !isProcessingFrame.compareAndSet(false, true)) {
            imageProxy.close()
            return
        }

        val rotationDegrees = imageProxy.imageInfo.rotationDegrees

        // FIX: Check scope.isActive and isClosed strictly before toBitmap()
        if (!scope.isActive || isClosed.get()) {
            isProcessingFrame.set(false)
            imageProxy.close()
            return
        }

        val previewBitmap = try {
            imageProxy.toBitmap()
        } catch (_: Throwable) {
            null
        }

        if (previewBitmap == null) {
            runTextRecognition(mediaImage, rotationDegrees, imageProxy)
            return
        }

        scope.launch {
            try {
                if (isClosed.get()) {
                    isProcessingFrame.set(false)
                    imageProxy.close()
                    return@launch
                }
                val decision = sharpnessChecker.evaluateReusable(previewBitmap)
                if (decision.usedDecisionsApi && !decision.isSharpAndReadable) {
                    // FIX: Switch to Dispatchers.Main for UI callback onSharpnessStatusChanged
                    withContext(Dispatchers.Main) {
                        onSharpnessStatusChanged?.invoke(
                            false,
                            decision.confidence,
                            decision.hint ?: MlKitHelper.BLURRY_RECEIPT_HINT
                        )
                    }
                    isProcessingFrame.set(false)
                    imageProxy.close()
                } else {
                    withContext(Dispatchers.Main) {
                        onSharpnessStatusChanged?.invoke(true, decision.confidence, null)
                    }
                    runTextRecognition(mediaImage, rotationDegrees, imageProxy)
                }
            } catch (_: CancellationException) {
                isProcessingFrame.set(false)
                imageProxy.close()
            } catch (_: Throwable) {
                runTextRecognition(mediaImage, rotationDegrees, imageProxy)
            } finally {
                if (!previewBitmap.isRecycled) {
                    runCatching { previewBitmap.recycle() }
                }
            }
        }
    }

    private fun runTextRecognition(
        mediaImage: Image,
        rotationDegrees: Int,
        imageProxy: ImageProxy
    ) {
        try {
            val image = InputImage.fromMediaImage(mediaImage, rotationDegrees)
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    onVisionTextDetected(visionText)
                }
                .addOnFailureListener { it.printStackTrace() }
                .addOnCompleteListener {
                    isProcessingFrame.set(false)
                    imageProxy.close()
                }
        } catch (e: Throwable) {
            e.printStackTrace()
            isProcessingFrame.set(false)
            imageProxy.close()
        }
    }

    // FIX: Secure close() against race conditions and ensure clean closure
    fun close() {
        if (isClosed.compareAndSet(false, true)) {
            scope.cancel()
            sharpnessChecker.close()
            runCatching { recognizer.close() }
        }
    }
}
