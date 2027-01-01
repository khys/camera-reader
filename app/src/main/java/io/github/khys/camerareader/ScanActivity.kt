package io.github.khys.camerareader

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.YuvImage
import android.media.Image
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import io.github.khys.uikit.FlatTheme
import io.github.khys.uikit.FlatThemeMode
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.ZoomSuggestionOptions
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.io.ByteArrayOutputStream
import java.util.LinkedHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * カメラ読み取り画面。ML Kit で画面内のコードを全部検出する:
 * 1つだけなら短い安定待ちのあと自動で確定（追加タップなし）、
 * 複数あれば画面を止めて大きなカードから選べる。撮影した
 * フレームは選んだコードを囲んで結果画面へ（メモリ上だけ）。
 *
 * v1.4 で画面を Compose 化した。プレビューは AndroidView で
 * PreviewView を埋め、枠の重ね描き（OverlayView）も従来の
 * View のまま。検出・確定・選択のロジックは従来の Java から
 * そのまま移した（判定条件は変えていない）。
 */
class ScanActivity : ComponentActivity() {

    companion object {
        /**
         * 検出を集めてから「1つなら自動確定／複数なら選択」を
         * 決めるまでの時間。同じ場面の2つ目が現れるには十分で、
         * 即時に感じる程度に短い。
         */
        private const val COLLECT_WINDOW_MS = 350L
        private const val REQUEST_CAMERA = 1
    }

    private var mode = Scan.MODE_QR
    private var previewView: PreviewView? = null
    private var overlay: OverlayView? = null
    private var camera: Camera? = null
    private var scanner: BarcodeScanner? = null
    private var analysisExecutor: ExecutorService? = null
    private var torchOn = false
    private var decided = false
    private var frozen = false
    private var windowStartElapsed = -1L
    private val windowCodes = LinkedHashMap<String, Barcode>()
    private var frozenBitmap: Bitmap? = null

    // ---- 画面の状態 (Compose が読む) ----
    private var hintText by mutableStateOf("")
    private var torchLabel by mutableStateOf("ライト")
    private var torchVisible by mutableStateOf(true)
    private var permissionDenied by mutableStateOf(false)
    private var frozenChoices by mutableStateOf<List<Barcode>>(emptyList())
    private var frozenMarked by mutableStateOf<Bitmap?>(null)
    private var frozenVisible by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mode = intent.getIntExtra(Scan.EXTRA_MODE, Scan.MODE_QR)
        Scan.resultPhoto = null
        hintText = Scan.modeLabel(mode) + "を画面に入れてください"
        setContent {
            // 読み取り画面はカメラ映像の上なので常時暗表示。
            // 表示テーマ設定はホーム・結果・ウィジェット設定に効く。
            FlatTheme(accent = ScanAccent, mode = FlatThemeMode.Dark) {
                ScanScreen()
            }
        }
        if (checkSelfPermission(Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            startCamera()
        } else {
            requestPermissions(
                arrayOf(Manifest.permission.CAMERA),
                REQUEST_CAMERA,
            )
        }
    }

