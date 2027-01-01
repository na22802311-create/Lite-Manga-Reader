package com.litemanga.reader.ui

import android.app.Application
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.viewModelScope
import com.litemanga.reader.App
import com.litemanga.reader.R
import com.litemanga.reader.database.BookmarkWithTitle
import com.litemanga.reader.database.MangaEntity
import com.litemanga.reader.library.LibraryRepository
import com.litemanga.reader.library.NsfwTitles
import com.litemanga.reader.library.isAdult
import com.litemanga.reader.models.SortOrder
import com.litemanga.reader.settings.Prefs
import com.litemanga.reader.settings.PrefsViewModel
import com.litemanga.reader.utils.CacheManager
import com.litemanga.reader.utils.NaturalOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class Msg(@StringRes val res: Int, val args: List<Any> = emptyList())

data class Stats(val manga: Int = 0, val favorites: Int = 0, val started: Int = 0, val pagesRead: Int = 0)

data class LibState(
    val loaded: Boolean = false,
    val all: List<MangaEntity> = emptyList(),
    val visible: List<MangaEntity> = emptyList(),
    val history: List<MangaEntity> = emptyList(),
    val favorites: List<MangaEntity> = emptyList(),
    val recent: List<MangaEntity> = emptyList(),
    val stats: Stats = Stats(),
)

class AppViewModel(app: Application) : PrefsViewModel(app) {
    private val a = app as App
    private val repo = a.repo

    val prefs: StateFlow<Prefs?> = settings.flow.stateIn(viewModelScope, SharingStarted.Eagerly, null as Prefs?)
    val query = MutableStateFlow("")
    val searchOpen = MutableStateFlow(false)
    /** null = idle, otherwise number of items processed so far. */
    val busy = MutableStateFlow<Int?>(null)
    val cacheBytes = MutableStateFlow(0L)
    val messages = Channel<Msg>(Channel.BUFFERED)
    val openRequests = Channel<Long>(Channel.BUFFERED)
    val updater = com.litemanga.reader.update.Updater(app, viewModelScope)

    // Flips to true once the bundled NSFW title list is loaded, which re-runs build().
    private val titlesReady = MutableStateFlow(false)
    init {
        viewModelScope.launch(Dispatchers.IO) {
            // A missing file just means no title list.
            runCatching { app.assets.open("nsfw_titles.txt").bufferedReader().useLines { NsfwTitles.load(it) } }
            titlesReady.value = true
        }
    }

    val lib: StateFlow<LibState> = combine(repo.manga, query, settings.flow, titlesReady) { all, q, p, _ -> build(all, q, p) }
        .flowOn(Dispatchers.Default) // adult filter scans the whole library; keep it off the UI thread
        .stateIn(viewModelScope, SharingStarted.Eagerly, LibState())
    // Bookmarks of hidden (18+) manga are hidden too.
    val bookmarks: StateFlow<List<BookmarkWithTitle>> =
        combine(repo.bookmarks, lib) { b, l ->
            val ids = l.all.mapTo(HashSet()) { it.id }
            b.filter { it.mangaId in ids }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private fun build(src: List<MangaEntity>, q: String, p: Prefs): LibState {
        val all = if (p.showAdult) src else src.filterNot { it.isAdult() }
        val filtered = if (q.isBlank()) all else all.filter { it.title.contains(q.trim(), ignoreCase = true) || it.folder.contains(q.trim(), ignoreCase = true) }
        val visible = when (p.sort) {
            SortOrder.NAME -> filtered.sortedWith { x, y -> NaturalOrder.compare(x.title, y.title) }
            SortOrder.NEWEST -> filtered.sortedByDescending { it.addedAt }
            SortOrder.LAST_READ -> filtered.sortedByDescending { it.lastReadAt ?: 0L }
        }
        return LibState(
            loaded = true,
            all = all,
            visible = visible,
            history = all.filter { it.lastReadAt != null }.sortedByDescending { it.lastReadAt },
            favorites = all.filter { it.favorite }.sortedWith { x, y -> NaturalOrder.compare(x.title, y.title) },
            recent = all.sortedByDescending { it.addedAt }.take(12),
            stats = Stats(
                manga = all.size,
                favorites = all.count { it.favorite },
                started = all.count { it.maxPage >= 0 },
                pagesRead = all.sumOf { it.maxPage + 1 },
            ),
        )
    }

    private fun say(res: Int, vararg args: Any) { messages.trySend(Msg(res, args.toList())) }

    private fun report(r: LibraryRepository.Result) =
        say(R.string.import_result, r.added, r.duplicate, r.unsupported, r.failed)

    private fun runBusy(block: suspend () -> Unit) {
        viewModelScope.launch {
            busy.value = 0
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                say(R.string.err_import)
            } finally {
                busy.value = null
            }
        }
    }

    fun importFiles(uris: List<Uri>) {
        if (uris.isNotEmpty()) runBusy { report(repo.importFiles(uris)) }
    }

    fun scanFolder(uri: Uri) = runBusy { report(repo.scanFolder(uri) { busy.value = it }) }

    fun openExternal(uri: Uri) {
        viewModelScope.launch {
            val id = runCatching { repo.addExternal(uri) }.getOrNull()
            if (id != null) openRequests.send(id) else say(R.string.err_open_external)
        }
    }

    fun toggleFavorite(m: MangaEntity) { viewModelScope.launch { repo.setFavorite(m.id, !m.favorite) } }
    fun remove(m: MangaEntity) { viewModelScope.launch { repo.remove(m.id); say(R.string.removed_from_library) } }
    fun removeSeries(list: List<MangaEntity>) {
        viewModelScope.launch { runCatching { repo.removeAll(list.map { it.id }) }.onSuccess { say(R.string.removed_from_library) } }
    }
    fun clearHistory() { viewModelScope.launch { repo.clearHistory() } }
    fun deleteBookmark(b: BookmarkWithTitle) { viewModelScope.launch { repo.deleteBookmark(b.mangaId, b.page) } }

    fun openSearch() { searchOpen.value = true }

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            val ok = runCatching { repo.exportBackup(uri) }.isSuccess
            say(if (ok) R.string.backup_done else R.string.backup_failed)
        }
    }

    fun importBackup(uri: Uri) {
        viewModelScope.launch {
            val n = runCatching { repo.importBackup(uri) }.getOrNull()
            if (n == null) say(R.string.restore_failed) else say(R.string.restore_done, n)
        }
    }

    fun refreshCache() {
        viewModelScope.launch {
            cacheBytes.value = withContext(Dispatchers.IO) { CacheManager.sizeBytes(a) }
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { CacheManager.clear(a) }
            refreshCache()
            say(R.string.cache_cleared)
        }
    }
}
