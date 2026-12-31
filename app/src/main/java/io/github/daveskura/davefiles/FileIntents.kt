package io.github.daveskura.davefiles

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File

private fun mimeOf(file: File): String =
    MimeTypeMap.getSingleton().getMimeTypeFromExtension(FileEntry.of(file).extension) ?: "application/octet-stream"

private fun uriOf(context: Context, file: File): Uri =
    FileProvider.getUriForFile(context, "${context.packageName}.files", file)

/** Opens [file] in another app. Returns an error message, or null on success. */
fun openFile(context: Context, file: File, choose: Boolean = false): String? = try {
    val view = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uriOf(context, file), if (choose) "*/*" else mimeOf(file))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
    context.startActivity(if (choose) Intent.createChooser(view, "Open with") else view)
    null
} catch (_: ActivityNotFoundException) {
    "No app on this device opens this type of file"
} catch (_: IllegalArgumentException) {
    "This file can't be opened from here"
}

fun shareFiles(context: Context, files: List<File>): String? = try {
    val uris = files.map { uriOf(context, it) }
    val types = files.map(::mimeOf).distinct()
    val send = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
    else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
    send.type = types.singleOrNull() ?: "*/*"
    send.clipData = ClipData.newRawUri(null, uris[0]).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
    send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, null))
    null
} catch (_: IllegalArgumentException) {
    "These files can't be shared from here"
}
