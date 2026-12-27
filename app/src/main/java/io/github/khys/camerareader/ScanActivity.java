package io.github.khys.camerareader;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ImageFormat;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.YuvImage;
import android.media.Image;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.camera.core.AspectRatio;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.FocusMeteringAction;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.MeteringPoint;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.LifecycleRegistry;

import com.google.common.util.concurrent.ListenableFuture;
import com.google.mlkit.vision.barcode.BarcodeScanner;
import com.google.mlkit.vision.barcode.BarcodeScannerOptions;
import com.google.mlkit.vision.barcode.BarcodeScanning;
import com.google.mlkit.vision.barcode.ZoomSuggestionOptions;
import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.common.InputImage;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Camera scanning screen. Detects every code in frame with
 * ML Kit: a single code confirms itself after a short stability
 * window (no extra tap), while several codes freeze the frame
 * and offer large tappable cards so the wanted one can be chosen.
 * The captured frame, with the chosen code boxed, goes to the
 * result screen in memory only. */
public class ScanActivity extends Activity implements LifecycleOwner {
    /** How long detections are collected before deciding between
     * auto-confirm (one code) and selection (several). Long enough
     * for a second code in the same scene to show up, short enough
     * to still feel immediate. */
    private static final long COLLECT_WINDOW_MS = 350;
    private static final int REQUEST_CAMERA = 1;

    private final LifecycleRegistry lifecycle =
            new LifecycleRegistry(this);
    private int mode;
    private PreviewView previewView;
    private OverlayView overlay;
    private LinearLayout frozenPanel;
    private ImageView frozenImage;
    private LinearLayout frozenCards;
    private TextView hint;
    private Button torchButton;
    private Camera camera;
    private BarcodeScanner scanner;
    private ExecutorService analysisExecutor;
    private boolean torchOn;
    private boolean decided;
    private boolean frozen;
    private long windowStartElapsed = -1;
    private final Map<String, Barcode> windowCodes =
            new LinkedHashMap<>();
    private Bitmap frozenBitmap;

    @Override
    public Lifecycle getLifecycle() {
        return lifecycle;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_CREATE);
        mode = getIntent().getIntExtra(Scan.EXTRA_MODE, Scan.MODE_QR);
        Scan.resultPhoto = null;
        buildLayout();
        if (checkSelfPermission(Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            startCamera();
        } else {
            requestPermissions(
                    new String[]{Manifest.permission.CAMERA},
                    REQUEST_CAMERA);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START);
    }

