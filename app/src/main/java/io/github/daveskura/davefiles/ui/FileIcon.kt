package io.github.daveskura.davefiles.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.daveskura.davefiles.FileEntry
import io.github.daveskura.davefiles.ui.theme.FolderYellow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val imageTypes = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif")

private fun iconFor(entry: FileEntry): Pair<ImageVector, Color> = when {
    entry.isDirectory -> Icons.Filled.Folder to FolderYellow
    entry.extension in imageTypes -> Icons.Filled.Image to Color(0xFF3A96DD)
    entry.extension in setOf("mp4", "mkv", "webm", "avi", "mov", "3gp") -> Icons.Filled.VideoFile to Color(0xFF8E5CD9)
    entry.extension in setOf("mp3", "wav", "flac", "ogg", "m4a", "aac", "opus") -> Icons.Filled.AudioFile to Color(0xFFE0568A)
    entry.extension == "pdf" -> Icons.Filled.PictureAsPdf to Color(0xFFD9453A)
    entry.extension in setOf("xls", "xlsx", "csv", "ods") -> Icons.Filled.TableChart to Color(0xFF2E9E5B)
    entry.extension in setOf("txt", "md", "log", "doc", "docx", "rtf", "odt", "json", "xml") ->
        Icons.Filled.Description to Color(0xFF4A8FD8)
    entry.extension in setOf("zip", "rar", "7z", "tar", "gz") -> Icons.Filled.FolderZip to Color(0xFFCB9A2B)
    entry.extension == "apk" -> Icons.Filled.Android to Color(0xFF45A85A)
    else -> Icons.AutoMirrored.Filled.InsertDriveFile to Color(0xFF8C97A3)
}

private const val THUMB_PX = 256

private val thumbnails = object : LruCache<String, Bitmap>(24 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = value.byteCount / 1024
}

private fun loadThumbnail(path: String): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0) return null
    val options = BitmapFactory.Options()
    options.inSampleSize = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (options.inSampleSize * 2) >= THUMB_PX) options.inSampleSize *= 2
    return BitmapFactory.decodeFile(path, options)
}

/** Limits how many photos are decoded at once, to keep memory use low while scrolling. */
private val decodeDispatcher = Dispatchers.IO.limitedParallelism(3)

@Composable
fun FileIcon(entry: FileEntry, size: Dp) {
    val key = "${entry.file.path}:${entry.modified}"
    val thumbnail by produceState(thumbnails.get(key), key) {
        if (value == null && entry.extension in imageTypes) {
            value = withContext(decodeDispatcher) { loadThumbnail(entry.file.path) }?.also { thumbnails.put(key, it) }
        }
    }
    val bitmap = thumbnail
    if (bitmap != null) {
        Image(
            bitmap.asImageBitmap(), null,
            Modifier.size(size).clip(RoundedCornerShape(3.dp)),
            contentScale = ContentScale.Crop,
        )
    } else {
        val (icon, tint) = iconFor(entry)
        Icon(icon, null, Modifier.size(size), tint = tint)
    }
}
