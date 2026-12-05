package com.twoverse.app.notify

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.twoverse.app.domain.ImportedSound
import java.io.File
import java.io.FileNotFoundException

/**
 * Lets Android play an imported sound for a notification: the sound is played by the
 * system, not by Amoria, so it cannot read private storage itself.
 *
 * Exported, but read only, and limited to files in the sounds folder whose names are
 * random identifiers. Nothing can be listed, and nothing else can be reached.
 */
class SoundProvider : ContentProvider() {
    private fun file(uri: Uri): File? {
        val name = uri.pathSegments.singleOrNull()?.takeIf(ImportedSound::isFileName) ?: return null
        return File(SoundLibrary.folder(context ?: return null), name).takeIf { it.isFile }
    }

    override fun onCreate() = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw SecurityException("read only")
        val file = file(uri) ?: throw FileNotFoundException()
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri): String? =
        file(uri)?.let { MimeTypeMap.getSingleton().getMimeTypeFromExtension(it.extension) ?: "audio/*" }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? {
        val file = file(uri) ?: return null
        val columns = projection?.toList() ?: listOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        return MatrixCursor(columns.toTypedArray()).apply {
            addRow(columns.map {
                when (it) {
                    OpenableColumns.DISPLAY_NAME -> "Amoria sound.${file.extension}"
                    OpenableColumns.SIZE -> file.length()
                    else -> null
                }
            })
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
}
