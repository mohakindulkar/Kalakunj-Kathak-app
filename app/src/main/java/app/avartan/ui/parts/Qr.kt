package app.avartan.ui.parts

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.avartan.R
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.util.concurrent.Executors

object Qr {
    fun encode(text: String): BitMatrix = QRCodeWriter().encode(
        text, BarcodeFormat.QR_CODE, 0, 0,
        mapOf(EncodeHintType.ERROR_CORRECTION to if (text.length > 400) ErrorCorrectionLevel.L else ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 0),
    )

    /** Reads a QR code out of one grey camera frame. */
    fun decode(luma: ByteArray, stride: Int, width: Int, height: Int): String? {
        val source = PlanarYUVLuminanceSource(luma, stride, height, 0, 0, width, height, false)
        val hints = mapOf(DecodeHintType.TRY_HARDER to true)
        return try {
            QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source)), hints).text
        } catch (_: ReaderException) {
            null
        }
    }
}

/** A QR code with rounded finder corners. Always dark on white, because scanners need that. */
@Composable
fun QrImage(text: String, modifier: Modifier = Modifier, ink: Color = Color(0xFF1B1118)) {
    val m = remember(text) { Qr.encode(text) }
    val label = stringResource(R.string.qr_code)
    Canvas(modifier.background(Color.White).padding(18.dp).aspectRatio(1f).semantics { contentDescription = label }) {
        val n = m.width
        val u = size.width / n
        fun eye(x: Int, y: Int) = (x < 7 && y < 7) || (x >= n - 7 && y < 7) || (x < 7 && y >= n - 7)
        for (y in 0 until n) for (x in 0 until n) if (m.get(x, y) && !eye(x, y)) {
            // A hair larger than a cell so neighbours join without seams.
            drawRect(ink, Offset(x * u, y * u), Size(u * 1.04f, u * 1.04f))
        }
        for ((ex, ey) in listOf(0 to 0, n - 7 to 0, 0 to n - 7)) {
            drawRoundRect(ink, Offset((ex + 0.5f) * u, (ey + 0.5f) * u), Size(6 * u, 6 * u), CornerRadius(1.6f * u), Stroke(u))
            drawRoundRect(ink, Offset((ex + 2) * u, (ey + 2) * u), Size(3 * u, 3 * u), CornerRadius(0.9f * u))
        }
    }
}

/** The camera, looking for QR codes. [onCode] can fire many times for the same code. */
@Composable
fun QrReader(modifier: Modifier = Modifier, onCode: (String) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var allowed by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    LaunchedEffect(Unit) { if (!allowed) ask.launch(Manifest.permission.CAMERA) }
    val latest by rememberUpdatedState(onCode)

    Box(modifier.clip(MaterialTheme.shapes.extraLarge).background(Color.Black), contentAlignment = Alignment.Center) {
        if (!allowed) {
            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(stringResource(R.string.camera_needed), color = Color.White, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
                SoftButton(stringResource(R.string.allow_camera), { ask.launch(Manifest.permission.CAMERA) })
            }
            return@Box
        }
        val view = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER; implementationMode = PreviewView.ImplementationMode.COMPATIBLE } }
        var failed by remember { mutableStateOf(false) }
        AndroidView({ view }, Modifier.fillMaxSize())
        DisposableEffect(owner) {
            val worker = Executors.newSingleThreadExecutor()
            val main = ContextCompat.getMainExecutor(context)
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                try {
                    val provider = future.get()
                    val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
                    val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                    analysis.setAnalyzer(worker) { frame -> frame.use { f -> read(f)?.let { text -> main.execute { latest(text) } } } }
                    val lens = if (provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
                    provider.unbindAll()
                    provider.bindToLifecycle(owner, lens, preview, analysis)
                } catch (_: Exception) {
                    // No camera, or another app is holding it. The page still offers doing it by hand.
                    failed = true
                }
            }, main)
            onDispose {
                if (future.isDone) runCatching { future.get().unbindAll() }
                worker.shutdown()
            }
        }
        if (failed) Text(stringResource(R.string.camera_failed), Modifier.padding(24.dp), color = Color.White, textAlign = TextAlign.Center)
        else Finder()
    }
}

private fun read(f: ImageProxy): String? {
    val plane = f.planes[0]
    val bytes = ByteArray(plane.buffer.remaining()).also { plane.buffer.get(it) }
    return Qr.decode(bytes, plane.rowStride, f.width, f.height)
}

@Composable
private fun Finder() = Canvas(Modifier.fillMaxSize()) {
    val side = minOf(size.width, size.height) * 0.68f
    val at = Offset((size.width - side) / 2, (size.height - side) / 2)
    drawRoundRect(Color.White.copy(alpha = 0.9f), at, Size(side, side), CornerRadius(28.dp.toPx()), Stroke(3.dp.toPx()))
}
