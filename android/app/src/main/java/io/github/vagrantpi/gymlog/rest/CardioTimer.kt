package io.github.vagrantpi.gymlog.rest

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import io.github.vagrantpi.gymlog.MainActivity
import io.github.vagrantpi.gymlog.R
import io.github.vagrantpi.gymlog.data.Exercise
import io.github.vagrantpi.gymlog.data.SetLog
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class CardioRun(val logId: Long, val sessionId: Long, val exerciseId: Long, val exerciseName: String, val startedAt: Long)

/**
 * 有氧碼表。只記開始的時間點，經過多久一律由它推算，通知列的碼表由系統自己跳秒，
 * 所以 app 在背景或被滑掉都不影響，不需要前景服務。一次只有一個在跑。
 */
class CardioTimer(private val context: Context, private val now: () -> Long = System::currentTimeMillis) {
    private val prefs = context.getSharedPreferences("cardio", Context.MODE_PRIVATE)
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<CardioRun?> = _state.asStateFlow()

    init {
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "有氧計時", NotificationManager.IMPORTANCE_LOW))
    }

    private fun read(): CardioRun? =
        prefs.getString(KEY, null)?.let { runCatching { Json.decodeFromString<CardioRun>(it) }.getOrNull() }

    private fun save(run: CardioRun?) {
        prefs.edit(commit = true) { if (run == null) remove(KEY) else putString(KEY, Json.encodeToString(run)) }
        _state.value = run
    }

    @Synchronized
    fun start(log: SetLog, exercise: Exercise) {
        save(CardioRun(log.id, log.sessionId, exercise.id, exercise.name, now()))
        showNotification()
    }

    /** 停止並回傳這次跑的是哪一段、幾分鐘（四捨五入，至少 1 分鐘）；沒有在跑回傳 null */
    @Synchronized
    fun stop(): Pair<CardioRun, Int>? {
        val run = _state.value ?: return null
        cancel()
        return run to maxOf(1, ((now() - run.startedAt) / 60_000.0).roundToInt())
    }

    @Synchronized
    fun cancel() {
        save(null)
        manager.cancel(ID)
    }

    /** 沒有通知權限時系統會忽略，app 內的碼表照常；剛允許通知時再呼叫一次補上 */
    @SuppressLint("NotificationPermission")
    fun showNotification() {
        val run = _state.value ?: return
        val open = PendingIntent.getActivity(
            context, REQUEST_OPEN,
            Intent(context, MainActivity::class.java)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                // 和休息倒數的通知分開，兩邊的目的地才不會互相蓋掉
                .setAction("cardio")
                .putExtra(MainActivity.EXTRA_SESSION_ID, run.sessionId)
                .putExtra(MainActivity.EXTRA_EXERCISE_ID, run.exerciseId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        manager.notify(
            ID,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_dumbbell)
                .setColor(0xFFF97316.toInt())
                .setContentTitle("有氧計時中")
                .setContentText(run.exerciseName)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
                .setWhen(run.startedAt)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(open)
                .build(),
        )
    }

    companion object {
        const val CHANNEL = "cardio_running"
        const val ID = 3
        private const val REQUEST_OPEN = 1
        private const val KEY = "run" // 設定的欄位名，不是金鑰 mobsf-ignore: android_kotlin_hardcoded
    }
}
