package com.litemanga.reader.reader

import android.app.ActivityManager
import android.app.Application
import android.graphics.Bitmap
import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.litemanga.reader.App
import com.litemanga.reader.R
import com.litemanga.reader.database.BookmarkEntity
import com.litemanga.reader.database.MangaEntity
import com.litemanga.reader.settings.Prefs
import com.litemanga.reader.settings.PrefsViewModel
import com.litemanga.reader.library.chapterOrder
import com.litemanga.reader.utils.Thumbs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException

sealed interface ReaderState {
    data object Loading : ReaderState
    data class Error(@StringRes val res: Int) : ReaderState
    class Ready(
        val manga: MangaEntity, val pageCount: Int, val loader: PageLoader,
        /** Pages look like long vertical strips -> read as webtoon. */
        val webtoon: Boolean,
        val prev: MangaEntity?, val next: MangaEntity?,
    ) : ReaderState
}

/** A following chapter appended below the current one in webtoon mode (seamless reading). */
class Seg(val manga: MangaEntity, val source: PageSource, val loader: PageLoader) {
    val count get() = source.pageCount
}

enum class Append { IDLE, LOADING, FAILED }

/** Chapter the reader is currently inside when it is an appended one. */
class Active(val manga: MangaEntity, val page: Int, val count: Int)

sealed interface ReaderCmd {
    data class Go(val page: Int) : ReaderCmd
    /** Page inside the chapter being read, which may be an appended one (used by the slider). */
    data class GoIn(val page: Int) : ReaderCmd
    /** +1 = next page in reading order, -1 = previous. */
    data class Step(val delta: Int) : ReaderCmd
    /** Small scroll by [fraction] of the viewport (vertical lists); a paged reader just turns one page. */
    data class Scroll(val fraction: Float) : ReaderCmd
}

class ReaderViewModel(app: Application, handle: SavedStateHandle) : PrefsViewModel(app) {
    private val id: Long = handle["id"] ?: -1L
    private val startArg: Int = handle["page"] ?: -1
    private val a = app as App
    private val dao = a.db.manga()
    private val bmDao = a.db.bookmarks()

    val state = MutableStateFlow<ReaderState>(ReaderState.Loading)
    val currentPage = MutableStateFlow(0)
    val cmds = MutableSharedFlow<ReaderCmd>(extraBufferCapacity = 8)
    val prefs: StateFlow<Prefs> = settings.flow.stateIn(viewModelScope, SharingStarted.Eagerly, Prefs())
    val bookmarks: StateFlow<List<BookmarkEntity>> =
        bmDao.forManga(id).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private var source: PageSource? = null
    private var saved = -1
    private var siblings: List<MangaEntity> = emptyList()
    private var spec: DecodeSpec? = null
    private var limit = 0L
    private var appending = false
    val appendState = MutableStateFlow(Append.IDLE)
    val segs = MutableStateFlow<List<Seg>>(emptyList())
    val active = MutableStateFlow<Active?>(null)

    init {
        viewModelScope.launch { open() }
    }

