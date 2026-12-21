package com.example.cinemacashier

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageProxy
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BinaryBitmap
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

@Composable
internal fun TicketCamera(onCode: (String) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var permitted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
            == PackageManager.PERMISSION_GRANTED)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permitted = it
    }
    if (permitted) {
        CameraPreview(onCode, modifier)
    } else {
        Column(modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center) {
            StatusMessage("Для сканирования нужен доступ к камере")
            TextButton(onClick = { permission.launch(Manifest.permission.CAMERA) }) { Text("Разрешить камеру") }
        }
    }
}

@Composable
private fun CameraPreview(onCode: (String) -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val reportCode by rememberUpdatedState(onCode)
    val controller = remember(context) { LifecycleCameraController(context) }
    var cameraError by remember { mutableStateOf(false) }

    DisposableEffect(controller, owner) {
        val decoder = Executors.newSingleThreadExecutor()
        val waitingForCode = AtomicBoolean(true)
        val main = ContextCompat.getMainExecutor(context)
        val reader = QRCodeReader()
        try {
            controller.cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
            controller.setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
            controller.setImageAnalysisAnalyzer(decoder) { image ->
                try {
                    if (waitingForCode.get()) {
                        val text = decodeQr(reader, image)
                        if (text != null && waitingForCode.compareAndSet(true, false)) {
                            main.execute { if (!decoder.isShutdown) reportCode(text) }
                        }
                    }
                } finally {
                    image.close()
                }
            }
            controller.bindToLifecycle(owner)
            controller.initializationFuture.addListener({
                if (!decoder.isShutdown) {
                    cameraError = runCatching { controller.initializationFuture.get() }.isFailure
                }
            }, main)
        } catch (_: RuntimeException) {
            cameraError = true
        }
        onDispose {
            waitingForCode.set(false)
            controller.clearImageAnalysisAnalyzer()
            controller.unbind()
            decoder.shutdown()
        }
    }

    if (cameraError) {
        Column(modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center) {
            StatusMessage("Камера недоступна. Можно вставить код билета вручную.", error = true)
        }
    } else {
        AndroidView(
            factory = { PreviewView(it).apply {
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                scaleType = PreviewView.ScaleType.FILL_CENTER
            } },
            update = { it.controller = controller },
            modifier = modifier.clip(RoundedCornerShape(16.dp)).fillMaxSize()
        )
    }
}

private fun decodeQr(reader: QRCodeReader, image: ImageProxy): String? {
    val y = image.planes[0]
    val buffer = y.buffer
    val start = buffer.position()
    val width = image.width
    val height = image.height
    if ((height - 1) * y.rowStride + width > buffer.remaining()) return null
    val pixels = ByteArray(width * height)
    if (y.rowStride == width) {
        buffer.get(pixels)
    } else {
        for (row in 0 until height) {
            buffer.position(start + row * y.rowStride)
            buffer.get(pixels, row * width, width)
        }
    }
    val source = PlanarYUVLuminanceSource(pixels, width, height, 0, 0, width, height, false)
    return try {
        reader.decode(BinaryBitmap(HybridBinarizer(source))).text
    } catch (_: ReaderException) {
        null
    }
}
