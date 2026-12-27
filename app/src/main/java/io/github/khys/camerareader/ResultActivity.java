package io.github.khys.camerareader;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.pm.PackageManager;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Shows what was read before anything is opened. Right after a
 * scan it also shows the captured frame with the chosen code
 * boxed, so it is clear which code was read when several were in
 * view; the photo is kept in memory only and never saved.
 * Reopened from history there is no photo, only the text. */
public class ResultActivity extends Activity {
    /** Price checker handoff: explicit intent carrying the JAN
     * digits. The button only appears when that app is installed,
     * so devices without it never see a dead button. */
    private static final String PRICE_PACKAGE =
            "io.github.khys.pricechecker";
    private static final String PRICE_ACTIVITY =
            "io.github.khys.pricechecker.MainActivity";
    private static final String PRICE_ACTION =
            "io.github.khys.pricechecker.action.CHECK_JAN";

    private int mode;
    private String rawValue = "";

    static Intent intent(Context context, int mode, String rawValue,
                         int format, boolean saveHistory, long atMs) {
        Intent intent = new Intent(context, ResultActivity.class);
        intent.putExtra(Scan.EXTRA_MODE, mode);
        intent.putExtra(Scan.EXTRA_RAW_VALUE,
                rawValue == null ? "" : rawValue);
        intent.putExtra(Scan.EXTRA_FORMAT, format);
        intent.putExtra(Scan.EXTRA_SAVE_HISTORY, saveHistory);
        intent.putExtra(Scan.EXTRA_AT_MS, atMs);
        return intent;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mode = getIntent().getIntExtra(Scan.EXTRA_MODE, Scan.MODE_QR);
        rawValue = getIntent().getStringExtra(Scan.EXTRA_RAW_VALUE);
        if (rawValue == null) {
            rawValue = "";
        }
        int format = getIntent().getIntExtra(Scan.EXTRA_FORMAT, 0);
        boolean saveHistory = getIntent().getBooleanExtra(
                Scan.EXTRA_SAVE_HISTORY, false);
        long atMs = getIntent().getLongExtra(Scan.EXTRA_AT_MS, 0);
        if (saveHistory && savedInstanceState == null) {
            History.add(this, mode, format, rawValue);
            ReportLog.log(this, "scan result format="
                    + Scan.formatLabel(format));
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.BG);
        LinearLayout root = Ui.column(this);
        scroll.addView(root);
        Ui.applyInsets(root, 16, this);

        TextView title = Ui.text(this, "読み取り結果", 22, Ui.INK, true);
        root.addView(title);

        String meta = Scan.formatLabel(format);
        if (!saveHistory && atMs > 0) {
            meta += " ・ " + new SimpleDateFormat(
                    "yyyy/M/d HH:mm", Locale.JAPAN)
                    .format(new Date(atMs)) + "の履歴";
        }
        TextView metaView = Ui.text(this, meta, 13, Ui.MUTED, false);
        root.addView(metaView, Ui.matchWrapTop(this, 4));

        if (Scan.resultPhoto != null) {
            LinearLayout photoCard = Ui.card(this);
            ImageView photo = new ImageView(this);
            photo.setImageBitmap(Scan.resultPhoto);
            photo.setAdjustViewBounds(true);
            photo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            photo.setContentDescription("読み取った瞬間の写真");
            photoCard.addView(photo, Ui.matchWrap());
            TextView caption = Ui.text(this,
                    "四角で囲んだコードを読み取りました。写真は保存されません。",
                    12, Ui.MUTED, false);
            photoCard.addView(caption, Ui.matchWrapTop(this, 8));
            root.addView(photoCard, Ui.matchWrapTop(this, 14));
        }

        LinearLayout contentCard = Ui.card(this);
        boolean isUrl = rawValue.startsWith("http://")
                || rawValue.startsWith("https://");
        String wifiSsid = wifiSsid(rawValue);
        if (isUrl) {
            String host = Uri.parse(rawValue).getHost();
            TextView hostView = Ui.text(this,
                    host == null ? rawValue : host, 24, Ui.INK, true);
            contentCard.addView(hostView);
            TextView urlView = Ui.text(this, rawValue, 15, Ui.MUTED,
                    false);
            urlView.setTextIsSelectable(true);
            contentCard.addView(urlView, Ui.matchWrapTop(this, 6));
        } else if (wifiSsid != null) {
            TextView label = Ui.text(this, "Wi-Fi", 14, Ui.MUTED, true);
            contentCard.addView(label);
            TextView ssid = Ui.text(this, wifiSsid, 24, Ui.INK, true);
            contentCard.addView(ssid, Ui.matchWrapTop(this, 4));
            TextView raw = Ui.text(this, rawValue, 13, Ui.MUTED, false);
            raw.setTextIsSelectable(true);
            contentCard.addView(raw, Ui.matchWrapTop(this, 6));
        } else {
            TextView value = Ui.text(this, rawValue,
                    mode == Scan.MODE_BARCODE ? 28 : 20, Ui.INK, true);
            if (mode == Scan.MODE_BARCODE) {
                // A 13-digit JAN at 28sp wraps on narrow screens
                // with large fonts; shrink to fit one line instead.
                value.setSingleLine(true);
                value.setAutoSizeTextTypeUniformWithConfiguration(
                        14, 28, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            }
            value.setTextIsSelectable(true);
            contentCard.addView(value);
        }
        root.addView(contentCard, Ui.matchWrapTop(this, 14));

        if (isUrl) {
            Button open = Ui.primaryButton(this, "開く");
            open.setOnClickListener(view -> openUrl(rawValue));
            root.addView(open, Ui.matchWrapTop(this, 14));
        } else if (mode == Scan.MODE_BARCODE) {
            boolean showPrice = Scan.isJanCode(format, rawValue)
                    && priceCheckerInstalled();
            if (showPrice) {
                Button price = Ui.primaryButton(this, "価格を調べる");
                price.setOnClickListener(view -> checkPrice());
                root.addView(price, Ui.matchWrapTop(this, 14));
            }
            Button search = showPrice
                    ? Ui.plainButton(this, "この番号で検索")
                    : Ui.primaryButton(this, "この番号で検索");
            search.setOnClickListener(view -> searchWeb(rawValue));
            root.addView(search, Ui.matchWrapTop(this, showPrice ? 10 : 14));
        }

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button copy = Ui.plainButton(this, "コピー");
        copy.setOnClickListener(view -> copyValue());
        LinearLayout.LayoutParams copyParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        copyParams.rightMargin = Ui.dp(this, 6);
        row.addView(copy, copyParams);
        Button share = Ui.plainButton(this, "共有");
        share.setOnClickListener(view -> shareValue());
        LinearLayout.LayoutParams shareParams =
                new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        shareParams.leftMargin = Ui.dp(this, 6);
        row.addView(share, shareParams);
        root.addView(row, Ui.matchWrapTop(this, 10));

        Button again = Ui.plainButton(this, "続けて読む");
        again.setOnClickListener(view -> scanAgain());
        root.addView(again, Ui.matchWrapTop(this, 10));

        setContentView(scroll);
    }

    private void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception error) {
            Toast.makeText(this, "開けるアプリがありません",
                    Toast.LENGTH_SHORT).show();
        }
    }

    /** True when the price checker app is present and its main
     * activity can be launched from here. Needs the <queries>
     * declaration in the manifest on Android 11+. */
    private boolean priceCheckerInstalled() {
        try {
            return getPackageManager().getActivityInfo(
                    new ComponentName(PRICE_PACKAGE, PRICE_ACTIVITY),
                    0).exported;
        } catch (PackageManager.NameNotFoundException error) {
            return false;
        }
    }

    private void checkPrice() {
        Intent intent = new Intent(PRICE_ACTION);
        intent.setClassName(PRICE_PACKAGE, PRICE_ACTIVITY);
        intent.putExtra("jan", rawValue);
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException error) {
            Toast.makeText(this, "価格チェッカーを開けませんでした",
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void searchWeb(String query) {
        try {
            Intent intent = new Intent(Intent.ACTION_WEB_SEARCH);
            intent.putExtra("query", query);
            startActivity(intent);
        } catch (Exception error) {
            openUrl("https://www.google.com/search?q="
                    + Uri.encode(query));
        }
    }

    private void copyValue() {
        ClipboardManager clipboard = (ClipboardManager)
                getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(
                ClipData.newPlainText("スキャン結果", rawValue));
        Toast.makeText(this, "コピーしました", Toast.LENGTH_SHORT).show();
    }

    private void shareValue() {
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_TEXT, rawValue);
        startActivity(Intent.createChooser(intent, "共有"));
    }

    private void scanAgain() {
        Intent intent = new Intent(this, ScanActivity.class);
        intent.putExtra(Scan.EXTRA_MODE, mode);
        startActivity(intent);
        finish();
    }

    /** SSID from a WIFI: payload, or null when it is not one. */
    static String wifiSsid(String value) {
        if (value == null || !value.startsWith("WIFI:")) {
            return null;
        }
        for (String field : value.substring(5).split(";")) {
            if (field.startsWith("S:")) {
                return field.substring(2)
                        .replace("\\;", ";")
                        .replace("\\,", ",")
                        .replace("\\\\", "\\");
            }
        }
        return "";
    }
}
