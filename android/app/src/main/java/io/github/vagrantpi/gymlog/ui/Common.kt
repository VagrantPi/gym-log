package io.github.vagrantpi.gymlog.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import io.github.vagrantpi.gymlog.GymApp
import io.github.vagrantpi.gymlog.data.EquipmentType
import io.github.vagrantpi.gymlog.data.LastPerformance
import java.math.BigDecimal
import java.time.LocalDate

object Palette {
    val Background = Color(0xFF0B0B0F)
    val Card = Color(0xFF18181B)
    val Raised = Color(0xFF27272A)
    val Outline = Color(0xFF3F3F46)
    val Text = Color(0xFFF4F4F5)
    val Dim = Color(0xFFA1A1AA)
    val Faint = Color(0xFF71717A)
    val Accent = Color(0xFFF97316)
    val Danger = Color(0xFFF87171)
    val Done = Color(0xFF22C55E)
}

fun hexColor(hex: String): Color = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Palette.Faint)

fun formatWeight(w: Double): String = BigDecimal.valueOf(w).stripTrailingZeros().toPlainString()

fun formatDate(key: String): String = LocalDate.parse(key).let { "${it.monthValue}/${it.dayOfMonth}" }

fun formatClock(ms: Long): String = ((ms + 999) / 1000).coerceAtLeast(0).let { "${it / 60}:${(it % 60).toString().padStart(2, '0')}" }

fun lastText(last: LastPerformance?): String = last?.let {
    val type = if (it.top.equipment == EquipmentType.MACHINE) "" else " · ${it.top.equipment.label}"
    "上次 ${formatWeight(it.top.weight)} kg × ${it.top.reps}（${formatDate(it.date)}）$type"
} ?: "還沒有紀錄"

/** 一般頁面：標題、返回、右側動作，內容可捲動 */
@Composable
fun Page(title: String, onBack: (() -> Unit)? = null, action: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                Text(
                    "‹", fontSize = 32.sp, color = Palette.Dim,
                    modifier = Modifier.clickable(role = Role.Button, onClick = onBack).semantics { contentDescription = "返回" }.padding(end = 16.dp),
                )
            }
            Text(title, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            action()
        }
        content()
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun SectionTitle(text: String) = Text(text, color = Palette.Dim, fontSize = 14.sp, modifier = Modifier.padding(top = 24.dp, bottom = 8.dp))

@Composable
fun Card(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Palette.Card)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically, content = content,
    )
}

/** fill 有值是實心按鈕，沒有是外框按鈕 */
@Composable
fun BigButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, fill: Color? = null, color: Color = Palette.Text,
    border: Color? = null, enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier.heightIn(min = 52.dp).alpha(if (enabled) 1f else 0.35f).clip(shape)
            .then(if (fill != null) Modifier.background(fill) else Modifier)
            .then(if (border != null) Modifier.border(BorderStroke(2.dp, border), shape) else Modifier)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = color, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
}

@Composable
fun SmallAction(text: String, onClick: () -> Unit, enabled: Boolean = true, color: Color = Palette.Dim, description: String = text) = Text(
    // 箭頭等單一符號放大，比較好按
    text, color = color, fontSize = if (text.length == 1) 24.sp else 15.sp,
    modifier = Modifier.alpha(if (enabled) 1f else 0.25f).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = description }.padding(horizontal = 8.dp, vertical = 12.dp),
)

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
        Text(label, color = Palette.Dim, fontSize = 12.sp)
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
    BasicTextField(
        text, onChange, modifier.semantics { contentDescription = label }, singleLine = true,
        textStyle = TextStyle(color = Palette.Text, fontSize = 16.sp), cursorBrush = SolidColor(Palette.Accent),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        decorationBox = { inner ->
            Box(Modifier.clip(RoundedCornerShape(10.dp)).background(Palette.Raised).padding(12.dp)) {
                if (text.isEmpty()) Text(hint, color = Palette.Faint, fontSize = 16.sp)
                inner()
            }
        },
    )
}

/** 自動備份還原後照片檔可能不在，載入失敗時顯示「沒有照片」 */
@Composable
fun Photo(name: String?, description: String, modifier: Modifier = Modifier) {
    val photos = (LocalContext.current.applicationContext as GymApp).photos
    var failed by remember(name) { mutableStateOf(false) }
    Box(modifier.background(Palette.Raised), contentAlignment = Alignment.Center) {
        if (name == null || failed) {
            Text("沒有照片", color = Palette.Faint, fontSize = 12.sp)
        } else {
            AsyncImage(
                photos.file(name), description, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                onState = { if (it is AsyncImagePainter.State.Error) failed = true },
            )
        }
    }
}

@Composable
fun Thumb(name: String?, description: String, size: Dp = 64.dp) = Photo(name, description, Modifier.size(size).clip(RoundedCornerShape(12.dp)))

@Composable
fun Dot(color: Color, size: Dp = 12.dp) = Box(Modifier.size(size).clip(RoundedCornerShape(50)).background(color))

@Composable
fun ConfirmDialog(text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss, text = { Text(text) },
    confirmButton = { TextButton({ onDismiss(); onConfirm() }) { Text(confirm) } },
    dismissButton = { TextButton(onDismiss) { Text("取消") } },
)
