package io.github.vagrantpi.gymlog.rest

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context

class RestAlarm(private val context: Context) {
    private val manager = context.getSystemService(AlarmManager::class.java)

    /** setAlarmClock 是唯一系統保證不延後的鬧鐘，省電模式也會響；倒數期間狀態列會有鬧鐘圖示 */
    @SuppressLint("MissingPermission") // lint 只認 SCHEDULE_EXACT_ALARM；Android 13 起可用 USE_EXACT_ALARM
    fun schedule(s: RestState) =
        manager.setAlarmClock(AlarmManager.AlarmClockInfo(s.endAt, openAppIntent(context, s)), intent(s.endAt))

    fun cancel() = manager.cancel(intent(0))

    private fun intent(endAt: Long): PendingIntent =
        RestReceiver.pendingIntent(context, RestReceiver.ACTION_ALARM) { putExtra(RestReceiver.EXTRA_END_AT, endAt) }
}
