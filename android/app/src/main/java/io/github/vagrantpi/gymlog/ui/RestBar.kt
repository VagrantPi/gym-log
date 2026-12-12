package io.github.vagrantpi.gymlog.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.vagrantpi.gymlog.GymApp
import io.github.vagrantpi.gymlog.R
import io.github.vagrantpi.gymlog.data.REST_ADJUST_STEP
import kotlinx.coroutines.delay

/** 最後幾秒圓環加速，提醒快到了 */
private const val HURRY_MS = 10_000L

/** app 內的倒數；準時提醒由系統鬧鐘負責，這裡只負責顯示 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RestBar(app: GymApp) {
    // 平常縮成一條，點一下才展開調整時間，不擋住要記錄的組
    var expanded by rememberSaveable { mutableStateOf(false) }
    val compact = !expanded
    val state by app.restTimer.state.collectAsStateWithLifecycle()
    val s = state ?: return
    val colors = MaterialTheme.colorScheme
    val outer = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)

    val motion = MaterialTheme.motionScheme
    val enter = fadeIn(motion.defaultEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), 0.92f)
    val exit = fadeOut(motion.fastEffectsSpec<Float>())
    AnimatedContent(s.finished, transitionSpec = { enter.togetherWith(exit) }, label = "rest") { finished ->
        if (finished) {
            Surface({ app.restTimer.dismiss() }, outer, shape = MaterialTheme.shapes.extraLarge, color = colors.primaryContainer) {
                Row(Modifier.padding(if (compact) 8.dp else 16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                    Surface(Modifier.size(if (compact) 40.dp else 56.dp), shape = MaterialShapes.Cookie9Sided.toShape(), color = colors.primary) {
                        Box(contentAlignment = Alignment.Center) { Icon(painterResource(R.drawable.ic_check), null, Modifier.size(28.dp)) }
                    }
                    Column {
                        Text("休息結束！", style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge, color = colors.onPrimaryContainer)
                        Text("開始下一組 · 點一下關閉", style = MaterialTheme.typography.bodyMedium, color = colors.onPrimaryContainer)
                    }
                }
            }
        } else {
            if (compact) Compact(app, s.endAt, s.durationSec, s.exerciseName, outer) { expanded = true }
            else Running(app, s.endAt, s.durationSec, s.exerciseName, outer) { expanded = false }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Running(app: GymApp, endAt: Long, durationSec: Int, name: String, modifier: Modifier, collapse: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val remaining = remainingMs(endAt)
    val hurry = remaining <= HURRY_MS
    val ring by animateColorAsState(if (hurry) colors.primary else colors.secondary, MaterialTheme.motionScheme.slowEffectsSpec(), label = "ring")
    val stroke = with(LocalDensity.current) { remember { Stroke(6.dp.toPx(), cap = StrokeCap.Round) } }

    Surface(modifier, shape = MaterialTheme.shapes.extraLarge, color = colors.surfaceContainerHigh) {
        Column {
            Row(Modifier.padding(12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Box(Modifier.size(104.dp).semantics(mergeDescendants = true) { }, contentAlignment = Alignment.Center) {
                    CircularWavyProgressIndicator(
                        progress = { (remaining / (durationSec * 1000f)).coerceIn(0f, 1f) },
                        modifier = Modifier.size(104.dp), color = ring, trackColor = colors.surfaceContainerHighest,
                        stroke = stroke, trackStroke = stroke,
                        amplitude = { 1f }, wavelength = 36.dp, waveSpeed = if (hurry) 90.dp else 12.dp,
                    )
                    Text(formatClock(remaining), style = mono(30.sp, 700), color = if (hurry) colors.primary else colors.onSurface)
                }
                Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("組間休息 · $name", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant, maxLines = 1, modifier = Modifier.weight(1f))
                        IconAction(R.drawable.ic_down, "收合倒數", collapse)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val small = PaddingValues(horizontal = 10.dp)
                        FilledTonalButton(onClick = { app.adjustRest(-REST_ADJUST_STEP) }, shapes = ButtonDefaults.shapesFor(48.dp), modifier = Modifier.weight(1f).heightIn(min = 48.dp), contentPadding = small) {
                            Text("−$REST_ADJUST_STEP 秒", maxLines = 1)
                        }
                        FilledTonalButton(onClick = { app.adjustRest(REST_ADJUST_STEP) }, shapes = ButtonDefaults.shapesFor(48.dp), modifier = Modifier.weight(1f).heightIn(min = 48.dp), contentPadding = small) {
                            Text("+$REST_ADJUST_STEP 秒", maxLines = 1)
                        }
                    }
                    TextButton(app.restTimer::dismiss, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Icon(painterResource(R.drawable.ic_skip), null, Modifier.size(18.dp))
                        Text("  跳過休息")
                    }
                }
            }
            if (!app.restNotifier.canNotify) {
                val context = LocalContext.current
                TextButton({
                    context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                }, Modifier.padding(horizontal = 4.dp)) {
                    Text("通知沒有開啟，切到背景只會震動，看不到倒數。點這裡開啟", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun remainingMs(endAt: Long): Long {
    var now by remember(endAt) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(endAt) {
        while (now < endAt) {
            delay(100)
            now = System.currentTimeMillis()
        }
    }
    return (endAt - now).coerceAtLeast(0)
}

/** 離開訓練頁時縮成一條，不擋住其他頁的內容 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Compact(app: GymApp, endAt: Long, durationSec: Int, name: String, modifier: Modifier, expand: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val remaining = remainingMs(endAt)
    val hurry = remaining <= HURRY_MS
    val ring by animateColorAsState(if (hurry) colors.primary else colors.secondary, MaterialTheme.motionScheme.slowEffectsSpec(), label = "ring")
    val stroke = with(LocalDensity.current) { remember { Stroke(4.dp.toPx(), cap = StrokeCap.Round) } }
    Surface(expand, modifier, shape = MaterialTheme.shapes.extraLarge, color = colors.surfaceContainerHigh) {
        Row(Modifier.padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            CircularWavyProgressIndicator(
                progress = { (remaining / (durationSec * 1000f)).coerceIn(0f, 1f) }, modifier = Modifier.size(44.dp),
                color = ring, trackColor = colors.surfaceContainerHighest, stroke = stroke, trackStroke = stroke,
                amplitude = { 1f }, wavelength = 18.dp, waveSpeed = if (hurry) 60.dp else 8.dp,
            )
            Text(formatClock(remaining), style = mono(22.sp, 700), color = if (hurry) colors.primary else colors.onSurface)
            Text("組間休息 · $name", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant, maxLines = 1, modifier = Modifier.weight(1f))
            IconAction(R.drawable.ic_skip, "跳過休息", app.restTimer::dismiss)
        }
    }
}
