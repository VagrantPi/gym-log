package io.github.vagrantpi.gymlog.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.vagrantpi.gymlog.GymApp
import io.github.vagrantpi.gymlog.data.FREE_COLOR
import io.github.vagrantpi.gymlog.data.FREE_LABEL
import io.github.vagrantpi.gymlog.data.GymData
import io.github.vagrantpi.gymlog.data.REST_COLOR
import io.github.vagrantpi.gymlog.data.Session
import io.github.vagrantpi.gymlog.data.SessionType
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.launch

/** 從週日開始，補到該月最後一週 */
fun monthGrid(month: YearMonth): List<LocalDate> {
    val lead = month.atDay(1).dayOfWeek.value % 7
    val weeks = (lead + month.lengthOfMonth() + 6) / 7
    return List(weeks * 7) { month.atDay(1).plusDays((it - lead).toLong()) }
}

fun sessionColor(data: GymData, s: Session): Color = hexColor(
    when (s.type) {
        SessionType.REST -> REST_COLOR
        SessionType.FREE -> FREE_COLOR
        SessionType.MENU -> data.menu(s.menuId)?.color ?: REST_COLOR
    },
)

fun sessionLabel(data: GymData, s: Session): String = when (s.type) {
    SessionType.REST -> "休息"
    SessionType.FREE -> FREE_LABEL
    SessionType.MENU -> (data.menu(s.menuId)?.name ?: "已刪除菜單") + if (s.addedExerciseIds.isEmpty()) "" else " +${s.addedExerciseIds.size}"
}

@Composable
fun CalendarScreen(app: GymApp, data: GymData, openWorkout: (Long, Long) -> Unit) {
    var today by remember { mutableStateOf(LocalDate.now()) }
    var selectedKey by rememberSaveable { mutableStateOf(today.toString()) }
    var monthKey by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    LifecycleResumeEffect(Unit) {
        // app 放著過了午夜，回來時跳到新的今天
        val current = LocalDate.now()
        if (current != today) {
            today = current
            selectedKey = current.toString()
            monthKey = YearMonth.from(current).toString()
        }
        onPauseOrDispose { }
    }
    val month = YearMonth.parse(monthKey)
    val selected = LocalDate.parse(selectedKey)
    val session = data.sessionByDate[selectedKey]
    val done = session?.let { data.doneCount(it.id) } ?: 0
    var confirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    fun choose(type: SessionType, menuId: Long? = null) {
        val apply: () -> Unit = {
            app.scope.launch {
                val id = app.repository.setDayPlan(selectedKey, type, menuId)
                if (type != SessionType.REST) openWorkout(id, 0)
            }
        }
        val changing = session != null && (session.type != type || session.menuId != menuId)
        if (changing && done > 0) confirm = "這天已有 $done 組紀錄，改掉會刪除，確定？" to apply else apply()
    }

    Page("健身紀錄") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            SmallAction("‹", { monthKey = month.minusMonths(1).toString() }, description = "上個月")
            Text("${month.year} 年 ${month.monthValue} 月", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            SmallAction("›", { monthKey = month.plusMonths(1).toString() }, description = "下個月")
        }
        Row {
            "日一二三四五六".forEach {
                Text("$it", Modifier.weight(1f).padding(vertical = 4.dp), color = Palette.Faint, fontSize = 12.sp, textAlign = TextAlign.Center)
            }
        }
        monthGrid(month).chunked(7).forEach { week ->
            Row(Modifier.padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                week.forEach { day ->
                    val s = data.sessionByDate[day.toString()]
                    val color = s?.let { sessionColor(data, it) }
                    val shape = RoundedCornerShape(12.dp)
                    Column(
                        Modifier.weight(1f).aspectRatio(1f).alpha(if (YearMonth.from(day) == month) 1f else 0.3f).clip(shape)
                            .background(color?.copy(alpha = 0.2f) ?: Palette.Card)
                            .then(if (day == selected) Modifier.border(2.dp, Color.White, shape) else Modifier)
                            .clickable { selectedKey = day.toString() }.testTag("day-$day"),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        Text("${day.dayOfMonth}", fontSize = 14.sp, color = if (day == today) Palette.Accent else Palette.Text)
                        if (s != null) Text(sessionLabel(data, s), color = color!!, fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        Column(Modifier.padding(top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Palette.Card).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (selected == today) "今天" else formatDate(selectedKey), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                if (session != null) Text("  " + sessionLabel(data, session), color = sessionColor(data, session))
                Spacer(Modifier.weight(1f))
                if (session != null) {
                    SmallAction("清除", {
                        val apply: () -> Unit = { app.scope.launch { app.repository.clearDay(selectedKey) } }
                        if (done > 0) confirm = "這天的 $done 組紀錄會被刪除，確定？" to apply else apply()
                    })
                }
            }
            if (session != null && session.type != SessionType.REST) {
                BigButton(
                    (if (selected == today) "繼續訓練" else "查看紀錄") + if (done > 0) "（已完成 $done 組）" else "",
                    { openWorkout(session.id, 0) }, Modifier.fillMaxWidth(), fill = sessionColor(data, session), color = Color.Black,
                )
            }
            Text(if (session != null) "改成：" else "要做什麼？", color = Palette.Dim, fontSize = 14.sp, modifier = Modifier.padding(vertical = 8.dp))
            val options = data.activeMenus.map { Triple(it.name, hexColor(it.color)) { choose(SessionType.MENU, it.id) } } +
                Triple(FREE_LABEL, hexColor(FREE_COLOR)) { choose(SessionType.FREE) } +
                Triple("休息", hexColor(REST_COLOR)) { choose(SessionType.REST) }
            options.chunked(3).forEach { row ->
                Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (label, color, action) ->
                        BigButton(label, action, Modifier.weight(1f).testTag("choose-$label"), border = color, color = if (label == "休息") Palette.Dim else color)
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f).height(1.dp)) }
                }
            }
        }
    }
    confirm?.let { (text, action) -> ConfirmDialog(text, "確定", action) { confirm = null } }
}
