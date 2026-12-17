package com.litemanga.reader.reader

import android.content.Context
import android.net.Uri
import com.github.junrar.Junrar
import com.litemanga.reader.database.MangaEntity
import com.litemanga.reader.models.MangaFormat
import com.litemanga.reader.utils.CacheManager
import com.litemanga.reader.utils.Files
import com.litemanga.reader.utils.NaturalOrder
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.zip.ZipFile
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.channels.SeekableByteChannel

/** Opens a [PageSource] for each supported format. Blocking: call from a background thread. */
object Sources {
    fun open(ctx: Context, m: MangaEntity, cacheLimitBytes: Long): PageSource {
        val uri = Uri.parse(m.uri)
        return when (MangaFormat.valueOf(m.format)) {
            MangaFormat.ZIP -> withChannel(ctx, uri) { zip(it) }
            MangaFormat.SEVEN_Z -> withChannel(ctx, uri) { sevenZ(it) }
            MangaFormat.EPUB -> withChannel(ctx, uri) { epub(it) }
            MangaFormat.RAR -> dir(extract(ctx, m, cacheLimitBytes) { out ->
                ctx.contentResolver.openInputStream(uri)!!.use { Junrar.extract(it, out) }
            })
            MangaFormat.TAR -> dir(extract(ctx, m, cacheLimitBytes) { out -> extractTar(ctx, uri, out) })
            MangaFormat.PDF -> {
                val pfd = Files.seekable(ctx, uri)
                try { PdfSource(pfd) } catch (e: Throwable) { pfd.close(); throw e }
            }
            MangaFormat.IMAGE -> ImageEntrySource(1, { ctx.contentResolver.openInputStream(uri) })
            MangaFormat.FOLDER -> {
                val kids = Files.list(ctx, uri)
                    .filter { !it.isDir && MangaFormat.isImage(it.name) }
                    .sortedWith { a, b -> NaturalOrder.compare(a.name, b.name) }
                ImageEntrySource(kids.size, { ctx.contentResolver.openInputStream(kids[it].uri) })
            }
        }
    }

    private inline fun withChannel(ctx: Context, uri: Uri, build: (SeekableByteChannel) -> PageSource): PageSource {
        val ch = Files.channel(ctx, uri)
        try { return build(ch) } catch (e: Throwable) { runCatching { ch.close() }; throw e }
    }

    private fun byName(a: String, b: String) = NaturalOrder.compare(a, b)

    private fun zip(ch: SeekableByteChannel): PageSource {
        val z = ZipFile(ch)
        val entries = z.entries.toList()
            .filter { !it.isDirectory && MangaFormat.isImage(it.name) }
            .sortedWith { a, b -> byName(a.name, b.name) }
        if (entries.isEmpty()) { z.close(); throw IOException("no images") }
        return ImageEntrySource(entries.size, { z.getInputStream(entries[it]) }) { z.close() }
    }

    private fun sevenZ(ch: SeekableByteChannel): PageSource {
        val z = SevenZFile(ch)
        val entries = z.entries.toList()
            .filter { !it.isDirectory && MangaFormat.isImage(it.name.orEmpty()) }
            .sortedWith { a, b -> byName(a.name.orEmpty(), b.name.orEmpty()) }
        if (entries.isEmpty()) { z.close(); throw IOException("no images") }
        // 7z streams are only valid until the next entry is touched, so read each page fully under a lock.
        return ImageEntrySource(entries.size, { i ->
            synchronized(z) { ByteArrayInputStream(z.getInputStream(entries[i]).readBytes()) }
        }) { z.close() }
    }

    private fun epub(ch: SeekableByteChannel): PageSource {
        val z = ZipFile(ch)
        val names = z.entries.toList().filter { !it.isDirectory }.map { it.name }
        val order = EpubParser.pageOrder(names) { n ->
            z.getEntry(n)?.let { e -> z.getInputStream(e).use { it.readBytes().toString(Charsets.UTF_8) } }
        }
        if (order.isEmpty()) { z.close(); throw IOException("no images") }
        return ImageEntrySource(order.size, { z.getInputStream(z.getEntry(order[it])) }) { z.close() }
    }

    private fun dir(root: File): PageSource {
        val files = root.walkTopDown()
            .filter { it.isFile && MangaFormat.isImage(it.relativeTo(root).path.replace('\\', '/')) }
            .sortedWith { a, b -> byName(a.relativeTo(root).path, b.relativeTo(root).path) }
            .toList()
        if (files.isEmpty()) throw IOException("no images")
        return ImageEntrySource(files.size, { FileInputStream(files[it]) })
    }

    private fun extract(ctx: Context, m: MangaEntity, limit: Long, run: (File) -> Unit): File {
        val out = File(CacheManager.extRoot(ctx), m.id.toString())
        val done = File(out, ".done")
        if (!done.exists()) {
            CacheManager.trim(ctx, limit)
            out.deleteRecursively()
            out.mkdirs()
            try { run(out) } catch (e: Throwable) { out.deleteRecursively(); throw e }
            done.createNewFile()
        }
        out.setLastModified(System.currentTimeMillis())
        return out
    }

    private fun extractTar(ctx: Context, uri: Uri, out: File) {
        val root = out.canonicalPath + File.separator
        TarArchiveInputStream(BufferedInputStream(ctx.contentResolver.openInputStream(uri)!!)).use { t ->
            var e = t.nextTarEntry
            while (e != null) {
                if (!e.isDirectory && MangaFormat.isImage(e.name)) {
                    val f = File(out, e.name).canonicalFile
                    if (f.path.startsWith(root)) { // zip-slip guard
                        f.parentFile?.mkdirs()
                        FileOutputStream(f).use { t.copyTo(it) }
                    }
                }
                e = t.nextTarEntry
            }
        }
    }
}
