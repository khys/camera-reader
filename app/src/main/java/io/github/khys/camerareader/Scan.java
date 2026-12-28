package io.github.khys.camerareader;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;

import com.google.mlkit.vision.barcode.common.Barcode;

/** Shared constants, preferences and the in-memory result photo.
 * The photo is never written to storage; it only lives here long
 * enough for the result screen to show which code was read. */
final class Scan {
    static final int MODE_QR = 0;
    static final int MODE_BARCODE = 1;

    static final String EXTRA_MODE = "mode";
    /** Widget photo/video buttons: open the chosen camera app
     * instead of scanning; true for video, false for photo.
     * Absent means a scan button. */
    static final String EXTRA_CAMERA_VIDEO = "camera_video";
    static final String EXTRA_RAW_VALUE = "raw_value";
    static final String EXTRA_FORMAT = "format";
    /** True when the result comes from a fresh scan (save to
     * history); false when reopened from the history list. */
    static final String EXTRA_SAVE_HISTORY = "save_history";
    static final String EXTRA_AT_MS = "at_ms";

    /** Captured frame with the chosen code already boxed, own
     * camera path only. Cleared when a new scan starts. */
    static Bitmap resultPhoto;

    private Scan() {
    }

    static int[] formatsForMode(int mode) {
        if (mode == MODE_QR) {
            return new int[]{Barcode.FORMAT_QR_CODE};
        }
        return new int[]{
                Barcode.FORMAT_EAN_13,
                Barcode.FORMAT_EAN_8,
                Barcode.FORMAT_UPC_A,
                Barcode.FORMAT_UPC_E,
                Barcode.FORMAT_CODE_128,
                Barcode.FORMAT_CODE_39,
                Barcode.FORMAT_CODE_93,
                Barcode.FORMAT_ITF,
                Barcode.FORMAT_CODABAR,
        };
    }

    /** JAN/EAN/UPC product codes only: the numeric formats a
     * price lookup understands. Code 128 and friends can carry
     * arbitrary text, so they never qualify, and the value itself
     * must be digits only. */
    static boolean isJanCode(int format, String value) {
        switch (format) {
            case Barcode.FORMAT_EAN_13:
            case Barcode.FORMAT_EAN_8:
            case Barcode.FORMAT_UPC_A:
            case Barcode.FORMAT_UPC_E:
                break;
            default:
                return false;
        }
        if (value == null || value.isEmpty()) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }

    static String modeLabel(int mode) {
        return mode == MODE_QR ? "QRコード" : "バーコード";
    }

    /** Widget label text size (sp) for a widget of the given
     * width. The longest labels (コード / ビデオ) are three
     * full-width characters, so they need 3em plus the label's
     * own 1dp padding on each side inside one tile. Tile width
     * follows widget_scan.xml: 3dp root padding on each side and
     * 2dp gaps between tiles. autoSizeTextType did not shrink
     * labels in the launcher host on a real device (the full
     * QRコード / バーコード labels were ellipsized), so the
     * provider sets this size explicitly instead. Unknown width
     * assumes a narrow two-column placement. */
    static float widgetLabelTextSizeSp(int widgetWidthDp,
                                       int visibleTiles,
                                       float fontScale) {
        int width = widgetWidthDp > 0 ? widgetWidthDp : 160;
        int tiles = Math.max(1, Math.min(4, visibleTiles));
        float scale = fontScale > 0 ? fontScale : 1f;
        float tileDp = (width - 6f - 2f * (tiles - 1)) / tiles;
        float fitSp = (tileDp - 2f) / (3f * scale);
        float stepped = (float) Math.floor(fitSp * 2f) / 2f;
        return Math.max(8f, Math.min(12f, stepped));
    }

    static String formatLabel(int format) {
        switch (format) {
            case Barcode.FORMAT_QR_CODE: return "QRコード";
            case Barcode.FORMAT_EAN_13: return "JAN/EAN-13";
            case Barcode.FORMAT_EAN_8: return "JAN/EAN-8";
            case Barcode.FORMAT_UPC_A: return "UPC-A";
            case Barcode.FORMAT_UPC_E: return "UPC-E";
            case Barcode.FORMAT_CODE_128: return "Code 128";
            case Barcode.FORMAT_CODE_39: return "Code 39";
            case Barcode.FORMAT_CODE_93: return "Code 93";
            case Barcode.FORMAT_ITF: return "ITF";
            case Barcode.FORMAT_CODABAR: return "Codabar";
            default: return "コード";
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("scan", Context.MODE_PRIVATE);
    }

    static void setWidgetMethod(Context context, int method) {
        prefs(context).edit().putInt("widget_method", method).apply();
    }

    /** Per-widget display items; default is all four buttons
     * shown so the widget stands alone as a single-app widget. */
    static boolean widgetShowsQr(Context context, int widgetId) {
        return prefs(context).getBoolean("widget_" + widgetId + "_qr", true);
    }

    static boolean widgetShowsBarcode(Context context, int widgetId) {
        return prefs(context).getBoolean(
                "widget_" + widgetId + "_barcode", true);
    }

    static boolean widgetShowsPhoto(Context context, int widgetId) {
        return prefs(context).getBoolean(
                "widget_" + widgetId + "_photo", true);
    }

    static boolean widgetShowsVideo(Context context, int widgetId) {
        return prefs(context).getBoolean(
                "widget_" + widgetId + "_video", true);
    }

    static void setWidgetItems(Context context, int widgetId,
                               boolean qr, boolean barcode,
                               boolean photo, boolean video) {
        prefs(context).edit()
                .putBoolean("widget_" + widgetId + "_qr", qr)
                .putBoolean("widget_" + widgetId + "_barcode", barcode)
                .putBoolean("widget_" + widgetId + "_photo", photo)
                .putBoolean("widget_" + widgetId + "_video", video)
                .apply();
    }

    static void clearWidgetItems(Context context, int widgetId) {
        prefs(context).edit()
                .remove("widget_" + widgetId + "_qr")
                .remove("widget_" + widgetId + "_barcode")
                .remove("widget_" + widgetId + "_photo")
                .remove("widget_" + widgetId + "_video")
                .apply();
    }
}
