package io.github.khys.camerareader

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.khys.uikit.FlatButton
import io.github.khys.uikit.FlatCard
import io.github.khys.uikit.FlatOutlinedButton
import io.github.khys.uikit.FlatScreen
import io.github.khys.uikit.FlatTheme
import io.github.khys.uikit.MutedText
import io.github.khys.uikit.flatPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 読み取った内容を、開く前に確認する画面。読み取り直後は
 * 撮影した瞬間の写真（選んだコードを四角で囲んだもの）も出す。
 * 写真はメモリ上だけで、保存されない。履歴から開いたときは
 * 写真なしで文字だけ。
 *
 * v1.4 で画面だけ Compose 化。価格チェッカー連携（JAN の
 * Intent）や履歴保存の契約は従来どおり。
 */
class ResultActivity : ComponentActivity() {

    private var mode = Scan.MODE_QR
    private var rawValue = ""
    private var format = 0
    private var saveHistory = false
    private var atMs = 0L

    companion object {
        // 価格チェッカー連携: JAN の数字を明示 Intent で渡す。
        // ボタンはそのアプリが入っている端末でだけ出す。
        private const val PRICE_PACKAGE = "io.github.khys.pricechecker"
        private const val PRICE_ACTIVITY =
            "io.github.khys.pricechecker.MainActivity"
        private const val PRICE_ACTION =
            "io.github.khys.pricechecker.action.CHECK_JAN"

        @JvmStatic
        fun intent(
            context: Context,
            mode: Int,
            rawValue: String?,
            format: Int,
            saveHistory: Boolean,
            atMs: Long,
        ): Intent {
            val intent = Intent(context, ResultActivity::class.java)
            intent.putExtra(Scan.EXTRA_MODE, mode)
            intent.putExtra(Scan.EXTRA_RAW_VALUE, rawValue ?: "")
            intent.putExtra(Scan.EXTRA_FORMAT, format)
            intent.putExtra(Scan.EXTRA_SAVE_HISTORY, saveHistory)
            intent.putExtra(Scan.EXTRA_AT_MS, atMs)
            return intent
        }

        /** WIFI: 形式から SSID を取り出す。違う形式なら null。 */
        @JvmStatic
        fun wifiSsid(value: String?): String? {
            if (value == null || !value.startsWith("WIFI:")) {
                return null
            }
            for (field in value.substring(5).split(";")) {
                if (field.startsWith("S:")) {
                    return field.substring(2)
                        .replace("\\;", ";")
                        .replace("\\,", ",")
                        .replace("\\\\", "\\")
                }
            }
            return ""
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mode = intent.getIntExtra(Scan.EXTRA_MODE, Scan.MODE_QR)
        rawValue = intent.getStringExtra(Scan.EXTRA_RAW_VALUE) ?: ""
        format = intent.getIntExtra(Scan.EXTRA_FORMAT, 0)
        saveHistory = intent.getBooleanExtra(Scan.EXTRA_SAVE_HISTORY, false)
        atMs = intent.getLongExtra(Scan.EXTRA_AT_MS, 0)
        if (saveHistory && savedInstanceState == null) {
            History.add(this, mode, format, rawValue)
            ReportLog.log(
                this,
                "scan result format=" + Scan.formatLabel(format),
            )
        }
        setContent {
            FlatTheme(accent = ScanAccent, mode = loadThemeMode(this)) {
                ResultScreen()
            }
        }
    }

    @Composable
    private fun ResultScreen() {
        FlatScreen {
            Text(
                "読み取り結果",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = flatPalette().text,
            )
            var meta = Scan.formatLabel(format)
            if (!saveHistory && atMs > 0) {
                meta += " ・ " + SimpleDateFormat(
                    "yyyy/M/d HH:mm", Locale.JAPAN,
                ).format(Date(atMs)) + "の履歴"
            }
            MutedText(meta, modifier = Modifier.padding(top = 4.dp))

            val photo = Scan.resultPhoto
            if (photo != null) {
                Spacer(Modifier.height(14.dp))
                FlatCard {
                    Image(
                        bitmap = photo.asImageBitmap(),
                        contentDescription = "読み取った瞬間の写真",
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    MutedText(
                        "四角で囲んだコードを読み取りました。" +
                            "写真は保存されません。",
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            ContentCard()

            val isUrl = rawValue.startsWith("http://") ||
                rawValue.startsWith("https://")
            if (isUrl) {
                Spacer(Modifier.height(8.dp))
                FlatButton("開く", onClick = { openUrl(rawValue) })
            } else if (mode == Scan.MODE_BARCODE) {
                val showPrice = Scan.isJanCode(format, rawValue) &&
                    priceCheckerInstalled()
                Spacer(Modifier.height(8.dp))
                if (showPrice) {
                    FlatButton("価格を調べる", onClick = { checkPrice() })
                    FlatOutlinedButton(
                        "この番号で検索",
                        onClick = { searchWeb(rawValue) },
                    )
                } else {
                    FlatButton(
                        "この番号で検索",
                        onClick = { searchWeb(rawValue) },
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                FlatOutlinedButton(
                    "コピー",
                    onClick = { copyValue() },
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                FlatOutlinedButton(
                    "共有",
                    onClick = { shareValue() },
                    modifier = Modifier.weight(1f),
                )
            }
            FlatOutlinedButton("続けて読む", onClick = { scanAgain() })
        }
    }

    @Composable
    private fun ContentCard() {
        val isUrl = rawValue.startsWith("http://") ||
            rawValue.startsWith("https://")
        val ssid = wifiSsid(rawValue)
        FlatCard {
            if (isUrl) {
                val host = Uri.parse(rawValue).host
                Text(
                    host ?: rawValue,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = flatPalette().text,
                    lineHeight = 30.sp,
                )
                SelectionContainer {
                    Text(
                        rawValue,
                        fontSize = 15.sp,
                        color = flatPalette().muted,
                        lineHeight = 21.sp,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            } else if (ssid != null) {
                Text(
                    "Wi-Fi",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = flatPalette().muted,
                )
                Text(
                    ssid,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = flatPalette().text,
                    lineHeight = 30.sp,
                    modifier = Modifier.padding(top = 4.dp),
                )
                SelectionContainer {
                    Text(
                        rawValue,
                        fontSize = 13.sp,
                        color = flatPalette().muted,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            } else if (mode == Scan.MODE_BARCODE) {
                // バーコードの数字は大きく1行で。狭い画面＋
                // 大きいフォントでは、従来の自動縮小と同じく
                // 幅から文字サイズを計算して収める（数字は
                // 等幅に近く、1文字は約0.62em）。
                BoxWithConstraints {
                    val fontScale = LocalDensity.current.fontScale
                    val fitSp = if (rawValue.isEmpty()) {
                        28f
                    } else {
                        maxWidth.value / (rawValue.length * 0.62f * fontScale)
                    }
                    val sizeSp = fitSp.coerceIn(14f, 28f)
                    SelectionContainer {
                        Text(
                            rawValue,
                            fontSize = sizeSp.sp,
                            fontWeight = FontWeight.Bold,
                            color = flatPalette().text,
                            lineHeight = (sizeSp * 1.25f).sp,
                            maxLines = 1,
                        )
                    }
                }
            } else {
                SelectionContainer {
                    Text(
                        rawValue,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = flatPalette().text,
                        lineHeight = 26.sp,
                    )
                }
            }
        }
    }

    private fun openUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (error: Exception) {
            Toast.makeText(
                this, "開けるアプリがありません", Toast.LENGTH_SHORT,
            ).show()
        }
    }

    /**
     * 価格チェッカーが入っていて起動できるか。Android 11+ では
     * マニフェストの <queries> 宣言が要る。
     */
    private fun priceCheckerInstalled(): Boolean {
        return try {
            packageManager.getActivityInfo(
                ComponentName(PRICE_PACKAGE, PRICE_ACTIVITY), 0,
            ).exported
        } catch (error: PackageManager.NameNotFoundException) {
            false
        }
    }

    private fun checkPrice() {
        val intent = Intent(PRICE_ACTION)
        intent.setClassName(PRICE_PACKAGE, PRICE_ACTIVITY)
        intent.putExtra("jan", rawValue)
        try {
            startActivity(intent)
        } catch (error: ActivityNotFoundException) {
            Toast.makeText(
                this,
                "価格チェッカーを開けませんでした",
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    private fun searchWeb(query: String) {
        try {
            val intent = Intent(Intent.ACTION_WEB_SEARCH)
            intent.putExtra("query", query)
            startActivity(intent)
        } catch (error: Exception) {
            openUrl("https://www.google.com/search?q=" + Uri.encode(query))
        }
    }

    private fun copyValue() {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE)
            as ClipboardManager
        clipboard.setPrimaryClip(
            ClipData.newPlainText("スキャン結果", rawValue),
        )
        Toast.makeText(this, "コピーしました", Toast.LENGTH_SHORT).show()
    }

    private fun shareValue() {
        val intent = Intent(Intent.ACTION_SEND)
        intent.type = "text/plain"
        intent.putExtra(Intent.EXTRA_TEXT, rawValue)
        startActivity(Intent.createChooser(intent, "共有"))
    }

    private fun scanAgain() {
        val intent = Intent(this, ScanActivity::class.java)
        intent.putExtra(Scan.EXTRA_MODE, mode)
        startActivity(intent)
        finish()
    }
}
