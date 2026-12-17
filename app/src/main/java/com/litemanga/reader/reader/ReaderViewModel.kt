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
    class Ready(val manga: MangaEntity, val pageCount: Int, val loader: PageLoader) : ReaderState
}

sealed interface ReaderCmd {
    data class Go(val page: Int) : ReaderCmd
    /** +1 = next page in reading order, -1 = previous. */
    data class Step(val delta: Int) : ReaderCmd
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

    init {
        viewModelScope.launch { open() }
    }

    @OptIn(FlowPreview::class)
    private suspend fun open() {
        try {
            val limit = settings.flow.first().cacheMb * 1024L * 1024L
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
            val loader = PageLoader(id, src, DecodeSpec(w, if (low) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888))
            currentPage.value = (if (startArg >= 0) startArg else m.lastPage).coerceIn(0, src.pageCount - 1)
            state.value = ReaderState.Ready(m, src.pageCount, loader)
            currentPage.debounce(600).collect { save(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            state.value = ReaderState.Error(errorRes(e))
        }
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
    }

    fun onPage(i: Int) { currentPage.value = i }
    fun go(page: Int) { cmds.tryEmit(ReaderCmd.Go(page)) }
    fun step(delta: Int) { cmds.tryEmit(ReaderCmd.Step(delta)) }

    fun toggleBookmark() {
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
    }
}
