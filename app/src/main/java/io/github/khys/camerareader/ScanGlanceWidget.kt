package io.github.khys.camerareader

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * ダーク4ボタンウィジェット（QR／コード／写真／ビデオ）の
 * Glance 実装（v1.4）。四角いチャコール地で、角丸は
 * ランチャーの切り抜きに任せる（従来どおり）。
 *
 * プロバイダのクラス名は ScanWidgetProvider のまま。
 * 配置済みウィジェットはプロバイダの ComponentName で
 * 紐づくので、クラス名と設定キー（Scan の widget_<id>_*
 * ）を変えなければ、更新しても配置と表示設定は残る。
 * ラベルは短い QR／コード／写真／ビデオのままで、文字
 * サイズは従来どおりウィジェット幅から計算する
 * （Scan.widgetLabelTextSizeSp）。
 */
class ScanWidgetProvider : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ScanGlanceWidget()
}

class ScanGlanceWidget : GlanceAppWidget() {

    // 配置サイズそのもので描く（ラベル計算に幅が要る）。
    override val sizeMode: SizeMode = SizeMode.Exact

    // 設定自体は既存 prefs のまま。Glance 状態には再描画を
    // 促すリビジョンだけを持つ（外部 prefs を読むだけだと、
    // 保存後に表示が古いままになることがあるため。
    // ホームウィジェットで確認済みの型）。
    override val stateDefinition: GlanceStateDefinition<*> =
        PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        provideContent {
            ScanWidgetContent(appWidgetId)
        }
    }

    override suspend fun onDelete(context: Context, glanceId: GlanceId) {
        val appWidgetId =
            GlanceAppWidgetManager(context).getAppWidgetId(glanceId)
        Scan.clearWidgetItems(context, appWidgetId)
    }
}

private val RevisionKey = intPreferencesKey("scanRevision")

/** 設定画面から呼ぶ再描画。終わるまで待てる形。 */
suspend fun updateScanWidget(context: Context, appWidgetId: Int) {
    try {
        val glanceId =
            GlanceAppWidgetManager(context).getGlanceIdBy(appWidgetId)
        updateAppWidgetState(
            context,
            PreferencesGlanceStateDefinition,
            glanceId,
        ) { prefs ->
            prefs.toMutablePreferences().apply {
                this[RevisionKey] = (prefs[RevisionKey] ?: 0) + 1
            }
        }
        ScanGlanceWidget().update(context, glanceId)
    } catch (error: Exception) {
        ReportLog.log(
            context,
            "widget glance update id=" + appWidgetId +
                " failed " + error.javaClass.simpleName,
        )
    }
}

/** 全配置の再描画（待たない版）。 */
fun updateScanWidgetsAsync(context: Context) {
    CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
        try {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, ScanWidgetProvider::class.java),
            )
            for (id in ids) {
                updateScanWidget(context, id)
            }
        } catch (error: Exception) {
            ReportLog.log(
                context,
                "widget glance updateAll failed " +
                    error.javaClass.simpleName,
            )
        }
    }
}

// タップで渡す値: どのボタンか。
// 0=QR読み取り、1=バーコード読み取り、2=写真、3=ビデオ。
private val TileKey = ActionParameters.Key<Int>("tile")

/** タイルのタップ。従来どおり ScanEntryActivity 経由で開く。 */
class ScanTileClickAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val tile = parameters[TileKey] ?: 0
        val intent = Intent(context, ScanEntryActivity::class.java)
        when (tile) {
            2 -> intent.putExtra(Scan.EXTRA_CAMERA_VIDEO, false)
            3 -> intent.putExtra(Scan.EXTRA_CAMERA_VIDEO, true)
            else -> intent.putExtra(Scan.EXTRA_MODE, tile)
        }
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_CLEAR_TOP
        context.startActivity(intent)
    }
}

// 従来 widget_scan.xml と同じ色。
private val WidgetBackground = Color(0xFF1D2129)
private val TileBackground = Color(0xFF2A2F38)
private val TileLabelColor = Color(0xFFF5F7FA)

private class TileSpec(
    val tile: Int,
    val label: String,
    val iconRes: Int,
    val description: String,
)

@Composable
private fun ScanWidgetContent(appWidgetId: Int) {
    // リビジョンを読むことで、保存のたびに再描画される。
    currentState<Preferences>()[RevisionKey]
    val context = LocalContext.current
    var showQr = Scan.widgetShowsQr(context, appWidgetId)
    var showBarcode = Scan.widgetShowsBarcode(context, appWidgetId)
    var showPhoto = Scan.widgetShowsPhoto(context, appWidgetId)
    var showVideo = Scan.widgetShowsVideo(context, appWidgetId)
    if (!showQr && !showBarcode && !showPhoto && !showVideo) {
        showQr = true
        showBarcode = true
        showPhoto = true
        showVideo = true
    }
    val tiles = ArrayList<TileSpec>()
    if (showQr) {
        tiles.add(TileSpec(0, "QR", R.drawable.ic_widget_qr, "QRコード"))
    }
    if (showBarcode) {
        tiles.add(
            TileSpec(1, "コード", R.drawable.ic_widget_barcode, "バーコード"),
        )
    }
    if (showPhoto) {
        tiles.add(TileSpec(2, "写真", R.drawable.ic_widget_camera, "写真"))
    }
    if (showVideo) {
        tiles.add(TileSpec(3, "ビデオ", R.drawable.ic_widget_video, "ビデオ"))
    }

    val size = LocalSize.current
    val fontScale = context.resources.configuration.fontScale
    val labelSp = Scan.widgetLabelTextSizeSp(
        size.width.value.toInt(), tiles.size, fontScale,
    )

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(WidgetBackground))
            .padding(3.dp),
    ) {
        Row(modifier = GlanceModifier.fillMaxSize()) {
            for (index in tiles.indices) {
                if (index > 0) {
                    Spacer(modifier = GlanceModifier.width(2.dp))
                }
                Box(
                    modifier = GlanceModifier
                        .defaultWeight()
                        .fillMaxHeight(),
                ) {
                    Tile(tiles[index], labelSp)
                }
            }
        }
    }
}

@Composable
private fun Tile(spec: TileSpec, labelSp: Float) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(TileBackground))
            .clickable(
                actionRunCallback<ScanTileClickAction>(
                    actionParametersOf(TileKey to spec.tile),
                ),
            )
            .padding(horizontal = 1.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            provider = ImageProvider(spec.iconRes),
            contentDescription = spec.description,
            modifier = GlanceModifier.size(24.dp),
        )
        Spacer(modifier = GlanceModifier.height(2.dp))
        Text(
            text = spec.label,
            maxLines = 1,
            style = TextStyle(
                color = ColorProvider(TileLabelColor),
                fontSize = labelSp.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            ),
        )
    }
}
