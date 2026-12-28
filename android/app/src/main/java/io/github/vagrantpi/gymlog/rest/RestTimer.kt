package io.github.vagrantpi.gymlog.rest

import android.content.Context
import androidx.core.content.edit
import io.github.vagrantpi.gymlog.data.Exercise
import io.github.vagrantpi.gymlog.data.MIN_REST_SECONDS
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class RestState(
    val exerciseId: Long,
    val exerciseName: String,
    val sessionId: Long,
    val durationSec: Int,
    /** 結束的時間點（ms），剩餘時間一律由它推算 */
    val endAt: Long,
    /** 已經提醒過，畫面顯示「休息結束」直到關閉 */
    val finished: Boolean = false,
)

/**
 * 組間休息。倒數畫面由系統通知自己跳秒、時間到由系統鬧鐘叫醒 [RestReceiver]，
 * 所以 app 在背景或被滑掉都會準時提醒，不需要前景服務。
 */
class RestTimer(
    context: Context,
    private val alarm: RestAlarm,
    private val notifier: RestNotifier,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val prefs = context.getSharedPreferences("rest", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<RestState?> = _state.asStateFlow()

    private fun read(): RestState? =
        prefs.getString(KEY, null)?.let { runCatching { Json.decodeFromString<RestState>(it) }.getOrNull() }

    private fun save(s: RestState?) {
        prefs.edit(commit = true) { if (s == null) remove(KEY) else putString(KEY, Json.encodeToString(s)) }
        _state.value = s
    }

    private fun run(s: RestState) {
        save(s)
        alarm.schedule(s)
        notifier.showRunning(s)
    }

    @Synchronized
    fun start(exercise: Exercise, sessionId: Long) =
        run(RestState(exercise.id, exercise.name, sessionId, exercise.rest, now() + exercise.rest * 1000L))

    /** 回傳要記到器材上的新秒數；沒有倒數在跑時回傳 null */
    @Synchronized
    fun adjust(deltaSec: Int): RestState? {
        val s = _state.value?.takeIf { !it.finished && it.endAt > now() } ?: return null
        val duration = maxOf(MIN_REST_SECONDS, s.durationSec + deltaSec)
        val next = s.copy(durationSec = duration, endAt = s.endAt + (duration - s.durationSec) * 1000L)
        if (next.endAt <= now()) finish(next) else run(next)
        return next
    }

    /** 鬧鐘響。endAt 對不上代表這是調整前的舊鬧鐘 */
    @Synchronized
    fun onAlarm(endAt: Long) {
        val s = _state.value ?: return
        if (!s.finished && s.endAt == endAt) finish(s)
    }

    private fun finish(s: RestState) {
        alarm.cancel()
        save(s.copy(finished = true))
        notifier.showFinished(s)
    }

    /** 跳過倒數，或關掉「休息結束」 */
    @Synchronized
    fun dismiss() {
        alarm.cancel()
        notifier.clear()
        save(null)
    }

    /**
     * 打開 app 時呼叫。重開機或強制停止會清掉系統鬧鐘和通知：
     * 還沒到點就重新排鬧鐘（重複排同一個鬧鐘無害），剛過點就立刻提醒，過期很久的直接收掉。
     */
    @Synchronized
    fun restore() {
        val s = _state.value?.takeIf { !it.finished } ?: return
        val late = now() - s.endAt
        when {
            late < 0 -> {
                alarm.schedule(s)
                notifier.showRunning(s)
            }
            late <= MISSED_GRACE_MS -> finish(s)
            else -> dismiss()
        }
    }

    private companion object {
        const val KEY = "state" // 設定的欄位名，不是金鑰 mobsf-ignore: android_kotlin_hardcoded
        const val MISSED_GRACE_MS = 5_000L
    }
}
