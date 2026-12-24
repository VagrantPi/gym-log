package io.github.vagrantpi.gymlog.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import io.github.vagrantpi.gymlog.GymApp
import io.github.vagrantpi.gymlog.R
import io.github.vagrantpi.gymlog.data.EquipmentType
import io.github.vagrantpi.gymlog.data.Exercise
import io.github.vagrantpi.gymlog.data.LastPerformance
import java.math.BigDecimal
import java.time.LocalDate

/** 菜單顏色是使用者選的資料，不是主題色；只當標籤用 */
fun hexColor(hex: String): Color = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color(0xFF6B7280))

fun formatWeight(w: Double): String = BigDecimal.valueOf(w).stripTrailingZeros().toPlainString()

fun formatDate(key: String): String = LocalDate.parse(key).let { "${it.monthValue}/${it.dayOfMonth}" }

fun formatClock(ms: Long): String = ((ms + 999) / 1000).coerceAtLeast(0).let { "${it / 60}:${(it % 60).toString().padStart(2, '0')}" }

fun lastText(last: LastPerformance?, cardio: Boolean = false): String = last?.let {
    if (cardio) return "上次 ${it.minutes} 分鐘（${formatDate(it.date)}）"
    val type = if (it.top.equipment == EquipmentType.MACHINE) "" else " · ${it.top.equipment.label}"
    "上次 ${formatWeight(it.top.weight)} kg × ${it.top.reps}（${formatDate(it.date)}）$type"
} ?: "還沒有紀錄"

/** 器材的目標：有氧是分鐘，重訓是組數 × 次數 */
fun targetText(e: Exercise): String = if (e.cardio) "目標 ${e.targetMinutes} 分鐘" else "${e.targetSets} 組 × ${e.targetReps} 下"

/** 一般頁面：標題、返回、右側動作，內容可捲動 */
@Composable
fun Page(
    title: String, onBack: (() -> Unit)? = null, action: @Composable () -> Unit = {},
    bottomBar: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit,
) = Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 72.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) IconAction(R.drawable.ic_back, "返回", onBack)
            Text(
                title, style = MaterialTheme.typography.headlineMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = if (onBack == null) 4.dp else 0.dp),
            )
            action()
        }
        content()
        Spacer(Modifier.height(32.dp))
    }
    bottomBar?.invoke()
}

/** 新增用的草稿頁底部：取消什麼都不留，按「新增」才真的建立 */
@Composable
fun DraftBar(onCancel: () -> Unit, onConfirm: () -> Unit, canConfirm: Boolean) = Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(8.dp)) {
        BigButton("取消", onCancel, Modifier.weight(1f), Emphasis.Tonal)
        BigButton("新增", onConfirm, Modifier.weight(1f), Emphasis.Primary, R.drawable.ic_check, enabled = canConfirm)
    }
}

@Composable
fun SectionTitle(text: String) = Text(
    text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(start = 4.dp, top = 28.dp, bottom = 10.dp),
)

@Composable
fun Card(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, color: Color = MaterialTheme.colorScheme.surfaceContainer, content: @Composable RowScope.() -> Unit) {
    val inner: @Composable () -> Unit = {
        Row(
            Modifier.heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically, content = content,
        )
    }
    if (onClick != null) Surface(onClick, modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = color, content = inner)
    else Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = color, content = inner)
}

enum class Emphasis { Primary, Tonal, Outline, Quiet }

