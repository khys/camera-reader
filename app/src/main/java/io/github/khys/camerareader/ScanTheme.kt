package io.github.khys.camerareader

import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.khys.uikit.FlatCardShape
import io.github.khys.uikit.FlatThemeMode
import io.github.khys.uikit.flatPalette

/**
 * 共通UIライブラリ ui-kit（v0.1.5）への結線（スキャン v1.5）。
 * ローカルにコピーしていた FlatTheme.kt は削除し、土台・部品・
 * 明暗パレットは ui-kit のものを使う。
 *
 * アプリ色は紺（#232F3E）のまま。元のティール（#147D82）へは
 * 戻さない（家族未使用のため保留決定済み）。
 *
 * 表示テーマ（システムに従う／明るい／暗い）の保存はアプリ側で、
 * 既存の設定ファイル "scan" の themeMode キーに置く。履歴・
 * ウィジェット設定・カメラ起動先の保存形式は従来どおり。
 */
val ScanAccent = Color(0xFF232F3E)

private const val PREFS = "scan"
private const val KEY_THEME_MODE = "themeMode"

fun loadThemeMode(context: Context): FlatThemeMode =
    when (context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getString(KEY_THEME_MODE, "system")) {
        "light" -> FlatThemeMode.Light
        "dark" -> FlatThemeMode.Dark
        else -> FlatThemeMode.System
    }

fun saveThemeMode(context: Context, mode: FlatThemeMode) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        .putString(
            KEY_THEME_MODE,
            when (mode) {
                FlatThemeMode.Light -> "light"
                FlatThemeMode.Dark -> "dark"
                FlatThemeMode.System -> "system"
            },
        )
        .apply()
}

/** 旧Viewダイアログも表示テーマの明暗に合わせる（暗で白く浮かせない）。 */
fun dialogThemeRes(context: Context, mode: FlatThemeMode): Int {
    val dark = when (mode) {
        FlatThemeMode.Dark -> true
        FlatThemeMode.Light -> false
        FlatThemeMode.System ->
            (context.resources.configuration.uiMode and
                Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
    }
    return if (dark) {
        io.github.khys.uikit.R.style.FlatDialogDark
    } else {
        io.github.khys.uikit.R.style.FlatDialogLight
    }
}

/**
 * ホームの2x2ボタン（QR／バーコード／写真／ビデオ）。高さ56dp・
 * 太字。色は役割色（副ボタン地・枠・本文色）で、明暗に追従する。
 * Material 部品は使わず影なしを保つ（check-flat-buttons.sh）。
 */
@Composable
fun FlatTileButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = flatPalette()
    Box(
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(p.secondaryFill)
            .border(1.dp, p.border, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = p.text,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * 複数コード選択の大きなカード。役割色の地・薄枠・影なし。
 * 読み取り画面（常時暗）の上に出るため、暗パレットで描かれる。
 */
@Composable
fun FlatChoiceCard(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = flatPalette()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(FlatCardShape)
            .background(p.surface)
            .border(1.dp, p.border, FlatCardShape)
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Text(
            title,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = p.text,
            lineHeight = 24.sp,
        )
        Text(
            subtitle,
            fontSize = 13.sp,
            color = p.muted,
            lineHeight = 18.sp,
        )
    }
}
