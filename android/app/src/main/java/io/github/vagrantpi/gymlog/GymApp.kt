package io.github.vagrantpi.gymlog

import android.app.Application
import androidx.room.Room
import io.github.vagrantpi.gymlog.backup.BackupManager
import io.github.vagrantpi.gymlog.backup.PhotoStore
import io.github.vagrantpi.gymlog.data.GymDatabase
import io.github.vagrantpi.gymlog.data.GymRepository
import io.github.vagrantpi.gymlog.rest.CardioTimer
import io.github.vagrantpi.gymlog.rest.RestAlarm
import io.github.vagrantpi.gymlog.rest.RestNotifier
import io.github.vagrantpi.gymlog.rest.RestTimer
import io.github.vagrantpi.gymlog.update.Updater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class GymApp : Application() {
    /** 寫入不跟著畫面取消；Main.immediate 讓同一畫面送出的寫入照順序排隊 */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val repository by lazy {
        GymRepository(Room.databaseBuilder(this, GymDatabase::class.java, "gym-log.db").build())
    }
    val photos by lazy { PhotoStore(this) }
    val backup by lazy { BackupManager(repository, photos) }
    val restNotifier by lazy { RestNotifier(this) }
    val restTimer by lazy { RestTimer(this, RestAlarm(this), restNotifier) }
    val cardioTimer by lazy { CardioTimer(this) }
    val updater by lazy { Updater(this) }

    /** 調整倒數，並記成這個器材之後的休息秒數 */
    fun adjustRest(deltaSec: Int): Job = scope.launch {
        restTimer.adjust(deltaSec)?.let { repository.setRestSeconds(it.exerciseId, it.durationSec) }
    }
}
