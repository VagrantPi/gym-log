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
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.RowScope
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.Icon
import io.github.vagrantpi.gymlog.R
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import kotlin.math.sign
import kotlin.math.abs
import sh.calvin.reorderable.ReorderableColumn

@Composable
fun MenuListScreen(app: GymApp, data: GymData, open: (Long) -> Unit, edit: (Long) -> Unit) = Page("菜單") {
    val menus = data.activeMenus
    val colors = MaterialTheme.colorScheme
    fun move(id: Long, delta: Int) = app.scope.launch { repeat(abs(delta)) { app.repository.moveMenu(id, delta.sign) } }
    Text("長按拖曳排序", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
    ReorderableColumn(menus, { from, to -> move(menus[from].id, to - from) }, verticalArrangement = Arrangement.spacedBy(12.dp)) { i, m, dragging ->
        key(m.id) {
            ReorderableItem {
                val exercises = data.menuExercises(m)
                Surface(
                    { open(m.id) },
                    Modifier.fillMaxWidth().longPressDraggableHandle().semantics {
                        customActions = listOfNotNull(
                            if (i > 0) CustomAccessibilityAction("上移") { move(m.id, -1); true } else null,
                            if (i < menus.lastIndex) CustomAccessibilityAction("下移") { move(m.id, 1); true } else null,
                        )
                    },
                    shape = MaterialTheme.shapes.large, color = colors.surfaceContainer, shadowElevation = if (dragging) 8.dp else 0.dp,
                ) {
                    Row(Modifier.heightIn(min = 88.dp).padding(16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                        Box(Modifier.size(6.dp, 52.dp).clip(CircleShape).background(hexColor(m.color)))
                        Column(Modifier.weight(1f)) {
                            Text(m.name, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (exercises.isEmpty()) "尚未設定器材" else exercises.joinToString(" · ") { it.name },
                                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text("${exercises.size}", style = numeral(36.sp), color = colors.onSurfaceVariant)
                        Icon(painterResource(R.drawable.ic_drag), null, Modifier.size(20.dp), tint = colors.outline)
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    BigButton("新增菜單", { app.scope.launch { edit(app.repository.createMenu()) } }, Modifier.fillMaxWidth(), Emphasis.Outline, R.drawable.ic_add)
}

@Composable
fun MenuDetailScreen(app: GymApp, data: GymData, id: Long, back: () -> Unit, edit: (Long) -> Unit, openWorkout: (Long, Long) -> Unit) {
    val menu = data.menu(id) ?: return
    val exercises = data.menuExercises(menu)
    var confirm by remember { mutableStateOf<String?>(null) }
    val start: () -> Unit = {
        app.scope.launch { openWorkout(app.repository.setDayPlan(LocalDate.now().toString(), SessionType.MENU, id), 0) }
    }
    Page(menu.name, back, { if (menu.archived) Text("已封存", color = MaterialTheme.colorScheme.onSurfaceVariant) else SmallAction("編輯", { edit(id) }) }) {
        if (exercises.isEmpty()) Card { Text("還沒有器材，按右上角「編輯」新增", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            exercises.forEachIndexed { i, e ->
                Card {
                    Thumb(e.photo, e.name, 88.dp)
                    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                        Text((i + 1).toString().padStart(2, '0'), style = mono(12.sp, 700), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(e.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("${e.targetSets} 組 × ${e.targetReps} 下", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(lastText(data.lastPerformance(e.id)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            if (exercises.isNotEmpty() && !menu.archived) {
                BigButton("今天做這份", {
                    val today = data.sessionByDate[LocalDate.now().toString()]
                    val done = today?.takeIf { it.type != SessionType.MENU || it.menuId != id }?.let { data.doneCount(it.id) } ?: 0
                    if (done > 0) confirm = "今天已有 $done 組其他紀錄，改成「${menu.name}」會刪除，確定？" else start()
                }, Modifier.fillMaxWidth(), Emphasis.Primary, R.drawable.ic_forward)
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
        Column(Modifier.clip(MaterialTheme.shapes.extraLarge).background(MaterialTheme.colorScheme.surfaceContainer).padding(16.dp)) {
            Text("菜單名稱", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
            TextInput(menu.name, "菜單名稱", { name ->
                if (name.isNotBlank()) app.scope.launch { repo.updateMenu(id) { it.copy(name = name.trim()) } }
            }, Modifier.fillMaxWidth())
            Text("顏色", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, top = 16.dp, bottom = 8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp), maxItemsInEachRow = 4) {
                MENU_COLORS.forEach { c ->
                    val on = menu.color == c
                    Box(
                        Modifier.size(48.dp).then(if (on) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier).padding(6.dp)
                            .clip(CircleShape).background(hexColor(c)).clickable { app.scope.launch { repo.updateMenu(id) { it.copy(color = c) } } }
                            .semantics { contentDescription = "顏色 $c"; selected = on },
                    )
                }
            }
        }
        SectionTitle("器材")
        Text("器材在器材庫共用，改名稱、照片、組數會套用到所有用到它的菜單", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            exercises.forEachIndexed { i, e ->
                key(e.id) {
                    ExerciseEditor(app, e, "器材 ${i + 1} 名稱") {
                        IconAction(R.drawable.ic_up, "${e.name}上移", { app.scope.launch { repo.moveInMenu(id, e.id, -1) } }, i > 0)
                        IconAction(R.drawable.ic_down, "${e.name}下移", { app.scope.launch { repo.moveInMenu(id, e.id, 1) } }, i < exercises.lastIndex)
                        SmallAction("從菜單移除", { app.scope.launch { repo.setInMenu(id, e.id, false) } }, danger = true)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton("新增器材", { app.scope.launch { repo.createExercise(menuId = id) } }, Modifier.weight(1f), Emphasis.Tonal, R.drawable.ic_add)
                BigButton("從器材庫加入", { picking = true }, Modifier.weight(1f), Emphasis.Outline, R.drawable.ic_equipment)
            }
            if (!menu.archived) BigButton("封存這份菜單", { archiving = true }, Modifier.fillMaxWidth(), Emphasis.Quiet, danger = true)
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
