package io.github.vagrantpi.gymlog.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.vagrantpi.gymlog.GymApp
import io.github.vagrantpi.gymlog.data.REST_ADJUST_STEP
import kotlinx.coroutines.delay

/** app 內的倒數條；準時提醒由系統鬧鐘負責，這裡只負責顯示 */
@Composable
fun RestBar(app: GymApp) {
    val state by app.restTimer.state.collectAsStateWithLifecycle()
    val s = state ?: return
    val shape = RoundedCornerShape(16.dp)
    val outer = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clip(shape)

    if (s.finished) {
        Column(outer.background(Palette.Done).clickable { app.restTimer.dismiss() }.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text("休息結束！", color = Color.Black, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text("開始下一組 · 點一下關閉", color = Color.Black, fontSize = 14.sp)
        }
        return
    }

    var now by remember(s.endAt) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(s.endAt) {
        while (now < s.endAt) {
            delay(200)
            now = System.currentTimeMillis()
        }
    }
    val remaining = (s.endAt - now).coerceAtLeast(0)
    Column(outer.background(Palette.Raised)) {
        Row(Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("組間休息 · ${s.exerciseName}", color = Palette.Dim, fontSize = 12.sp, maxLines = 1)
                Text(formatClock(remaining), fontSize = 24.sp, fontWeight = FontWeight.Bold)
            }
            SmallAction("−$REST_ADJUST_STEP 秒", { app.adjustRest(-REST_ADJUST_STEP) }, color = Palette.Text)
            SmallAction("+$REST_ADJUST_STEP 秒", { app.adjustRest(REST_ADJUST_STEP) }, color = Palette.Text)
            SmallAction("跳過", app.restTimer::dismiss)
        }
        if (!app.restNotifier.canNotify) {
            val context = LocalContext.current
            Text(
                "通知沒有開啟，切到背景只會震動，看不到倒數。點這裡開啟", color = Palette.Accent, fontSize = 13.sp,
                modifier = Modifier.clickable {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                    )
                }.padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
            )
        }
        val progress = (1f - remaining / (s.durationSec * 1000f)).coerceIn(0f, 1f)
        Box(Modifier.fillMaxWidth(progress).height(4.dp).background(Color.White.copy(alpha = 0.7f)))
    }
}
