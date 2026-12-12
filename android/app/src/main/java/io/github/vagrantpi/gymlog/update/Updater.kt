package io.github.vagrantpi.gymlog.update

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** GitHub Releases 上的一版；build 是 release.sh 傳入的 commit 總數，等於 versionCode - 1 */
data class Release(val build: Int, val name: String, val apkUrl: String)

@Serializable
private data class GitHubRelease(@SerialName("tag_name") val tag: String, val assets: List<Asset> = emptyList()) {
    @Serializable
    data class Asset(val name: String, @SerialName("browser_download_url") val url: String)
}

/**
 * 從 GitHub Releases 檢查並下載新版，交給系統安裝程式。
 * 系統一定會跳出確認畫面，不能靜默安裝；簽章不同的 APK 系統會拒絕，所以只有自己發佈的版本裝得上去。
 */
class Updater(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }

    val installedBuild: Long
        get() = context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode - 1

    /** 有比手機上新的版本才回傳 */
    suspend fun check(): Release? = withContext(Dispatchers.IO) {
        val body = open(LATEST).use { it.inputStream.readBytes().decodeToString() }
        val release = json.decodeFromString<GitHubRelease>(body)
        val build = release.tag.substringAfterLast('.').toIntOrNull() ?: throw IOException("看不懂版本 ${release.tag}")
        val apk = release.assets.find { it.name.endsWith(".apk") } ?: throw IOException("這一版沒有 APK")
        Release(build, release.tag.removePrefix("android-v"), apk.url).takeIf { build > installedBuild }
    }

    /** 下載到 cache，確認是同一個 app 且版本真的比較新 */
    suspend fun download(release: Release, progress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val file = File(context.cacheDir, "updates/gym-log.apk").apply { parentFile?.mkdirs(); delete() }
        open(release.apkUrl).use { conn ->
            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total > 0) progress(done.toFloat() / total)
                    }
                }
            }
        }
        val info = context.packageManager.getPackageArchiveInfo(file.path, 0)
        if (info == null || info.packageName != context.packageName || info.longVersionCode - 1 <= installedBuild) {
            file.delete()
            throw IOException("下載的檔案不是新版的健身紀錄")
        }
        file
    }

    /** 第一次要先允許「安裝不明應用程式」 */
    fun canInstall() = context.packageManager.canRequestPackageInstalls()

    fun allowInstallIntent() =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri())

    fun installIntent(apk: File): Intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(FileProvider.getUriForFile(context, "${context.packageName}.files", apk), "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)

    private class Connection(val conn: HttpURLConnection) : AutoCloseable {
        val inputStream get() = conn.inputStream
        val contentLengthLong get() = conn.contentLengthLong
        override fun close() = conn.disconnect()
    }

    private fun open(url: String): Connection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        if (conn.responseCode !in 200..299) {
            val code = conn.responseCode
            conn.disconnect()
            throw IOException(if (code == 404) "還沒有發佈任何版本" else "伺服器回應 $code")
        }
        return Connection(conn)
    }

    private companion object {
        const val LATEST = "https://api.github.com/repos/VagrantPi/gym-log/releases/latest"
    }
}
