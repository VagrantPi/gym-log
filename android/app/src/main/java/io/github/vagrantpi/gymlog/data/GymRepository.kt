package io.github.vagrantpi.gymlog.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** 所有資料規則都在這裡 */
class GymRepository(private val db: GymDatabase, private val now: () -> Long = System::currentTimeMillis) {
    private val dao = db.dao()

    // 連續打字會送出多次寫入，用 Mutex 確保照送出的順序執行
    private val writeLock = Mutex()
    private suspend fun <T> write(block: suspend (GymData) -> T): T =
        writeLock.withLock { db.withTransaction { block(load()) } }

    private suspend fun load() = GymData(dao.menus(), dao.exercises(), dao.sessions(), dao.logs())

    val data: Flow<GymData> =
        db.invalidationTracker.createFlow("menus", "exercises", "sessions", "set_logs").map { snapshot() }

    suspend fun snapshot(): GymData = db.withTransaction { load() }

    private suspend fun seed() {
        dao.insert(Menu(name = "上肢", order = 0, color = MENU_COLORS[0]))
        dao.insert(Menu(name = "下肢", order = 1, color = MENU_COLORS[1]))
    }

    suspend fun seedIfEmpty() = write { if (it.menus.isEmpty()) seed() }

    suspend fun replaceAll(data: GymData) = write {
        clear()
        dao.insertMenus(data.menus)
        dao.insertExercises(data.exercises)
        dao.insertSessions(data.sessions)
        dao.insertLogs(data.logs)
    }

    suspend fun reset() = write { clear(); seed() }

    private suspend fun clear() {
        dao.clearLogs(); dao.clearSessions(); dao.clearExercises(); dao.clearMenus()
    }

    // ── 器材庫 ──
    suspend fun createExercise(name: String = "", menuId: Long? = null): Long = write { d ->
        val id = dao.insert(Exercise(name = name))
        d.menu(menuId)?.let { dao.update(it.copy(exerciseIds = it.exerciseIds + id)) }
        id
    }

    /** 新增頁按「新增」時才建立，並放進勾選的菜單 */
    suspend fun addExercise(draft: Exercise, menuIds: List<Long>): Long = write { d ->
        val id = dao.insert(draft.copy(id = 0, name = draft.name.trim()))
        menuIds.mapNotNull { d.menu(it) }.forEach { dao.update(it.copy(exerciseIds = it.exerciseIds + id)) }
        id
    }

    suspend fun updateExercise(id: Long, change: (Exercise) -> Exercise) = write { d ->
        d.exercise(id)?.let { dao.update(change(it)) }
    }

    suspend fun setRestSeconds(id: Long, seconds: Int) = write { dao.setRestSeconds(id, seconds) }

    // ── 菜單 ──
    /** 排在最後；沒指定顏色時用 [GymData.nextMenuColor] */
    suspend fun createMenu(name: String = NEW_MENU_NAME, color: String? = null): Long = write { d ->
        dao.insert(Menu(name = name.trim(), order = (d.menus.maxOfOrNull { it.order } ?: -1) + 1, color = color ?: d.nextMenuColor()))
    }

    suspend fun updateMenu(id: Long, change: (Menu) -> Menu) = write { d -> d.menu(id)?.let { dao.update(change(it)) } }

    /** 和畫面上相鄰的（未封存）菜單交換順序 */
    suspend fun moveMenu(id: Long, delta: Int) = write { d ->
        val list = d.activeMenus
        val i = list.indexOfFirst { it.id == id }
        val other = list.getOrNull(i + delta)
        if (i >= 0 && other != null) {
            dao.update(list[i].copy(order = other.order))
            dao.update(other.copy(order = list[i].order))
        }
    }

    suspend fun setInMenu(menuId: Long, exerciseId: Long, included: Boolean) = updateMenu(menuId) {
        it.copy(exerciseIds = if (included) (it.exerciseIds + exerciseId).distinct() else it.exerciseIds - exerciseId)
    }

    suspend fun moveInMenu(menuId: Long, exerciseId: Long, delta: Int) = write { d ->
        d.menu(menuId)?.let { m ->
            dao.update(m.copy(exerciseIds = m.exerciseIds.moved(exerciseId, delta) { d.exercise(it)?.archived == false }))
        }
    }

    // ── 某一天 ──
    /** 換成別的安排時，當天已有的組數紀錄會清掉；呼叫前畫面要先確認 */
    suspend fun setDayPlan(date: String, type: SessionType, menuId: Long? = null): Long = write { d ->
        val existing = d.sessionByDate[date]
        if (existing != null && existing.type == type && existing.menuId == menuId) return@write existing.id
        val ids = d.menu(menuId)?.let { m -> d.menuExercises(m).map { it.id } }.orEmpty()
        if (existing == null) {
            dao.insert(Session(date = date, type = type, menuId = menuId, createdAt = now(), exerciseIds = ids))
        } else {
            dao.deleteSessionLogs(existing.id)
            dao.update(existing.copy(type = type, menuId = menuId, exerciseIds = ids, addedExerciseIds = emptyList()))
            existing.id
        }
    }

