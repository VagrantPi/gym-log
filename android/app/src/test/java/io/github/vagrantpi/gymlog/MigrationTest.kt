package io.github.vagrantpi.gymlog

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.vagrantpi.gymlog.data.DEFAULT_TARGET_MINUTES
import io.github.vagrantpi.gymlog.data.ExerciseKind
import io.github.vagrantpi.gymlog.data.GymDatabase
import io.github.vagrantpi.gymlog.data.GymRepository
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @Test fun `第 1 版資料升級後全部當重訓，紀錄不變`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<GymApp>()
        val path = context.getDatabasePath("migration-test.db").apply { parentFile?.mkdirs(); delete() }
        // 照第 1 版匯出的 schema 建出舊的資料庫
        val schema = Json.parseToJsonElement(File("schemas/${GymDatabase::class.qualifiedName}/1.json").readText()).jsonObject["database"]!!.jsonObject
        SQLiteDatabase.openOrCreateDatabase(path, null).use { db ->
            schema["entities"]!!.jsonArray.forEach { e ->
                val table = e.jsonObject["tableName"]!!.jsonPrimitive.content
                db.execSQL(e.jsonObject["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                e.jsonObject["indices"]?.jsonArray?.forEach { db.execSQL(it.jsonObject["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", table)) }
            }
            schema["setupQueries"]!!.jsonArray.forEach { db.execSQL(it.jsonPrimitive.content) }
            db.execSQL("INSERT INTO exercises (id, name, archived, targetSets, targetReps, note) VALUES (1, '胸推', 0, 4, 10, '')")
            db.execSQL("INSERT INTO sessions (id, date, type, createdAt, exerciseIds, addedExerciseIds) VALUES (1, '2026-12-01', 'FREE', 0, '[1]', '[]')")
            db.execSQL("INSERT INTO set_logs (sessionId, exerciseId, setIndex, weight, reps, done, updatedAt, equipment) VALUES (1, 1, 0, 40.0, 8, 1, 0, 'MACHINE')")
            db.version = 1
        }

        val room = Room.databaseBuilder(context, GymDatabase::class.java, path.absolutePath).build()
        val d = GymRepository(room).snapshot()
        room.close()
        assertEquals(ExerciseKind.STRENGTH to DEFAULT_TARGET_MINUTES, d.exercise(1)!!.let { it.kind to it.targetMinutes })
        assertEquals(listOf(Triple(40.0, 8, 0)), d.logs.map { Triple(it.weight, it.reps, it.minutes) })
    }
}
