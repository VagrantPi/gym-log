package io.github.vagrantpi.gymlog

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.vagrantpi.gymlog.data.EquipmentType.BODYWEIGHT
import io.github.vagrantpi.gymlog.data.EquipmentType.DUMBBELL
import io.github.vagrantpi.gymlog.data.EquipmentType.MACHINE
import io.github.vagrantpi.gymlog.data.ExerciseKind
import io.github.vagrantpi.gymlog.data.GymDatabase
import io.github.vagrantpi.gymlog.data.GymRepository
import io.github.vagrantpi.gymlog.data.SessionType
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RepositoryTest {
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), GymDatabase::class.java).build()
    private val repo = GymRepository(db)
    private var upper = 0L
    private var lower = 0L

    @Before fun seed() = runBlocking {
        repo.seedIfEmpty(); repo.seedIfEmpty()
        val menus = repo.snapshot().menus
        assertEquals(listOf("上肢", "下肢"), menus.map { it.name })
        upper = menus[0].id; lower = menus[1].id
    }

    @After fun close() = db.close()

    private suspend fun doSets(session: Long, exercise: Long, vararg weights: Double) {
        repo.ensureFirstSet(session, exercise)
        weights.forEachIndexed { i, w ->
            if (i > 0) repo.addSet(session, exercise)
            repo.updateSet(open(session, exercise).id) { it.copy(weight = w, done = true) }
        }
    }
    private suspend fun open(session: Long, exercise: Long) = repo.snapshot().sets(session, exercise).single { !it.done }
    private suspend fun names(menu: Long) = repo.snapshot().let { d -> d.menuExercises(d.menu(menu)!!).map { it.name } }

    @Test fun `一天一筆，換安排會清掉組數，同一份不會`() = runBlocking {
        val e = repo.createExercise("胸推", upper)
        val s = repo.setDayPlan("2026-11-05", SessionType.MENU, upper)
        doSets(s, e, 40.0)
        assertEquals(s, repo.setDayPlan("2026-11-05", SessionType.MENU, upper))
        assertEquals(1, repo.snapshot().logs.size)
        assertEquals(s, repo.setDayPlan("2026-11-05", SessionType.REST))
        assertEquals(0, repo.snapshot().logs.size)
        repo.clearDay("2026-11-05")
        assertTrue(repo.snapshot().sessions.isEmpty())
    }

    @Test fun `第一組帶入上次第一組，加一組沿用最後一組，還有未完成的組時不加`() = runBlocking {
        val e = repo.createExercise("胸推", upper)
        val s1 = repo.setDayPlan("2026-11-01", SessionType.MENU, upper)
        doSets(s1, e, 30.0, 35.0)
        val s2 = repo.setDayPlan("2026-11-03", SessionType.MENU, upper)
        repo.ensureFirstSet(s2, e); repo.ensureFirstSet(s2, e)
        repo.addSet(s2, e)
        val first = open(s2, e)
        assertEquals(30.0 to 10, first.weight to first.reps)
        repo.updateSet(first.id) { it.copy(weight = 50.5, reps = 8, done = true) }
        repo.addSet(s2, e)
        assertEquals(Triple(1, 50.5, 8), open(s2, e).let { Triple(it.setIndex, it.weight, it.reps) })
        val d = repo.snapshot()
        assertEquals("2026-11-03", d.lastPerformance(e)!!.date)
        assertEquals(35.0, d.lastPerformance(e, s2)!!.top.weight, 0.0)
    }

    @Test fun `新增器材按下新增才建立，放進勾選的菜單；新菜單用指定的名稱和顏色`() = runBlocking {
        val e = repo.addExercise(io.github.vagrantpi.gymlog.data.Exercise(name = " 深蹲 ", targetSets = 5), listOf(lower, 999))
        val d = repo.snapshot()
        assertEquals("深蹲" to 5, d.exercise(e)!!.let { it.name to it.targetSets })
        assertEquals(listOf("深蹲"), names(lower))
        assertTrue(names(upper).isEmpty())
        val m = repo.createMenu("有氧", "#22c55e")
        assertEquals("有氧" to "#22c55e", repo.snapshot().menu(m)!!.let { it.name to it.color })
    }

    @Test fun `破紀錄只算比以前重的那組，第一次不算；總結算出組數、總重量、有氧分鐘`() = runBlocking {
        val press = repo.createExercise("胸推", upper)
        val run = repo.createExercise("跑步機", upper)
        repo.updateExercise(run) { it.copy(kind = ExerciseKind.CARDIO) }
        val s1 = repo.setDayPlan("2026-11-01", SessionType.MENU, upper)
        doSets(s1, press, 40.0, 45.0)
        repo.ensureFirstSet(s1, run)
        repo.updateSet(open(s1, run).id) { it.copy(minutes = 20, done = true) }
        assertNull("第一次做不算破紀錄", repo.snapshot().recordSet(s1, press))

        val s2 = repo.setDayPlan("2026-11-03", SessionType.MENU, upper)
        doSets(s2, press, 45.0, 47.5, 47.5)
        repo.ensureFirstSet(s2, run)
        repo.updateSet(open(s2, run).id) { it.copy(minutes = 25, done = true) }
        val d = repo.snapshot()
        assertEquals("最重的那組，同重取先做的", 1, d.recordSet(s2, press)!!.setIndex)
        assertEquals(25, d.recordSet(s2, run)!!.minutes)
        assertNull("之後的日子破紀錄不影響以前", d.recordSet(s1, press))
        val sum = d.summary(d.session(s2)!!)
        assertEquals(listOf(2, 2, 3, 25, 2), listOf(sum.exercisesDone, sum.exercisesTotal, sum.sets, sum.minutes, sum.records))
        assertEquals((45.0 + 47.5 + 47.5) * 10, sum.volume, 0.001)
        assertEquals(s1, d.previousOfMenu(d.session(s2)!!)!!.id)
    }

    @Test fun `有氧第一段帶入上次第一段的分鐘，沒有紀錄用目標分鐘，加一段沿用分鐘`() = runBlocking {
        val e = repo.createExercise("跑步機", lower)
        repo.updateExercise(e) { it.copy(kind = ExerciseKind.CARDIO, targetMinutes = 25) }
        val s1 = repo.setDayPlan("2026-11-01", SessionType.MENU, lower)
        repo.ensureFirstSet(s1, e)
        assertEquals(Triple(0.0, 0, 25), open(s1, e).let { Triple(it.weight, it.reps, it.minutes) })
        repo.updateSet(open(s1, e).id) { it.copy(minutes = 20, done = true) }
        repo.addSet(s1, e)
        repo.updateSet(open(s1, e).id) { it.copy(minutes = 10, done = true) }
        assertEquals(30, repo.snapshot().lastPerformance(e)!!.minutes)

        val s2 = repo.setDayPlan("2026-11-03", SessionType.MENU, lower)
        repo.ensureFirstSet(s2, e)
        assertEquals(20, open(s2, e).minutes)
    }

    @Test fun `上次重量依種類分開，切換種類依本場、上一場、0 帶入`() = runBlocking {
        val e = repo.createExercise("胸推", upper)
        val s1 = repo.setDayPlan("2026-11-01", SessionType.MENU, upper)
        repo.ensureFirstSet(s1, e)
        repo.changeEquipment(open(s1, e).id, DUMBBELL)
        repo.updateSet(open(s1, e).id) { it.copy(weight = 12.0, reps = 8, done = true) }
        val s2 = repo.setDayPlan("2026-11-03", SessionType.MENU, upper)
        repo.ensureFirstSet(s2, e)
        assertEquals(MACHINE to 0.0, open(s2, e).let { it.equipment to it.weight })
        repo.changeEquipment(open(s2, e).id, DUMBBELL)
        assertEquals(12.0 to 8, open(s2, e).let { it.weight to it.reps })
        repo.updateSet(open(s2, e).id) { it.copy(weight = 16.0, done = true) }
        repo.addSet(s2, e)
        assertEquals(DUMBBELL, open(s2, e).equipment)
        repo.changeEquipment(open(s2, e).id, BODYWEIGHT)
        assertEquals(0.0 to 8, open(s2, e).let { it.weight to it.reps })
        repo.changeEquipment(open(s2, e).id, DUMBBELL)
        assertEquals(16.0, open(s2, e).weight, 0.0)
        assertNull(repo.snapshot().lastPerformance(e, equipment = MACHINE))
    }

    @Test fun `今天的清單獨立於菜單，加器材記為加N，有完成組的不能移出`() = runBlocking {
        val a = repo.createExercise("A", upper)
        val squat = repo.createExercise("深蹲", lower)
        val extra = repo.createExercise("臨時")
        val s = repo.setDayPlan("2026-11-05", SessionType.MENU, upper)
        repo.addToSession(s, squat); repo.addToSession(s, squat)
        repo.addToSession(s, extra, alsoAddToMenu = true)
        repo.moveInSession(s, extra, -1)
        repo.setInMenu(upper, a, false)
        var session = repo.snapshot().session(s)!!
        assertEquals(listOf(a, extra, squat), session.exerciseIds)
        assertEquals(listOf(squat, extra), session.addedExerciseIds)
        assertEquals(listOf("臨時"), names(upper))
        doSets(s, squat, 60.0)
        assertFalse(repo.removeFromSession(s, squat))
        repo.ensureFirstSet(s, a)
        assertTrue(repo.removeFromSession(s, a))
        session = repo.snapshot().session(s)!!
        assertEquals(listOf(extra, squat), session.exerciseIds)
        assertTrue(repo.snapshot().sets(s, a).isEmpty())
    }

    @Test fun `器材跨菜單共用紀錄，封存後看不到但紀錄還在，排序跳過看不到的`() = runBlocking {
        val a = repo.createExercise("A", upper)
        val hidden = repo.createExercise("隱", upper)
        val c = repo.createExercise("C", upper)
        repo.setInMenu(lower, hidden, true)
        val s = repo.setDayPlan("2026-11-01", SessionType.MENU, upper)
        doSets(s, hidden, 80.0)
        val s2 = repo.setDayPlan("2026-11-02", SessionType.MENU, lower)
        repo.ensureFirstSet(s2, hidden)
        assertEquals(80.0, open(s2, hidden).weight, 0.0)
        repo.updateExercise(hidden) { it.copy(archived = true) }
        repo.moveInMenu(upper, c, -1)
        assertEquals(listOf("C", "A"), names(upper))
        assertTrue(hidden in repo.snapshot().let { d -> d.sessionExercises(d.session(s)!!) }.map { it.id })
        assertEquals(listOf("隱"), repo.snapshot().library(archived = true).map { it.name })
        repo.updateExercise(hidden) { it.copy(archived = false) }
        assertEquals(listOf("C", "隱", "A"), names(upper))
        assertTrue(a > 0)
    }

    @Test fun `新菜單排最後並挑沒用過的顏色，封存後排序跳過它`() = runBlocking {
        val core = repo.createMenu()
        assertEquals("#22c55e", repo.snapshot().menu(core)!!.color)
        repo.updateMenu(lower) { it.copy(archived = true) }
        repo.moveMenu(core, -1)
        assertEquals(listOf("新菜單", "上肢"), repo.snapshot().activeMenus.map { it.name })
        repo.updateMenu(lower) { it.copy(archived = false) }
        assertEquals(3, repo.snapshot().activeMenus.size)
    }

    @Test fun `連續寫入照送出順序生效`() = runBlocking {
        val e = repo.createExercise("A", upper)
        val s = repo.setDayPlan("2026-11-05", SessionType.MENU, upper)
        repo.ensureFirstSet(s, e)
        val id = open(s, e).id
        (1..50).map { w -> launch { repo.updateSet(id) { it.copy(weight = w.toDouble()) } } }.forEach { it.join() }
        assertEquals(50.0, open(s, e).weight, 0.0)
    }
}
