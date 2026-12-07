package io.github.vagrantpi.gymlog.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.vagrantpi.gymlog.GymApp
import io.github.vagrantpi.gymlog.data.EquipmentType
import io.github.vagrantpi.gymlog.data.Exercise
import io.github.vagrantpi.gymlog.data.GymData
import io.github.vagrantpi.gymlog.data.Session
import io.github.vagrantpi.gymlog.data.SessionType
import io.github.vagrantpi.gymlog.data.SetLog
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun WorkoutScreen(app: GymApp, data: GymData, sessionId: Long, initialExercise: Long, close: () -> Unit) {
    val session = data.session(sessionId)?.takeIf { it.type != SessionType.REST }
    if (session == null) {
        // 剛建立的訓練要等資料更新才看得到，先不顯示，避免閃一下
        var waited by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { delay(500); waited = true }
        if (waited) Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
            Text("這天沒有訓練", color = Palette.Dim)
            SmallAction("回日曆", close, color = Palette.Accent)
        }
        return
    }
    val menu = data.menu(session.menuId)
    val color = sessionColor(data, session)
    val title = menu?.name ?: sessionLabel(data, session)
    val exercises = data.sessionExercises(session)

    // 記住「哪個器材」而不是第幾個，排序後畫面不會跳掉；器材被移出時停在原位置
    var currentId by rememberSaveable(initialExercise) { mutableLongStateOf(initialExercise) }
    var lastIndex by rememberSaveable { mutableIntStateOf(0) }
    val found = exercises.indexOfFirst { it.id == currentId }
    val index = if (found >= 0) found else lastIndex.coerceIn(0, maxOf(0, exercises.lastIndex))
    val exercise = exercises.getOrNull(index)
    // 剛加的器材要等資料更新才會出現在清單，出現後再跳過去
    var pendingId by remember { mutableLongStateOf(0) }
    LaunchedEffect(index, exercise?.id, pendingId, exercises.size) {
        lastIndex = index
        if (exercises.any { it.id == pendingId }) {
            currentId = pendingId
            pendingId = 0
        } else if (found < 0 && exercise != null) currentId = exercise.id
    }

    var sheet by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var alsoAddToMenu by remember { mutableStateOf(false) }

    if (exercise == null) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(24.dp), Arrangement.spacedBy(20.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Badge(title, session, color)
            Text("今天的清單還沒有器材", color = Palette.Dim)
            BigButton("＋ 加器材", { picking = true }, Modifier.fillMaxWidth(), fill = color, color = Color.Black)
            SmallAction("回日曆", close)
        }
    } else {
        Column(Modifier.fillMaxSize().background(Color.Black).navigationBarsPadding().imePadding()) {
            key(exercise.id) { ExercisePage(app, data, session, exercise, index, exercises.size, title, color, close, Modifier.weight(1f)) }
            RestBar(app)
            Row(Modifier.background(Palette.Background).padding(12.dp, 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                BigButton("‹ 上一個", { currentId = exercises[index - 1].id }, Modifier.weight(1f), fill = Palette.Raised, enabled = index > 0)
                Column(
                    Modifier.width(64.dp).clickable(role = Role.Button) { sheet = true }.semantics(mergeDescendants = true) { contentDescription = "今天的清單" },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("☰", fontSize = 18.sp)
                    Text("${index + 1} / ${exercises.size}", color = Palette.Dim, fontSize = 14.sp)
                }
                if (index == exercises.lastIndex) BigButton("完成訓練", close, Modifier.weight(1f), fill = color, color = Color.Black)
                else BigButton("下一個 ›", { currentId = exercises[index + 1].id }, Modifier.weight(1f), fill = Palette.Raised)
            }
        }
    }

    if (sheet && exercise != null) {
        TodaySheet(app, data, session, exercises, index, color, { sheet = false }, { sheet = false; picking = true }) { id ->
            currentId = id
            sheet = false
        }
    }
    if (picking) {
        ExercisePicker(app, data, session.exerciseIds, { picking = false }, footer = {
            if (menu != null) {
                Row(Modifier.fillMaxWidth().clickable { alsoAddToMenu = !alsoAddToMenu }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(alsoAddToMenu, { alsoAddToMenu = it })
                    Text("也加進「${menu.name}」菜單，下次也做")
                }
            }
        }) { id ->
            picking = false
            app.scope.launch {
                app.repository.addToSession(sessionId, id, alsoAddToMenu)
                pendingId = id
                alsoAddToMenu = false
            }
        }
    }
}

@Composable
private fun Badge(title: String, session: Session, color: Color) = Text(
    "$title · ${formatDate(session.date)}", color = Color.Black, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
    modifier = Modifier.clip(RoundedCornerShape(50)).background(color).padding(horizontal = 12.dp, vertical = 4.dp),
)