/** 一頁最多一個 Primary；其他用 Tonal、Outline */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BigButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, emphasis: Emphasis = Emphasis.Tonal,
    @DrawableRes icon: Int? = null, enabled: Boolean = true, danger: Boolean = false,
) {
    val m = modifier.heightIn(min = 56.dp)
    val shapes = ButtonDefaults.shapesFor(56.dp)
    val padding = PaddingValues(horizontal = 16.dp)
    val label: @Composable RowScope.() -> Unit = {
        if (icon != null) {
            Icon(painterResource(icon), null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    when (emphasis) {
        Emphasis.Primary -> Button(onClick = onClick, shapes = shapes, modifier = m, enabled = enabled, contentPadding = padding, content = label)
        Emphasis.Tonal -> FilledTonalButton(onClick = onClick, shapes = shapes, modifier = m, enabled = enabled, contentPadding = padding, content = label)
        Emphasis.Outline -> OutlinedButton(
            onClick = onClick, shapes = shapes, modifier = m, enabled = enabled, contentPadding = padding, content = label,
            colors = if (danger) ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error) else ButtonDefaults.outlinedButtonColors(),
        )
        Emphasis.Quiet -> TextButton(
            onClick = onClick, shapes = shapes, modifier = m, enabled = enabled, contentPadding = padding, content = label,
            colors = if (danger) ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error) else ButtonDefaults.textButtonColors(),
        )
    }
}

/** 文字小按鈕，觸控範圍至少 48dp */
@Composable
fun SmallAction(text: String, onClick: () -> Unit, enabled: Boolean = true, danger: Boolean = false, neutral: Boolean = false, description: String = text) = TextButton(
    onClick, Modifier.heightIn(min = 48.dp).semantics { contentDescription = description }, enabled,
    colors = ButtonDefaults.textButtonColors(
        contentColor = when {
            danger -> MaterialTheme.colorScheme.error
            neutral -> MaterialTheme.colorScheme.onSurfaceVariant
            else -> MaterialTheme.colorScheme.primary
        },
    ),
) { Text(text, style = MaterialTheme.typography.labelLarge) }

@Composable
fun IconAction(@DrawableRes icon: Int, description: String, onClick: () -> Unit, enabled: Boolean = true, tint: Color = Color.Unspecified) =
    IconButton(onClick, Modifier.size(48.dp), enabled) {
        Icon(painterResource(icon), description, tint = if (tint == Color.Unspecified) androidx.compose.material3.LocalContentColor.current else tint)
    }

/** 打字當下就送出 */
@Composable
fun TextInput(initial: String, hint: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, label: String = hint) {
    var text by remember { mutableStateOf(initial) }
    InputBox(text, hint, label, KeyboardType.Text, modifier) { text = it; onChange(it) }
}

/** 打字時顯示草稿，離開欄位後顯示實際的值（例如倒數中按 ±15 秒改掉的） */
@Composable
fun IntInput(value: Int, label: String, min: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    var draft by remember { mutableStateOf<String?>(null) }
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
        InputBox(
            draft ?: value.toString(), "", label, KeyboardType.Number,
            Modifier.fillMaxWidth().onFocusChanged { draft = if (it.isFocused) draft ?: value.toString() else null },
        ) { s ->
            val digits = s.filter(Char::isDigit).take(4)
            draft = digits
            digits.toIntOrNull()?.takeIf { it >= min }?.let(onChange)
        }
    }
}

@Composable
private fun InputBox(text: String, hint: String, label: String, keyboard: KeyboardType, modifier: Modifier, onChange: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        text, onChange, modifier.onFocusChanged { focused = it.isFocused }.semantics { contentDescription = label }, singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface), cursorBrush = SolidColor(colors.primary),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        decorationBox = { inner ->
            Surface(
                shape = MaterialTheme.shapes.medium, color = colors.surfaceContainerHighest,
                border = if (focused) androidx.compose.foundation.BorderStroke(2.dp, colors.primary) else null,
            ) {
                Box(Modifier.heightIn(min = 52.dp).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
                    if (text.isEmpty()) Text(hint, style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
                    inner()
                }
            }
        },
    )
}

/** 自動備份還原後照片檔可能不在，載入失敗時顯示器材名稱的第一個字 */
@Composable
fun Photo(name: String?, description: String, modifier: Modifier = Modifier, monogramSize: Dp = 28.dp) {
    val photos = (LocalContext.current.applicationContext as GymApp).photos
    var failed by remember(name) { mutableStateOf(false) }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
        if (name == null || failed) {
            val line = MaterialTheme.colorScheme.outlineVariant
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val gap = 7.dp.toPx()
                var x = -size.height
                while (x < size.width) {
                    drawLine(line, androidx.compose.ui.geometry.Offset(x, size.height), androidx.compose.ui.geometry.Offset(x + size.height, 0f), 1.dp.toPx())
                    x += gap
                }
            }
            Text(
                description.trim().take(1).ifEmpty { "?" }, style = numeral(monogramSize.value.sp, 800),
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.clearAndSetSemantics { },
            )
        } else {
            AsyncImage(
                // 名稱一定會另外顯示成文字，照片不再唸一次
                photos.file(name), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                onState = { if (it is AsyncImagePainter.State.Error) failed = true },
            )
        }
    }
}

@Composable
fun Thumb(name: String?, description: String, size: Dp = 64.dp) =
    Photo(name, description, Modifier.size(size).clip(MaterialTheme.shapes.medium), monogramSize = size * 0.45f)

@Composable
fun Dot(color: Color, size: Dp = 12.dp) = Box(Modifier.size(size).clip(CircleShape).background(color))

/** 菜單顏色的小標籤 */
@Composable
fun Tag(text: String, color: Color) = Row(
    Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(start = 8.dp, end = 10.dp, top = 3.dp, bottom = 3.dp),
    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Dot(color, 8.dp)
    Text(text, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** 只有說明、不用決定的對話框 */
@Composable
fun InfoDialog(text: String, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss, text = { Text(text, style = MaterialTheme.typography.bodyLarge) },
    confirmButton = { TextButton(onDismiss) { Text("知道了") } },
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
)

@Composable
fun ConfirmDialog(text: String, confirm: String, onConfirm: () -> Unit, dismiss: String = "取消", onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss, text = { Text(text, style = MaterialTheme.typography.bodyLarge) },
    confirmButton = { TextButton({ onDismiss(); onConfirm() }) { Text(confirm) } },
    dismissButton = { TextButton(onDismiss) { Text(dismiss) } },
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
)
