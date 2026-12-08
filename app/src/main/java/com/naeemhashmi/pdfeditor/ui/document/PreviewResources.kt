package com.naeemhashmi.pdfeditor.ui.document

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceResponse
import androidx.documentfile.provider.DocumentFile
import java.io.ByteArrayInputStream

internal enum class PreviewResource { INLINE, LOCAL, ONLINE, BLOCKED }
internal fun previewResource(uri: Uri, online: Boolean): PreviewResource = when {
    uri.scheme in setOf("data", "blob", "about") -> PreviewResource.INLINE
    uri.scheme == "https" && uri.host == "pagewell.local" && uri.userInfo == null -> PreviewResource.LOCAL
    online && uri.scheme == "https" && uri.userInfo == null -> PreviewResource.ONLINE
    else -> PreviewResource.BLOCKED
}

/** Serves only descendants of an explicitly selected document-provider folder. */
internal fun previewAsset(context: Context, root: Uri?, uri: Uri): WebResourceResponse {
    fun missing() = WebResourceResponse("text/plain", "UTF-8", 404, "Asset unavailable", emptyMap(), ByteArrayInputStream(ByteArray(0)))
    if (root == null) return missing()
    val segments = uri.pathSegments
    if (segments.isEmpty() || segments.size > 32 || segments.any { it in setOf(".", "..") || '/' in it || '\\' in it || it.length > 255 }) return missing()
    return try {
        var item = DocumentFile.fromTreeUri(context, root) ?: return missing()
        for (segment in segments) item = item.findFile(segment) ?: return missing()
        if (!item.isFile) return missing()
        val extension = item.name.orEmpty().substringAfterLast('.', "").lowercase()
        val mime = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
            ?: item.type ?: "application/octet-stream"
        val stream = context.contentResolver.openInputStream(item.uri) ?: return missing()
        WebResourceResponse(mime, if (mime.startsWith("text/") || mime.contains("javascript")) "UTF-8" else null, stream)
    } catch (_: Exception) { missing() }
}