/** 第一屏是滿版照片，往下滑是每組紀錄 */
@Composable
private fun ExercisePage(
    app: GymApp, data: GymData, session: Session, exercise: Exercise, index: Int, total: Int,
    title: String, color: Color, close: () -> Unit, modifier: Modifier,
) = BoxWithConstraints(modifier) {
    // 用看過的最大高度：鍵盤或倒數條出現時第一屏不跟著縮，正在輸入的位置才不會跳
    var tallest by remember { mutableStateOf(maxHeight) }
    val screen = maxOf(tallest, maxHeight)
    SideEffect { tallest = screen }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val sets = data.sets(session.id, exercise.id)
    LaunchedEffect(Unit) { app.repository.ensureFirstSet(session.id, exercise.id) }
    val rest by app.restTimer.state.collectAsStateWithLifecycle()
    val askNotification = rememberLauncherForActivityResult(RequestPermission()) { granted ->
        // 允許後補上剛才沒顯示出來的倒數通知
        if (granted) app.restTimer.state.value?.takeIf { !it.finished }?.let(app.restNotifier::showRunning)
    }

    // 上次紀錄看「目前展開那組」的種類，沒有展開的就看最後一組
    val equipment = (sets.find { !it.done } ?: sets.lastOrNull())?.equipment ?: EquipmentType.MACHINE
    val machine = equipment == EquipmentType.MACHINE
    val last = data.lastPerformance(exercise.id, session.id, equipment)
    val lastLabel = if (machine) "上次" else "上次（${equipment.label}）"
    val done = sets.count { it.done }

    Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
        Box(Modifier.fillMaxWidth().height(screen)) {
            Photo(exercise.photo, exercise.name, Modifier.fillMaxSize())
            Row(
                Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent)))
                    .statusBarsPadding().padding(8.dp),
                Arrangement.SpaceBetween, Alignment.CenterVertically,
            ) {
                SmallAction("✕", close, color = Color.White, description = "離開")
                Badge(title, session, color)
            }
            Column(
                Modifier.align(Alignment.BottomStart).fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f), Color.Black)))
                    .padding(start = 20.dp, end = 20.dp, top = 64.dp, bottom = 12.dp),
            ) {
                Text("器材 ${index + 1} / $total", color = Palette.Dim, fontSize = 14.sp)
                Text(exercise.name.ifEmpty { "器材 ${index + 1}" }, fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, modifier = Modifier.testTag("exercise-name"))
                Text("目標 ${exercise.targetSets} 組 × ${exercise.targetReps} 下 · 休息 ${exercise.rest} 秒", fontSize = 17.sp)
                Text(
                    when {
                        last != null -> "$lastLabel${if (machine) " " else ""}${formatWeight(last.top.weight)} kg × ${last.top.reps}（${formatDate(last.date)}）"
                        machine -> "第一次做這個器材"
                        else -> "第一次用${equipment.label}做"
                    },
                    color = color, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.testTag("last"),
                )
                if (exercise.note.isNotEmpty()) Text("📝 ${exercise.note}", color = Palette.Dim, fontSize = 14.sp)
                Text(
                    "往下滑記錄 ⌄" + if (done > 0) "（已完成 $done 組）" else "", color = Palette.Dim, fontSize = 14.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().clickable { scope.launch { scroll.animateScrollTo(scroll.maxValue) } }.padding(vertical = 12.dp),
                )
            }
        }
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
            if (last != null) Text("$lastLabel：" + last.sets.joinToString("、") { "${formatWeight(it.weight)}×${it.reps}" }, color = Palette.Faint, fontSize = 14.sp)
            sets.forEachIndexed { i, log -> key(log.id) { SetRow(app, log, i + 1, color, sets.size > 1) } }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (rest?.finished != false) {
                    BigButton("⏱ 休息 ${formatClock(exercise.rest * 1000L)}", {
                        app.restTimer.start(exercise, session.id)
                        if (!app.restNotifier.canRemind) askNotification.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }, Modifier.weight(1f), border = color, color = color)
                }
                if (sets.isNotEmpty() && sets.all { it.done }) {
                    BigButton("＋ 加一組", { app.scope.launch { app.repository.addSet(session.id, exercise.id) } }, Modifier.weight(1f), border = Palette.Outline)
                }
            }
        }
    }
}

