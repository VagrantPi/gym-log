package io.github.vagrantpi.gymlog.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.vagrantpi.gymlog.GymApp
import io.github.vagrantpi.gymlog.R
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

/** 日曆格子裡放得下的短標籤（全形字算 2 格），不用刪節號；完整名稱在下方面板 */
fun sessionShortLabel(data: GymData, s: Session): String {
    val added = if (s.type == SessionType.MENU && s.addedExerciseIds.isNotEmpty()) "+${s.addedExerciseIds.size}" else ""
    val name = sessionLabel(data, s).substringBefore(" +")
    fun width(c: Char) = if (c.code < 0x2E80) 1 else 2
    // 整個名稱放得下就全放，放不下只留前 4 格（兩個中文字），不切在奇怪的地方
    var room = if (added.isEmpty() && name.sumOf(::width) <= 6) 6 else 4
    return name.takeWhile { c -> room -= width(c); room >= 0 } + added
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
    var info by remember { mutableStateOf<String?>(null) }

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

    val colors = MaterialTheme.colorScheme
    Page("健身紀錄") {
        // 排了訓練的日子裡，有完成至少一組的才算訓練日
        val (counted, skipped) = data.sessionByDate.values
            .filter { it.type != SessionType.REST && YearMonth.from(LocalDate.parse(it.date)) == month }
            .sortedBy { it.date }.partition { data.doneCount(it.id) > 0 }
        val trained = counted.size
        Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.Bottom) {
                Text("${month.monthValue}".padStart(2, '0'), style = numeral(72.sp))
                Column(Modifier.padding(start = 8.dp, bottom = 8.dp)) {
                    Text("月", style = MaterialTheme.typography.titleMedium)
                    Text("${month.year}", style = mono(13.sp), color = colors.onSurfaceVariant)
                }
            }
            Spacer(Modifier.width(4.dp))
            IconAction(R.drawable.ic_back, "上個月", { monthKey = month.minusMonths(1).toString() })
            IconAction(R.drawable.ic_forward, "下個月", { monthKey = month.plusMonths(1).toString() })
            Spacer(Modifier.weight(1f))
            Column(
                horizontalAlignment = Alignment.End,
                modifier = Modifier.clip(MaterialTheme.shapes.medium).clickable(onClickLabel = "看怎麼算") {
                    info = "有完成至少一組（或一段有氧）的日子才算訓練日，這個月有 $trained 天。" +
                        if (skipped.isEmpty()) "" else "\n\n排了訓練但還沒有完成紀錄：" + skipped.joinToString("、") { formatDate(it.date) } +
                            "\n進去按「完成這組／這段」就會算進來。"
                }.padding(horizontal = 4.dp),
            ) {
                Text("$trained", style = numeral(40.sp), color = if (trained > 0) colors.primary else colors.onSurfaceVariant)
                Text(if (month == YearMonth.from(today)) "本月訓練天數" else "當月訓練天數", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            }
        }
        if (month != YearMonth.from(today)) {
            SmallAction("回到本月", { monthKey = YearMonth.from(today).toString(); selectedKey = today.toString() })
        }
        Row {
            "日一二三四五六".forEach {
                Text("$it", Modifier.weight(1f).padding(vertical = 6.dp), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
            }
        }
        monthGrid(month).chunked(7).forEach { week ->
            Row(Modifier.padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                week.forEach { day ->
                    val s = data.sessionByDate[day.toString()]
                    val color = s?.let { sessionColor(data, it) }
                    val inMonth = YearMonth.from(day) == month
                    val isSelected = day == selected
                    val isToday = day == today
                    val future = day.isAfter(today)
                    Surface(
                        { selectedKey = day.toString() },
                        Modifier.weight(1f).aspectRatio(0.82f).testTag("day-$day"),
                        shape = MaterialTheme.shapes.medium,
                        color = when {
                            isSelected -> colors.primaryContainer
                            s != null && inMonth -> colors.surfaceContainerHigh
                            else -> colors.surface
                        },
                        border = when {
                            isToday && !isSelected -> BorderStroke(1.5.dp, colors.primary)
                            else -> null
                        },
                    ) {
                        Column(Modifier.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                "${day.dayOfMonth}", style = mono(15.sp, if (isToday || isSelected) 700 else 500),
                                color = when {
                                    isSelected -> colors.onPrimaryContainer
                                    !inMonth || future -> colors.outline
                                    isToday -> colors.primary
                                    else -> colors.onSurface
                                },
                            )
                            if (s != null) {
                                Text(
                                    sessionShortLabel(data, s), style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
                                    color = if (isSelected) colors.onPrimaryContainer else colors.onSurfaceVariant, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip,
                                )
                                Box(Modifier.fillMaxWidth(0.6f).height(4.dp).clip(CircleShape).background(color!!))
                            }
                        }
                    }
                }
            }
        }

        Surface(Modifier.padding(top = 16.dp).fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, color = colors.surfaceContainer) {
            Column(Modifier.padding(20.dp), Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (selected == today) "今天" else formatDate(selectedKey), style = MaterialTheme.typography.headlineMedium)
                        Text(WEEKDAYS[selected.dayOfWeek.value % 7], style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                    }
                    if (session != null) {
                        Tag(sessionLabel(data, session), sessionColor(data, session))
                        SmallAction("清除", neutral = true, onClick = {
                            val apply: () -> Unit = { app.scope.launch { app.repository.clearDay(selectedKey) } }
                            if (done > 0) confirm = "這天的 $done 組紀錄會被刪除，確定？" to apply else apply()
                        })
                    }
                }
                if (session != null && session.type != SessionType.REST) {
                    BigButton(
                        (if (selected == today) "繼續訓練" else "查看紀錄") + if (done > 0) "（已完成 $done 組）" else "",
                        { openWorkout(session.id, 0) }, Modifier.fillMaxWidth(), Emphasis.Primary, R.drawable.ic_forward,
                    )
                }
                Text(if (session != null) "改成" else "要做什麼？", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                val options = data.activeMenus.map { Triple(it.name, hexColor(it.color)) { choose(SessionType.MENU, it.id) } } +
                    Triple(FREE_LABEL, hexColor(FREE_COLOR)) { choose(SessionType.FREE) } +
                    Triple("休息", hexColor(REST_COLOR)) { choose(SessionType.REST) }
                options.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (label, color, action) -> Choice(label, color, action, Modifier.weight(1f).testTag("choose-$label")) }
                        repeat(2 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
    confirm?.let { (text, action) -> ConfirmDialog(text, "確定", action) { confirm = null } }
    info?.let { InfoDialog(it) { info = null } }
}

private val WEEKDAYS = listOf("週日", "週一", "週二", "週三", "週四", "週五", "週六")

@Composable
private fun Choice(label: String, color: Color, onClick: () -> Unit, modifier: Modifier) = Surface(
    onClick, modifier.heightIn(min = 56.dp), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh,
) {
    Row(Modifier.padding(horizontal = 14.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Box(Modifier.size(width = 4.dp, height = 24.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
