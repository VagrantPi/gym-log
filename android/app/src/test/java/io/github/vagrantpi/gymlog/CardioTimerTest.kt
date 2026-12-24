package io.github.vagrantpi.gymlog

import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.vagrantpi.gymlog.data.Exercise
import io.github.vagrantpi.gymlog.data.SetLog
import io.github.vagrantpi.gymlog.rest.CardioTimer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class CardioTimerTest {
    private val app = ApplicationProvider.getApplicationContext<GymApp>()
    private var clock = 1_000_000L
    private val timer = CardioTimer(app) { clock }
    private val notifications get() = shadowOf(app.getSystemService(NotificationManager::class.java))
    private val log = SetLog(id = 7, sessionId = 3, exerciseId = 5, setIndex = 0, weight = 0.0, reps = 0, updatedAt = 0)
    private val exercise = Exercise(id = 5, name = "跑步機")

    @Test fun `停止時回傳四捨五入的分鐘，至少 1 分鐘，通知跟著開始和停止`() {
        assertNull(timer.stop())
        timer.start(log, exercise)
        assertEquals(1, notifications.activeNotifications.count { it.id == CardioTimer.ID })
        clock += 12 * 60_000 + 40_000
        assertEquals(7L to 13, timer.stop()!!.let { (run, minutes) -> run.logId to minutes })
        assertEquals(0, notifications.activeNotifications.count { it.id == CardioTimer.ID })

        timer.start(log, exercise)
        clock += 10_000
        assertEquals(1, timer.stop()!!.second)
    }

    @Test fun `app 重開後碼表還在，取消後不留`() {
        timer.start(log, exercise)
        clock += 5 * 60_000
        val reopened = CardioTimer(app) { clock }
        assertEquals(7L, reopened.state.value!!.logId)
        assertEquals(5, reopened.stop()!!.second)
        timer.start(log, exercise)
        timer.cancel()
        assertNull(CardioTimer(app) { clock }.state.value)
    }
}
