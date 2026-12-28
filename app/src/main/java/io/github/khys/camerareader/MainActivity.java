package io.github.khys.camerareader;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Home screen: the QR / barcode scan buttons, the camera-app
 * launch button with its target setting, the text-only history,
 * and the diagnostics card. The photo / video buttons open the
 * chosen camera app. Scanning uses the own camera
 * (CameraX + ML Kit) so the result can show the captured photo
 * and several codes can be chosen from large cards. */
public class MainActivity extends Activity {
    private LinearLayout scanCard;
    private LinearLayout historyCard;
    private LinearLayout diagCard;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.BG);
        LinearLayout root = Ui.column(this);
        scroll.addView(root);
        Ui.applyInsets(root, 16, this);

        root.addView(Ui.text(this, "スキャン", 26, Ui.INK, true));
        TextView note = Ui.text(this,
                "QRコードとバーコードを読み取ります。"
                        + "内容は確認してから開きます。",
                13, Ui.MUTED, false);
        root.addView(note, Ui.matchWrapTop(this, 4));

        scanCard = Ui.card(this);
        root.addView(scanCard, Ui.matchWrapTop(this, 16));

        historyCard = Ui.card(this);
        root.addView(historyCard, Ui.matchWrapTop(this, 12));

        diagCard = Ui.card(this);
        root.addView(diagCard, Ui.matchWrapTop(this, 12));

        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        buildScanCard();
        buildHistoryCard();
        buildDiagCard();
    }

    private void buildScanCard() {
        scanCard.removeAllViews();
        LinearLayout card = scanCard;
        // Compact 2x2 grid so the history card keeps its space:
        // QR / barcode on top, photo / video below.
        card.addView(buttonRow(
                "QRコード", view -> startScan(Scan.MODE_QR),
                "バーコード", view -> startScan(Scan.MODE_BARCODE)));
        LinearLayout second = buttonRow(
                "写真", view -> CameraLauncher.launch(this, false),
                "ビデオ", view -> CameraLauncher.launch(this, true));
        card.addView(second, Ui.matchWrapTop(this, 8));
        TextView desc = Ui.text(this,
                "結果に写真が出ます。複数あるときは選べます。"
                        + "初回だけカメラの許可が要ります。",
                13, Ui.MUTED, false);
        card.addView(desc, Ui.matchWrapTop(this, 12));
        TextView target = Ui.text(this,
                CameraLauncher.statusLabel(this), 13, Ui.INK, false);
        card.addView(target, Ui.matchWrapTop(this, 12));
        Button choose = Ui.plainButton(this, "起動するカメラを選ぶ");
        choose.setOnClickListener(view -> chooseCamera());
        card.addView(choose, Ui.matchWrapTop(this, 8));
    }

    private LinearLayout buttonRow(String leftLabel,
                                   View.OnClickListener leftAction,
                                   String rightLabel,
                                   View.OnClickListener rightAction) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button left = Ui.compactButton(this, leftLabel);
        left.setOnClickListener(leftAction);
        LinearLayout.LayoutParams leftParams =
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        leftParams.rightMargin = Ui.dp(this, 4);
        row.addView(left, leftParams);
        Button right = Ui.compactButton(this, rightLabel);
        right.setOnClickListener(rightAction);
        LinearLayout.LayoutParams rightParams =
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        rightParams.leftMargin = Ui.dp(this, 4);
        row.addView(right, rightParams);
        return row;
    }

    /** Pick which camera app the photo / video buttons (home and
     * widget) open: the standard camera, or any installed camera
     * app. Before the first pick, Open Camera wins when
     * present. Photo and video share the choice. */
    private void chooseCamera() {
        List<CameraLauncher.Candidate> candidates =
                CameraLauncher.candidates(this);
        String[] labels = new String[candidates.size() + 1];
        labels[0] = "標準カメラ";
        for (int i = 0; i < candidates.size(); i++) {
            labels[i + 1] = candidates.get(i).label;
        }
        String stored = CameraLauncher.storedTarget(this);
        int checked = 0;
        if (stored == null) {
            for (int i = 0; i < candidates.size(); i++) {
                if (CameraLauncher.OPEN_CAMERA_PACKAGE.equals(
                        candidates.get(i).packageName)) {
                    checked = i + 1;
                    break;
                }
            }
        } else if (!CameraLauncher.STANDARD.equals(stored)) {
            for (int i = 0; i < candidates.size(); i++) {
                if (stored.equals(candidates.get(i).packageName)) {
                    checked = i + 1;
                    break;
                }
            }
        }
        new AlertDialog.Builder(this)
                .setTitle("起動するカメラ")
                .setSingleChoiceItems(labels, checked,
                        (dialog, which) -> {
                            CameraLauncher.setTarget(this, which == 0
                                    ? CameraLauncher.STANDARD
                                    : candidates.get(which - 1)
                                            .packageName);
                            dialog.dismiss();
                            buildScanCard();
                        })
                .setNegativeButton("キャンセル", null)
                .show();
    }

    private void startScan(int mode) {
        ReportLog.log(this, "scan start mode=" + Scan.modeLabel(mode));
        Intent intent = new Intent(this, ScanActivity.class);
        intent.putExtra(Scan.EXTRA_MODE, mode);
        startActivity(intent);
    }

    // ---------- 履歴 ----------

    private void buildHistoryCard() {
        historyCard.removeAllViews();
        historyCard.addView(Ui.text(this, "履歴", 16, Ui.INK, true));
        List<History.Entry> entries = History.list(this);
        if (entries.isEmpty()) {
            TextView empty = Ui.text(this,
                    "まだ履歴がありません。読み取った内容がここに残ります"
                            + "（写真は保存されません）。",
                    13, Ui.MUTED, false);
            historyCard.addView(empty, Ui.matchWrapTop(this, 4));
            return;
        }
        for (History.Entry entry : entries) {
            historyCard.addView(historyRow(entry),
                    Ui.matchWrapTop(this, 10));
        }
        Button clear = Ui.plainButton(this, "履歴をすべて削除");
        clear.setOnClickListener(view -> confirmClearHistory());
        historyCard.addView(clear, Ui.matchWrapTop(this, 14));
    }

    private LinearLayout historyRow(History.Entry entry) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(Ui.rounded(Ui.BG, Ui.BORDER, 10, this));
        int pad = Ui.dp(this, 12);
        row.setPadding(pad, pad, pad, pad);
        row.setMinimumHeight(Ui.dp(this, 56));

        LinearLayout texts = Ui.column(this);
        TextView value = Ui.text(this, historyLabel(entry), 15,
                Ui.INK, true);
        value.setMaxLines(2);
        value.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(value);
        String when = new SimpleDateFormat("M/d HH:mm", Locale.JAPAN)
                .format(new Date(entry.atMs));
        TextView meta = Ui.text(this,
                Scan.formatLabel(entry.format) + " ・ " + when,
                12, Ui.MUTED, false);
        texts.addView(meta, Ui.matchWrapTop(this, 2));
        row.addView(texts, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button delete = Ui.plainButton(this, "削除");
        delete.setTextSize(14);
        delete.setMinHeight(Ui.dp(this, 44));
        delete.setOnClickListener(view -> {
            History.remove(this, entry.id);
            buildHistoryCard();
        });
        LinearLayout.LayoutParams deleteParams =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        deleteParams.leftMargin = Ui.dp(this, 10);
        row.addView(delete, deleteParams);

        row.setOnClickListener(view -> {
            Scan.resultPhoto = null;
            startActivity(ResultActivity.intent(this, entry.mode,
                    entry.value, entry.format, false, entry.atMs));
        });
        return row;
    }

    private String historyLabel(History.Entry entry) {
        String value = entry.value;
        if (value.startsWith("http://") || value.startsWith("https://")) {
            String host = Uri.parse(value).getHost();
            return host == null ? value : host;
        }
        String ssid = ResultActivity.wifiSsid(value);
        if (ssid != null) {
            return "Wi-Fi: " + ssid;
        }
        return value;
    }

    private void confirmClearHistory() {
        new AlertDialog.Builder(this)
                .setTitle("履歴をすべて削除")
                .setMessage("読み取り履歴をすべて削除します。"
                        + "元に戻せません。")
                .setPositiveButton("削除", (dialog, which) -> {
                    History.clear(this);
                    buildHistoryCard();
                })
                .setNegativeButton("キャンセル", null)
                .show();
    }

    // ---------- 診断カード ----------

    private void buildDiagCard() {
        diagCard.removeAllViews();
        diagCard.addView(Ui.text(this, "診断", 16, Ui.INK, true));
        TextView note = Ui.text(this,
                "不具合の連絡用に、アプリの状態とログを送信します。"
                        + "読み取った内容・履歴・写真は含みません。",
                13, Ui.MUTED, false);
        diagCard.addView(note, Ui.matchWrapTop(this, 4));
        TextView status = Ui.text(this,
                ReportDispatch.statusLine(this, ReportLog.hasCrash(this)),
                13, Ui.INK, false);
        status.setLineSpacing(0, 1.35f);
        diagCard.addView(status, Ui.matchWrapTop(this, 8));

        Button report = Ui.plainButton(this, "レポートを送信");
        report.setOnClickListener(view ->
                startSend("manual", ReportLog.buildReport(this)));
        diagCard.addView(report, Ui.matchWrapTop(this, 10));

        boolean unsentCrash =
                ReportDispatch.hasUnsentCrash(this, ReportLog.hasCrash(this));
        if (ReportDispatch.hasPending(this) || unsentCrash) {
            Button resend = Ui.plainButton(this, "再送");
            resend.setOnClickListener(view -> {
                if (ReportDispatch.hasPending(this)) {
                    boolean started = ReportDispatch.resendPending(
                            this, sendDone("resend"));
                    Toast.makeText(this, started ? "送信中…" : "送信中です",
                            Toast.LENGTH_SHORT).show();
                } else {
                    startSend("crash", ReportLog.buildReport(this));
                }
            });
            diagCard.addView(resend, Ui.matchWrapTop(this, 10));
        }
    }

    private void startSend(String kind, String body) {
        boolean started = ReportDispatch.send(this, kind, body,
                sendDone(kind));
        Toast.makeText(this, started ? "送信中…" : "送信中です",
                Toast.LENGTH_SHORT).show();
    }

    private ReportDispatch.Done sendDone(String kind) {
        android.content.Context app = getApplicationContext();
        return (ok, message) -> {
            if (ok) {
                ReportLog.clearCrash(app);
                ReportDispatch.clearCrashPending(app);
            }
            ReportLog.log(app, "report send kind=" + kind + " "
                    + (ok ? "ok" : "failed: " + message));
            runOnUiThread(() -> {
                Toast.makeText(this, message, Toast.LENGTH_LONG).show();
                buildDiagCard();
            });
        };
    }
}
