package io.github.vagrantpi.gymlog.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.vagrantpi.gymlog.GymApp
import io.github.vagrantpi.gymlog.data.GymData
import io.github.vagrantpi.gymlog.data.MENU_COLORS
import io.github.vagrantpi.gymlog.data.SessionType
import java.time.LocalDate
import kotlinx.coroutines.launch

@Composable
fun MenuListScreen(app: GymApp, data: GymData, open: (Long) -> Unit, edit: (Long) -> Unit) = Page("菜單") {
    val menus = data.activeMenus
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        menus.forEachIndexed { i, m ->
            Card(onClick = { open(m.id) }) {
                Box(Modifier.size(6.dp, 44.dp).clip(CircleShape).background(hexColor(m.color)))
                Text(m.name, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                val count = data.menuExercises(m).size
                Text(if (count > 0) "$count 個器材" else "尚未設定", color = Palette.Dim)
                SmallAction("↑", { app.scope.launch { app.repository.moveMenu(m.id, -1) } }, i > 0, description = "${m.name}上移")
                SmallAction("↓", { app.scope.launch { app.repository.moveMenu(m.id, 1) } }, i < menus.lastIndex, description = "${m.name}下移")
            }
        }
        BigButton("＋ 新增菜單", { app.scope.launch { edit(app.repository.createMenu()) } }, Modifier.fillMaxWidth(), border = Palette.Outline)
    }
}

@Composable
fun MenuDetailScreen(app: GymApp, data: GymData, id: Long, back: () -> Unit, edit: (Long) -> Unit, openWorkout: (Long, Long) -> Unit) {
    val menu = data.menu(id) ?: return
    val exercises = data.menuExercises(menu)
    var confirm by remember { mutableStateOf<String?>(null) }
    val start: () -> Unit = {
        app.scope.launch { openWorkout(app.repository.setDayPlan(LocalDate.now().toString(), SessionType.MENU, id), 0) }
    }
    Page(menu.name, back, { if (menu.archived) Text("已封存", color = Palette.Dim) else SmallAction("編輯", { edit(id) }, color = Palette.Accent) }) {
        if (exercises.isEmpty()) Card { Text("還沒有器材，按右上角「編輯」新增", color = Palette.Dim) }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            exercises.forEachIndexed { i, e ->
                Card {
                    Thumb(e.photo, e.name, 96.dp)
                    Column(Modifier.weight(1f)) {
                        Text("${i + 1}. ${e.name}", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text("${e.targetSets} 組 × ${e.targetReps} 下", color = Palette.Dim)
                        Text(lastText(data.lastPerformance(e.id)), color = hexColor(menu.color), fontSize = 14.sp)
                    }
                }
            }
            if (exercises.isNotEmpty() && !menu.archived) {
                BigButton("今天做這份", {
                    val today = data.sessionByDate[LocalDate.now().toString()]
                    val done = today?.takeIf { it.type != SessionType.MENU || it.menuId != id }?.let { data.doneCount(it.id) } ?: 0
                    if (done > 0) confirm = "今天已有 $done 組其他紀錄，改成「${menu.name}」會刪除，確定？" else start()
                }, Modifier.fillMaxWidth(), fill = hexColor(menu.color), color = Color.Black)
            }
        }
    }
    confirm?.let { ConfirmDialog(it, "確定", start) { confirm = null } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MenuEditScreen(app: GymApp, data: GymData, id: Long, back: () -> Unit, toList: () -> Unit) {
    val menu = data.menu(id) ?: return
    val exercises = data.menuExercises(menu)
    val repo = app.repository
    var picking by remember { mutableStateOf(false) }
    var archiving by remember { mutableStateOf(false) }
    Page("編輯菜單", back) {
        Column(Modifier.clip(RoundedCornerShape(16.dp)).background(Palette.Card).padding(16.dp)) {
            Text("菜單名稱", color = Palette.Dim, fontSize = 12.sp)
            TextInput(menu.name, "菜單名稱", { name ->
                if (name.isNotBlank()) app.scope.launch { repo.updateMenu(id) { it.copy(name = name.trim()) } }
            }, Modifier.fillMaxWidth())
            Text("顏色", color = Palette.Dim, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MENU_COLORS.forEach { c ->
                    val on = menu.color == c
                    Box(
                        Modifier.size(40.dp).then(if (on) Modifier.border(2.dp, Color.White, CircleShape) else Modifier).padding(4.dp)
                            .clip(CircleShape).background(hexColor(c)).clickable { app.scope.launch { repo.updateMenu(id) { it.copy(color = c) } } }
                            .semantics { contentDescription = "顏色 $c"; selected = on },
                    )
                }
            }
        }
        SectionTitle("器材")
        Text("器材在器材庫共用，改名稱、照片、組數會套用到所有用到它的菜單", color = Palette.Faint, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            exercises.forEachIndexed { i, e ->
                key(e.id) {
                    ExerciseEditor(app, e, "器材 ${i + 1} 名稱") {
                        SmallAction("↑", { app.scope.launch { repo.moveInMenu(id, e.id, -1) } }, i > 0, description = "${e.name}上移")
                        SmallAction("↓", { app.scope.launch { repo.moveInMenu(id, e.id, 1) } }, i < exercises.lastIndex, description = "${e.name}下移")
                        SmallAction("從菜單移除", { app.scope.launch { repo.setInMenu(id, e.id, false) } }, color = Palette.Danger)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton("＋ 新增器材", { app.scope.launch { repo.createExercise(menuId = id) } }, Modifier.weight(1f), border = Palette.Outline)
                BigButton("＋ 從器材庫加入", { picking = true }, Modifier.weight(1f), border = Palette.Outline)
            }
            if (!menu.archived) BigButton("封存這份菜單", { archiving = true }, Modifier.fillMaxWidth(), fill = Palette.Card, color = Palette.Dim)
        }
    }
    if (picking) {
        ExercisePicker(app, data, menu.exerciseIds, { picking = false }) { e -> app.scope.launch { repo.setInMenu(id, e, true) }; picking = false }
    }
    if (archiving) {
        ConfirmDialog("封存「${menu.name}」？\n過去的紀錄會保留，之後新的一天選不到它；可以在「設定」還原。", "封存", {
            app.scope.launch { repo.updateMenu(id) { it.copy(archived = true) }; toList() }
        }) { archiving = false }
    }
}