    @OptIn(FlowPreview::class)
    private suspend fun open() {
        try {
            val p0 = settings.flow.first()
            limit = p0.cacheMb * 1024L * 1024L
            val ctx = getApplication<Application>()
            val (m, src) = withContext(Dispatchers.IO) {
                val m = dao.get(id) ?: throw FileNotFoundException()
                val src = Sources.open(ctx, m, limit)
                if (src.pageCount == 0) { src.close(); throw java.io.IOException("empty") }
                if (src.pageCount != m.pageCount || !m.hasCover) {
                    dao.setMeta(id, src.pageCount, m.hasCover || Thumbs.make(ctx, id, src))
                }
                m to src
            }
            source = src
            val dm = ctx.resources.displayMetrics
            val w = minOf(dm.widthPixels, dm.heightPixels).coerceAtLeast(480)
            val low = ctx.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true
            val ds = DecodeSpec(w, if (low) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888)
            spec = ds
            val loader = PageLoader(id, src, ds)
            currentPage.value = (if (startArg >= 0) startArg else m.lastPage).coerceIn(0, src.pageCount - 1)

            // Neighbouring chapters = other entries of the same folder, in natural order.
            siblings = if (m.folder.isBlank()) emptyList()
            else chapterOrder(withContext(Dispatchers.IO) { dao.byFolder(m.folder) })
            val idx = siblings.indexOfFirst { it.id == id }
            val prev = if (idx > 0) siblings[idx - 1] else null
            val next = if (idx >= 0) siblings.getOrNull(idx + 1) else null
            val webtoon = p0.autoWebtoon && looksLikeWebtoon(loader, src.pageCount)

            state.value = ReaderState.Ready(m, src.pageCount, loader, webtoon, prev, next)
            currentPage.debounce(600).collect { save(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            state.value = ReaderState.Error(errorRes(e))
        }
    }

    /** Samples first / middle / last page: mostly very tall (w/h < 0.5) means a long-strip chapter. */
    private suspend fun looksLikeWebtoon(loader: PageLoader, count: Int): Boolean {
        val sample = listOf(0, count / 2, count - 1).distinct()
        var tall = 0
        for (i in sample) {
            val b = loader.load(i) ?: continue
            if (b.width.toFloat() / b.height < 0.5f) tall++
        }
        return tall * 2 > sample.size
    }

    private fun errorRes(e: Throwable): Int = when {
        e is FileNotFoundException -> R.string.err_missing
        e.javaClass.simpleName.contains("V5") -> R.string.err_rar5
        e is OutOfMemoryError -> R.string.err_memory
        else -> R.string.err_open
    }

    private suspend fun save(page: Int) {
        if (page == saved) return
        saved = page
        dao.saveProgress(id, page, System.currentTimeMillis())
    }

    fun saveNow() {
        if (state.value is ReaderState.Ready) a.appScope.launch { save(currentPage.value) }
        active.value?.let { ac -> a.appScope.launch { dao.saveProgress(ac.manga.id, ac.page, System.currentTimeMillis()) } }
    }

    /** Opens the chapter after the last appended one (or after this one) and adds it below. */
    fun appendNext(retry: Boolean = false) {
        if (!prefs.value.continuous || appending) return
        if (appendState.value == Append.FAILED && !retry) return // wait for the Retry button
        val last = segs.value.lastOrNull()?.manga ?: (state.value as? ReaderState.Ready)?.manga ?: return
        val nxt = siblings.getOrNull(siblings.indexOfFirst { it.id == last.id } + 1) ?: return
        if (nxt.id == id || segs.value.any { it.manga.id == nxt.id }) return // never load a chapter twice
        val ds = spec ?: return
        appending = true
        appendState.value = Append.LOADING
        viewModelScope.launch {
            try {
                val src = withContext(Dispatchers.IO) {
                    Sources.open(getApplication<Application>(), nxt, limit).also { if (it.pageCount == 0) { it.close(); throw java.io.IOException("empty") } }
                }
                segs.value = segs.value + Seg(nxt, src, PageLoader(nxt.id, src, ds))
                appendState.value = Append.IDLE
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                appendState.value = Append.FAILED // chapters above stay readable
            } finally {
                appending = false
            }
        }
    }

    /** Chapter before (-1) / after (+1) the one being read, which may be an appended one. */
    fun neighbor(delta: Int): MangaEntity? {
        val cur = active.value?.manga?.id ?: id
        val i = siblings.indexOfFirst { it.id == cur }
        return if (i < 0) null else siblings.getOrNull(i + delta)
    }

    /** Reports the page inside an appended chapter (null = still in the main chapter). */
    fun onSeg(seg: Seg?, page: Int) {
        val cur = active.value
        if (seg == null) { if (cur != null) active.value = null; return }
        if (cur?.manga?.id == seg.manga.id && cur.page == page) return
        active.value = Active(seg.manga, page, seg.count)
        viewModelScope.launch { dao.saveProgress(seg.manga.id, page, System.currentTimeMillis()) }
    }

    fun onPage(i: Int) { currentPage.value = i }
    fun go(page: Int) { cmds.tryEmit(ReaderCmd.Go(page)) }
    fun goIn(page: Int) { cmds.tryEmit(ReaderCmd.GoIn(page)) }
    fun step(delta: Int) { cmds.tryEmit(ReaderCmd.Step(delta)) }
    fun scroll(fraction: Float) { cmds.tryEmit(ReaderCmd.Scroll(fraction)) }

    fun toggleBookmark() {
        if (active.value != null) return
        viewModelScope.launch(Dispatchers.IO) {
            val p = currentPage.value
            if (bookmarks.value.any { it.page == p }) bmDao.delete(id, p)
            else bmDao.insert(BookmarkEntity(mangaId = id, page = p, createdAt = System.currentTimeMillis()))
        }
    }

    fun deleteBookmark(page: Int) {
        viewModelScope.launch(Dispatchers.IO) { bmDao.delete(id, page) }
    }

    override fun onCleared() {
        runCatching { source?.close() }
        segs.value.forEach { runCatching { it.source.close() } }
    }
}
