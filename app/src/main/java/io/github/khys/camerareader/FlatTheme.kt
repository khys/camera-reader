package io.github.khys.camerareader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.Alignment
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 家族アプリ共通の「影なしフラット」テーマ（デイリーチェックリスト
 * v1.9 の FlatTheme.kt をコピーして適応（スキャン v1.4）。将来は共通モジュール化）。
 *
 * Material 3 は既定で Card に elevation 1dp、ボタンにも影／トーンの
 * 段差を付けるため、色だけでは影なしにならない。ここでは
 * (1) colorScheme を白地＋紺 primary＋薄灰 outline に固定し
 * dynamic color を使わない、(2) 共通部品（FlatCard / FlatButton /
 * FlatOutlinedButton）で全状態の elevation を 0dp にし、枠は
 * BorderStroke 1dp で描く、の2点で表現する。
 * 画面側は Material 部品を直接使わず、この共通部品だけを使う
 * （tests/check-flat-buttons.sh が機械的に守る）。
 */
object FlatColors {
    val Navy = Color(0xFF232F3E)
    val TextDark = Color(0xFF212529)
    val Grey = Color(0xFF757575)
    val Border = Color(0xFFDCE0E4)
    val Background = Color(0xFFF7F8FA)
    val Surface = Color.White
    val SecondaryFill = Color(0xFFF2F4F6)
    val Accent = Color(0xFF1A73E8)
    val ErrorRed = Color(0xFFC62828)
    // スキャンの従来色（ホームの4ボタンと読み取り枠）。
    val Teal = Color(0xFF147D82)
    val TealLight = Color(0xFFE7F2F2)
}

private val FlatColorScheme = lightColorScheme(
    primary = FlatColors.Navy,
    onPrimary = Color.White,
    primaryContainer = FlatColors.SecondaryFill,
    onPrimaryContainer = FlatColors.Navy,
    secondary = FlatColors.Navy,
    onSecondary = Color.White,
    secondaryContainer = FlatColors.SecondaryFill,
    onSecondaryContainer = FlatColors.Navy,
    background = FlatColors.Background,
    onBackground = FlatColors.TextDark,
    surface = FlatColors.Surface,
    onSurface = FlatColors.TextDark,
    surfaceVariant = FlatColors.SecondaryFill,
    onSurfaceVariant = FlatColors.Grey,
    // M3 の surface container 系はトーンで段差を付ける仕組み。
    // 全部白に寄せて、段差は枠線だけで表す。
    surfaceContainerLowest = FlatColors.Surface,
    surfaceContainerLow = FlatColors.Surface,
    surfaceContainer = FlatColors.Surface,
    surfaceContainerHigh = FlatColors.Surface,
    surfaceContainerHighest = FlatColors.SecondaryFill,
    outline = FlatColors.Border,
    outlineVariant = FlatColors.Border,
)

private val FlatTypography = Typography(
    titleLarge = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold),
    bodyLarge = TextStyle(fontSize = 16.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
    bodySmall = TextStyle(fontSize = 12.sp),
)

@Composable
fun FlatTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = FlatColorScheme,
        typography = FlatTypography,
        content = content,
    )
}

val FlatCardShape = RoundedCornerShape(11.dp)
val FlatButtonShape = RoundedCornerShape(9.dp)

/**
 * 画面の土台。背景色・スクロール・システムバー分の余白
 * （safeDrawingPadding）をここに内蔵する。targetSdk 36 は
 * edge-to-edge が既定のため、これが無いとタイトルが
 * ステータスバーに重なる（tests/check-compose-insets.sh が守る）。
 */
@Composable
fun FlatScreen(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FlatColors.Background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        content = content,
    )
}

/** 白地・薄灰枠・影なしのカード。画面の区切りはこれだけを使う。 */
@Composable
fun FlatCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = CardDefaults.cardColors(containerColor = FlatColors.Surface)
    val border = BorderStroke(1.dp, FlatColors.Border)
    val elevation = CardDefaults.cardElevation(
        defaultElevation = 0.dp,
        pressedElevation = 0.dp,
        focusedElevation = 0.dp,
        hoveredElevation = 0.dp,
        draggedElevation = 0.dp,
        disabledElevation = 0.dp,
    )
    if (onClick != null) {
        Card(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = FlatCardShape,
            colors = colors,
            border = border,
            elevation = elevation,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                content = content,
            )
        }
    } else {
        Card(
            modifier = modifier.fillMaxWidth(),
            shape = FlatCardShape,
            colors = colors,
            border = border,
            elevation = elevation,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                content = content,
            )
        }
    }
}

