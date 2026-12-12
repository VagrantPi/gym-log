package io.github.vagrantpi.gymlog

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import android.os.Looper
import android.os.VibratorManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.vagrantpi.gymlog.data.Exercise
import io.github.vagrantpi.gymlog.rest.RestAlarm
import io.github.vagrantpi.gymlog.rest.RestNotifier
import io.github.vagrantpi.gymlog.rest.RestReceiver
import io.github.vagrantpi.gymlog.rest.RestTimer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33, 36])
class RestTimerTest {
    private val app = ApplicationProvider.getApplicationContext<GymApp>()
    private val notifications = app.getSystemService(NotificationManager::class.java)
    private val alarms = shadowOf(app.getSystemService(AlarmManager::class.java))
    private var now = System.currentTimeMillis()
    private val timer = newTimer()
    private val exercise = Exercise(id = 7, name = "胸推機")

    private fun newTimer() = RestTimer(app, RestAlarm(app), RestNotifier(app)) { now }
    private fun shown(id: Int): Notification? = shadowOf(notifications).getNotification(id)
    private fun alarmAt() = alarms.scheduledAlarms.singleOrNull()?.alarmClockInfo?.triggerTime

    @Test fun `開始倒數：鬧鐘時鐘等級、系統自己跳秒的常駐通知`() {
        timer.start(exercise, 3)
        assertEquals(now + 60_000, alarmAt())
        val n = shown(RestNotifier.ID_RUNNING)!!
        assertEquals(now + 60_000, n.`when`)
        assertTrue(n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertTrue(n.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        assertTrue(n.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertEquals(listOf("−15 秒", "+15 秒", "跳過"), n.actions.map { it.title.toString() })
        if (Build.VERSION.SDK_INT >= 36) assertTrue("符合 Live Update 條件", n.hasPromotableCharacteristics())
    }

    @Test fun `時間到：換成無聲的高優先通知並直接震動，只提醒一次`() {
        timer.start(exercise, 3)
        val endAt = timer.state.value!!.endAt
        now = endAt
        timer.onAlarm(endAt)
        assertTrue(timer.state.value!!.finished)
        assertNull(shown(RestNotifier.ID_RUNNING))
        assertNull(alarmAt())
        val channel = notifications.getNotificationChannel(shown(RestNotifier.ID_FINISHED)!!.channelId)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, channel.importance)
        assertNull(channel.sound)
        assertFalse("避免和直接震動重複", channel.shouldVibrate())
        val vibrator = shadowOf(app.getSystemService(VibratorManager::class.java).defaultVibrator)
        assertArrayEquals(longArrayOf(0, 400, 200, 400, 200, 400), vibrator.pattern)
        notifications.cancelAll()
        timer.onAlarm(endAt)
        assertNull(shown(RestNotifier.ID_FINISHED))
    }

    @Test fun `調整：結束時間一起移動，舊鬧鐘無效，最少 15 秒，減到過期就立刻結束`() {
        timer.start(exercise, 3)
        val old = timer.state.value!!.endAt
        assertEquals(75, timer.adjust(15)!!.durationSec)
        assertEquals(old + 15_000, alarmAt())
        timer.onAlarm(old)
        assertFalse(timer.state.value!!.finished)
        repeat(6) { timer.adjust(-15) }
        assertEquals(15, timer.state.value!!.durationSec)
        timer.adjust(15)
        now += 20_000
        timer.adjust(-15)
        assertTrue(timer.state.value!!.finished)
        assertNotNull(shown(RestNotifier.ID_FINISHED))
        assertNull(timer.adjust(15))
    }

    @Test fun `程序被關掉後狀態還在；跳過會清乾淨；錯過很久的倒數會收掉`() {
        timer.start(exercise, 3)
        val revived = newTimer()
        assertEquals(timer.state.value, revived.state.value)
        revived.restore()
        assertNotNull(revived.state.value)
        now += 120_000
        revived.restore()
        assertNull(revived.state.value)
        assertNull(alarmAt())
        assertNull(shown(RestNotifier.ID_RUNNING))
        assertNull(newTimer().state.value)
    }

    @Test fun `重開機或強制停止清掉鬧鐘後打開 app：沒到點就補排鬧鐘，剛過點就立刻提醒`() {
        timer.start(exercise, 3)
        val endAt = timer.state.value!!.endAt
        // 模擬系統清掉鬧鐘和通知
        RestAlarm(app).cancel()
        notifications.cancelAll()
        assertNull(alarmAt())

        val revived = newTimer()
        revived.restore()
        assertEquals(endAt, alarmAt())
        assertNotNull(shown(RestNotifier.ID_RUNNING))
        revived.restore()
        assertEquals("重複呼叫不會多排", endAt, alarmAt())

        RestAlarm(app).cancel()
        now = endAt + 2_000
        revived.restore()
        assertTrue(revived.state.value!!.finished)
        assertNotNull(shown(RestNotifier.ID_FINISHED))
    }

    @Test fun `通知按鈕與鬧鐘廣播走到接收器，調整會記到器材`() {
        val id = runBlocking { app.repository.createExercise("硬舉") }
        app.restTimer.start(Exercise(id = id, name = "硬舉"), 3)
        val receiver = RestReceiver()
        receiver.onReceive(app, Intent(RestReceiver.ACTION_PLUS))
        repeat(100) {
            shadowOf(Looper.getMainLooper()).idle()
            if (runBlocking { app.repository.snapshot() }.exercise(id)!!.restSeconds == 75) return@repeat
            Thread.sleep(10)
        }
        assertEquals(75, runBlocking { app.repository.snapshot() }.exercise(id)!!.restSeconds)
        val alarm = shadowOf(alarms.scheduledAlarms.single().operation).savedIntent
        receiver.onReceive(app, alarm)
        assertTrue(app.restTimer.state.value!!.finished)
        receiver.onReceive(app, Intent(RestReceiver.ACTION_DISMISS))
        assertNull(app.restTimer.state.value)
    }
}
