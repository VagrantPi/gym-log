package io.github.vagrantpi.gymlog

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.vagrantpi.gymlog.backup.BackupException
import io.github.vagrantpi.gymlog.data.EquipmentType
import io.github.vagrantpi.gymlog.data.ExerciseKind
import io.github.vagrantpi.gymlog.data.SessionType
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupTest {
    private val app = ApplicationProvider.getApplicationContext<GymApp>()
    private val pwa = javaClass.getResource("/pwa-backup.json")!!.readText()

    @Test fun `匯入 PWA 實際匯出的備份，再匯出匯入內容不變`() = runBlocking {
        val summary = app.backup.import(pwa)
        assertEquals(listOf(2, 3, 1), listOf(summary.menus, summary.exercises, summary.days))
        val d = app.repository.snapshot()
        val chest = d.exercises.first { it.name == "胸推機" }
        assertEquals("座椅 3" to 90, chest.note to chest.rest)
        val photo = app.photos.file(chest.photo!!).readBytes()
        assertArrayEquals(byteArrayOf(0xFF.toByte(), 0xD8.toByte()), photo.copyOf(2))
        assertEquals(listOf(3L), d.sessions.single().addedExerciseIds)
        assertEquals(listOf(42.5 to EquipmentType.MACHINE, 14.0 to EquipmentType.DUMBBELL), d.sets(1, chest.id).map { it.weight to it.equipment })

        val exported = app.backup.export()
        assertFalse("PWA 不接受 null", exported.contains(":null"))
        // 給 PWA 反向匯入驗證用
        File("build/native-backup.json").writeText(exported)
        app.backup.import(exported)
        val again = app.repository.snapshot()
        assertEquals(d.copy(exercises = d.exercises.map { it.copy(photo = null) }), again.copy(exercises = again.exercises.map { it.copy(photo = null) }))
        assertArrayEquals(photo, app.photos.file(again.exercise(chest.id)!!.photo!!).readBytes())
        assertEquals("舊照片要清掉", 1, app.photos.all().size)
    }

    @Test fun `舊備份沒有清單、種類、休息秒也能匯入，小數次數四捨五入`() = runBlocking {
        app.backup.import(
            """{"version":1,"exportedAt":1,"menus":[{"id":1,"name":"上肢","order":0,"color":"#f97316"}],
            "exercises":[{"id":1,"menuId":1,"order":1,"name":"B","targetSets":3,"targetReps":10},{"id":2,"menuId":1,"order":0,"name":"A","targetSets":3,"targetReps":10},
              {"id":3,"menuId":9,"order":0,"name":"C","targetSets":3,"targetReps":10}],
            "sessions":[{"id":1,"date":"2026-11-01","type":"MENU","menuId":1,"createdAt":0},{"id":2,"date":"2026-11-02","type":"REST","createdAt":0}],
            "setLogs":[{"id":1,"sessionId":1,"exerciseId":3,"setIndex":0,"weight":50,"reps":7.5,"done":true,"updatedAt":0}]}""",
        )
        val d = app.repository.snapshot()
        assertEquals(listOf(2L, 1L), d.menus.single().exerciseIds)
        assertEquals(listOf(2L, 1L, 3L), d.session(1)!!.exerciseIds)
        assertEquals(SessionType.REST to emptyList<Long>(), d.session(2)!!.let { it.type to it.exerciseIds })
        assertEquals(EquipmentType.MACHINE to 8, d.logs.single().let { it.equipment to it.reps })
        assertEquals(60, d.exercise(1)!!.rest)
    }

    @Test fun `有氧器材與分鐘匯出再匯入不變，重訓不多輸出欄位`() = runBlocking {
        app.backup.import(pwa)
        val chest = app.repository.snapshot().exercises.first { it.name == "胸推機" }
        val run = app.repository.createExercise("跑步機")
        app.repository.updateExercise(run) { it.copy(kind = ExerciseKind.CARDIO, targetMinutes = 40) }
        val s = app.repository.setDayPlan("2026-12-01", SessionType.FREE)
        app.repository.addToSession(s, run)
        app.repository.ensureFirstSet(s, run)
        val before = app.repository.snapshot()

        val exported = app.backup.export()
        assertEquals("只有有氧器材輸出 kind", 1, Regex("\"kind\"").findAll(exported).count())
        assertEquals("只有有氧紀錄輸出 minutes", 1, Regex("\"minutes\"").findAll(exported).count())
        app.backup.import(exported)
        val after = app.repository.snapshot()
        assertEquals(before.copy(exercises = before.exercises.map { it.copy(photo = null) }), after.copy(exercises = after.exercises.map { it.copy(photo = null) }))
        assertEquals(ExerciseKind.STRENGTH, after.exercise(chest.id)!!.kind)
        assertEquals(ExerciseKind.CARDIO to 40, after.exercise(run)!!.let { it.kind to it.targetMinutes })
        assertEquals(40, after.sets(s, run).single().minutes)
    }

    @Test fun `壞檔不動原資料`() {
        runBlocking { app.backup.import(pwa) }
        val before = runBlocking { app.repository.snapshot() }
        val bad = listOf(
            "不是 json", "{}", pwa.replace("\"version\":1", "\"version\":2"), pwa.replace("base64,/9j/", "base64,!!!!"),
            pwa.replace("\"exerciseIds\":[1,2,3]", "\"exerciseIds\":\"x\""), pwa.replace(Regex("\"date\":\"[^\"]+\""), "\"date\":\"昨天\""),
        )
        bad.forEach { text ->
            assertTrue(text != pwa)
            assertThrows(BackupException::class.java) { runBlocking { app.backup.import(text) } }
        }
        assertEquals(before, runBlocking { app.repository.snapshot() })
        assertEquals(before.exercises.mapNotNull { it.photo }, app.photos.all())
    }
}
