package io.github.vagrantpi.gymlog.backup

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import java.io.File
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class PhotoStore(private val context: Context) {
    private val dir = File(context.filesDir, "photos").apply { mkdirs() }

    fun file(name: String) = File(dir, name)

    fun save(bytes: ByteArray): String = newName().also { file(it).writeBytes(bytes) }

    /** 縮到長邊 1280 並轉 JPEG；ImageDecoder 會處理照片方向 */
    suspend fun import(uri: Uri): String = withContext(Dispatchers.IO) {
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val scale = MAX_EDGE.toDouble() / maxOf(info.size.width, info.size.height)
            if (scale < 1) {
                decoder.setTargetSize(
                    (info.size.width * scale).roundToInt().coerceAtLeast(1),
                    (info.size.height * scale).roundToInt().coerceAtLeast(1),
                )
            }
        }
        newName().also { name -> file(name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it) } }
    }

    fun delete(names: Collection<String>) = names.forEach { file(it).delete() }

    fun all(): List<String> = dir.list().orEmpty().toList()

    private fun newName() = "${UUID.randomUUID()}.jpg"

    private companion object {
        const val MAX_EDGE = 1280
    }
}
