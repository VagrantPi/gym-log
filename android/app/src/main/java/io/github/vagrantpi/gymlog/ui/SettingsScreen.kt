package io.github.vagrantpi.gymlog.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.vagrantpi.gymlog.GymApp
import io.github.vagrantpi.gymlog.backup.BackupException
import io.github.vagrantpi.gymlog.data.GymData
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.Icon
import io.github.vagrantpi.gymlog.R
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.MaterialTheme
import java.io.File
import io.github.vagrantpi.gymlog.update.Release
import androidx.compose.ui.platform.LocalContext

@Composable
fun SettingsScreen(app: GymApp, data: GymData, openMenu: (Long) -> Unit) {
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf<Uri?>(null) }
    var resetting by remember { mutableStateOf(false) }

    fun run(label: String, block: suspend () -> String) {
        if (busy) return
        busy = true
        message = "${label}中…"
        app.scope.launch {
            message = try {
                block()
            } catch (e: BackupException) {
                "${label}失敗：${e.message}"
            } catch (e: Exception) {
                "${label}失敗：${e.message ?: e.javaClass.simpleName}"
            }
            busy = false
        }
    }

    val export = rememberLauncherForActivityResult(CreateDocument("application/json")) { uri ->
        if (uri != null) run("匯出") {
            val json = app.backup.export()
            withContext(Dispatchers.IO) {
                (app.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("無法寫入檔案")).use { it.write(json.toByteArray()) }
            }
            "匯出完成"
        }
    }
    val open = rememberLauncherForActivityResult(OpenDocument()) { importing = it }

    Page("設定") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "資料只存在這支手機裡。換手機或重灌前先匯出備份；舊網頁版匯出的備份檔也能匯入。",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp),
            )
            Card(onClick = { if (!busy) export.launch("gym-log-${LocalDate.now()}.json") }) { SettingText("匯出備份", "存成一個 .json 檔") }
            // 有些檔案管理員會把 .json 標成其他類型，所以不限制
            Card(onClick = { if (!busy) open.launch(arrayOf("*/*")) }) { SettingText("匯入備份", "會覆蓋目前所有資料") }
            UpdateCard(app)
            Card(onClick = { if (!busy) resetting = true }) { SettingText("清除所有資料", "菜單、照片與紀錄都會刪除", danger = true) }
            if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 4.dp))
        }
        if (data.archivedMenus.isNotEmpty()) {
            SectionTitle("已封存的菜單")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                data.archivedMenus.forEach { m ->
                    Card {
                        Dot(hexColor(m.color))
                        Text(m.name, Modifier.weight(1f).clickable { openMenu(m.id) }, style = MaterialTheme.typography.titleMedium)
                        SmallAction("還原", { app.scope.launch { app.repository.updateMenu(m.id) { it.copy(archived = false) } } })
                    }
                }
            }
        }
    }
    importing?.let { uri ->
        ConfirmDialog("匯入會覆蓋目前所有資料，確定？", "匯入", {
            run("匯入") {
                val text = withContext(Dispatchers.IO) {
                    (app.contentResolver.openInputStream(uri) ?: throw IOException("無法讀取檔案")).use { it.readBytes().decodeToString() }
                }
                val s = app.backup.import(text)
                app.restTimer.dismiss()
                "匯入完成：${s.menus} 份菜單、${s.exercises} 個器材、${s.days} 天紀錄"
            }
        }) { importing = null }
    }
    if (resetting) {
        ConfirmDialog("刪除所有菜單、照片與紀錄？此動作無法復原", "刪除", {
            run("清除") {
                app.restTimer.dismiss()
                app.repository.reset()
                app.photos.delete(app.photos.all())
                "已清除"
            }
        }) { resetting = false }
    }
}

@Composable
private fun RowScope.SettingText(title: String, detail: String, danger: Boolean = false, highlight: Boolean = false) = Column(Modifier.weight(1f)) {
    Text(
        title, style = MaterialTheme.typography.titleMedium,
        color = when {
            danger -> MaterialTheme.colorScheme.error
            highlight -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurface
        },
    )
    Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object Latest : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Downloading(val release: Release, val progress: Float) : UpdateState
    data class Ready(val apk: File) : UpdateState
    data class Failed(val message: String) : UpdateState
}

/** 檢查 GitHub 上的新版，下載後交給系統安裝（系統會跳確認畫面） */
@Composable
private fun UpdateCard(app: GymApp) {
    val updater = app.updater
    val context = LocalContext.current
    var state by remember { mutableStateOf<UpdateState>(UpdateState.Idle) }
    fun install(apk: File) {
        if (updater.canInstall()) context.startActivity(updater.installIntent(apk))
        else context.startActivity(updater.allowInstallIntent())
    }
    fun run() {
        when (val s = state) {
            UpdateState.Checking, is UpdateState.Downloading -> return
            is UpdateState.Available -> app.scope.launch {
                state = UpdateState.Downloading(s.release, 0f)
                state = try {
                    val apk = updater.download(s.release) { p -> app.scope.launch { if (state is UpdateState.Downloading) state = UpdateState.Downloading(s.release, p) } }
                    install(apk)
                    UpdateState.Ready(apk)
                } catch (e: Exception) {
                    UpdateState.Failed("下載失敗：${e.message ?: e.javaClass.simpleName}")
                }
            }
            is UpdateState.Ready -> install(s.apk)
            else -> app.scope.launch {
                state = UpdateState.Checking
                state = try {
                    updater.check()?.let { UpdateState.Available(it) } ?: UpdateState.Latest
                } catch (e: Exception) {
                    UpdateState.Failed("檢查失敗：${e.message ?: e.javaClass.simpleName}，確認有連上網路")
                }
            }
        }
    }
    val (title, detail) = when (val s = state) {
        UpdateState.Idle -> "檢查更新" to "目前版本 1.0.${updater.installedBuild}"
        UpdateState.Checking -> "檢查中…" to "目前版本 1.0.${updater.installedBuild}"
        UpdateState.Latest -> "已經是最新版" to "目前版本 1.0.${updater.installedBuild}"
        is UpdateState.Available -> "下載並更新到 ${s.release.name}" to "目前版本 1.0.${updater.installedBuild}，資料會保留"
        is UpdateState.Downloading -> "下載中 ${(s.progress * 100).toInt()}%" to "更新到 ${s.release.name}"
        is UpdateState.Ready -> "安裝新版" to "第一次要先允許安裝，允許後回來再按一次"
        is UpdateState.Failed -> "再檢查一次" to s.message
    }
    Card(onClick = ::run) {
        SettingText(title, detail, highlight = state is UpdateState.Available || state is UpdateState.Ready)
    }
}