    override fun onDestroy() {
        analysisExecutor?.shutdown()
        scanner?.close()
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_CAMERA) {
            return
        }
        if (grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED
        ) {
            startCamera()
        } else {
            showPermissionDenied()
        }
    }

    // ---------- 画面 ----------

    @Composable
    private fun ScanScreen() {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            // プレビューは従来の PreviewView をそのまま埋める。
            // factory は1回だけ呼ばれ、再描画で作り直されない。
            AndroidView(
                factory = { context ->
                    val view = PreviewView(context)
                    view.scaleType = PreviewView.ScaleType.FILL_CENTER
                    view.setOnTouchListener { _, event ->
                        if (event.action == MotionEvent.ACTION_UP &&
                            camera != null && !frozen
                        ) {
                            val point = view.meteringPointFactory
                                .createPoint(event.x, event.y)
                            camera?.cameraControl?.startFocusAndMetering(
                                FocusMeteringAction.Builder(point).build(),
                            )
                        }
                        true
                    }
                    previewView = view
                    // プレビューができてからカメラを始める
                    // （onCreate 時点ではまだ無いことがある）。
                    if (checkSelfPermission(Manifest.permission.CAMERA) ==
                        PackageManager.PERMISSION_GRANTED
                    ) {
                        startCamera()
                    }
                    view
                },
                modifier = Modifier.fillMaxSize(),
            )
            AndroidView(
                factory = { context ->
                    val view = OverlayView(context)
                    overlay = view
                    view
                },
                modifier = Modifier.fillMaxSize(),
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CameraButton("閉じる") { finish() }
                    Text(
                        Scan.modeLabel(mode),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                    if (torchVisible) {
                        CameraButton(torchLabel) { toggleTorch() }
                    } else {
                        // タイトルを中央に保つための場所取り。
                        Spacer(Modifier.padding(horizontal = 28.dp))
                    }
                }
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!frozenVisible) {
                        Text(
                            hintText,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .padding(bottom = 28.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xAA1D2129))
                                .padding(10.dp),
                        )
                    }
                }
            }

            if (permissionDenied) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CameraButton("設定を開く") {
                        val intent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", packageName, null),
                        )
                        startActivity(intent)
                    }
                }
            }

            if (frozenVisible) {
                FrozenPanel()
            }
        }
    }

    @Composable
    private fun CameraButton(label: String, onClick: () -> Unit) {
        Text(
            label,
            fontSize = 15.sp,
            color = Color.White,
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xAA1D2129))
                .clickable { onClick() }
                .padding(horizontal = 16.dp, vertical = 14.dp),
        )
    }

    @Composable
    private fun FrozenPanel() {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF1D2129))
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState()),
        ) {
            val marked = frozenMarked
            if (marked != null) {
                Image(
                    bitmap = marked.asImageBitmap(),
                    contentDescription = "読み取った瞬間の写真",
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Text(
                "複数見つかりました。読みたいものを選んでください",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFF5F7FA),
                modifier = Modifier.padding(
                    start = 16.dp, end = 16.dp, top = 12.dp,
                ),
            )
            Column(modifier = Modifier.padding(16.dp)) {
                val choices = frozenChoices
                for (index in choices.indices) {
                    val barcode = choices[index]
                    if (index > 0) {
                        Spacer(Modifier.height(10.dp))
                    }
                    FlatChoiceCard(
                        title = (index + 1).toString() + "  " +
                            cardLabel(barcode),
                        subtitle = Scan.formatLabel(barcode.format),
                        onClick = { chooseFrozen(barcode) },
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row {
                    CameraButton("読み直す") { rescan() }
                }
            }
        }
    }

    private fun chooseFrozen(barcode: Barcode) {
        if (decided) {
            return
        }
        decided = true
        val photo = frozenBitmap
        Scan.resultPhoto = if (photo == null) {
            null
        } else {
            boxOnPhoto(photo, barcode, null)
        }
        startActivity(
            ResultActivity.intent(
                this, mode, barcode.rawValue, barcode.format, true, 0,
            ),
        )
        finish()
    }

    private fun rescan() {
        frozen = false
        windowStartElapsed = -1
        windowCodes.clear()
        frozenVisible = false
    }

    private fun showPermissionDenied() {
        hintText = "カメラの許可がないと読み取れません"
        torchVisible = false
        permissionDenied = true
    }

    private fun toggleTorch() {
        val current = camera ?: return
        torchOn = !torchOn
        current.cameraControl.enableTorch(torchOn)
        torchLabel = if (torchOn) "ライト消す" else "ライト"
    }

    // ---------- カメラと検出 (従来ロジックのまま) ----------

    private var cameraStarted = false

    private fun startCamera() {
        if (cameraStarted || previewView == null) {
            return
        }
        cameraStarted = true
        analysisExecutor = Executors.newSingleThreadExecutor()
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                val provider = future.get()
                val preview = Preview.Builder()
                    .setTargetAspectRatio(AspectRatio.RATIO_16_9)
                    .build()
                preview.setSurfaceProvider(previewView?.surfaceProvider)
                val analysis = ImageAnalysis.Builder()
                    .setTargetAspectRatio(AspectRatio.RATIO_16_9)
                    .setBackpressureStrategy(
                        ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST,
                    )
                    .build()
                analysis.setAnalyzer(analysisExecutor!!) { proxy ->
                    analyze(proxy)
                }
                provider.unbindAll()
                camera = provider.bindToLifecycle(
                    this,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis,
                )
                scanner = buildScanner()
            } catch (error: Exception) {
                Toast.makeText(
                    this,
                    "カメラを開始できませんでした: " + error.message,
                    Toast.LENGTH_LONG,
                ).show()
                finish()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun buildScanner(): BarcodeScanner {
        val formats = Scan.formatsForMode(mode)
        val builder = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                formats[0],
                *formats.copyOfRange(1, formats.size),
            )
            .enableAllPotentialBarcodes()
        try {
            val maxZoom = camera!!.cameraInfo.zoomState.value!!
                .maxZoomRatio
            builder.setZoomSuggestionOptions(
                ZoomSuggestionOptions.Builder { zoomRatio ->
                    if (camera != null && !frozen && !decided) {
                        camera?.cameraControl?.setZoomRatio(zoomRatio)
                    }
                    true
                }.setMaxSupportedZoomRatio(maxZoom).build(),
            )
        } catch (ignored: Exception) {
            // 自動ズームは補助。無くても読み取りはできる。
        }
        return BarcodeScanning.getClient(builder.build())
    }

    private fun analyze(proxy: ImageProxy) {
        val image = proxy.image
        val currentScanner = scanner
        if (image == null || currentScanner == null || decided || frozen) {
            proxy.close()
            return
        }
        val rotation = proxy.imageInfo.rotationDegrees
        val input = InputImage.fromMediaImage(image, rotation)
        currentScanner.process(input)
            .addOnSuccessListener { barcodes ->
                onBarcodes(barcodes, proxy, rotation)
            }
            .addOnFailureListener { }
            .addOnCompleteListener { proxy.close() }
    }

    private fun onBarcodes(
        barcodes: List<Barcode>,
        proxy: ImageProxy,
        rotation: Int,
    ) {
        if (decided || frozen) {
            return
        }
        val decoded = ArrayList<Barcode>()
        for (barcode in barcodes) {
            val value = barcode.rawValue
            if (value != null && value.isNotEmpty()) {
                decoded.add(barcode)
            }
        }
        val imageWidth = if (rotation % 180 == 0) {
            proxy.width
        } else {
            proxy.height
        }
        val imageHeight = if (rotation % 180 == 0) {
            proxy.height
        } else {
            proxy.width
        }
        runOnUiThread {
            overlay?.setBoxes(decoded, imageWidth, imageHeight)
        }

        if (decoded.isEmpty()) {
            windowStartElapsed = -1
            windowCodes.clear()
            return
        }
        val now = SystemClock.elapsedRealtime()
        if (windowStartElapsed < 0) {
            windowStartElapsed = now
            windowCodes.clear()
        }
        for (barcode in decoded) {
            windowCodes[barcode.rawValue!!] = barcode
        }
        if (now - windowStartElapsed < COLLECT_WINDOW_MS) {
            return
        }
        // 待ち時間終了: このフレームで決める。
        if (windowCodes.size == 1) {
            val only = windowCodes.values.iterator().next()
            val photo = frameBitmap(proxy, rotation)
            confirm(only, photo)
        } else {
            val choices = if (decoded.size >= 2) {
                decoded
            } else {
                ArrayList(windowCodes.values)
            }
            val photo = frameBitmap(proxy, rotation)
            freeze(choices, photo)
        }
    }

    private fun confirm(barcode: Barcode, photo: Bitmap?) {
        if (decided) {
            return
        }
        decided = true
        Scan.resultPhoto = if (photo == null) {
            null
        } else {
            boxOnPhoto(photo, barcode, null)
        }
        runOnUiThread {
            startActivity(
                ResultActivity.intent(
                    this, mode, barcode.rawValue, barcode.format,
                    true, 0,
                ),
            )
            finish()
        }
    }

    private fun freeze(choices: List<Barcode>, photo: Bitmap?) {
        frozen = true
        frozenBitmap = photo
        runOnUiThread {
            if (torchOn && camera != null) {
                camera?.cameraControl?.enableTorch(false)
                torchOn = false
                torchLabel = "ライト"
            }
            if (frozenBitmap != null) {
                val marked = frozenBitmap!!.copy(
                    Bitmap.Config.ARGB_8888, true,
                )
                val canvas = Canvas(marked)
                for (index in choices.indices) {
                    drawBox(
                        canvas, choices[index],
                        (index + 1).toString(), marked.width,
                    )
                }
                frozenMarked = marked
            } else {
                frozenMarked = null
            }
            frozenChoices = choices
            frozenVisible = true
        }
    }

    private fun cardLabel(barcode: Barcode): String {
        val value = barcode.rawValue ?: ""
        if (value.startsWith("http://") || value.startsWith("https://")) {
            val host = Uri.parse(value).host
            return (host ?: value) + "\n" + value
        }
        val ssid = ResultActivity.wifiSsid(value)
        if (ssid != null) {
            return "Wi-Fi: " + ssid
        }
        return value
    }

    private fun boxOnPhoto(
        photo: Bitmap,
        barcode: Barcode,
        number: String?,
    ): Bitmap {
        val marked = photo.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(marked)
        drawBox(canvas, barcode, number, marked.width)
        return marked
    }

    private fun drawBox(
        canvas: Canvas,
        barcode: Barcode,
        number: String?,
        photoWidth: Int,
    ) {
        val bounds = barcode.boundingBox ?: return
        val stroke = maxOf(4f, photoWidth / 160f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = stroke
        paint.color = 0xFF4CC3C7.toInt()
        val rect = RectF(bounds)
        rect.inset(-stroke, -stroke)
        canvas.drawRoundRect(rect, stroke * 2, stroke * 2, paint)
        if (number != null) {
            val textSize = maxOf(28f, photoWidth / 22f)
            paint.style = Paint.Style.FILL
            paint.textSize = textSize
            paint.isFakeBoldText = true
            val labelWidth = paint.measureText(number) + textSize
            val label = RectF(
                rect.left, rect.top - textSize * 1.5f,
                rect.left + labelWidth, rect.top,
            )
            if (label.top < 0) {
                label.offset(0f, textSize * 1.5f + stroke)
            }
            canvas.drawRoundRect(label, stroke, stroke, paint)
            paint.color = 0xFF1D2129.toInt()
            canvas.drawText(
                number,
                label.left + textSize / 2,
                label.bottom - textSize * 0.35f,
                paint,
            )
        }
    }

    /** 現在の解析フレームを正立したビットマップに。失敗したら null。 */
    private fun frameBitmap(proxy: ImageProxy, rotation: Int): Bitmap? {
        return try {
            val image = proxy.image ?: return null
            val nv21 = toNv21(image)
            val yuv = YuvImage(
                nv21, ImageFormat.NV21, proxy.width, proxy.height, null,
            )
            val out = ByteArrayOutputStream()
            yuv.compressToJpeg(
                Rect(0, 0, proxy.width, proxy.height), 85, out,
            )
            val bitmap = BitmapFactory.decodeByteArray(
                out.toByteArray(), 0, out.size(),
            )
            if (bitmap == null || rotation == 0) {
                bitmap
            } else {
                val matrix = Matrix()
                matrix.postRotate(rotation.toFloat())
                Bitmap.createBitmap(
                    bitmap, 0, 0, bitmap.width, bitmap.height,
                    matrix, true,
                )
            }
        } catch (error: Exception) {
            null
        }
    }

    private fun toNv21(image: Image): ByteArray {
        val width = image.width
        val height = image.height
        val nv21 = ByteArray(width * height * 3 / 2)
        val planes = image.planes
        val yBuffer = planes[0].buffer
        val uBuffer = planes[1].buffer
        val vBuffer = planes[2].buffer
        val yRowStride = planes[0].rowStride
        val uvRowStride = planes[1].rowStride
        val uvPixelStride = planes[1].pixelStride
        var pos = 0
        val row = ByteArray(yRowStride)
        for (y in 0 until height) {
            yBuffer.position(y * yRowStride)
            val length = minOf(yRowStride, yBuffer.remaining())
            yBuffer.get(row, 0, length)
            System.arraycopy(row, 0, nv21, pos, width)
            pos += width
        }
        val uRow = ByteArray(uvRowStride)
        val vRow = ByteArray(uvRowStride)
        for (y in 0 until height / 2) {
            uBuffer.position(y * uvRowStride)
            uBuffer.get(uRow, 0, minOf(uvRowStride, uBuffer.remaining()))
            vBuffer.position(y * uvRowStride)
            vBuffer.get(vRow, 0, minOf(uvRowStride, vBuffer.remaining()))
            for (x in 0 until width / 2) {
                val index = x * uvPixelStride
                nv21[pos++] = vRow[index]
                nv21[pos++] = uRow[index]
            }
        }
        return nv21
    }

    /**
     * ライブプレビュー上の枠。PreviewView の fill-center
     * 切り抜きと同じ変換で位置を合わせる（従来の View のまま）。
     */
    class OverlayView(context: android.content.Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var barcodes: List<Barcode> = emptyList()
        private var imageWidth = 0
        private var imageHeight = 0

        init {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth =
                3f * context.resources.displayMetrics.density
            paint.color = 0xFF4CC3C7.toInt()
        }

        fun setBoxes(barcodes: List<Barcode>, width: Int, height: Int) {
            this.barcodes = barcodes
            this.imageWidth = width
            this.imageHeight = height
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (imageWidth == 0 || imageHeight == 0) {
                return
            }
            val scale = maxOf(
                width.toFloat() / imageWidth,
                height.toFloat() / imageHeight,
            )
            val dx = (width - imageWidth * scale) / 2f
            val dy = (height - imageHeight * scale) / 2f
            for (barcode in barcodes) {
                val bounds = barcode.boundingBox ?: continue
                val rect = RectF(
                    dx + bounds.left * scale,
                    dy + bounds.top * scale,
                    dx + bounds.right * scale,
                    dy + bounds.bottom * scale,
                )
                canvas.drawRoundRect(rect, 12f, 12f, paint)
            }
        }
    }
}
