package io.github.vagrantpi.gymlog.backup

import io.github.vagrantpi.gymlog.data.DEFAULT_TARGET_MINUTES
import io.github.vagrantpi.gymlog.data.EquipmentType
import io.github.vagrantpi.gymlog.data.ExerciseKind
import io.github.vagrantpi.gymlog.data.Exercise
import io.github.vagrantpi.gymlog.data.GymData
import io.github.vagrantpi.gymlog.data.GymRepository
import io.github.vagrantpi.gymlog.data.Menu
import io.github.vagrantpi.gymlog.data.Session
import io.github.vagrantpi.gymlog.data.SessionType
import io.github.vagrantpi.gymlog.data.SetLog
import java.time.LocalDate
import java.util.Base64
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

class BackupException(message: String) : Exception(message)

data class ImportSummary(val menus: Int, val exercises: Int, val days: Int)

class BackupManager(private val repository: GymRepository, private val photos: PhotoStore) {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

    suspend fun export(): String = withContext(Dispatchers.IO) {
        val d = repository.snapshot()
        json.encodeToString(
            BackupFile(
                version = BACKUP_VERSION,
                exportedAt = System.currentTimeMillis().toDouble(),
                menus = d.menus.map { BackupMenu(it.id, it.name, it.order, it.color, it.archived, it.exerciseIds) },
                exercises = d.exercises.map { e ->
                    BackupExercise(
                        id = e.id, name = e.name, archived = e.archived, photo = e.photo?.let(::photoDataUrl),
                        defaultPhoto = e.defaultPhoto, targetSets = e.targetSets, targetReps = e.targetReps,
                        note = e.note, restSeconds = e.restSeconds,
                        kind = e.kind.takeIf { e.cardio }, targetMinutes = e.targetMinutes.takeIf { e.cardio },
                    )
                },
                sessions = d.sessions.map {
                    BackupSession(it.id, it.date, it.type, it.menuId, it.createdAt, it.exerciseIds, it.addedExerciseIds)
                },
                setLogs = d.logs.map {
                    BackupSetLog(
                        it.id, it.sessionId, it.exerciseId, it.setIndex, it.weight, it.reps.toDouble(), it.done, it.updatedAt, it.equipment,
                        it.minutes.takeIf { m -> m > 0 },
                    )
                },
            ),
        )
    }

    /** 系統自動備份不含照片，所以檔案可能不在 */
    private fun photoDataUrl(name: String): String? =
        photos.file(name).takeIf { it.exists() }?.let { "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(it.readBytes()) }

    /** 覆蓋所有資料。先完整解析與檢查，有問題就丟 [BackupException]，原資料不動 */
    suspend fun import(text: String): ImportSummary = withContext(Dispatchers.IO) {
        val file = try {
            json.decodeFromString<BackupFile>(text)
        } catch (_: SerializationException) {
            throw BackupException("這不是健身紀錄的備份檔")
        } catch (_: IllegalArgumentException) {
            throw BackupException("這不是健身紀錄的備份檔")
        }
        validate(file)
        val photoBytes = file.exercises.mapNotNull { e -> e.photo?.let { e.id to decodePhoto(it) } }.toMap()

        val oldPhotos = photos.all()
        val saved = mutableMapOf<Long, String>()
        try {
            photoBytes.forEach { (id, bytes) -> saved[id] = photos.save(bytes) }
            repository.replaceAll(convert(file, saved))
        } catch (e: Exception) {
            photos.delete(saved.values)
            throw e
        }
        photos.delete(oldPhotos)
        ImportSummary(file.menus.size, file.exercises.size, file.sessions.size)
    }

    private fun validate(f: BackupFile) {
        fun check(ok: Boolean, message: String) { if (!ok) throw BackupException(message) }
        fun unique(values: List<Any>) = values.size == values.toSet().size
        check(f.version == BACKUP_VERSION, "不支援的備份版本（${f.version}）")
        check(
            unique(f.menus.map { it.id }) && unique(f.exercises.map { it.id }) && unique(f.sessions.map { it.id }) &&
                unique(f.setLogs.map { it.id }) && unique(f.sessions.map { it.date }),
            "備份檔有重複的資料",
        )
        check(f.sessions.all { runCatching { LocalDate.parse(it.date) }.isSuccess }, "備份檔有無法辨識的日期")
    }

    private fun decodePhoto(dataUrl: String): ByteArray {
        val comma = dataUrl.indexOf(";base64,")
        if (!dataUrl.startsWith("data:") || comma < 0) throw BackupException("備份檔的照片格式不正確")
        return try {
            Base64.getDecoder().decode(dataUrl.substring(comma + ";base64,".length))
        } catch (_: IllegalArgumentException) {
            throw BackupException("備份檔的照片已損壞")
        }
    }

    private fun convert(f: BackupFile, photoNames: Map<Long, String>): GymData {
        // 舊備份沒有 exerciseIds：菜單由器材的 menuId/order 推回，訓練用菜單清單再補上當天有紀錄的器材
        val menuIds = f.menus.associate { m ->
            m.id to (m.exerciseIds ?: f.exercises.filter { it.menuId == m.id }.sortedBy { it.order ?: 0 }.map { it.id })
        }
        val logged = f.setLogs.groupBy({ it.sessionId }, { it.exerciseId })
        fun sessionIds(s: BackupSession) = s.exerciseIds
            ?: if (s.type == SessionType.MENU) (menuIds[s.menuId].orEmpty() + logged[s.id].orEmpty()).distinct() else emptyList()

        return GymData(
            menus = f.menus.map { Menu(it.id, it.name, it.order, it.color, it.archived ?: false, menuIds.getValue(it.id)) },
            exercises = f.exercises.map {
                Exercise(
                    it.id, it.name, it.archived ?: false, photoNames[it.id], it.defaultPhoto,
                    it.targetSets, it.targetReps, it.note.orEmpty(), it.restSeconds,
                    kind = it.kind ?: ExerciseKind.STRENGTH, targetMinutes = it.targetMinutes ?: DEFAULT_TARGET_MINUTES,
                )
            },
            sessions = f.sessions.map {
                Session(it.id, it.date, it.type, it.menuId, it.createdAt, sessionIds(it), it.addedExerciseIds.orEmpty())
            },
            logs = f.setLogs.map {
                SetLog(
                    it.id, it.sessionId, it.exerciseId, it.setIndex, it.weight, it.reps.roundToInt(), it.done, it.updatedAt,
                    it.equipment ?: EquipmentType.MACHINE, it.minutes ?: 0,
                )
            },
        )
    }
}
