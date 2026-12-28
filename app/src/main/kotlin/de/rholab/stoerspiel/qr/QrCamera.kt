// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.qr

import android.util.Size
import androidx.camera.core.CameraInfoUnavailableException
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors

// The default of the analysis, about 640 x 480, cannot resolve the modules of a full code.
private val ANALYSIS_SIZE = Size(1920, 1080)

/**
 * The picture of the back camera; [onCode] gets the content of every code that is seen, on another thread and again
 * and again while it stays in sight. Only to be shown with the camera permission.
 */
@Composable
fun QrCamera(onCode: (String) -> Unit, onUnavailable: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val found by rememberUpdatedState(onCode)
    val unavailable by rememberUpdatedState(onUnavailable)
    val view = remember {
        PreviewView(context).apply {
            // A texture, which moves and is clipped with the page it lies on.
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    DisposableEffect(owner) {
        val executor = Executors.newSingleThreadExecutor()
        val preview = Preview.Builder().build().apply { surfaceProvider = view.surfaceProvider }
        val analysis = ImageAnalysis.Builder()
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(ANALYSIS_SIZE, ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER),
                    )
                    .build(),
            )
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
        analysis.setAnalyzer(executor) { image -> image.use { read(it)?.let(found) } }
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        var disposed = false
        future.addListener({
            if (disposed) return@addListener
            // The app may be installed on a device without any camera.
            try {
                val cameras = future.get()
                provider = cameras
                // No back camera: any other one reads a code as well.
                val selector = if (cameras.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                    CameraSelector.DEFAULT_BACK_CAMERA
                } else {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                }
                cameras.bindToLifecycle(owner, selector, preview, analysis)
            } catch (_: ExecutionException) {
                unavailable()
            } catch (_: CameraInfoUnavailableException) {
                unavailable()
            } catch (_: IllegalArgumentException) {
                unavailable()
            } catch (_: IllegalStateException) {
                unavailable()
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            disposed = true
            provider?.unbind(preview, analysis)
            executor.shutdown()
        }
    }
    AndroidView({ view }, modifier)
}

private fun read(image: ImageProxy): String? {
    // The first plane of YUV_420_888 is the brightness, one byte per pixel.
    val plane = image.planes[0]
    val buffer = plane.buffer
    val data = ByteArray(plane.rowStride * image.height)
    buffer.get(data, 0, minOf(buffer.remaining(), data.size))
    return decodeQr(data, plane.rowStride, image.width, image.height)
}
