package com.naeemhashmi.pdfeditor.ui.common

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.automirrored.outlined.TextSnippet
import androidx.compose.ui.graphics.vector.ImageVector
import com.naeemhashmi.pdfeditor.MainActivity
import java.text.DateFormat
import java.util.Date

/** Opens a file in another app (for types the app has no viewer for). */
fun openExternally(context: Context, uri: Uri, mimeType: String) {
    val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mimeType).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        val chooser = Intent.createChooser(intent, "Open with")
            .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(context, MainActivity::class.java)))
        context.startActivity(chooser)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "No app on this phone can open this file type", Toast.LENGTH_LONG).show()
    }
}

fun shareFiles(context: Context, uris: List<Uri>, mimeTypes: List<String>) {
    if (uris.isEmpty()) return
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0]).setType(mimeTypes.first())
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            .setType(mimeTypes.distinct().singleOrNull() ?: "*/*")
    }.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(intent, "Share"))
}

fun shareText(context: Context, text: String, subject: String) {
    val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).putExtra(Intent.EXTRA_SUBJECT, subject)
    context.startActivity(Intent.createChooser(intent, "Share text"))
}

fun iconFor(mimeType: String, name: String = ""): ImageVector {
    val ext = name.substringAfterLast('.', "").lowercase()
    return when {
        mimeType == "application/pdf" || ext == "pdf" -> Icons.Outlined.PictureAsPdf
        mimeType.startsWith("image/") -> Icons.Outlined.Image
        ext in setOf("docx", "doc") || mimeType.contains("wordprocessing") -> Icons.Outlined.Description
        ext in setOf("pptx", "ppt") || mimeType.contains("presentation") -> Icons.Outlined.Slideshow
        ext in setOf("xlsx", "xls") || mimeType.contains("spreadsheet") -> Icons.Outlined.TableChart
        mimeType.startsWith("text/") -> Icons.AutoMirrored.Outlined.TextSnippet
        else -> Icons.AutoMirrored.Outlined.InsertDriveFile
    }
}

fun formatDate(millis: Long): String = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis))