/** 未完成是展開的輸入；完成後縮成一行，點一下重新展開 */
@Composable
private fun SetRow(app: GymApp, log: SetLog, number: Int, color: Color, canRemove: Boolean) {
    fun save(change: (SetLog) -> SetLog) = app.scope.launch { app.repository.updateSet(log.id, change) }
    if (log.done) {
        Card(Modifier.testTag("set-done-$number"), { save { it.copy(done = false) } }) {
            Text("第 $number 組", color = Palette.Faint, fontSize = 14.sp)
            if (log.equipment != EquipmentType.MACHINE) {
                Text(log.equipment.label, fontSize = 12.sp, modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Palette.Raised).padding(6.dp, 2.dp))
            }
            val weight = if (log.equipment == EquipmentType.BODYWEIGHT && log.weight == 0.0) "" else "${formatWeight(log.weight)} kg "
            Text("$weight× ${log.reps} 下", fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text("✓", color = color, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        return
    }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(RoundedCornerShape(16.dp)).background(Palette.Card).padding(12.dp), Arrangement.spacedBy(10.dp)) {
        Text("第\n$number\n組", textAlign = TextAlign.Center, color = Palette.Dim, modifier = Modifier.align(Alignment.CenterVertically))
        Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                EquipmentType.entries.forEach { type ->
                    val on = type == log.equipment
                    Text(
                        type.label, color = if (on) Color.Black else Palette.Dim, fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 1,
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(if (on) color else Palette.Raised)
                            .selectable(on, role = Role.RadioButton) { app.scope.launch { app.repository.changeEquipment(log.id, type) } }.padding(vertical = 8.dp),
                    )
                }
            }
            // 換種類會從外部改掉數值，用 key 重建
            key(log.equipment) {
                Stepper("重量", "kg", log.weight, { it.toDoubleOrNull() }) { v -> save { it.copy(weight = v) } }
                Stepper("次數", "下", log.reps.toDouble(), { it.toIntOrNull()?.toDouble() }) { v -> save { it.copy(reps = v.toInt()) } }
            }
            if (canRemove) SmallAction("刪除這組", { app.scope.launch { app.repository.removeSet(log.id) } }, color = Palette.Faint)
        }
        val focus = LocalFocusManager.current
        Box(
            Modifier.width(60.dp).fillMaxHeight().clip(RoundedCornerShape(14.dp)).border(2.dp, color, RoundedCornerShape(14.dp))
                .clickable(role = Role.Button) { focus.clearFocus(); save { it.copy(done = true) } }.semantics { contentDescription = "完成這組" },
            contentAlignment = Alignment.Center,
        ) { Text("✓", color = color, fontSize = 28.sp, fontWeight = FontWeight.Bold) }
    }
}

/** 點進去直接打新數字；沒打就維持原值。打字當下就存 */
@Composable
private fun Stepper(label: String, unit: String, initial: Double, parse: (String) -> Double?, onChange: (Double) -> Unit) {
    var value by remember { mutableStateOf(initial) }
    var draft by remember { mutableStateOf<String?>(null) }
    val focus = LocalFocusManager.current
    fun set(v: Double) { value = v; onChange(v) }
    fun bump(delta: Int) { focus.clearFocus(); draft = null; set(maxOf(0.0, value + delta)) }

    Row(verticalAlignment = Alignment.CenterVertically) {
        StepButton("−", "${label}減少") { bump(-1) }
        BasicTextField(
            draft ?: formatWeight(value),
            { text ->
                if (text.length <= 6) {
                    draft = text
                    parse(text.replace(',', '.'))?.takeIf { it.isFinite() && it >= 0 }?.let(::set)
                }
            },
            Modifier.weight(1f).semantics { contentDescription = label }.onFocusChanged { draft = if (it.isFocused) draft ?: "" else null },
            singleLine = true, cursorBrush = SolidColor(Palette.Accent),
            textStyle = TextStyle(color = Palette.Text, fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.Center) {
                    if (draft?.isEmpty() == true) Text(formatWeight(value), color = Palette.Faint, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    inner()
                }
            },
        )
        Text(unit, color = Palette.Dim, fontSize = 14.sp, modifier = Modifier.width(24.dp))
        StepButton("+", "${label}增加") { bump(1) }
    }
}

@Composable
private fun StepButton(text: String, description: String, onClick: () -> Unit) = Box(
    Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(Palette.Raised).clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = description },
    contentAlignment = Alignment.Center,
) { Text(text, fontSize = 24.sp) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TodaySheet(
    app: GymApp, data: GymData, session: Session, exercises: List<Exercise>, current: Int, color: Color,
    onDismiss: () -> Unit, onAdd: () -> Unit, onJump: (Long) -> Unit,
) = ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp), Arrangement.spacedBy(8.dp)) {
        Text("今天的清單", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        exercises.forEachIndexed { i, e ->
            val done = data.sets(session.id, e.id).count { it.done }
            fun move(delta: Int) = app.scope.launch { app.repository.moveInSession(session.id, e.id, delta) }
            Card(
                Modifier.testTag("today-$i").then(if (i == current) Modifier.border(2.dp, color, RoundedCornerShape(16.dp)) else Modifier),
                { onJump(e.id) },
            ) {
                Text("${i + 1}", color = Palette.Faint)
                Text(e.name.ifEmpty { "器材 ${i + 1}" }, Modifier.weight(1f), maxLines = 1)
                Text(if (done > 0) "$done 組" else "未做", color = if (done > 0) color else Palette.Faint, fontSize = 14.sp)
                Row {
                    SmallAction("↑", { move(-1) }, i > 0, description = "${e.name}上移")
                    SmallAction("↓", { move(1) }, i < exercises.lastIndex, description = "${e.name}下移")
                    if (done == 0) {
                        SmallAction("移出", { app.scope.launch { app.repository.removeFromSession(session.id, e.id) } }, color = Palette.Danger, description = "${e.name}移出")
                    }
                }
            }
        }
        BigButton("＋ 加器材", onAdd, Modifier.fillMaxWidth(), border = Palette.Outline)
    }
}
