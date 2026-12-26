package com.victorious.victordrax.cve

import android.content.Context
import android.net.Uri
import java.io.File

/**
 * Loads the bundled offline catalog and an optional operator-imported pack from app storage.
 * Import is local-only (SAF). Nothing is downloaded.
 */
object CveStore {
    private const val IMPORT_NAME = "cve-import.json"

    fun bundled(ctx: Context): CveCatalog.Loaded =
        CveCatalog.parse(ctx.assets.open(CveCatalog.ASSET_PATH).bufferedReader().readText())

    fun importedFile(ctx: Context): File = File(ctx.filesDir, IMPORT_NAME)

    fun imported(ctx: Context): CveCatalog.Loaded? {
        val f = importedFile(ctx)
        if (!f.isFile) return null
        return runCatching { CveCatalog.parse(f.readText(), imported = true) }.getOrNull()
    }

    fun merged(ctx: Context): CveCatalog.Loaded = CveCatalog.merge(bundled(ctx), imported(ctx))

    fun importFromUri(ctx: Context, uri: Uri): Result<CveCatalog.Loaded> = runCatching {
        val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw CveCatalog.InvalidCatalog("Could not read that file.")
        if (bytes.size > CveCatalog.MAX_IMPORT_BYTES) {
            throw CveCatalog.InvalidCatalog("Catalog is larger than the 1 MiB size cap.")
        }
        val loaded = CveCatalog.parse(bytes.toString(Charsets.UTF_8), imported = true)
        importedFile(ctx).writeText(bytes.toString(Charsets.UTF_8))
        loaded
    }

    fun clearImported(ctx: Context) {
        importedFile(ctx).delete()
    }
}
