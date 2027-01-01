package io.github.khys.camerareader

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.khys.uikit.BodyText
import io.github.khys.uikit.FlatCard
import io.github.khys.uikit.FlatOutlinedButton
import io.github.khys.uikit.FlatScreen
import io.github.khys.uikit.FlatTheme
import io.github.khys.uikit.FlatThemeMode
import io.github.khys.uikit.MutedText
import io.github.khys.uikit.SectionTitle
import io.github.khys.uikit.flatPalette
import io.github.khys.uikit.FlatThemeModeSelector
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * ホーム画面: QR／バーコード読み取り、写真／ビデオのカメラアプリ
 * 起動（起動先の選択つき）、文字だけの履歴、診断カード。
 *
 * v1.5 で共通UIを ui-kit（v0.1.5）へ寄せ、表示テーマ選択
 * （システムに従う／明るい／暗い）を追加した。読み取り（CameraX +
 * ML Kit）、履歴、カメラ起動、診断送信のロジックは従来の Java
 * （Scan / History / CameraLauncher / ReportDispatch）のまま。
 * 保存形式も従来どおりで、履歴と設定はそのまま引き継がれる。
 *
 * 画面の状態は uiTick に集約する: 履歴や設定が変わったら
 * render() で進め、Compose が読み直して描き直す。表示に使う値は
 * 必ず Compose が読む状態経由にする（再描画事故の防止）。
 */
class MainActivity : ComponentActivity() {

    private var uiTick by mutableIntStateOf(0)
    private var themeMode by mutableStateOf(FlatThemeMode.System)

