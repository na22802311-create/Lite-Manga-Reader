package com.litemanga.reader.reader

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.litemanga.reader.utils.BitmapDecoder
import java.io.Closeable
import java.io.InputStream

data class DecodeSpec(val maxW: Int, val cfg: Bitmap.Config, val maxPixels: Int = 8_000_000)

/** A readable book: knows its page count and decodes one page at a time. */
abstract class PageSource : Closeable {
    abstract val pageCount: Int
    abstract fun decode(index: Int, spec: DecodeSpec): Bitmap?
}

/** Pages that are image streams (zip entry, extracted file, SAF document, single image). */
class ImageEntrySource(
    override val pageCount: Int,
    private val opener: (Int) -> InputStream?,
    private val onClose: () -> Unit = {},
) : PageSource() {
    override fun decode(index: Int, spec: DecodeSpec): Bitmap? =
        BitmapDecoder.decode({ opener(index) }, spec)

    override fun close() = onClose()
}

class PdfSource(private val pfd: ParcelFileDescriptor) : PageSource() {
    private val renderer = PdfRenderer(pfd)
    override val pageCount: Int get() = renderer.pageCount

    override fun decode(index: Int, spec: DecodeSpec): Bitmap? = synchronized(renderer) {
        renderer.openPage(index).use { p ->
            var w = spec.maxW
            var h = (p.height.toFloat() * w / p.width).toInt().coerceAtLeast(1)
            while (w.toLong() * h > spec.maxPixels) { w /= 2; h /= 2 }
            Bitmap.createBitmap(w.coerceAtLeast(1), h.coerceAtLeast(1), Bitmap.Config.ARGB_8888).also {
                it.eraseColor(Color.WHITE)
                p.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            }
        }
    }

    override fun close() {
        runCatching { renderer.close() }
        runCatching { pfd.close() }
    }
}
