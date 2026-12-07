package io.github.vagrantpi.gymlog.backup

import io.github.vagrantpi.gymlog.data.EquipmentType
import io.github.vagrantpi.gymlog.data.SessionType
import kotlinx.serialization.Serializable

/** 與 PWA 的 src/lib/backup.ts version 1 相同；PWA 不接受 null，所以沒有值的欄位不輸出 */
const val BACKUP_VERSION = 1

@Serializable
data class BackupFile(
    val version: Int,
    val exportedAt: Double,
    val menus: List<BackupMenu>,
    val exercises: List<BackupExercise>,
    val sessions: List<BackupSession>,
    val setLogs: List<BackupSetLog>,
)

@Serializable
data class BackupMenu(
    val id: Long, val name: String, val order: Int, val color: String,
    val archived: Boolean? = null, val exerciseIds: List<Long>? = null,
)

/** menuId、order 是 PWA 舊版欄位，只用來轉換舊備份 */
@Serializable
data class BackupExercise(
    val id: Long, val menuId: Long? = null, val order: Int? = null, val name: String, val archived: Boolean? = null,
    val photo: String? = null, val defaultPhoto: String? = null,
    val targetSets: Int, val targetReps: Int, val note: String? = null, val restSeconds: Int? = null,
)

@Serializable
data class BackupSession(
    val id: Long, val date: String, val type: SessionType, val menuId: Long? = null, val createdAt: Long,
    val exerciseIds: List<Long>? = null, val addedExerciseIds: List<Long>? = null,
)

/** reps 用 Double：PWA 可以輸入小數 */
@Serializable
data class BackupSetLog(
    val id: Long, val sessionId: Long, val exerciseId: Long, val setIndex: Int, val weight: Double, val reps: Double,
    val done: Boolean, val updatedAt: Long, val equipment: EquipmentType? = null,
)
