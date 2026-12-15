package io.github.vagrantpi.gymlog.data

import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Update
import kotlinx.serialization.json.Json

class Converters {
    @TypeConverter fun idsToJson(ids: List<Long>): String = Json.encodeToString(ids)
    @TypeConverter fun jsonToIds(json: String): List<Long> = Json.decodeFromString(json)
}

@Dao
interface GymDao {
    @Query("SELECT * FROM menus ORDER BY sort_order, id") suspend fun menus(): List<Menu>
    @Query("SELECT * FROM exercises ORDER BY id") suspend fun exercises(): List<Exercise>
    @Query("SELECT * FROM sessions ORDER BY date") suspend fun sessions(): List<Session>
    @Query("SELECT * FROM set_logs ORDER BY id") suspend fun logs(): List<SetLog>

    @Query("SELECT * FROM set_logs WHERE id = :id") suspend fun log(id: Long): SetLog?

    @Insert suspend fun insert(menu: Menu): Long
    @Insert suspend fun insert(exercise: Exercise): Long
    @Insert suspend fun insert(session: Session): Long
    @Insert suspend fun insert(log: SetLog): Long
    @Insert suspend fun insertMenus(rows: List<Menu>)
    @Insert suspend fun insertExercises(rows: List<Exercise>)
    @Insert suspend fun insertSessions(rows: List<Session>)
    @Insert suspend fun insertLogs(rows: List<SetLog>)

    @Update suspend fun update(menu: Menu)
    @Update suspend fun update(exercise: Exercise)
    @Update suspend fun update(session: Session)
    @Update suspend fun update(log: SetLog)

    @Query("UPDATE exercises SET restSeconds = :seconds WHERE id = :id") suspend fun setRestSeconds(id: Long, seconds: Int)

    @Query("DELETE FROM set_logs WHERE id = :id") suspend fun deleteLog(id: Long)
    @Query("DELETE FROM set_logs WHERE sessionId = :sessionId") suspend fun deleteSessionLogs(sessionId: Long)
    @Query("DELETE FROM set_logs WHERE sessionId = :sessionId AND exerciseId = :exerciseId")
    suspend fun deleteExerciseLogs(sessionId: Long, exerciseId: Long)
    @Query("DELETE FROM sessions WHERE id = :id") suspend fun deleteSession(id: Long)

    @Query("DELETE FROM menus") suspend fun clearMenus()
    @Query("DELETE FROM exercises") suspend fun clearExercises()
    @Query("DELETE FROM sessions") suspend fun clearSessions()
    @Query("DELETE FROM set_logs") suspend fun clearLogs()
}

// 第 2 版：器材加上有氧類型與目標分鐘，紀錄加上分鐘；舊資料一律當重訓
@Database(
    entities = [Menu::class, Exercise::class, Session::class, SetLog::class], version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
@TypeConverters(Converters::class)
abstract class GymDatabase : RoomDatabase() {
    abstract fun dao(): GymDao
}