    @Override
    protected void onResume() {
        super.onResume();
        lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_RESUME);
    }

    @Override
    protected void onPause() {
        lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE);
        super.onPause();
    }

    @Override
    protected void onStop() {
        lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_STOP);
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY);
        if (analysisExecutor != null) {
            analysisExecutor.shutdown();
        }
        if (scanner != null) {
            scanner.close();
        }
        super.onDestroy();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode,
                                           String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(
                requestCode, permissions, grantResults);
        if (requestCode != REQUEST_CAMERA) {
            return;
        }
        if (grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startCamera();
        } else {
            showPermissionDenied();
        }
    }

    private void buildLayout() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);

        previewView = new PreviewView(this);
        previewView.setScaleType(PreviewView.ScaleType.FILL_CENTER);
        root.addView(previewView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        previewView.setOnTouchListener((view, event) -> {
            if (event.getAction() == MotionEvent.ACTION_UP
                    && camera != null && !frozen) {
                MeteringPoint point = previewView
                        .getMeteringPointFactory()
                        .createPoint(event.getX(), event.getY());
                camera.getCameraControl().startFocusAndMetering(
                        new FocusMeteringAction.Builder(point).build());
            }
            return true;
        });

        overlay = new OverlayView(this);
        root.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        Button close = cameraButton("閉じる");
        close.setOnClickListener(view -> finish());
        topBar.addView(close);
        TextView title = Ui.text(this,
                Scan.modeLabel(mode), 16,
                0xFFFFFFFF, true);
        title.setGravity(Gravity.CENTER);
        topBar.addView(title, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        torchButton = cameraButton("ライト");
        torchButton.setOnClickListener(view -> toggleTorch());
        topBar.addView(torchButton);
        FrameLayout.LayoutParams topParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP);
        root.addView(topBar, topParams);

        hint = Ui.text(this,
                Scan.modeLabel(mode) + "を画面に入れてください",
                15, 0xFFFFFFFF, true);
        hint.setGravity(Gravity.CENTER);
        hint.setBackground(Ui.rounded(0xAA1D2129, 0, 10, this));
        int hintPad = Ui.dp(this, 10);
        hint.setPadding(hintPad, hintPad, hintPad, hintPad);
        FrameLayout.LayoutParams hintParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        hintParams.bottomMargin = Ui.dp(this, 28);
        root.addView(hint, hintParams);

        frozenPanel = Ui.column(this);
        frozenPanel.setBackgroundColor(0xFF1D2129);
        frozenPanel.setVisibility(View.GONE);
        frozenImage = new ImageView(this);
        frozenImage.setAdjustViewBounds(true);
        frozenImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        frozenImage.setContentDescription("読み取った瞬間の写真");
        frozenPanel.addView(frozenImage, Ui.matchWrap());
        TextView frozenTitle = Ui.text(this,
                "複数見つかりました。読みたいものを選んでください",
                16, 0xFFF5F7FA, true);
        LinearLayout.LayoutParams titleParams = Ui.matchWrap();
        titleParams.setMargins(Ui.dp(this, 16), Ui.dp(this, 12),
                Ui.dp(this, 16), 0);
        frozenPanel.addView(frozenTitle, titleParams);
        ScrollView cardsScroll = new ScrollView(this);
        frozenCards = Ui.column(this);
        int cardsPad = Ui.dp(this, 16);
        frozenCards.setPadding(cardsPad, Ui.dp(this, 8),
                cardsPad, cardsPad);
        cardsScroll.addView(frozenCards);
        frozenPanel.addView(cardsScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(frozenPanel, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        root.setOnApplyWindowInsetsListener((view, insets) -> {
            topBar.setPadding(Ui.dp(this, 12),
                    Ui.dp(this, 8) + insets.getSystemWindowInsetTop(),
                    Ui.dp(this, 12), Ui.dp(this, 8));
            frozenPanel.setPadding(0,
                    insets.getSystemWindowInsetTop(), 0,
                    insets.getSystemWindowInsetBottom());
            return insets;
        });

        setContentView(root);
    }

    private Button cameraButton(String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(15);
        button.setTextColor(0xFFFFFFFF);
        button.setAllCaps(false);
        button.setBackground(Ui.rounded(0xAA1D2129, 0, 10, this));
        button.setStateListAnimator(null);
        button.setMinHeight(Ui.dp(this, 48));
        return button;
    }

    private void showPermissionDenied() {
        hint.setText("カメラの許可がないと読み取れません");
        torchButton.setVisibility(View.GONE);
        Button settings = cameraButton("設定を開く");
        settings.setOnClickListener(view -> {
            Intent intent = new Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", getPackageName(), null));
            startActivity(intent);
        });
        FrameLayout root = (FrameLayout) previewView.getParent();
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        root.addView(settings, params);
    }

    private void toggleTorch() {
        if (camera == null) {
            return;
        }
        torchOn = !torchOn;
        camera.getCameraControl().enableTorch(torchOn);
        torchButton.setText(torchOn ? "ライト消す" : "ライト");
    }

    private void startCamera() {
        analysisExecutor = Executors.newSingleThreadExecutor();
        ListenableFuture<ProcessCameraProvider> future =
                ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try {
                ProcessCameraProvider provider = future.get();
                Preview preview = new Preview.Builder()
                        .setTargetAspectRatio(AspectRatio.RATIO_16_9)
                        .build();
                preview.setSurfaceProvider(
                        previewView.getSurfaceProvider());
                ImageAnalysis analysis = new ImageAnalysis.Builder()
                        .setTargetAspectRatio(AspectRatio.RATIO_16_9)
                        .setBackpressureStrategy(ImageAnalysis
                                .STRATEGY_KEEP_ONLY_LATEST)
                        .build();
                analysis.setAnalyzer(analysisExecutor, this::analyze);
                provider.unbindAll();
                camera = provider.bindToLifecycle(this,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview, analysis);
                scanner = buildScanner();
            } catch (Exception error) {
                Toast.makeText(this,
                        "カメラを開始できませんでした: "
                                + error.getMessage(),
                        Toast.LENGTH_LONG).show();
                finish();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private BarcodeScanner buildScanner() {
        int[] formats = Scan.formatsForMode(mode);
        BarcodeScannerOptions.Builder builder =
                new BarcodeScannerOptions.Builder()
                        .setBarcodeFormats(formats[0],
                                java.util.Arrays.copyOfRange(
                                        formats, 1, formats.length))
                        .enableAllPotentialBarcodes();
        try {
            float maxZoom = camera.getCameraInfo().getZoomState()
                    .getValue().getMaxZoomRatio();
            builder.setZoomSuggestionOptions(
                    new ZoomSuggestionOptions.Builder(zoomRatio -> {
                        if (camera != null && !frozen && !decided) {
                            camera.getCameraControl()
                                    .setZoomRatio(zoomRatio);
                        }
                        return true;
                    }).setMaxSupportedZoomRatio(maxZoom).build());
        } catch (Exception ignored) {
            // Auto-zoom is a nicety; scanning works without it.
        }
        return BarcodeScanning.getClient(builder.build());
    }

    private void analyze(ImageProxy proxy) {
        Image image = proxy.getImage();
        if (image == null || scanner == null || decided || frozen) {
            proxy.close();
            return;
        }
        int rotation = proxy.getImageInfo().getRotationDegrees();
        InputImage input = InputImage.fromMediaImage(image, rotation);
        scanner.process(input)
                .addOnSuccessListener(barcodes ->
                        onBarcodes(barcodes, proxy, rotation))
                .addOnFailureListener(error -> {
                })
                .addOnCompleteListener(task -> proxy.close());
    }

    private void onBarcodes(List<Barcode> barcodes, ImageProxy proxy,
                            int rotation) {
        if (decided || frozen) {
            return;
        }
        List<Barcode> decoded = new ArrayList<>();
        for (Barcode barcode : barcodes) {
            if (barcode.getRawValue() != null
                    && !barcode.getRawValue().isEmpty()) {
                decoded.add(barcode);
            }
        }
        int imageWidth = rotation % 180 == 0
                ? proxy.getWidth() : proxy.getHeight();
        int imageHeight = rotation % 180 == 0
                ? proxy.getHeight() : proxy.getWidth();
        runOnUiThread(() -> overlay.setBoxes(decoded,
                imageWidth, imageHeight));

        if (decoded.isEmpty()) {
            windowStartElapsed = -1;
            windowCodes.clear();
            return;
        }
        long now = SystemClock.elapsedRealtime();
        if (windowStartElapsed < 0) {
            windowStartElapsed = now;
            windowCodes.clear();
        }
        for (Barcode barcode : decoded) {
            windowCodes.put(barcode.getRawValue(), barcode);
        }
        if (now - windowStartElapsed < COLLECT_WINDOW_MS) {
            return;
        }
        // Window over: decide with this frame.
        if (windowCodes.size() == 1) {
            Barcode only = windowCodes.values().iterator().next();
            Bitmap photo = frameBitmap(proxy, rotation);
            confirm(only, photo);
        } else {
            List<Barcode> choices = decoded.size() >= 2
                    ? decoded
                    : new ArrayList<>(windowCodes.values());
            Bitmap photo = frameBitmap(proxy, rotation);
            freeze(choices, photo);
        }
    }

    private void confirm(Barcode barcode, Bitmap photo) {
        if (decided) {
            return;
        }
        decided = true;
        Scan.resultPhoto = photo == null ? null
                : boxOnPhoto(photo, barcode, null);
        runOnUiThread(() -> {
            startActivity(ResultActivity.intent(this, mode,
                    barcode.getRawValue(), barcode.getFormat(),
                    true, 0));
            finish();
        });
    }

    private void freeze(List<Barcode> choices, Bitmap photo) {
        frozen = true;
        frozenBitmap = photo;
        runOnUiThread(() -> {
            if (torchOn && camera != null) {
                camera.getCameraControl().enableTorch(false);
                torchOn = false;
                torchButton.setText("ライト");
            }
            hint.setVisibility(View.GONE);
            if (frozenBitmap != null) {
                Bitmap marked = frozenBitmap.copy(
                        Bitmap.Config.ARGB_8888, true);
                Canvas canvas = new Canvas(marked);
                for (int i = 0; i < choices.size(); i++) {
                    drawBox(canvas, choices.get(i),
                            String.valueOf(i + 1), marked.getWidth());
                }
                frozenImage.setImageBitmap(marked);
            }
            frozenCards.removeAllViews();
            for (int i = 0; i < choices.size(); i++) {
                Barcode barcode = choices.get(i);
                Button card = new Button(this);
                card.setText((i + 1) + "  " + cardLabel(barcode)
                        + "\n" + Scan.formatLabel(barcode.getFormat()));
                card.setTextSize(18);
                card.setTextColor(Ui.INK);
                card.setAllCaps(false);
                card.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                card.setBackground(
                        Ui.rounded(Ui.CARD, Ui.BORDER, 12, this));
                card.setStateListAnimator(null);
                card.setMinHeight(Ui.dp(this, 72));
                int pad = Ui.dp(this, 16);
                card.setPadding(pad, pad, pad, pad);
                card.setOnClickListener(view -> {
                    if (decided) {
                        return;
                    }
                    decided = true;
                    Scan.resultPhoto = frozenBitmap == null ? null
                            : boxOnPhoto(frozenBitmap, barcode, null);
                    startActivity(ResultActivity.intent(this, mode,
                            barcode.getRawValue(), barcode.getFormat(),
                            true, 0));
                    finish();
                });
                frozenCards.addView(card,
                        i == 0 ? Ui.matchWrap()
                                : Ui.matchWrapTop(this, 10));
            }
            Button rescan = cameraButton("読み直す");
            rescan.setOnClickListener(view -> {
                frozen = false;
                windowStartElapsed = -1;
                windowCodes.clear();
                frozenPanel.setVisibility(View.GONE);
                hint.setVisibility(View.VISIBLE);
            });
            frozenCards.addView(rescan, Ui.matchWrapTop(this, 14));
            frozenPanel.setVisibility(View.VISIBLE);
        });
    }

    private String cardLabel(Barcode barcode) {
        String value = barcode.getRawValue();
        if (value.startsWith("http://") || value.startsWith("https://")) {
            String host = Uri.parse(value).getHost();
            return (host == null ? value : host) + "\n" + value;
        }
        String ssid = ResultActivity.wifiSsid(value);
        if (ssid != null) {
            return "Wi-Fi: " + ssid;
        }
        return value;
    }

    private Bitmap boxOnPhoto(Bitmap photo, Barcode barcode,
                              String number) {
        Bitmap marked = photo.copy(Bitmap.Config.ARGB_8888, true);
        Canvas canvas = new Canvas(marked);
        drawBox(canvas, barcode, number, marked.getWidth());
        return marked;
    }

    private void drawBox(Canvas canvas, Barcode barcode,
                         String number, int photoWidth) {
        Rect bounds = barcode.getBoundingBox();
        if (bounds == null) {
            return;
        }
        float stroke = Math.max(4f, photoWidth / 160f);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(stroke);
        paint.setColor(0xFF4CC3C7);
        RectF rect = new RectF(bounds);
        rect.inset(-stroke, -stroke);
        canvas.drawRoundRect(rect, stroke * 2, stroke * 2, paint);
        if (number != null) {
            float textSize = Math.max(28f, photoWidth / 22f);
            paint.setStyle(Paint.Style.FILL);
            paint.setTextSize(textSize);
            paint.setFakeBoldText(true);
            float labelWidth = paint.measureText(number) + textSize;
            RectF label = new RectF(rect.left, rect.top - textSize * 1.5f,
                    rect.left + labelWidth, rect.top);
            if (label.top < 0) {
                label.offset(0, textSize * 1.5f + stroke);
            }
            canvas.drawRoundRect(label, stroke, stroke, paint);
            paint.setColor(0xFF1D2129);
            canvas.drawText(number, label.left + textSize / 2,
                    label.bottom - textSize * 0.35f, paint);
        }
    }

    /** Current analysis frame as an upright bitmap, or null. */
    private Bitmap frameBitmap(ImageProxy proxy, int rotation) {
        try {
            Image image = proxy.getImage();
            if (image == null) {
                return null;
            }
            byte[] nv21 = toNv21(image);
            YuvImage yuv = new YuvImage(nv21, ImageFormat.NV21,
                    proxy.getWidth(), proxy.getHeight(), null);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            yuv.compressToJpeg(new Rect(0, 0, proxy.getWidth(),
                    proxy.getHeight()), 85, out);
            Bitmap bitmap = BitmapFactory.decodeByteArray(
                    out.toByteArray(), 0, out.size());
            if (bitmap == null || rotation == 0) {
                return bitmap;
            }
            Matrix matrix = new Matrix();
            matrix.postRotate(rotation);
            return Bitmap.createBitmap(bitmap, 0, 0,
                    bitmap.getWidth(), bitmap.getHeight(), matrix, true);
        } catch (Exception error) {
            return null;
        }
    }

    private byte[] toNv21(Image image) {
        int width = image.getWidth();
        int height = image.getHeight();
        byte[] nv21 = new byte[width * height * 3 / 2];
        Image.Plane[] planes = image.getPlanes();
        ByteBuffer yBuffer = planes[0].getBuffer();
        ByteBuffer uBuffer = planes[1].getBuffer();
        ByteBuffer vBuffer = planes[2].getBuffer();
        int yRowStride = planes[0].getRowStride();
        int uvRowStride = planes[1].getRowStride();
        int uvPixelStride = planes[1].getPixelStride();
        int pos = 0;
        byte[] row = new byte[yRowStride];
        for (int y = 0; y < height; y++) {
            yBuffer.position(y * yRowStride);
            int length = Math.min(yRowStride, yBuffer.remaining());
            yBuffer.get(row, 0, length);
            System.arraycopy(row, 0, nv21, pos, width);
            pos += width;
        }
        byte[] uRow = new byte[uvRowStride];
        byte[] vRow = new byte[uvRowStride];
        for (int y = 0; y < height / 2; y++) {
            uBuffer.position(y * uvRowStride);
            uBuffer.get(uRow, 0,
                    Math.min(uvRowStride, uBuffer.remaining()));
            vBuffer.position(y * uvRowStride);
            vBuffer.get(vRow, 0,
                    Math.min(uvRowStride, vBuffer.remaining()));
            for (int x = 0; x < width / 2; x++) {
                int index = x * uvPixelStride;
                nv21[pos++] = vRow[index];
                nv21[pos++] = uRow[index];
            }
        }
        return nv21;
    }

    /** Boxes over the live preview, mapped with the same
     * fill-center crop the PreviewView uses. */
    static class OverlayView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private List<Barcode> barcodes = new ArrayList<>();
        private int imageWidth;
        private int imageHeight;

        OverlayView(Activity activity) {
            super(activity);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Ui.dp(activity, 3));
            paint.setColor(0xFF4CC3C7);
        }

        void setBoxes(List<Barcode> barcodes, int width, int height) {
            this.barcodes = barcodes;
            this.imageWidth = width;
            this.imageHeight = height;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (imageWidth == 0 || imageHeight == 0) {
                return;
            }
            float scale = Math.max(
                    (float) getWidth() / imageWidth,
                    (float) getHeight() / imageHeight);
            float dx = (getWidth() - imageWidth * scale) / 2f;
            float dy = (getHeight() - imageHeight * scale) / 2f;
            for (Barcode barcode : barcodes) {
                Rect bounds = barcode.getBoundingBox();
                if (bounds == null) {
                    continue;
                }
                RectF rect = new RectF(
                        dx + bounds.left * scale,
                        dy + bounds.top * scale,
                        dx + bounds.right * scale,
                        dy + bounds.bottom * scale);
                canvas.drawRoundRect(rect, 12f, 12f, paint);
            }
        }
    }
}