/** 紺地・白文字の主ボタン。押下時も浮かない（全状態 elevation 0）。 */
@Composable
fun FlatButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .heightIn(min = 48.dp),
        shape = FlatButtonShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = FlatColors.Navy,
            contentColor = Color.White,
            disabledContainerColor = FlatColors.SecondaryFill,
            disabledContentColor = FlatColors.Grey,
        ),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 0.dp,
            pressedElevation = 0.dp,
            focusedElevation = 0.dp,
            hoveredElevation = 0.dp,
            disabledElevation = 0.dp,
        ),
    ) {
        Text(label, fontSize = 15.sp, textAlign = TextAlign.Center)
    }
}

/** 薄灰地・薄灰枠・紺文字の副ボタン。danger のときだけ文字が赤い。 */
@Composable
fun FlatOutlinedButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = true,
    enabled: Boolean = true,
    danger: Boolean = false,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
            .padding(vertical = 6.dp)
            .heightIn(min = 48.dp),
        shape = FlatButtonShape,
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = FlatColors.SecondaryFill,
            contentColor = if (danger) FlatColors.ErrorRed else FlatColors.Navy,
            disabledContainerColor = FlatColors.SecondaryFill,
            disabledContentColor = FlatColors.Grey,
        ),
        border = BorderStroke(1.dp, FlatColors.Border),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 0.dp,
            pressedElevation = 0.dp,
            focusedElevation = 0.dp,
            hoveredElevation = 0.dp,
            disabledElevation = 0.dp,
        ),
    ) {
        Text(label, fontSize = 15.sp, textAlign = TextAlign.Center)
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = FlatColors.TextDark)
}

@Composable
fun NoteText(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = FlatColors.Grey,
        lineHeight = 17.sp,
        modifier = modifier,
    )
}

@Composable
fun BodyText(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = FlatColors.TextDark,
        lineHeight = 20.sp,
        modifier = modifier,
    )
}

@Composable
fun MutedText(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        fontSize = 13.sp,
        color = FlatColors.Grey,
        lineHeight = 18.sp,
        modifier = modifier,
    )
}

@Composable
fun VerticalSpace(heightDp: Int) {
    Spacer(Modifier.height(heightDp.dp))
}

/** 白地・薄灰枠の入力欄（ホームウィジェットの型）。影は付けない。 */
@Composable
fun FlatTextField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(hint, color = FlatColors.Grey, fontSize = 15.sp) },
        singleLine = true,
        shape = FlatButtonShape,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = FlatColors.Surface,
            unfocusedContainerColor = FlatColors.Surface,
            focusedBorderColor = FlatColors.Navy,
            unfocusedBorderColor = FlatColors.Border,
            focusedTextColor = FlatColors.TextDark,
            unfocusedTextColor = FlatColors.TextDark,
            cursorColor = FlatColors.Navy,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

/** 紺のチェックボックス。 */
@Composable
fun FlatCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Checkbox(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = CheckboxDefaults.colors(
            checkedColor = FlatColors.Navy,
            checkmarkColor = Color.White,
            uncheckedColor = FlatColors.Grey,
        ),
    )
}

/** ホームの2x2ボタン（QR／バーコード／写真／ビデオ）。
 * 従来どおり薄いティール地・太字・高さ56dp。影なし。 */
@Composable
fun FlatTileButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 56.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = FlatColors.TealLight,
            contentColor = FlatColors.Navy,
        ),
        border = BorderStroke(1.dp, FlatColors.Border),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 0.dp,
            pressedElevation = 0.dp,
            focusedElevation = 0.dp,
            hoveredElevation = 0.dp,
            disabledElevation = 0.dp,
        ),
    ) {
        Text(
            label,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
    }
}

/** 複数コード選択の大きなカード。白地・薄枠・影なし、高さ72dp以上。 */
@Composable
fun FlatChoiceCard(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = FlatCardShape,
        colors = CardDefaults.cardColors(containerColor = FlatColors.Surface),
        border = BorderStroke(1.dp, FlatColors.Border),
        elevation = CardDefaults.cardElevation(
            defaultElevation = 0.dp,
            pressedElevation = 0.dp,
            focusedElevation = 0.dp,
            hoveredElevation = 0.dp,
            draggedElevation = 0.dp,
            disabledElevation = 0.dp,
        ),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Text(
                title,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = FlatColors.TextDark,
                lineHeight = 24.sp,
            )
            Text(
                subtitle,
                fontSize = 13.sp,
                color = FlatColors.Grey,
                lineHeight = 18.sp,
            )
        }
    }
}

/** ラベル＋スイッチの1行（ウィジェット表示項目の設定用）。 */
@Composable
fun FlatSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            label,
            fontSize = 16.sp,
            color = FlatColors.TextDark,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = FlatColors.Navy,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = FlatColors.Border,
                uncheckedBorderColor = FlatColors.Border,
            ),
        )
    }
}
