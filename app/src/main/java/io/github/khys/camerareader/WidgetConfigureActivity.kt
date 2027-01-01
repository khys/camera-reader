package io.github.khys.camerareader

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import io.github.khys.uikit.FlatButton
import io.github.khys.uikit.FlatCard
import io.github.khys.uikit.FlatScreen
import io.github.khys.uikit.FlatSwitchRow
import io.github.khys.uikit.FlatTheme
import io.github.khys.uikit.MutedText
import io.github.khys.uikit.flatPalette
import kotlinx.coroutines.launch

/**
 * 配置したウィジェット1つ分の表示項目設定。配置時と再設定
 * （長押し、Android 12+）で出る。既定は4ボタン全部表示で、
 * 消すのはこの配置だけに効く。最低1つは残す。
 *
 * v1.4 で画面だけ Compose 化。保存キー（Scan の
 * widget_<id>_qr 等）は従来どおりで、既存配置の設定は
 * そのまま引き継がれる。
 */
class WidgetConfigureActivity : ComponentActivity() {

    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private var showQr by mutableStateOf(true)
    private var showBarcode by mutableStateOf(true)
    private var showPhoto by mutableStateOf(true)
    private var showVideo by mutableStateOf(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 新規配置を途中で戻ったら、配置自体を取り消す。
        setResult(RESULT_CANCELED)

        val extras = intent.extras
        if (extras != null) {
            widgetId = extras.getInt(
                AppWidgetManager.EXTRA_APPWIDGET_ID,
                AppWidgetManager.INVALID_APPWIDGET_ID,
            )
        }
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        showQr = Scan.widgetShowsQr(this, widgetId)
        showBarcode = Scan.widgetShowsBarcode(this, widgetId)
        showPhoto = Scan.widgetShowsPhoto(this, widgetId)
        showVideo = Scan.widgetShowsVideo(this, widgetId)

        setContent {
            FlatTheme(accent = ScanAccent, mode = loadThemeMode(this)) {
                ConfigureScreen()
            }
        }
    }

    @Composable
    private fun ConfigureScreen() {
        FlatScreen {
            Text(
                "ウィジェットの表示項目",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = flatPalette().text,
            )
            MutedText(
                "消したボタンの分だけ、残りが広がります。" +
                    "この設定はこのウィジェットだけに効きます。",
                modifier = Modifier.padding(top = 6.dp),
            )
            Spacer(Modifier.height(14.dp))
            FlatCard {
                FlatSwitchRow("QRコードボタン", showQr, onCheckedChange = { showQr = it })
                FlatSwitchRow("バーコードボタン", showBarcode,
                    onCheckedChange = { showBarcode = it })
                FlatSwitchRow("写真ボタン", showPhoto, onCheckedChange = { showPhoto = it })
                FlatSwitchRow("ビデオボタン", showVideo, onCheckedChange = { showVideo = it })
            }
            Spacer(Modifier.height(8.dp))
            FlatButton("完了", onClick = { saveAndFinish() })
        }
    }

    private fun saveAndFinish() {
        if (!showQr && !showBarcode && !showPhoto && !showVideo) {
            Toast.makeText(
                this,
                "どれか1つは表示してください",
                Toast.LENGTH_SHORT,
            ).show()
            return
        }
        Scan.setWidgetItems(
            this, widgetId, showQr, showBarcode, showPhoto, showVideo,
        )
        val result = Intent()
        result.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        setResult(RESULT_OK, result)
        // Glance の再描画が終わってから閉じる（保存直後に
        // 古い表示が残らないように）。
        lifecycleScope.launch {
            updateScanWidget(this@WidgetConfigureActivity, widgetId)
            finish()
        }
    }
}
