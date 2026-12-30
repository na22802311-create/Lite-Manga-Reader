package com.litemanga.reader.utils

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import java.io.File
import java.io.IOException
import java.nio.channels.SeekableByteChannel

object Files {
    data class Child(val uri: Uri, val name: String, val isDir: Boolean, val size: Long)

    fun name(ctx: Context, uri: Uri): String? {
        if (uri.scheme == "file") return uri.path?.let { File(it).name }
        return runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()
    }

    fun size(ctx: Context, uri: Uri): Long {
        if (uri.scheme == "file") return uri.path?.let { File(it).length() } ?: 0L
        return runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
                ?.use { if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else 0L }
        }.getOrNull() ?: 0L
    }

    /** Lists a SAF directory (tree uri or document-under-tree uri) with a single query. */
    fun list(ctx: Context, dir: Uri): List<Child> {
        if (dir.scheme == "file") // plain folder (opened from a file manager with direct path access)
            return File(dir.path.orEmpty()).listFiles().orEmpty().map { Child(Uri.fromFile(it), it.name, it.isDirectory, it.length()) }
        val parentId = if (DocumentsContract.isDocumentUri(ctx, dir)) DocumentsContract.getDocumentId(dir)
        else DocumentsContract.getTreeDocumentId(dir)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(dir, parentId)
        val out = ArrayList<Child>()
        ctx.contentResolver.query(
            children,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE,
            ),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                out += Child(
                    DocumentsContract.buildDocumentUriUsingTree(dir, c.getString(0)),
                    c.getString(1).orEmpty(),
                    c.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR,
                    if (c.isNull(3)) 0L else c.getLong(3),
                )
            }
        }
        return out
    }

    /** A file descriptor that supports seeking (copies to a temp file when the provider gives a pipe). */
    fun seekable(ctx: Context, uri: Uri): ParcelFileDescriptor {
        val pfd = ctx.contentResolver.openFileDescriptor(uri, "r") ?: throw IOException("cannot open $uri")
        val ok = try {
            Os.lseek(pfd.fileDescriptor, 0, OsConstants.SEEK_CUR)
            true
        } catch (e: ErrnoException) {
            false
        }
        if (ok) return pfd
        pfd.close()
        val dir = File(ctx.cacheDir, "spool").apply { mkdirs() }
        val tmp = File.createTempFile("src", null, dir)
        ctx.contentResolver.openInputStream(uri)!!.use { i -> tmp.outputStream().use { i.copyTo(it) } }
        return ParcelFileDescriptor.open(tmp, ParcelFileDescriptor.MODE_READ_ONLY).also { tmp.delete() }
    }

    fun channel(ctx: Context, uri: Uri): SeekableByteChannel =
        ParcelFileDescriptor.AutoCloseInputStream(seekable(ctx, uri)).channel
}
