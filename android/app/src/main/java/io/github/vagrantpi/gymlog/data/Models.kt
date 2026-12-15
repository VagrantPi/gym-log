package io.github.vagrantpi.gymlog.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class SessionType { MENU, REST, FREE }

/** 重訓記重量×次數；有氧只記分鐘 */
enum class ExerciseKind { STRENGTH, CARDIO }

enum class EquipmentType(val label: String) {
    MACHINE("機械式"), DUMBBELL("啞鈴"), BARBELL("槓鈴"), BODYWEIGHT("徒手")
}

const val DEFAULT_TARGET_SETS = 4
const val DEFAULT_TARGET_REPS = 10
const val DEFAULT_REST_SECONDS = 60
const val DEFAULT_TARGET_MINUTES = 30
const val MIN_REST_SECONDS = 15
const val REST_ADJUST_STEP = 15
const val NEW_MENU_NAME = "新菜單"
const val FREE_LABEL = "自由訓練"
const val REST_COLOR = "#6b7280"
const val FREE_COLOR = "#d4d4d8"
val MENU_COLORS = listOf("#f97316", "#3b82f6", "#22c55e", "#a855f7", "#ec4899", "#eab308", "#14b8a6", "#ef4444")

/** 菜單是範本，只引用器材庫的器材；只能封存、不能刪除 */
@Entity(tableName = "menus")
data class Menu(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "sort_order") val order: Int,
    val color: String,
    val archived: Boolean = false,
    val exerciseIds: List<Long> = emptyList(),
)

@Entity(tableName = "exercises")
data class Exercise(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String = "",
    val archived: Boolean = false,
    /** filesDir/photos 底下的檔名 */
    val photo: String? = null,
    /** 舊網頁版的預設圖路徑；app 不用，只為了匯出時不遺失 */
    val defaultPhoto: String? = null,
    val targetSets: Int = DEFAULT_TARGET_SETS,
    val targetReps: Int = DEFAULT_TARGET_REPS,
    val note: String = "",
    val restSeconds: Int? = null,
    @ColumnInfo(defaultValue = "STRENGTH") val kind: ExerciseKind = ExerciseKind.STRENGTH,
    @ColumnInfo(defaultValue = "$DEFAULT_TARGET_MINUTES") val targetMinutes: Int = DEFAULT_TARGET_MINUTES,
) {
    val rest: Int get() = restSeconds ?: DEFAULT_REST_SECONDS
    val cardio: Boolean get() = kind == ExerciseKind.CARDIO
}

/** 某一天的安排，一天一筆。exerciseIds 是開始時從菜單存下來的清單，之後改菜單不影響 */
@Entity(tableName = "sessions", indices = [Index("date", unique = true)])
data class Session(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String,
    val type: SessionType,
    val menuId: Long? = null,
    val createdAt: Long,
    val exerciseIds: List<Long> = emptyList(),
    /** 從菜單以外加進來的器材，日曆顯示「上肢 +N」用 */
    val addedExerciseIds: List<Long> = emptyList(),
)

@Entity(tableName = "set_logs", indices = [Index("sessionId", "exerciseId"), Index("exerciseId")])
data class SetLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val exerciseId: Long,
    val setIndex: Int,
    val weight: Double,
    val reps: Int,
    val done: Boolean = false,
    val updatedAt: Long,
    val equipment: EquipmentType = EquipmentType.MACHINE,
    /** 有氧這一段的分鐘數；重訓是 0 */
    @ColumnInfo(defaultValue = "0") val minutes: Int = 0,
)

data class LastPerformance(val date: String, val top: SetLog, val sets: List<SetLog>) {
    val minutes: Int get() = sets.sumOf { it.minutes }
}
