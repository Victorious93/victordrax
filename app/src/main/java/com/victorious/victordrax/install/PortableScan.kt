package com.victorious.victordrax.install

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import java.io.File

/** Device-side lookup for a portable core. Pure path rules live in [PortableCore]. */
object PortableScan {
    fun scan(): List<String> = PortableCore.scanDirs(
        listNames = { dir -> runCatching { File(dir).list()?.toList() }.getOrNull() },
        isFile = { path -> runCatching { File(path).isFile }.getOrDefault(false) },
    )

    fun displayName(ctx: Context, uri: Uri): String? = runCatching {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    /**
     * SAF hands back a content URI. VictorSuite can only read a real path, so resolve a document id
     * or a Download file that is already on disk. Never copy the core into app storage.
     */
    fun resolve(uri: Uri, displayName: String?): String? {
        val doc = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull()
        if (doc != null) PortableCore.fromDocumentId(doc)?.let { return it }
        if (uri.scheme == "file") uri.path?.takeIf { PortableCore.isSafeCorePath(it) }?.let { return it }
        if (displayName != null) {
            for (dir in PortableCore.DOWNLOAD_DIRS) {
                val path = PortableCore.joinDownload(dir, displayName) ?: continue
                if (runCatching { File(path).isFile }.getOrDefault(false)) return path
            }
        }
        return null
    }
}
