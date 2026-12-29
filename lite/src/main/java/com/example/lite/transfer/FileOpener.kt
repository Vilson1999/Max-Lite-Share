package com.example.lite.transfer

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.example.lite.model.FileItem
import java.io.File

object FileOpener {

    fun openFile(context: Context, item: FileItem): Result<Unit> = runCatching {
        val rawUri = item.openableUriString
            ?: throw IllegalStateException("File location is unavailable")
        val parsed = Uri.parse(rawUri)
        val contentUri = if (parsed.scheme == ContentResolver.SCHEME_FILE) {
            val filePath = parsed.path
                ?: throw IllegalStateException("File path is unavailable")
            val file = File(filePath)
            if (!file.exists()) {
                throw IllegalStateException("File no longer exists")
            }
            try {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            } catch (_: IllegalArgumentException) {
                throw IllegalStateException("This file location cannot be opened directly")
            }
        } else {
            parsed
        }

        val resolvedMime = resolveMimeType(item.name, item.mimeType)
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, resolvedMime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        try {
            context.startActivity(viewIntent)
        } catch (_: ActivityNotFoundException) {
            val fallbackIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "*/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(Intent.createChooser(fallbackIntent, "Open with"))
        }
    }

    private fun resolveMimeType(name: String, rawMime: String): String {
        val trimmed = rawMime.trim()
        if (trimmed.isNotEmpty() && !trimmed.contains('*') && trimmed.contains('/')) {
            return trimmed
        }
        val ext = name.substringAfterLast('.', "").lowercase()
        val guessed = if (ext.isNotEmpty()) {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
        } else null
        return guessed ?: "*/*"
    }
}
