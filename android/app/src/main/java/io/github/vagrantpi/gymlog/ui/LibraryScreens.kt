package io.github.vagrantpi.gymlog.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.TakePicture
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import io.github.vagrantpi.gymlog.GymApp
import io.github.vagrantpi.gymlog.data.Exercise
import io.github.vagrantpi.gymlog.data.ExerciseKind
import io.github.vagrantpi.gymlog.data.Menu
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import io.github.vagrantpi.gymlog.data.GymData
import io.github.vagrantpi.gymlog.data.MIN_REST_SECONDS
import java.io.File
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.size
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.Icon
import io.github.vagrantpi.gymlog.R
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.MaterialTheme

@Composable
fun LibraryScreen(app: GymApp, data: GymData, open: (Long) -> Unit, create: (String) -> Unit) = Page("器材") {
    var query by rememberSaveable { mutableStateOf("") }
    val q = query.trim()
    TextInput(query, "搜尋器材", { query = it }, Modifier.fillMaxWidth())
    Spacer(Modifier.height(12.dp))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        data.library(archived = false).filter { q in it.name }.forEach { e ->
            Card(Modifier.testTag("library-${e.name}"), { open(e.id) }) {
                Thumb(e.photo, e.name, 72.dp)
                Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                    Text(e.name.ifEmpty { "（未命名）" }, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val menus = data.menusUsing(e.id)
                    if (menus.isEmpty()) Text("沒有在任何菜單", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { menus.forEach { Tag(it.name, hexColor(it.color)) } }
                    Text(lastText(data.lastPerformance(e.id), e.cardio), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        BigButton(
            "新增器材" + if (q.isEmpty()) "" else "「$q」", { create(q) },
            Modifier.fillMaxWidth(), Emphasis.Outline, R.drawable.ic_add,
        )
    }
    val archived = data.library(archived = true)
    if (archived.isNotEmpty()) {
        SectionTitle("已封存的器材")
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            archived.forEach { e ->
                Card {
                    Text(e.name.ifEmpty { "（未命名）" }, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    SmallAction("還原", { app.scope.launch { app.repository.updateExercise(e.id) { it.copy(archived = false) } } })
                }
            }
        }
    }
}

@Composable
fun ExerciseEditScreen(app: GymApp, data: GymData, id: Long, back: () -> Unit) {
    val e = data.exercise(id) ?: return
    var archiving by remember { mutableStateOf(false) }
    fun archive(value: Boolean) = app.scope.launch { app.repository.updateExercise(id) { it.copy(archived = value) } }
    Page("編輯器材", back) {
        ExerciseEditor(app, e, "器材名稱")
        SectionTitle("放在哪些菜單")
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MenuChecks(data, { id in it.exerciseIds }) { m, on -> app.scope.launch { app.repository.setInMenu(m.id, id, on) } }
            BigButton(
                if (e.archived) "還原這個器材" else "封存這個器材", { if (e.archived) archive(false) else archiving = true },
                Modifier.fillMaxWidth(), Emphasis.Quiet, danger = !e.archived,
            )
        }
    }
    if (archiving) {
        ConfirmDialog("封存「${e.name.ifEmpty { "這個器材" }}」？\n過去的紀錄會保留，菜單裡暫時不顯示；可以在器材頁最下方還原。", "封存", {
            archive(true)
            back()
        }) { archiving = false }
    }
}

/** 新增器材：先放在草稿，按「新增」才建立；離開時沒新增就連照片一起丟掉 */
@Composable
fun ExerciseNewScreen(app: GymApp, data: GymData, initialName: String, menuId: Long?, back: () -> Unit) {
    var draft by remember { mutableStateOf(Exercise(name = initialName.trim())) }
    var menus by remember { mutableStateOf(listOfNotNull(menuId)) }
    var saved by remember { mutableStateOf(false) }
    val photo by rememberUpdatedState(draft.photo)
    DisposableEffect(Unit) { onDispose { if (!saved) app.photos.delete(listOfNotNull(photo)) } }
    val confirm: () -> Unit = {
        saved = true
        val e = draft
        app.scope.launch { app.repository.addExercise(e, menus) }
        back()
    }
    Page("新增器材", back, bottomBar = { DraftBar(back, confirm, draft.name.isNotBlank()) }) {
        ExerciseFields(app, draft, "器材名稱", { change -> draft = change(draft) }, onPhoto = { name ->
            app.photos.delete(listOfNotNull(draft.photo))
            draft = draft.copy(photo = name)
        })
        SectionTitle("放在哪些菜單")
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MenuChecks(data, { it.id in menus }) { m, on -> menus = if (on) menus + m.id else menus - m.id }
        }
    }
}

@Composable
private fun MenuChecks(data: GymData, included: (Menu) -> Boolean, toggle: (Menu, Boolean) -> Unit) {
    data.activeMenus.forEach { m ->
        val on = included(m)
        Card(onClick = { toggle(m, !on) }) {
            Checkbox(on, { toggle(m, it) }, Modifier.semantics { contentDescription = "放在${m.name}" })
            Dot(hexColor(m.color))
            Text(m.name, style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** 編輯器材庫裡的一個器材，改了就存；actions 放各頁自己的按鈕 */
@Composable
fun ExerciseEditor(app: GymApp, e: Exercise, hint: String, actions: @Composable RowScope.() -> Unit = {}) =
    ExerciseFields(app, e, hint, { change -> app.scope.launch { app.repository.updateExercise(e.id, change) } }, { name ->
        var old: String? = null
        app.repository.updateExercise(e.id) { old = it.photo; it.copy(photo = name) }
        app.photos.delete(listOfNotNull(old))
    }, actions)

/** 器材的欄位；改動交給 save，新照片的檔名交給 onPhoto */
@Composable
private fun ExerciseFields(
    app: GymApp, e: Exercise, hint: String, save: ((Exercise) -> Exercise) -> Unit,
    onPhoto: suspend (String) -> Unit, actions: @Composable RowScope.() -> Unit = {},
) {
    Column(Modifier.clip(MaterialTheme.shapes.extraLarge).background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PhotoField(app, e, onPhoto)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextInput(e.name, hint, { v -> save { it.copy(name = v.trim()) } }, Modifier.fillMaxWidth())
                KindToggle(e.kind) { k -> save { it.copy(kind = k) } }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (e.cardio) {
                        IntInput(e.targetMinutes, "目標分鐘", 1, { v -> save { it.copy(targetMinutes = v) } }, Modifier.weight(1f))
                    } else {
                        IntInput(e.targetSets, "組數", 1, { v -> save { it.copy(targetSets = v) } }, Modifier.weight(1f))
                        IntInput(e.targetReps, "次數", 1, { v -> save { it.copy(targetReps = v) } }, Modifier.weight(1f))
                        IntInput(e.rest, "休息秒", MIN_REST_SECONDS, { v -> save { it.copy(restSeconds = v) } }, Modifier.weight(1f))
                    }
                }
            }
        }
        TextInput(e.note, if (e.cardio) "備註（速度、坡度…）" else "備註（座椅高度、握法…）", { v -> save { it.copy(note = v) } }, Modifier.fillMaxWidth().padding(top = 8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, content = actions)
    }
}

/** 重訓記重量×次數，有氧只記分鐘 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun KindToggle(kind: ExerciseKind, onChange: (ExerciseKind) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        listOf(ExerciseKind.STRENGTH to "重訓", ExerciseKind.CARDIO to "有氧").forEachIndexed { i, (k, label) ->
            ToggleButton(
                k == kind, { onChange(k) }, Modifier.weight(1f).heightIn(min = 48.dp),
                shapes = if (i == 0) ButtonGroupDefaults.connectedLeadingButtonShapes() else ButtonGroupDefaults.connectedTrailingButtonShapes(),
                colors = ToggleButtonDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
            ) { Text(label, style = MaterialTheme.typography.labelLarge) }
        }
    }
}

@Composable
private fun PhotoField(app: GymApp, e: Exercise, onPhoto: suspend (String) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    val cameraFile = remember(e.id) { File(app.cacheDir, "camera/${e.id}.jpg") }
    val cameraUri = { FileProvider.getUriForFile(app, "${app.packageName}.files", cameraFile.apply { parentFile?.mkdirs() }) }

    fun use(uri: Uri) = app.scope.launch {
        status = "處理中…"
        status = try {
            onPhoto(app.photos.import(uri))
            null
        } catch (_: Exception) {
            "讀取失敗"
        }
        cameraFile.delete()
    }
    val pick = rememberLauncherForActivityResult(PickVisualMedia()) { it?.let(::use) }
    val take = rememberLauncherForActivityResult(TakePicture()) { ok -> if (ok) use(cameraUri()) }

    Box(Modifier.size(96.dp).clip(MaterialTheme.shapes.medium).clickable { menu = true }.semantics(mergeDescendants = true) { contentDescription = if (e.photo != null) "換照片" else "加照片" }) {
        Thumb(e.photo, e.name, 96.dp)
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(vertical = 4.dp),
            Arrangement.Center, Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_camera), null, Modifier.size(14.dp))
            Text(" " + (status ?: if (e.photo != null) "換照片" else "加照片"), style = MaterialTheme.typography.labelSmall)
        }
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem({ Text("拍照") }, { menu = false; runCatching { take.launch(cameraUri()) }.onFailure { status = "沒有相機" } })
            DropdownMenuItem({ Text("從相簿選") }, { menu = false; pick.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) })
        }
    }
}

/** 全螢幕從器材庫挑一個器材，也可以用搜尋字直接新增 */
@Composable
fun ExercisePicker(app: GymApp, data: GymData, exclude: List<Long>, onClose: () -> Unit, footer: @Composable () -> Unit = {}, onPick: (Long) -> Unit) {
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        var query by remember { mutableStateOf("") }
        val q = query.trim()
        val library = data.library(archived = false)
        val shown = library.filter { it.id !in exclude && q in it.name }
        val inMenus = data.activeMenus.flatMap { it.exerciseIds }.toSet()
        val sections = data.activeMenus.map { m -> Triple(m.name, hexColor(m.color), shown.filter { it.id in m.exerciseIds }) } +
            Triple("沒有在任何菜單", MaterialTheme.colorScheme.outline, shown.filter { it.id !in inMenus })
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).systemBarsPadding().imePadding().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextInput("", "搜尋，或輸入新器材名稱", { query = it }, Modifier.weight(1f), label = "搜尋器材")
                SmallAction("取消", onClose)
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                if (q.isNotEmpty() && library.none { it.name == q }) {
                    BigButton("新增「$q」", { app.scope.launch { onPick(app.repository.createExercise(q)) } }, Modifier.fillMaxWidth().padding(top = 12.dp), Emphasis.Primary, R.drawable.ic_add)
                }
                if (library.isEmpty() && q.isEmpty()) Text("器材庫是空的，輸入名稱新增一個", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(24.dp))
                sections.filter { it.third.isNotEmpty() }.forEach { (title, color, items) ->
                    Row(Modifier.padding(top = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Dot(color, 10.dp)
                        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    items.forEach { e ->
                        Card(Modifier.padding(bottom = 4.dp).testTag("pick-${e.name}"), { onPick(e.id) }) {
                            Thumb(e.photo, e.name, 48.dp)
                            Text(e.name.ifEmpty { "（未命名）" }, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            footer()
        }
    }
}
