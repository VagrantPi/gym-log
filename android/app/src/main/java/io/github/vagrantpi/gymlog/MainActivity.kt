package io.github.vagrantpi.gymlog

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.vagrantpi.gymlog.ui.GymAppUi
import io.github.vagrantpi.gymlog.ui.WorkoutTarget

class MainActivity : ComponentActivity() {
    /** 從通知點進來要打開的器材 */
    private var target by mutableStateOf<WorkoutTarget?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        if (savedInstanceState == null) readTarget(intent)
        setContent { GymAppUi(application as GymApp, target, onTargetOpened = { target = null }) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readTarget(intent)
    }

    override fun onStart() {
        super.onStart()
        (application as GymApp).restTimer.discardIfMissed()
    }

    private fun readTarget(intent: Intent) {
        val sessionId = intent.getLongExtra(EXTRA_SESSION_ID, 0)
        if (sessionId == 0L) return
        target = WorkoutTarget(sessionId, intent.getLongExtra(EXTRA_EXERCISE_ID, 0))
        val rest = (application as GymApp).restTimer
        if (rest.state.value?.finished == true) rest.dismiss()
    }

    companion object {
        const val EXTRA_SESSION_ID = "sessionId"
        const val EXTRA_EXERCISE_ID = "exerciseId"
    }
}