    suspend fun clearDay(date: String) = write { d ->
        d.sessionByDate[date]?.let { dao.deleteSessionLogs(it.id); dao.deleteSession(it.id) }
    }

    suspend fun addToSession(sessionId: Long, exerciseId: Long, alsoAddToMenu: Boolean = false) = write { d ->
        val s = d.session(sessionId) ?: return@write
        if (exerciseId in s.exerciseIds) return@write
        val menu = d.menu(s.menuId)
        val inMenu = menu != null && exerciseId in menu.exerciseIds
        dao.update(
            s.copy(
                exerciseIds = s.exerciseIds + exerciseId,
                addedExerciseIds = if (inMenu) s.addedExerciseIds else s.addedExerciseIds + exerciseId,
            ),
        )
        if (alsoAddToMenu && menu != null && !inMenu) dao.update(menu.copy(exerciseIds = menu.exerciseIds + exerciseId))
    }

    /** 今天已有完成的組就不移出，回傳是否成功 */
    suspend fun removeFromSession(sessionId: Long, exerciseId: Long): Boolean = write { d ->
        val s = d.session(sessionId)
        if (s == null || d.sets(sessionId, exerciseId).any { it.done }) return@write false
        dao.deleteExerciseLogs(sessionId, exerciseId)
        dao.update(s.copy(exerciseIds = s.exerciseIds - exerciseId, addedExerciseIds = s.addedExerciseIds - exerciseId))
        true
    }

    suspend fun moveInSession(sessionId: Long, exerciseId: Long, delta: Int) = write { d ->
        d.session(sessionId)?.let { dao.update(it.copy(exerciseIds = it.exerciseIds.moved(exerciseId, delta))) }
    }

    // ── 組 ──
    /** 第一次進到器材時建立第 1 組，帶入上次機械式的第 1 組；有氧帶入上次第 1 段的分鐘，沒有就用目標分鐘 */
    suspend fun ensureFirstSet(sessionId: Long, exerciseId: Long) = write { d ->
        val e = d.exercise(exerciseId)
        if (e == null || d.session(sessionId) == null || d.sets(sessionId, exerciseId).isNotEmpty()) return@write
        val prev = d.lastPerformance(exerciseId, sessionId, EquipmentType.MACHINE)?.sets?.first()
        dao.insert(
            if (e.cardio) {
                SetLog(
                    sessionId = sessionId, exerciseId = exerciseId, setIndex = 0, weight = 0.0, reps = 0,
                    minutes = prev?.minutes?.takeIf { it > 0 } ?: e.targetMinutes, updatedAt = now(),
                )
            } else {
                SetLog(
                    sessionId = sessionId, exerciseId = exerciseId, setIndex = 0,
                    weight = prev?.weight ?: 0.0, reps = prev?.reps ?: e.targetReps, updatedAt = now(),
                )
            },
        )
    }

    /** 沿用最後一組的重量、次數、種類（有氧是分鐘）；還有沒打勾的組時不加 */
    suspend fun addSet(sessionId: Long, exerciseId: Long) = write { d ->
        val sets = d.sets(sessionId, exerciseId)
        val prev = sets.lastOrNull() ?: return@write
        if (sets.all { it.done }) dao.insert(prev.copy(id = 0, setIndex = prev.setIndex + 1, done = false, updatedAt = now()))
    }

    suspend fun updateSet(id: Long, change: (SetLog) -> SetLog) = write {
        dao.log(id)?.let { dao.update(change(it).copy(updatedAt = now())) }
    }

    suspend fun removeSet(id: Long) = write { dao.deleteLog(id) }

    /** 換種類並重新帶入：本場同種類最後一組 → 上一場同種類第 1 組 → 0 kg、次數不變 */
    suspend fun changeEquipment(id: Long, equipment: EquipmentType) = write { d ->
        val log = dao.log(id) ?: return@write
        if (log.equipment == equipment) return@write
        val prev = d.sets(log.sessionId, log.exerciseId).lastOrNull { it.id != id && it.equipment == equipment }
            ?: d.lastPerformance(log.exerciseId, log.sessionId, equipment)?.sets?.first()
        dao.update(
            log.copy(equipment = equipment, weight = prev?.weight ?: 0.0, reps = prev?.reps ?: log.reps, updatedAt = now()),
        )
    }
}
