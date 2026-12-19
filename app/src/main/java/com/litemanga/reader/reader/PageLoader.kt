package com.litemanga.reader.reader

import android.graphics.Bitmap
import android.os.Process
import com.litemanga.reader.utils.BitmapCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** Loads pages lazily (max 2 decodes at once) through the shared bitmap cache. */
class PageLoader(private val mangaId: Long, private val source: PageSource, private val spec: DecodeSpec) {
    private val gate = Semaphore(2)
    private val ratios = ConcurrentHashMap<Int, Float>()
    @Volatile private var lastRatio = 0.7f

    /** Decoding must not steal CPU from the UI thread while the user scrolls. */
    private inline fun <T> background(block: () -> T): T {
        val old = Process.getThreadPriority(Process.myTid())
        Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
        try { return block() } finally { Process.setThreadPriority(old) }
    }

    /** width / height of a page, used to size placeholders in webtoon mode. */
    fun ratio(i: Int): Float = ratios[i] ?: lastRatio

    private fun remember(i: Int, b: Bitmap) {
        val r = b.width.toFloat() / b.height
        ratios[i] = r
        lastRatio = r
    }

    /** Webtoon: the page as slices of at most [maxH] px (a short page stays one piece). */
    suspend fun loadSlices(i: Int, maxH: Int = 1600): List<Bitmap>? {
        val key = "$mangaId:$i:${spec.maxW}"
        BitmapCache.slices(key)?.let { return it }
        return gate.withPermit {
            BitmapCache.slices(key)?.let { return@withPermit it }
            withContext(Dispatchers.IO) { background {
                val full = BitmapCache.get(key) ?: try {
                    source.decode(i, spec)
                } catch (e: OutOfMemoryError) {
                    BitmapCache.clear(); null
                } catch (e: Exception) {
                    null
                }
                full?.let { b ->
                    remember(i, b)
                    val parts = if (b.height <= maxH * 3 / 2) listOf(b) else try {
                        List((b.height + maxH - 1) / maxH) { n ->
                            val y = n * maxH
                            Bitmap.createBitmap(b, 0, y, b.width, minOf(maxH, b.height - y))
                        }.also { BitmapCache.remove(key) }
                    } catch (e: OutOfMemoryError) {
                        BitmapCache.clear(); listOf(b)
                    }
                    parts.also { BitmapCache.putSlices(key, it) }
                }
            } }
        }
    }

    suspend fun load(i: Int): Bitmap? {
        val key = "$mangaId:$i:${spec.maxW}"
        BitmapCache.get(key)?.let { remember(i, it); return it }
        return gate.withPermit {
            val hit = BitmapCache.get(key)
            if (hit != null) { remember(i, hit); return@withPermit hit }
            withContext(Dispatchers.IO) {
                background {
                    try {
                        source.decode(i, spec)
                    } catch (e: OutOfMemoryError) {
                        BitmapCache.clear(); null
                    } catch (e: Exception) {
                        null
                    }
                }
            }?.also { BitmapCache.put(key, it); remember(i, it) }
        }
    }
}
