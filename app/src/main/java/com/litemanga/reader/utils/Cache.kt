package com.litemanga.reader.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import com.litemanga.reader.reader.DecodeSpec
import com.litemanga.reader.reader.PageSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream

/** In-memory cache of decoded pages, bounded by bytes. */
object BitmapCache {
    private val cache = object : LruCache<String, Bitmap>(
        (Runtime.getRuntime().maxMemory() / 6).toInt().coerceAtLeast(8 shl 20)
    ) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    /** Webtoon pages, cut into short slices so each GPU upload / decode step stays small. */
    private val slices = object : LruCache<String, List<Bitmap>>(
        (Runtime.getRuntime().maxMemory() / 4).toInt().coerceAtLeast(16 shl 20)
    ) {
        override fun sizeOf(key: String, value: List<Bitmap>) = value.sumOf { it.allocationByteCount }
    }

    fun get(key: String): Bitmap? = cache.get(key)
    fun put(key: String, bmp: Bitmap) { cache.put(key, bmp) }
    fun remove(key: String) { cache.remove(key) }
    fun slices(key: String): List<Bitmap>? = slices.get(key)
    fun putSlices(key: String, v: List<Bitmap>) { slices.put(key, v) }
    fun clear() { cache.evictAll(); slices.evictAll() }
}

object BitmapDecoder {
    /** Decodes with power-of-two sampling so the result is about [DecodeSpec.maxW] wide (never loads the full size). */
    fun decode(open: () -> InputStream?, spec: DecodeSpec): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        (open() ?: return null).use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var s = 1
        while (bounds.outWidth / (s * 2) >= spec.maxW) s *= 2
        var cfg = spec.cfg
        var cap = spec.maxPixels.toLong()
        // Very tall strips: use 16-bit pixels and a 2x budget instead of shrinking below screen width.
        if ((bounds.outWidth.toLong() / s) * (bounds.outHeight / s) > cap && cfg == Bitmap.Config.ARGB_8888) {
            cfg = Bitmap.Config.RGB_565
            cap *= 2
        }
        while ((bounds.outWidth.toLong() / s) * (bounds.outHeight / s) > cap) s *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = s
            inPreferredConfig = cfg
        }
        return (open() ?: return null).use { BitmapFactory.decodeStream(it, null, opts) }
    }
}

/** Cover thumbnails: small JPEGs in filesDir/covers plus a tiny memory cache. */
object Thumbs {
    private val mem = object : LruCache<Long, Bitmap>(
        (Runtime.getRuntime().maxMemory() / 16).toInt().coerceAtLeast(2 shl 20)
    ) {
        override fun sizeOf(key: Long, value: Bitmap) = value.allocationByteCount
    }

    fun file(ctx: Context, id: Long) = File(File(ctx.filesDir, "covers"), "$id.jpg")

    fun make(ctx: Context, id: Long, src: PageSource): Boolean {
        val bmp = runCatching { src.decode(0, DecodeSpec(360, Bitmap.Config.ARGB_8888, 2_000_000)) }.getOrNull()
            ?: return false
        val f = file(ctx, id)
        f.parentFile?.mkdirs()
        mem.remove(id)
        return runCatching { f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 80, it) } }
            .getOrDefault(false)
    }

    suspend fun load(ctx: Context, id: Long): Bitmap? = mem.get(id) ?: withContext(Dispatchers.IO) {
        BitmapFactory.decodeFile(file(ctx, id).path)?.also { mem.put(id, it) }
    }

    fun delete(ctx: Context, id: Long) {
        mem.remove(id)
        file(ctx, id).delete()
    }
}

/** Disk cache for archives that cannot be read randomly (RAR, TAR): extracted pages live in cache/ext/<id>. */
object CacheManager {
    fun extRoot(ctx: Context) = File(ctx.cacheDir, "ext")

    fun sizeBytes(ctx: Context): Long =
        extRoot(ctx).walkTopDown().filter { it.isFile }.sumOf { it.length() }

    fun clear(ctx: Context) {
        extRoot(ctx).deleteRecursively()
        File(ctx.cacheDir, "spool").deleteRecursively()
        BitmapCache.clear()
    }

    /** Deletes least recently used extractions until the cache is under [limitBytes]. */
    fun trim(ctx: Context, limitBytes: Long) {
        val dirs = extRoot(ctx).listFiles { f -> f.isDirectory }?.sortedBy { it.lastModified() } ?: return
        var total = sizeBytes(ctx)
        for (d in dirs) {
            if (total <= limitBytes) break
            val s = d.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            d.deleteRecursively()
            total -= s
        }
    }
}
