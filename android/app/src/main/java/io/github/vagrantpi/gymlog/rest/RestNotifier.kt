package io.github.vagrantpi.gymlog.rest

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import io.github.vagrantpi.gymlog.MainActivity
import io.github.vagrantpi.gymlog.R
import io.github.vagrantpi.gymlog.data.REST_ADJUST_STEP

fun openAppIntent(context: Context, s: RestState): PendingIntent = PendingIntent.getActivity(
    context, 0,
    Intent(context, MainActivity::class.java)
        .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        .putExtra(MainActivity.EXTRA_SESSION_ID, s.sessionId)
        .putExtra(MainActivity.EXTRA_EXERCISE_ID, s.exerciseId),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
)

class RestNotifier(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val vibrator = context.getSystemService(VibratorManager::class.java).defaultVibrator

    init {
        // 1.0.0 由通知頻道震動，靜音模式下不會震，改成下面的 vibrate()
        manager.deleteNotificationChannel("rest_finished")
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(CHANNEL_RUNNING, "休息倒數", NotificationManager.IMPORTANCE_LOW),
                // 頻道本身無聲也不震，震動由 vibrate() 負責
                NotificationChannel(CHANNEL_FINISHED, "休息結束", NotificationManager.IMPORTANCE_HIGH).apply {
                    setSound(null, null)
                    enableVibration(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
            ),
        )
    }

    val canNotify: Boolean
        get() = manager.areNotificationsEnabled() &&
            manager.getNotificationChannel(CHANNEL_FINISHED)?.importance != NotificationManager.IMPORTANCE_NONE

    /**
     * 系統計時器自己倒數，不用每秒更新。Android 16 以上會升級成 Live Update；
     * 舊版系統或使用者關閉時，同一則通知就是一般的倒數通知。
     */
    fun runningNotification(s: RestState): Notification {
        val builder = base(CHANNEL_RUNNING, s)
            .setContentTitle("組間休息")
            .setContentText(s.exerciseName)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setWhen(s.endAt)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setRequestPromotedOngoing(true)
            .addAction(0, "−$REST_ADJUST_STEP 秒", RestReceiver.pendingIntent(context, RestReceiver.ACTION_MINUS))
            .addAction(0, "+$REST_ADJUST_STEP 秒", RestReceiver.pendingIntent(context, RestReceiver.ACTION_PLUS))
            .addAction(0, "跳過", RestReceiver.pendingIntent(context, RestReceiver.ACTION_DISMISS))
        val notification = builder.build()
        // 最早的 Android 16 要上色才能成為 Live Update，之後的更新改成不准上色；版本號分不出來，直接問系統
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA && !notification.hasPromotableCharacteristics()) {
            return builder.setColorized(true).build()
        }
        return notification
    }

    fun finishedNotification(s: RestState): Notification =
        base(CHANNEL_FINISHED, s)
            .setContentTitle("休息結束")
            .setContentText("${s.exerciseName}：開始下一組")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setDeleteIntent(RestReceiver.pendingIntent(context, RestReceiver.ACTION_DISMISS))
            .build()

    private fun base(channel: String, s: RestState) = NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_dumbbell)
        .setColor(ACCENT)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setContentIntent(openAppIntent(context, s))

    // 沒有通知權限時系統會忽略，app 內倒數照常
    @SuppressLint("NotificationPermission")
    fun showRunning(s: RestState) {
        manager.cancel(ID_FINISHED)
        manager.notify(ID_RUNNING, runningNotification(s))
    }

    @SuppressLint("NotificationPermission")
    fun showFinished(s: RestState) {
        manager.cancel(ID_RUNNING)
        manager.notify(ID_FINISHED, finishedNotification(s))
        vibrate()
    }

    /** 用途標成鬧鐘，靜音模式也會震，就算沒開通知也會震 */
    private fun vibrate() = vibrator.vibrate(
        VibrationEffect.createWaveform(VIBRATION, -1),
        VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM),
    )

    fun clear() {
        vibrator.cancel()
        manager.cancel(ID_RUNNING)
        manager.cancel(ID_FINISHED)
    }

    companion object {
        const val CHANNEL_RUNNING = "rest_running"
        const val CHANNEL_FINISHED = "rest_finished_v2"
        private const val ACCENT = 0xFFF97316.toInt()
        const val ID_RUNNING = 1
        const val ID_FINISHED = 2
        val VIBRATION = longArrayOf(0, 400, 200, 400, 200, 400)
    }
}
