package io.github.vagrantpi.gymlog.ui

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.vagrantpi.gymlog.GymApp
import io.github.vagrantpi.gymlog.R
import io.github.vagrantpi.gymlog.data.EquipmentType
import io.github.vagrantpi.gymlog.data.Exercise
import io.github.vagrantpi.gymlog.data.GymData
import io.github.vagrantpi.gymlog.data.Session
import io.github.vagrantpi.gymlog.data.SessionType
import io.github.vagrantpi.gymlog.data.SetLog
import io.github.vagrantpi.gymlog.rest.CardioRun
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableColumn

@Composable
fun WorkoutScreen(app: GymApp, data: GymData, sessionId: Long, initialExercise: Long, close: () -> Unit) {
    val session = data.session(sessionId)?.takeIf { it.type != SessionType.REST }
    if (session == null) {
        // 剛建立的訓練要等資料更新才看得到，先不顯示，避免閃一下
        var waited by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { delay(500); waited = true }
        if (waited) Column(Modifier.fillMaxSize(), Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Text("這天沒有訓練", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SmallAction("回日曆", close)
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
    var ending by rememberSaveable { mutableStateOf(false) }
    // 這次改過數字、卻還沒按完成的組：沒按完成不算紀錄，離開前提醒一次
    val edited = remember { mutableStateListOf<Long>() }
    val pending = data.logs.count { it.sessionId == sessionId && !it.done && it.id in edited }
    var leaving by remember { mutableStateOf(false) }
    val leave: () -> Unit = { if (pending > 0) leaving = true else close() }
    BackHandler(pending > 0) { leaving = true }
    var picking by rememberSaveable { mutableStateOf(false) }
    var alsoAddToMenu by remember { mutableStateOf(false) }

    if (exercise == null) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(24.dp), Arrangement.spacedBy(20.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Tag("$title · ${formatDate(session.date)}", color)
            Text("今天的清單還沒有器材", style = MaterialTheme.typography.headlineSmall)
            Text("從器材庫挑一個，或輸入名稱新增", color = MaterialTheme.colorScheme.onSurfaceVariant)
            BigButton("加器材", { picking = true }, Modifier.fillMaxWidth(), Emphasis.Primary, R.drawable.ic_add)
            SmallAction("回日曆", close)
        }
    } else {
        val pager = rememberPagerState(initialPage = index) { exercises.size }
        val latest by rememberUpdatedState(exercises)
        // 按鈕、清單跳轉、排序改了目前器材時翻過去；手滑停下後記住新的器材
        LaunchedEffect(index) { if (pager.currentPage != index) pager.animateScrollToPage(index) }
        LaunchedEffect(pager) {
            snapshotFlow { pager.settledPage }.collect { page -> latest.getOrNull(page)?.let { currentId = it.id } }
        }
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).navigationBarsPadding().imePadding()) {
            Box(Modifier.weight(1f)) {
                HorizontalPager(pager, Modifier.fillMaxSize(), key = { exercises[it].id }) { page ->
                    ExercisePage(app, data, session, exercises[page], page, exercises.size, title, color, page == index, edited, leave)
                }
                // 往下捲時內容不要壓在狀態列的字下面
                val scrim = MaterialTheme.colorScheme.surface
                Column {
                    Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(scrim))
                    Box(Modifier.fillMaxWidth().height(20.dp).background(Brush.verticalGradient(listOf(scrim, scrim.copy(alpha = 0f)))))
                }
            }
            RestBar(app)
            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                BigButton("上一個", { currentId = exercises[index - 1].id }, Modifier.weight(1f), Emphasis.Tonal, R.drawable.ic_back, enabled = index > 0)
                Surface(
                    { sheet = true }, Modifier.heightIn(min = 56.dp).semantics(mergeDescendants = true) { contentDescription = "今天的清單" },
                    shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_list), null, Modifier.size(20.dp))
                        Text("${index + 1}/${exercises.size}", style = mono(16.sp, 700))
                    }
                }
                // 最後一個器材的位置平常是「下一個」，容易順手按到：不用主色，並先確認
                if (index == exercises.lastIndex) BigButton("結束訓練", { ending = true }, Modifier.weight(1f), Emphasis.Tonal, R.drawable.ic_check)
                else BigButton("下一個", { currentId = exercises[index + 1].id }, Modifier.weight(1f), Emphasis.Tonal, R.drawable.ic_forward)
            }
        }
    }

    if (ending) SummarySheet(data, session, exercises, title, color, pending, { ending = false }, close)
    if (leaving) {
        ConfirmDialog("有 $pending 組填了還沒按完成，沒按完成不會算進紀錄", "直接離開", close, "回去完成") { leaving = false }
    }
    if (sheet && exercise != null) {
        TodaySheet(app, data, session, exercises, index, { sheet = false }, { sheet = false; picking = true }) { id ->
            currentId = id
            sheet = false
        }
    }
    if (picking) {
        ExercisePicker(app, data, session.exerciseIds, { picking = false }, footer = {
            if (menu != null) {
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { alsoAddToMenu = !alsoAddToMenu }, verticalAlignment = Alignment.CenterVertically) {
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

/** 第一屏是器材本身（照片，或沒有照片時的大字海報），往下滑是每組紀錄 */
@Composable
private fun ExercisePage(
    app: GymApp, data: GymData, session: Session, exercise: Exercise, index: Int, total: Int,
    title: String, color: Color, active: Boolean, edited: MutableList<Long>, close: () -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize()) {
    // 用看過的最大高度：鍵盤或倒數條出現時第一屏不跟著縮，正在輸入的位置才不會跳
    var tallest by remember { mutableStateOf(maxHeight) }
    val screen = maxOf(tallest, maxHeight)
    SideEffect { tallest = screen }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val sets = data.sets(session.id, exercise.id)
    // 只有停在這頁才建立第 1 組，滑動時瞄到隔壁頁不算
    LaunchedEffect(active) { if (active) app.repository.ensureFirstSet(session.id, exercise.id) }
    val doneNow = sets.count { it.done }
    // 今天還沒做到目標組數時，永遠有一組展開著等著記錄（看過去的紀錄不動）；有氧通常一段就結束，不自動加
    val today = session.date == java.time.LocalDate.now().toString()
    LaunchedEffect(active, doneNow, sets.size) {
        if (active && today && !exercise.cardio && sets.isNotEmpty() && sets.all { it.done } && doneNow < exercise.targetSets) {
            app.repository.addSet(session.id, exercise.id)
        }
    }
    // 新的一組展開時捲到底，讓「完成這組」完整露出
    var seenSets by remember { mutableIntStateOf(sets.size) }
    LaunchedEffect(sets.size) {
        if (sets.size > seenSets && seenSets > 0 && scroll.value > 0) scroll.animateScrollTo(scroll.maxValue)
        seenSets = sets.size
    }
    val rest by app.restTimer.state.collectAsStateWithLifecycle()
    val askNotification = rememberLauncherForActivityResult(RequestPermission()) { granted ->
        // 允許後補上剛才沒顯示出來的倒數通知
        if (granted) {
            app.restTimer.state.value?.takeIf { !it.finished }?.let(app.restNotifier::showRunning)
            app.cardioTimer.showNotification()
        }
    }
    val run by app.cardioTimer.state.collectAsStateWithLifecycle()
    val recordId = data.recordSet(session.id, exercise.id)?.id

    // 上次紀錄看「目前展開那組」的種類，沒有展開的就看最後一組
    val equipment = (sets.find { !it.done } ?: sets.lastOrNull())?.equipment ?: EquipmentType.MACHINE
    val machine = equipment == EquipmentType.MACHINE
    val last = data.lastPerformance(exercise.id, session.id, equipment)
    val done = sets.count { it.done }
    val cardio = exercise.cardio
    val unit = if (cardio) "段" else "組"

    Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
        Box(Modifier.fillMaxWidth().height(screen)) {
            if (exercise.photo != null) {
                Photo(exercise.photo, exercise.name, Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to colors.scrim.copy(alpha = 0.55f), 0.25f to Color.Transparent, 0.45f to Color.Transparent, 0.8f to colors.surface.copy(alpha = 0.92f), 1f to colors.surface)))
            } else {
                Poster(index)
            }
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                IconAction(R.drawable.ic_close, "離開", close)
                Tag("$title · ${formatDate(session.date)}", color)
            }
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(20.dp).height(4.dp).clip(MaterialTheme.shapes.extraSmall).background(color))
                    Text(
                        "  器材 ${(index + 1).toString().padStart(2, '0')} / ${total.toString().padStart(2, '0')}",
                        style = mono(13.sp, 500), color = colors.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    exercise.name.ifEmpty { "器材 ${index + 1}" }, style = MaterialTheme.typography.displaySmall.copy(fontSize = 40.sp, lineHeight = 46.sp),
                    maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("exercise-name"),
                )
                Spacer(Modifier.height(6.dp))
                Text(if (cardio) targetText(exercise) else "目標 ${exercise.targetSets} 組 × ${exercise.targetReps} 下 · 休息 ${exercise.rest} 秒", style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
                Spacer(Modifier.height(20.dp))
                if (cardio) CardioLastBlock(last?.minutes, last?.date) else LastBlock(last?.top?.weight, last?.top?.reps, last?.date, equipment, machine)
                if (exercise.note.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(color = colors.primary)) { append("備註  ") }
                            append(exercise.note)
                        },
                        style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                    )
                }
                // 第一屏最顯眼的動作是開始記錄，避免順手按到底部的「下一個／結束訓練」
                BigButton(
                    if (done > 0) "繼續記錄（已完成 $done $unit）" else "開始記錄", { scope.launch { scroll.animateScrollTo(scroll.maxValue) } },
                    Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp), Emphasis.Primary, R.drawable.ic_down,
                )
            }
        }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(12.dp)) {
            Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.Bottom) {
                Text("紀錄", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                if (cardio) {
                    val minutes = sets.filter { it.done }.sumOf { it.minutes }
                    Text("$minutes / ${exercise.targetMinutes} 分鐘", style = mono(15.sp, 700), color = if (minutes >= exercise.targetMinutes) colors.primary else colors.onSurfaceVariant)
                } else {
                    Text("$done / ${exercise.targetSets} 組", style = mono(15.sp, 700), color = if (done >= exercise.targetSets) colors.primary else colors.onSurfaceVariant)
                }
            }
            sets.forEachIndexed { i, log ->
                key(log.id) {
                    SetRow(
                        app, log, i + 1, sets.size > 1, last?.sets?.getOrNull(i), cardio, log.id == recordId, run,
                        onEdited = { if (log.id !in edited) edited += log.id },
                        onStartTimer = {
                            app.cardioTimer.start(log, exercise)
                            if (!app.restNotifier.canNotify) askNotification.launch(Manifest.permission.POST_NOTIFICATIONS)
                        },
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // 有氧不用組間休息
                if (!cardio && rest?.finished != false) {
                    BigButton("休息 ${formatClock(exercise.rest * 1000L)}", {
                        app.restTimer.start(exercise, session.id)
                        if (!app.restNotifier.canNotify) askNotification.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }, Modifier.weight(1f), Emphasis.Tonal, R.drawable.ic_timer)
                }
                if (sets.isNotEmpty() && sets.all { it.done }) {
                    BigButton("加一$unit", { app.scope.launch { app.repository.addSet(session.id, exercise.id) } }, Modifier.weight(1f), Emphasis.Outline, R.drawable.ic_add)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** 沒有照片時的第一屏：巨大的序號當底紋，加上菜單顏色的斜線 */
@Composable
private fun Poster(index: Int) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().background(colors.surfaceContainerLowest).clearAndSetSemantics { }) {
        Canvas(Modifier.fillMaxSize()) {
            val gap = 22.dp.toPx()
            var x = -size.height
            while (x < size.width) {
                drawLine(colors.surfaceContainerHigh, Offset(x, size.height), Offset(x + size.height, 0f), strokeWidth = 1.dp.toPx())
                x += gap
            }
        }
        Text(
            (index + 1).toString().padStart(2, '0'), style = numeral(340.sp, 900), color = colors.surfaceContainerHigh,
            modifier = Modifier.align(Alignment.TopEnd).offset(x = 24.dp, y = 56.dp),
        )
    }
}

/** 上次的成績：大數字是要打敗的目標 */
@Composable
private fun LastBlock(weight: Double?, reps: Int?, date: String?, equipment: EquipmentType, machine: Boolean) {
    val colors = MaterialTheme.colorScheme
    if (weight == null || reps == null || date == null) {
        Text(
            if (machine) "第一次做這個器材" else "第一次用${equipment.label}做", style = MaterialTheme.typography.titleLarge,
            color = colors.primary, modifier = Modifier.testTag("last"),
        )
        return
    }
    Column(Modifier.testTag("last").semantics(mergeDescendants = true) { }) {
        Text(
            (if (machine) "上次" else "上次（${equipment.label}）") + " · ${formatDate(date)}",
            style = MaterialTheme.typography.labelLarge, color = colors.primary,
        )
        Row(verticalAlignment = Alignment.Bottom) {
            Text(formatWeight(weight), style = numeral(84.sp), color = colors.onSurface)
            Text(" kg", style = MaterialTheme.typography.titleMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(bottom = 12.dp))
            Text("  ×  ", style = numeral(36.sp, 300), color = colors.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp))
            Text("$reps", style = numeral(84.sp), color = colors.onSurface)
            Text(" 下", style = MaterialTheme.typography.titleMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(bottom = 12.dp))
        }
    }
}

/** 有氧上次的成績：那天所有段加起來的分鐘 */
@Composable
private fun CardioLastBlock(minutes: Int?, date: String?) {
    val colors = MaterialTheme.colorScheme
    if (minutes == null || date == null) {
        Text("第一次做這個有氧", style = MaterialTheme.typography.titleLarge, color = colors.primary, modifier = Modifier.testTag("last"))
        return
    }
    Column(Modifier.testTag("last").semantics(mergeDescendants = true) { }) {
        Text("上次 · ${formatDate(date)}", style = MaterialTheme.typography.labelLarge, color = colors.primary)
        Row(verticalAlignment = Alignment.Bottom) {
            Text("$minutes", style = numeral(84.sp), color = colors.onSurface)
            Text(" 分鐘", style = MaterialTheme.typography.titleMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(bottom = 12.dp))
        }
    }
}

/** 未完成是展開的輸入；完成後縮成一行，點一下重新展開。有氧一段只記分鐘 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SetRow(
    app: GymApp, log: SetLog, number: Int, canRemove: Boolean, prev: SetLog?, cardio: Boolean,
    record: Boolean, run: CardioRun?, onEdited: () -> Unit, onStartTimer: () -> Unit,
) {
    val prevText = prev?.let { if (cardio) "上次 ${it.minutes} 分鐘" else "上次 ${formatWeight(it.weight)}×${it.reps}" }
    val unit = if (cardio) "段" else "組"
    fun save(change: (SetLog) -> SetLog) = app.scope.launch { app.repository.updateSet(log.id, change) }
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    // 剛按完成的那一下才蓋章，重新打開頁面不重播
    var justDone by remember { mutableStateOf(false) }
    if (log.done) {
        val stamp = remember { Animatable(if (justDone) 0f else 1f) }
        val spec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
        LaunchedEffect(Unit) { stamp.animateTo(1f, spec) }
        // 剛完成的這組破紀錄時多震一下
        LaunchedEffect(record) { if (record && justDone) haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
        Card(Modifier.testTag("set-done-$number"), { save { it.copy(done = false) } }, color = if (record) colors.primaryContainer else colors.surfaceContainerLow) {
            Text(number.toString().padStart(2, '0'), style = mono(14.sp, 700), color = colors.onSurfaceVariant)
            Column(Modifier.weight(1f)) {
                val bare = log.equipment == EquipmentType.BODYWEIGHT && log.weight == 0.0
                Text(
                    buildAnnotatedString {
                        if (cardio) {
                            withStyle(numeral(30.sp).toSpanStyle()) { append("${log.minutes}") }
                            append(" 分鐘")
                            return@buildAnnotatedString
                        }
                        if (!bare) {
                            withStyle(numeral(30.sp).toSpanStyle()) { append(formatWeight(log.weight)) }
                            append(" kg ")
                        }
                        append("× ")
                        withStyle(numeral(30.sp).toSpanStyle()) { append("${log.reps}") }
                        append(" 下")
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
                // 和上次同一組比，有進步才標出來
                val gain = if (cardio) {
                    prev?.let { log.minutes - it.minutes }?.takeIf { it > 0 }?.let { "比上次 +$it 分鐘" }
                } else {
                    prev?.takeIf { it.equipment == log.equipment }?.let { log.weight - it.weight }?.takeIf { it > 0 }?.let { "比上次 +${formatWeight(it)} kg" }
                }
                val sub = listOfNotNull("新紀錄".takeIf { record }, log.equipment.takeIf { !cardio && it != EquipmentType.MACHINE }?.label, gain).joinToString(" · ")
                if (sub.isNotEmpty()) Text(sub, style = mono(12.sp, if (record) 700 else 400), color = if (record) colors.onPrimaryContainer else colors.onSurfaceVariant)
            }
            Surface(
                Modifier.size(44.dp).graphicsLayer {
                    val p = stamp.value
                    scaleX = 1.8f - 0.8f * p; scaleY = scaleX; rotationZ = -24f * (1 - p); alpha = p
                },
                shape = (if (record) MaterialShapes.SoftBurst else MaterialShapes.Cookie9Sided).toShape(), color = colors.primary,
            ) { Box(contentAlignment = Alignment.Center) { Icon(painterResource(R.drawable.ic_check), if (record) "已完成，新紀錄" else "已完成", Modifier.size(22.dp)) } }
        }
        return
    }
    Surface(Modifier.fillMaxWidth().animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()), shape = MaterialTheme.shapes.extraLarge, color = colors.surfaceContainer) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("第 $number $unit", style = mono(20.sp, 700))
                    if (prevText != null) Text(prevText, style = mono(13.sp, 400), color = colors.onSurfaceVariant)
                }
                if (canRemove) SmallAction("刪除這$unit", {
                    if (run?.logId == log.id) app.cardioTimer.cancel()
                    app.scope.launch { app.repository.removeSet(log.id) }
                }, danger = true)
            }
            if (cardio && run?.logId == log.id) {
                // 計時中：按停止就把分鐘填好並完成這段
                CardioClock(run.startedAt)
                Button(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        justDone = true
                        app.cardioTimer.stop()?.let { (_, minutes) -> save { it.copy(minutes = minutes, done = true) } }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp), shapes = ButtonDefaults.shapesFor(64.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_check), null, Modifier.size(24.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("停止並記錄", style = MaterialTheme.typography.titleLarge)
                }
                BigButton("取消計時", { app.cardioTimer.cancel() }, Modifier.fillMaxWidth(), Emphasis.Quiet)
                return@Column
            }
            if (cardio) {
                Stepper("時間", "分鐘", log.minutes.toDouble(), { it.toIntOrNull()?.toDouble() }, 64.sp, step = 5) { v -> onEdited(); save { it.copy(minutes = v.toInt()) } }
                // 一次只能有一個碼表在跑
                if (run == null) BigButton("開始計時", onStartTimer, Modifier.fillMaxWidth(), Emphasis.Tonal, R.drawable.ic_timer)
            } else Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                val types = EquipmentType.entries
                types.forEachIndexed { i, type ->
                    ToggleButton(
                        type == log.equipment, { onEdited(); app.scope.launch { app.repository.changeEquipment(log.id, type) } },
                        Modifier.weight(1f).heightIn(min = 48.dp),
                        shapes = when (i) {
                            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                            types.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                        },
                        contentPadding = PaddingValues(horizontal = 4.dp),
                        colors = ToggleButtonDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
                    ) { Text(type.label, maxLines = 1, style = MaterialTheme.typography.labelLarge) }
                }
            }
            // 換種類會從外部改掉數值，用 key 重建
            if (!cardio) key(log.equipment) {
                Stepper("重量", "kg", log.weight, { it.toDoubleOrNull() }, 64.sp) { v -> onEdited(); save { it.copy(weight = v) } }
                Stepper("次數", "下", log.reps.toDouble(), { it.toIntOrNull()?.toDouble() }, 52.sp) { v -> onEdited(); save { it.copy(reps = v.toInt()) } }
            }
            val focus = LocalFocusManager.current
            Button(
                onClick = {
                    focus.clearFocus()
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    justDone = true
                    save { it.copy(done = true) }
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).semantics { contentDescription = "完成這$unit" },
                shapes = ButtonDefaults.shapesFor(64.dp),
            ) {
                Icon(painterResource(R.drawable.ic_check), null, Modifier.size(24.dp))
                Spacer(Modifier.width(10.dp))
                Text("完成這$unit", style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}

/** 有氧碼表：從開始的時間點推算，每秒更新 */
@Composable
private fun CardioClock(startedAt: Long) {
    var elapsed by remember { mutableLongStateOf(maxOf(0, System.currentTimeMillis() - startedAt)) }
    LaunchedEffect(startedAt) {
        while (true) {
            elapsed = maxOf(0, System.currentTimeMillis() - startedAt)
            delay(250)
        }
    }
    Column(Modifier.fillMaxWidth().testTag("cardio-clock").semantics(mergeDescendants = true) { }, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(formatClock(elapsed), style = numeral(84.sp), color = MaterialTheme.colorScheme.primary)
        Text("計時中", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** 點進去直接打新數字；沒打就維持原值。打字當下就存 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Stepper(label: String, unit: String, initial: Double, parse: (String) -> Double?, size: TextUnit, step: Int = 1, onChange: (Double) -> Unit) {
    var value by remember { mutableStateOf(initial) }
    var draft by remember { mutableStateOf<String?>(null) }
    val focus = LocalFocusManager.current
    val haptics = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme
    fun set(v: Double) { value = v; onChange(v) }
    fun bump(delta: Int) {
        focus.clearFocus(); draft = null
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        set(maxOf(0.0, value + delta))
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        StepButton(R.drawable.ic_remove, "${label}減少") { bump(-step) }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            BasicTextField(
                draft ?: formatWeight(value),
                { text ->
                    if (text.length <= 6) {
                        draft = text
                        parse(text.replace(',', '.'))?.takeIf { it.isFinite() && it >= 0 }?.let(::set)
                    }
                },
                Modifier.fillMaxWidth().semantics { contentDescription = label }.onFocusChanged { draft = if (it.isFocused) draft ?: "" else null },
                singleLine = true, cursorBrush = SolidColor(colors.primary),
                textStyle = numeral(size).copy(color = colors.onSurface, textAlign = TextAlign.Center),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.Center) {
                        if (draft?.isEmpty() == true) Text(formatWeight(value), style = numeral(size), color = colors.outline)
                        inner()
                    }
                },
            )
            Text("$label · $unit", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
        }
        StepButton(R.drawable.ic_add, "${label}增加") { bump(step) }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StepButton(icon: Int, description: String, onClick: () -> Unit) = FilledTonalIconButton(
    onClick = onClick, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(64.dp),
) { Icon(painterResource(icon), description, Modifier.size(28.dp)) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TodaySheet(
    app: GymApp, data: GymData, session: Session, exercises: List<Exercise>, current: Int,
    onDismiss: () -> Unit, onAdd: () -> Unit, onJump: (Long) -> Unit,
) = ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
    val colors = MaterialTheme.colorScheme
    fun move(id: Long, delta: Int) = app.scope.launch { repeat(abs(delta)) { app.repository.moveInSession(session.id, id, delta.sign) } }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp), Arrangement.spacedBy(8.dp)) {
        Row(Modifier.padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.Bottom) {
            Text("今天的清單", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            Text("長按拖曳排序", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
        }
        ReorderableColumn(exercises, { from, to -> move(exercises[from].id, to - from) }, verticalArrangement = Arrangement.spacedBy(8.dp)) { i, e, dragging ->
            key(e.id) {
                ReorderableItem {
                    val doneSets = data.sets(session.id, e.id).filter { it.done }
                    val done = doneSets.size
                    Surface(
                        { onJump(e.id) },
                        // 拖曳的無障礙替代：讀螢幕時可用「上移／下移」動作
                        Modifier.testTag("today-$i").longPressDraggableHandle().semantics {
                            customActions = listOfNotNull(
                                if (i > 0) CustomAccessibilityAction("上移") { move(e.id, -1); true } else null,
                                if (i < exercises.lastIndex) CustomAccessibilityAction("下移") { move(e.id, 1); true } else null,
                            )
                        },
                        shape = MaterialTheme.shapes.large,
                        color = if (i == current) colors.secondaryContainer else colors.surfaceContainerHigh,
                        shadowElevation = if (dragging) 8.dp else 0.dp,
                    ) {
                        Row(Modifier.heightIn(min = 64.dp).padding(start = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(painterResource(R.drawable.ic_drag), null, Modifier.padding(horizontal = 4.dp).size(20.dp), tint = colors.onSurfaceVariant)
                            Text((i + 1).toString().padStart(2, '0'), style = mono(14.sp, 700), color = colors.onSurfaceVariant, modifier = Modifier.padding(horizontal = 6.dp))
                            Column(Modifier.weight(1f)) {
                                Text(e.name.ifEmpty { "器材 ${i + 1}" }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(if (done == 0) "未做" else if (e.cardio) "已完成 ${doneSets.sumOf { it.minutes }} 分鐘" else "已完成 $done 組", style = MaterialTheme.typography.labelMedium, color = if (done > 0) colors.primary else colors.onSurfaceVariant)
                            }
                            if (done == 0) {
                                IconAction(R.drawable.ic_close, "${e.name}移出", { app.scope.launch { app.repository.removeFromSession(session.id, e.id) } }, tint = colors.onSurfaceVariant)
                            } else Spacer(Modifier.size(48.dp))
                        }
                    }
                }
            }
        }
        BigButton("加器材", onAdd, Modifier.fillMaxWidth().padding(top = 4.dp), Emphasis.Outline, R.drawable.ic_add)
    }
}

/** 結束訓練前的成果：今天做了什麼、和上次同一份菜單比、哪些破紀錄；也是結束前的確認 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SummarySheet(
    data: GymData, session: Session, exercises: List<Exercise>, title: String, color: Color, pending: Int,
    onDismiss: () -> Unit, onEnd: () -> Unit,
) = ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
    val colors = MaterialTheme.colorScheme
    val sum = data.summary(session)
    val left = sum.exercisesTotal - sum.exercisesDone
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp), Arrangement.spacedBy(12.dp)) {
        Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (session.date == java.time.LocalDate.now().toString()) "今天的訓練" else "${formatDate(session.date)} 的訓練", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            Tag(title, color)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat("${sum.exercisesDone}", "/ ${sum.exercisesTotal} 個器材", Modifier.weight(1f))
            Stat("${sum.sets}", "組", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat(formatWeight(sum.volume), "kg 總重量", Modifier.weight(1f))
            Stat("${sum.minutes}", "分鐘有氧", Modifier.weight(1f))
        }
        if (sum.records > 0) {
            Surface(Modifier.fillMaxWidth().testTag("summary-records"), shape = MaterialTheme.shapes.large, color = colors.primaryContainer) {
                Text("${sum.records} 個新紀錄", Modifier.padding(16.dp), style = MaterialTheme.typography.titleLarge, color = colors.onPrimaryContainer)
            }
        }
        // 和上次同一份菜單比總重量，有重訓紀錄才比
        data.previousOfMenu(session)?.let { prev ->
            val diff = sum.volume - data.summary(prev).volume
            if (sum.volume > 0 && diff != 0.0) Text(
                "總重量比上次「$title」（${formatDate(prev.date)}）${if (diff > 0) "多" else "少"} ${formatWeight(kotlin.math.abs(diff))} kg",
                Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
            )
        }
        exercises.forEach { e ->
            val done = data.sets(session.id, e.id).filter { it.done }
            val best = when {
                done.isEmpty() -> "沒做"
                e.cardio -> "${done.sumOf { it.minutes }} 分鐘"
                else -> done.maxBy { it.weight }.let { "${done.size} 組 · 最重 ${formatWeight(it.weight)} kg × ${it.reps}" }
            }
            Row(Modifier.padding(horizontal = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(e.name.ifEmpty { "（未命名）" }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(best, style = mono(13.sp, 400), color = colors.onSurfaceVariant)
                }
                if (data.recordSet(session.id, e.id) != null) Tag("新紀錄", colors.primary)
            }
        }
        if (pending > 0) Text("有 $pending 組填了還沒按完成，沒按完成不會算進紀錄", Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodyMedium, color = colors.error)
        if (left > 0) Text("還有 $left 個器材沒做", Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(8.dp)) {
            BigButton("繼續訓練", onDismiss, Modifier.weight(1f), Emphasis.Tonal)
            BigButton("結束", onEnd, Modifier.weight(1f), Emphasis.Primary, R.drawable.ic_check)
        }
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) = Surface(modifier, shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp).semantics(mergeDescendants = true) { }) {
        Text(value, style = numeral(44.sp), maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
