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
import io.github.vagrantpi.gymlog.data.GymData
import io.github.vagrantpi.gymlog.data.MIN_REST_SECONDS
import java.io.File
import kotlinx.coroutines.launch

@Composable
fun LibraryScreen(app: GymApp, data: GymData, open: (Long) -> Unit) = Page("器材") {
    var query by rememberSaveable { mutableStateOf("") }
    val q = query.trim()
    TextInput(query, "搜尋器材", { query = it }, Modifier.fillMaxWidth())
    Spacer(Modifier.height(12.dp))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        data.library(archived = false).filter { q in it.name }.forEach { e ->
            Card(Modifier.testTag("library-${e.name}"), { open(e.id) }) {
                Thumb(e.photo, e.name)
                Column(Modifier.weight(1f)) {
                    Text(e.name.ifEmpty { "（未命名）" }, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    val menus = data.menusUsing(e.id)
                    if (menus.isEmpty()) Text("沒有在任何菜單", color = Palette.Faint, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        menus.forEach {
                            Text(
                                it.name, color = Color.Black, fontSize = 12.sp, maxLines = 1,
                                modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(hexColor(it.color)).padding(horizontal = 6.dp),
                            )
                        }
                    }
                    Text(lastText(data.lastPerformance(e.id)), color = Palette.Dim, fontSize = 14.sp)
                }
            }
        }
        BigButton(
            "＋ 新增器材" + if (q.isEmpty()) "" else "「$q」", { app.scope.launch { open(app.repository.createExercise(q)) } },
            Modifier.fillMaxWidth(), border = Palette.Outline,
        )
    }
    val archived = data.library(archived = true)
    if (archived.isNotEmpty()) {
        SectionTitle("已封存的器材")
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            archived.forEach { e ->
                Card {
                    Text(e.name.ifEmpty { "（未命名）" }, fontSize = 18.sp, modifier = Modifier.weight(1f))
                    SmallAction("還原", { app.scope.launch { app.repository.updateExercise(e.id) { it.copy(archived = false) } } }, color = Palette.Accent)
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
            data.activeMenus.forEach { m ->
                val included = id in m.exerciseIds
                val toggle: () -> Unit = { app.scope.launch { app.repository.setInMenu(m.id, id, !included) } }
                Card(onClick = toggle) {
                    Checkbox(included, { toggle() }, Modifier.semantics { contentDescription = "放在${m.name}" })
                    Dot(hexColor(m.color))
                    Text(m.name, fontSize = 18.sp)
                }
            }
            BigButton(
                if (e.archived) "還原這個器材" else "封存這個器材", { if (e.archived) archive(false) else archiving = true },
                Modifier.fillMaxWidth(), fill = Palette.Card, color = if (e.archived) Palette.Accent else Palette.Dim,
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

/** 編輯器材庫裡的一個器材；actions 放各頁自己的按鈕 */
@Composable
fun ExerciseEditor(app: GymApp, e: Exercise, hint: String, actions: @Composable RowScope.() -> Unit = {}) {
    fun save(change: (Exercise) -> Exercise) = app.scope.launch { app.repository.updateExercise(e.id, change) }
    Column(Modifier.clip(RoundedCornerShape(16.dp)).background(Palette.Card).padding(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PhotoField(app, e)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextInput(e.name, hint, { v -> save { it.copy(name = v.trim()) } }, Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IntInput(e.targetSets, "組數", 1, { v -> save { it.copy(targetSets = v) } }, Modifier.weight(1f))
                    IntInput(e.targetReps, "次數", 1, { v -> save { it.copy(targetReps = v) } }, Modifier.weight(1f))
                    IntInput(e.rest, "休息秒", MIN_REST_SECONDS, { v -> save { it.copy(restSeconds = v) } }, Modifier.weight(1f))
                }
            }
        }
        TextInput(e.note, "備註（座椅高度、握法…）", { v -> save { it.copy(note = v) } }, Modifier.fillMaxWidth().padding(top = 8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, content = actions)
    }
}

@Composable
private fun PhotoField(app: GymApp, e: Exercise) {
    var menu by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    val cameraFile = remember(e.id) { File(app.cacheDir, "camera/${e.id}.jpg") }
    val cameraUri = { FileProvider.getUriForFile(app, "${app.packageName}.files", cameraFile.apply { parentFile?.mkdirs() }) }

    fun use(uri: Uri) = app.scope.launch {
        status = "處理中…"
        status = try {
            val name = app.photos.import(uri)
            var old: String? = null
            app.repository.updateExercise(e.id) { old = it.photo; it.copy(photo = name) }
            app.photos.delete(listOfNotNull(old))
            null
        } catch (_: Exception) {
            "讀取失敗"
        }
        cameraFile.delete()
    }
    val pick = rememberLauncherForActivityResult(PickVisualMedia()) { it?.let(::use) }
    val take = rememberLauncherForActivityResult(TakePicture()) { ok -> if (ok) use(cameraUri()) }

    Box(Modifier.clip(RoundedCornerShape(12.dp)).clickable { menu = true }) {
        Thumb(e.photo, e.name, 96.dp)
        Text(
            status ?: if (e.photo != null) "換照片" else "加照片", fontSize = 12.sp,
            modifier = Modifier.align(Alignment.BottomCenter).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 8.dp, vertical = 2.dp),
        )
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
            Triple("沒有在任何菜單", Palette.Faint, shown.filter { it.id !in inMenus })
        Column(Modifier.fillMaxSize().background(Palette.Background).systemBarsPadding().imePadding().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextInput("", "搜尋，或輸入新器材名稱", { query = it }, Modifier.weight(1f), label = "搜尋器材")
                SmallAction("取消", onClose)
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                if (q.isNotEmpty() && library.none { it.name == q }) {
                    BigButton("＋ 新增「$q」", { app.scope.launch { onPick(app.repository.createExercise(q)) } }, Modifier.fillMaxWidth().padding(top = 12.dp), border = Palette.Outline)
                }
                if (library.isEmpty() && q.isEmpty()) Text("器材庫是空的，輸入名稱新增一個", color = Palette.Faint, modifier = Modifier.padding(24.dp))
                sections.filter { it.third.isNotEmpty() }.forEach { (title, color, items) ->
                    Row(Modifier.padding(top = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Dot(color, 10.dp)
                        Text(title, color = Palette.Dim, fontSize = 14.sp)
                    }
                    items.forEach { e ->
                        Card(Modifier.padding(bottom = 4.dp).testTag("pick-${e.name}"), { onPick(e.id) }) {
                            Thumb(e.photo, e.name, 48.dp)
                            Text(e.name.ifEmpty { "（未命名）" }, fontSize = 16.sp)
                        }
                    }
                }
            }
            footer()
        }
    }
}