    private fun render() {
        uiTick++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        themeMode = loadThemeMode(this)
        setContent {
            // アプリ色は紺のまま。明暗モードの保存はアプリ側
            // （prefs "scan" の themeMode、ScanTheme.kt）。
            FlatTheme(accent = ScanAccent, mode = themeMode) {
                HomeScreen()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // 履歴・起動先・診断状態は戻ってくるたびに読み直す。
        render()
    }

    @Composable
    private fun HomeScreen() {
        // uiTick を読むことで、render() のたびに全体が描き直される。
        val tick = uiTick
        FlatScreen {
            Text(
                "スキャン",
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = flatPalette().text,
            )
            MutedText(
                "QRコードとバーコードを読み取ります。" +
                    "内容は確認してから開きます。",
                modifier = Modifier.padding(top = 4.dp),
            )
            Spacer(Modifier.height(16.dp))
            ScanCard()
            Spacer(Modifier.height(12.dp))
            HistoryCard()
            Spacer(Modifier.height(12.dp))
            DisplayCard()
            Spacer(Modifier.height(12.dp))
            DiagCard()
            // tick は描画のきっかけとして読むだけ。
            if (tick < 0) {
                Text("")
            }
        }
    }

    @Composable
    private fun ScanCard() {
        FlatCard {
            // 履歴カードの場所を残すため、コンパクトな2x2配置。
            Row(modifier = Modifier.fillMaxWidth()) {
                FlatTileButton(
                    "QRコード",
                    onClick = { startScan(Scan.MODE_QR) },
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                FlatTileButton(
                    "バーコード",
                    onClick = { startScan(Scan.MODE_BARCODE) },
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                FlatTileButton(
                    "写真",
                    onClick = { CameraLauncher.launch(this@MainActivity, false) },
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                FlatTileButton(
                    "ビデオ",
                    onClick = { CameraLauncher.launch(this@MainActivity, true) },
                    modifier = Modifier.weight(1f),
                )
            }
            MutedText(
                "結果に写真が出ます。複数あるときは選べます。" +
                    "初回だけカメラの許可が要ります。",
                modifier = Modifier.padding(top = 12.dp),
            )
            BodyText(
                CameraLauncher.statusLabel(this@MainActivity),
                modifier = Modifier.padding(top = 12.dp),
            )
            FlatOutlinedButton(
                "起動するカメラを選ぶ",
                onClick = { chooseCamera() },
            )
        }
    }

    /**
     * 写真／ビデオボタン（ホームとウィジェット共通）が開く
     * カメラアプリを選ぶ。未選択の間は Open Camera があれば
     * それが既定。写真とビデオで選択は共通。
     */
    private fun chooseCamera() {
        val candidates = CameraLauncher.candidates(this)
        val labels = ArrayList<String>()
        labels.add("標準カメラ")
        for (candidate in candidates) {
            labels.add(candidate.label)
        }
        val stored = CameraLauncher.storedTarget(this)
        var checked = 0
        if (stored == null) {
            for (i in candidates.indices) {
                if (CameraLauncher.OPEN_CAMERA_PACKAGE ==
                    candidates[i].packageName
                ) {
                    checked = i + 1
                    break
                }
            }
        } else if (CameraLauncher.STANDARD != stored) {
            for (i in candidates.indices) {
                if (stored == candidates[i].packageName) {
                    checked = i + 1
                    break
                }
            }
        }
        AlertDialog.Builder(this, dialogThemeRes(this, themeMode))
            .setTitle("起動するカメラ")
            .setSingleChoiceItems(
                labels.toTypedArray(), checked,
            ) { dialog, which ->
                CameraLauncher.setTarget(
                    this,
                    if (which == 0) {
                        CameraLauncher.STANDARD
                    } else {
                        candidates[which - 1].packageName
                    },
                )
                dialog.dismiss()
                render()
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    private fun startScan(mode: Int) {
        ReportLog.log(this, "scan start mode=" + Scan.modeLabel(mode))
        val intent = Intent(this, ScanActivity::class.java)
        intent.putExtra(Scan.EXTRA_MODE, mode)
        startActivity(intent)
    }

    // ---------- 履歴 ----------

    @Composable
    private fun HistoryCard() {
        FlatCard {
            SectionTitle("履歴")
            val entries = History.list(this@MainActivity)
            if (entries.isEmpty()) {
                MutedText(
                    "まだ履歴がありません。読み取った内容がここに残ります" +
                        "（写真は保存されません）。",
                    modifier = Modifier.padding(top = 4.dp),
                )
            } else {
                for (entry in entries) {
                    Spacer(Modifier.height(10.dp))
                    HistoryRow(entry)
                }
                Spacer(Modifier.height(8.dp))
                FlatOutlinedButton(
                    "履歴をすべて削除",
                    onClick = { confirmClearHistory() },
                )
            }
        }
    }

    @Composable
    private fun HistoryRow(entry: History.Entry) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(flatPalette().background)
                .border(1.dp, flatPalette().border, RoundedCornerShape(10.dp))
                .clickable {
                    Scan.resultPhoto = null
                    startActivity(
                        ResultActivity.intent(
                            this@MainActivity, entry.mode,
                            entry.value, entry.format, false, entry.atMs,
                        ),
                    )
                }
                .padding(12.dp)
                .heightIn(min = 32.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    historyLabel(entry),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = flatPalette().text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val whenText = SimpleDateFormat("M/d HH:mm", Locale.JAPAN)
                    .format(Date(entry.atMs))
                Text(
                    Scan.formatLabel(entry.format) + " ・ " + whenText,
                    fontSize = 12.sp,
                    color = flatPalette().muted,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(flatPalette().surface)
                    .border(1.dp, flatPalette().border, RoundedCornerShape(9.dp))
                    .clickable {
                        History.remove(this@MainActivity, entry.id)
                        render()
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text(
                    "削除",
                    fontSize = 14.sp,
                    color = flatPalette().text,
                )
            }
        }
    }

    private fun historyLabel(entry: History.Entry): String {
        val value = entry.value
        if (value.startsWith("http://") || value.startsWith("https://")) {
            val host = Uri.parse(value).host
            return host ?: value
        }
        val ssid = ResultActivity.wifiSsid(value)
        if (ssid != null) {
            return "Wi-Fi: " + ssid
        }
        return value
    }

    private fun confirmClearHistory() {
        AlertDialog.Builder(this, dialogThemeRes(this, themeMode))
            .setTitle("履歴をすべて削除")
            .setMessage("読み取り履歴をすべて削除します。元に戻せません。")
            .setPositiveButton("削除") { _, _ ->
                History.clear(this)
                render()
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    // ---------- 表示テーマ ----------

    @Composable
    private fun DisplayCard() {
        FlatCard {
            SectionTitle("表示")
            BodyText("表示テーマ", modifier = Modifier.padding(top = 8.dp))
            FlatThemeModeSelector(
                themeMode,
                onModeChange = { mode ->
                    themeMode = mode
                    saveThemeMode(this@MainActivity, mode)
                },
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }

    // ---------- 診断カード ----------

    @Composable
    private fun DiagCard() {
        FlatCard {
            SectionTitle("診断")
            MutedText(
                "不具合の連絡用に、アプリの状態とログを送信します。" +
                    "読み取った内容・履歴・写真は含みません。",
                modifier = Modifier.padding(top = 4.dp),
            )
            BodyText(
                ReportDispatch.statusLine(
                    this@MainActivity, ReportLog.hasCrash(this@MainActivity),
                ),
                modifier = Modifier.padding(top = 8.dp),
            )
            FlatOutlinedButton(
                "レポートを送信",
                onClick = {
                    startSend("manual", ReportLog.buildReport(this@MainActivity))
                },
            )
            val unsentCrash = ReportDispatch.hasUnsentCrash(
                this@MainActivity, ReportLog.hasCrash(this@MainActivity),
            )
            if (ReportDispatch.hasPending(this@MainActivity) || unsentCrash) {
                FlatOutlinedButton(
                    "再送",
                    onClick = {
                        if (ReportDispatch.hasPending(this@MainActivity)) {
                            val started = ReportDispatch.resendPending(
                                this@MainActivity, sendDone("resend"),
                            )
                            Toast.makeText(
                                this@MainActivity,
                                if (started) "送信中…" else "送信中です",
                                Toast.LENGTH_SHORT,
                            ).show()
                        } else {
                            startSend(
                                "crash",
                                ReportLog.buildReport(this@MainActivity),
                            )
                        }
                    },
                )
            }
        }
    }

    private fun startSend(kind: String, body: String) {
        val started = ReportDispatch.send(this, kind, body, sendDone(kind))
        Toast.makeText(
            this,
            if (started) "送信中…" else "送信中です",
            Toast.LENGTH_SHORT,
        ).show()
    }

    private fun sendDone(kind: String): ReportDispatch.Done {
        val app = applicationContext
        return ReportDispatch.Done { ok, message ->
            if (ok) {
                ReportLog.clearCrash(app)
                ReportDispatch.clearCrashPending(app)
            }
            ReportLog.log(
                app,
                "report send kind=" + kind + " " +
                    if (ok) "ok" else "failed: " + message,
            )
            runOnUiThread {
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                render()
            }
        }
    }
}
