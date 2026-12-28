package io.github.khys.camerareader;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/** Display-item settings for one placed widget, shown when the
 * widget is placed and again on reconfigure (long-press the
 * widget, Android 12+). Default is all four buttons shown;
 * hiding one only affects this widget instance. At least one
 * stays visible. */
public class WidgetConfigureActivity extends Activity {
    private int widgetId = AppWidgetManager.INVALID_APPWIDGET_ID;
    private Switch qrSwitch;
    private Switch barcodeSwitch;
    private Switch photoSwitch;
    private Switch videoSwitch;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Backing out of a fresh placement cancels the widget.
        setResult(RESULT_CANCELED);

        Bundle extras = getIntent().getExtras();
        if (extras != null) {
            widgetId = extras.getInt(
                    AppWidgetManager.EXTRA_APPWIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID);
        }
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish();
            return;
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.BG);
        LinearLayout root = Ui.column(this);
        scroll.addView(root);
        Ui.applyInsets(root, 16, this);

        root.addView(Ui.text(this, "ウィジェットの表示項目", 20,
                Ui.INK, true));
        TextView note = Ui.text(this,
                "消したボタンの分だけ、残りが広がります。"
                        + "この設定はこのウィジェットだけに効きます。",
                13, Ui.MUTED, false);
        root.addView(note, Ui.matchWrapTop(this, 6));

        LinearLayout card = Ui.card(this);
        qrSwitch = addRow(card, "QRコードボタン",
                Scan.widgetShowsQr(this, widgetId));
        barcodeSwitch = addRow(card, "バーコードボタン",
                Scan.widgetShowsBarcode(this, widgetId));
        photoSwitch = addRow(card, "写真ボタン",
                Scan.widgetShowsPhoto(this, widgetId));
        videoSwitch = addRow(card, "ビデオボタン",
                Scan.widgetShowsVideo(this, widgetId));
        root.addView(card, Ui.matchWrapTop(this, 14));

        Button done = Ui.primaryButton(this, "完了");
        done.setOnClickListener(view -> saveAndFinish());
        root.addView(done, Ui.matchWrapTop(this, 14));

        setContentView(scroll);
    }

    private Switch addRow(LinearLayout card, String label,
                          boolean checked) {
        Switch row = new Switch(this);
        row.setText(label);
        row.setTextSize(16);
        row.setTextColor(Ui.INK);
        row.setChecked(checked);
        row.setMinHeight(Ui.dp(this, 52));
        card.addView(row, Ui.matchWrap());
        return row;
    }

    private void saveAndFinish() {
        boolean qr = qrSwitch.isChecked();
        boolean barcode = barcodeSwitch.isChecked();
        boolean photo = photoSwitch.isChecked();
        boolean video = videoSwitch.isChecked();
        if (!qr && !barcode && !photo && !video) {
            Toast.makeText(this,
                    "どれか1つは表示してください",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        Scan.setWidgetItems(this, widgetId, qr, barcode, photo, video);
        AppWidgetManager manager = AppWidgetManager.getInstance(this);
        ScanWidgetProvider.updateWidget(this, manager, widgetId);
        Intent result = new Intent();
        result.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId);
        setResult(RESULT_OK, result);
        finish();
    }
}
