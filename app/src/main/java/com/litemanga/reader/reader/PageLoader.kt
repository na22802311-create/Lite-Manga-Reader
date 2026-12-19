package com.litemanga.reader.reader

import android.graphics.Bitmap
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

    /** width / height of a page, used to size placeholders in webtoon mode. */
    fun ratio(i: Int): Float = ratios[i] ?: lastRatio

    private fun remember(i: Int, b: Bitmap) {
        val r = b.width.toFloat() / b.height
        ratios[i] = r
        lastRatio = r
    }

    suspend fun load(i: Int): Bitmap? {
        val key = "$mangaId:$i:${spec.maxW}"
        BitmapCache.get(key)?.let { remember(i, it); return it }
        return gate.withPermit {
            val hit = BitmapCache.get(key)
            if (hit != null) { remember(i, hit); return@withPermit hit }
            withContext(Dispatchers.IO) {
                try {
                    source.decode(i, spec)
                } catch (e: OutOfMemoryError) {
                    BitmapCache.clear(); null
                } catch (e: Exception) {
                    null
                }
            }?.also { BitmapCache.put(key, it); remember(i, it) }
        }
    }
}
