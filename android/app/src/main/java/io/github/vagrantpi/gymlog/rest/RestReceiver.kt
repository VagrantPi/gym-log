package io.github.vagrantpi.gymlog.rest

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.vagrantpi.gymlog.GymApp
import io.github.vagrantpi.gymlog.data.REST_ADJUST_STEP

/** 系統鬧鐘與通知按鈕的入口；app 沒在執行時系統會為它啟動程序 */
class RestReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as GymApp
        when (intent.action) {
            ACTION_ALARM -> app.restTimer.onAlarm(intent.getLongExtra(EXTRA_END_AT, 0))
            ACTION_DISMISS -> app.restTimer.dismiss()
            ACTION_MINUS, ACTION_PLUS -> {
                val pending = goAsync()
                app.adjustRest(if (intent.action == ACTION_PLUS) REST_ADJUST_STEP else -REST_ADJUST_STEP)
                    .invokeOnCompletion { pending?.finish() }
            }
        }
    }

    companion object {
        const val ACTION_ALARM = "io.github.vagrantpi.gymlog.REST_ALARM"
        const val ACTION_MINUS = "io.github.vagrantpi.gymlog.REST_MINUS"
        const val ACTION_PLUS = "io.github.vagrantpi.gymlog.REST_PLUS"
        const val ACTION_DISMISS = "io.github.vagrantpi.gymlog.REST_DISMISS"
        const val EXTRA_END_AT = "endAt"

        fun pendingIntent(context: Context, action: String, extras: Intent.() -> Unit = {}): PendingIntent =
            PendingIntent.getBroadcast(
                context, 0,
                Intent(context, RestReceiver::class.java).setAction(action).addFlags(Intent.FLAG_RECEIVER_FOREGROUND).apply(extras),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
    }
}
