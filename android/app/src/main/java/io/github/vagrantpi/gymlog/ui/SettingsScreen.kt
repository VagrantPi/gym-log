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
            Card { Text("資料存在這支手機裡。可以匯入網頁版的備份，匯出的檔案網頁版也讀得回去。", color = Palette.Dim, fontSize = 14.sp) }
            Card(onClick = { if (!busy) export.launch("gym-log-${LocalDate.now()}.json") }) { Text("匯出備份", fontSize = 18.sp) }
            // 有些檔案管理員會把 .json 標成其他類型，所以不限制
            Card(onClick = { if (!busy) open.launch(arrayOf("*/*")) }) { Text("匯入備份", fontSize = 18.sp) }
            Card(onClick = { if (!busy) resetting = true }) { Text("清除所有資料", fontSize = 18.sp, color = Palette.Danger) }
            if (message.isNotEmpty()) Text(message, color = Palette.Dim)
        }
        if (data.archivedMenus.isNotEmpty()) {
            SectionTitle("已封存的菜單")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                data.archivedMenus.forEach { m ->
                    Card {
                        Dot(hexColor(m.color))
                        Text(m.name, Modifier.weight(1f).clickable { openMenu(m.id) }, fontSize = 18.sp)
                        SmallAction("還原", { app.scope.launch { app.repository.updateMenu(m.id) { it.copy(archived = false) } } }, color = Palette.Accent)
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
