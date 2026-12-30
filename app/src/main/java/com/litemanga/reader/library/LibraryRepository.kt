package com.litemanga.reader.library

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.litemanga.reader.database.AppDatabase
import com.litemanga.reader.database.BookmarkEntity
import com.litemanga.reader.database.MangaEntity
import com.litemanga.reader.models.MangaFormat
import com.litemanga.reader.reader.Sources
import com.litemanga.reader.utils.CacheManager
import com.litemanga.reader.utils.Files
import com.litemanga.reader.utils.Thumbs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class LibraryRepository(private val ctx: Context, db: AppDatabase) {
    private val dao = db.manga()
    private val bm = db.bookmarks()

    val manga = dao.all()
    val bookmarks = bm.allWithTitle()

    class Result {
        var added = 0
        var unsupported = 0
        var duplicate = 0
        var failed = 0
    }

    private fun persist(u: Uri): Boolean = runCatching {
        ctx.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }.isSuccess

    private fun supported(name: String): MangaFormat? {
        val f = MangaFormat.fromName(name) ?: return null
        if (f == MangaFormat.FOLDER) return null
        if (name.endsWith(".avif", true) && Build.VERSION.SDK_INT < 31) return null // BitmapFactory decodes AVIF on Android 12+
        return f
    }

    suspend fun importFiles(uris: List<Uri>): Result = withContext(Dispatchers.IO) {
        known = null
        val r = Result()
        for (u in uris) {
            persist(u)
            val name = Files.name(ctx, u) ?: u.lastPathSegment.orEmpty()
            val fmt = supported(name)
            if (fmt == null) { r.unsupported++; continue }
            if (isTempName(name)) continue
            add(u, name.substringBeforeLast('.'), Files.size(ctx, u), fmt, "", r)
        }
        r
    }

    /** Recursively scans a folder: archives/PDF/EPUB become one entry each; loose images in a folder become one entry. */
    suspend fun scanFolder(tree: Uri, onProgress: (Int) -> Unit): Result = withContext(Dispatchers.IO) {
        persist(tree)
        known = null
        val r = Result()
        suspend fun walk(dir: Uri, dirName: String, parentName: String) {
            val kids = Files.list(ctx, dir)
            var images = 0
            for (k in kids) {
                if (isTempName(k.name)) continue
                if (k.isDir) { walk(k.uri, k.name, dirName); continue }
                val fmt = MangaFormat.fromName(k.name) ?: continue
                if (fmt == MangaFormat.IMAGE) { images++; continue }
                if (supported(k.name) == null) continue
                add(k.uri, k.name.substringBeforeLast('.'), k.size, fmt, dirName, r)
                onProgress(r.added + r.duplicate + r.failed)
            }
            if (images > 0) {
                add(dir, dirName, 0, MangaFormat.FOLDER, parentName, r)
                onProgress(r.added + r.duplicate + r.failed)
            }
        }
        val rootName = Files.name(ctx, tree).orEmpty()
        walk(tree, rootName, rootName)
        r
    }

    /** Opens a file handed over by a file manager (ACTION_VIEW). Returns the manga id. */
    suspend fun addExternal(uri: Uri): Long? = withContext(Dispatchers.IO) {
        dao.byUri(uri.toString())?.let { return@withContext it.id }
        known = null
        val name = Files.name(ctx, uri) ?: return@withContext null
        val fmt = supported(name) ?: return@withContext null
        var u = uri
        if (!persist(uri)) {
            // No lasting permission: keep a private copy so the entry still opens after a restart.
            val copy = File(File(ctx.filesDir, "opened").apply { mkdirs() }, "${System.currentTimeMillis()}_$name")
            ctx.contentResolver.openInputStream(uri)?.use { i -> copy.outputStream().use { i.copyTo(it) } }
                ?: return@withContext null
            u = Uri.fromFile(copy)
        }
        add(u, name.substringBeforeLast('.'), Files.size(ctx, u), fmt, "", Result())
        dao.byUri(u.toString())?.id
    }

    // Files already in the library, by docKey. Rebuilt at the start of every import so deletions are respected.
    private var known: MutableSet<String>? = null

    private suspend fun knownKeys(): MutableSet<String> =
        known ?: dao.all().first().mapTo(HashSet()) { docKey(it.uri) }.also { known = it }

    private suspend fun add(uri: Uri, title: String, size: Long, fmt: MangaFormat, folder: String, r: Result) {
        val key = docKey(uri.toString())
        if (!knownKeys().add(key)) { r.duplicate++; return } // already imported (possibly via another folder grant)
        val m = MangaEntity(
            uri = uri.toString(), title = title, format = fmt.name, folder = folder,
            sizeBytes = size, addedAt = System.currentTimeMillis(),
        )
        val id = dao.insert(m)
        if (id < 0) { r.duplicate++; return }        // RAR/TAR cannot be listed without unpacking: page count and cover appear on first open.
        if (fmt == MangaFormat.RAR || fmt == MangaFormat.TAR) { r.added++; return }
        try {
            Sources.open(ctx, m.copy(id = id), 0).use { s ->
                if (s.pageCount == 0) throw IllegalStateException("no pages")
                dao.setMeta(id, s.pageCount, Thumbs.make(ctx, id, s))
            }
            r.added++
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            dao.delete(id)
            known?.remove(key)
            r.failed++
        }
    }

    suspend fun setFavorite(id: Long, fav: Boolean) = dao.setFavorite(id, fav)
    suspend fun clearHistory() = dao.clearHistory()
    suspend fun deleteBookmark(mangaId: Long, page: Int) = bm.delete(mangaId, page)

    /** Removes the entry and our own derived data only. The original file is never touched. */
    suspend fun remove(id: Long) = withContext(Dispatchers.IO) {
        val m = dao.get(id) ?: return@withContext
        dao.delete(id)
        known = null
        Thumbs.delete(ctx, id)
        File(CacheManager.extRoot(ctx), "$id").deleteRecursively()
        if (m.uri.startsWith("file:")) { // only private copies made by addExternal
            Uri.parse(m.uri).path?.let { File(it) }
                ?.takeIf { it.parentFile?.name == "opened" && it.parentFile?.parentFile == ctx.filesDir }
                ?.delete()
        }
    }

    suspend fun exportBackup(out: Uri) = withContext(Dispatchers.IO) {
        val mangas = JSONArray()
        val byId = HashMap<Long, MangaEntity>()
        for (m in dao.snapshot()) {
            byId[m.id] = m
            mangas.put(JSONObject().put("uri", m.uri).put("title", m.title).put("size", m.sizeBytes)
                .put("lastPage", m.lastPage).put("maxPage", m.maxPage).put("favorite", m.favorite)
                .put("lastReadAt", m.lastReadAt ?: JSONObject.NULL))
        }
        val marks = JSONArray()
        for (b in bm.snapshot()) {
            val m = byId[b.mangaId] ?: continue
            marks.put(JSONObject().put("uri", m.uri).put("title", m.title).put("size", m.sizeBytes)
                .put("page", b.page).put("createdAt", b.createdAt))
        }
        val json = JSONObject().put("version", 1).put("manga", mangas).put("bookmarks", marks)
        ctx.contentResolver.openOutputStream(out, "wt")!!.use { it.write(json.toString().toByteArray()) }
    }

    /** Matches entries by URI, then by title + size. Returns how many entries got their progress back. */
    suspend fun importBackup(src: Uri): Int = withContext(Dispatchers.IO) {
        val json = JSONObject(ctx.contentResolver.openInputStream(src)!!.use { it.readBytes().toString(Charsets.UTF_8) })
        val local = dao.snapshot()
        fun find(uri: String, title: String, size: Long) =
            local.firstOrNull { it.uri == uri } ?: local.firstOrNull { it.title == title && size > 0 && it.sizeBytes == size }
        var n = 0
        val arr = json.getJSONArray("manga")
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val m = find(o.getString("uri"), o.optString("title"), o.optLong("size")) ?: continue
            dao.restore(m.id, o.optInt("lastPage"), o.optInt("maxPage", -1),
                if (o.isNull("lastReadAt")) null else o.optLong("lastReadAt"), o.optBoolean("favorite"))
            n++
        }
        val marks = json.optJSONArray("bookmarks") ?: JSONArray()
        for (i in 0 until marks.length()) {
            val o = marks.getJSONObject(i)
            val m = find(o.getString("uri"), o.optString("title"), o.optLong("size")) ?: continue
            bm.insert(BookmarkEntity(mangaId = m.id, page = o.getInt("page"), createdAt = o.optLong("createdAt")))
        }
        n
    }
}

/** Downloader leftovers such as "Chapter 09.1_56fb71_tmp" (folder) or "x.cbz.tmp" / ".part": never imported. */
fun isTempName(name: String): Boolean = Regex("(?i)([_.\\-]tmp|\\.part|\\.crdownload|\\.download)$").containsMatchIn(name.trim())
