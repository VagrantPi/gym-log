package io.github.vagrantpi.gymlog.data

import java.text.Collator
import java.util.Locale

/** 整個資料庫在某個時間點的內容。個人紀錄量很小，畫面直接從這裡推算 */
data class GymData(
    val menus: List<Menu> = emptyList(),
    val exercises: List<Exercise> = emptyList(),
    val sessions: List<Session> = emptyList(),
    val logs: List<SetLog> = emptyList(),
) {
    private val exerciseById = exercises.associateBy { it.id }
    private val logsByExercise = logs.groupBy { it.exerciseId }
    private val logsBySession = logs.groupBy { it.sessionId }
    private val sessionById = sessions.associateBy { it.id }
    val sessionByDate = sessions.associateBy { it.date }

    val activeMenus get() = menus.filter { !it.archived }
    val archivedMenus get() = menus.filter { it.archived }

    /** 色盤中還沒被未封存菜單用掉的第一個 */
    fun nextMenuColor(): String = activeMenus.map { it.color }.let { used -> MENU_COLORS.firstOrNull { it !in used } ?: MENU_COLORS.first() }

    fun menu(id: Long?) = menus.find { it.id == id }
    fun exercise(id: Long) = exerciseById[id]
    fun session(id: Long) = sessionById[id]

    fun library(archived: Boolean): List<Exercise> {
        val collator = Collator.getInstance(Locale.TRADITIONAL_CHINESE)
        return exercises.filter { it.archived == archived }.sortedWith { a, b -> collator.compare(a.name, b.name) }
    }

    /** 菜單裡看得到的器材（不含已封存的） */
    fun menuExercises(menu: Menu) = menu.exerciseIds.mapNotNull { exerciseById[it] }.filter { !it.archived }

    /** 某天的器材（含已封存的，過去紀錄要看得到） */
    fun sessionExercises(session: Session) = session.exerciseIds.mapNotNull { exerciseById[it] }

    fun menusUsing(exerciseId: Long) = menus.filter { exerciseId in it.exerciseIds }

    fun sets(sessionId: Long, exerciseId: Long) =
        logsBySession[sessionId].orEmpty().filter { it.exerciseId == exerciseId }.sortedBy { it.setIndex }

    fun doneCount(sessionId: Long) = logsBySession[sessionId].orEmpty().count { it.done }

    /** 最近一次有完成的紀錄（排除指定那天）；給 equipment 時只看該種類 */
    fun lastPerformance(exerciseId: Long, excludeSessionId: Long? = null, equipment: EquipmentType? = null): LastPerformance? {
        val candidates = logsByExercise[exerciseId].orEmpty().filter {
            it.done && it.sessionId != excludeSessionId && it.sessionId in sessionById && (equipment == null || it.equipment == equipment)
        }
        val latest = candidates.map { sessionById.getValue(it.sessionId) }.maxByOrNull { it.date } ?: return null
        val sets = candidates.filter { it.sessionId == latest.id }.sortedBy { it.setIndex }
        return LastPerformance(latest.date, sets.maxBy { it.weight }, sets)
    }
}

/** 把 id 和前一個（-1）或後一個（+1）看得到的項目交換位置 */
fun List<Long>.moved(id: Long, delta: Int, visible: (Long) -> Boolean = { true }): List<Long> {
    val i = indexOf(id)
    if (i < 0) return this
    var j = i + delta
    while (j in indices && !visible(this[j])) j += delta
    if (j !in indices) return this
    return toMutableList().also { it[i] = this[j]; it[j] = id }
}
