package com.litemanga.reader.reader

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerScope
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import android.view.KeyEvent
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.litemanga.reader.R
import com.litemanga.reader.library.label
import com.litemanga.reader.models.*
import com.litemanga.reader.settings.Prefs
import kotlinx.coroutines.launch

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun ReaderScreen(onBack: () -> Unit, onChapter: (Long, Int) -> Unit, vm: ReaderViewModel = viewModel()) {
    val st by vm.state.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    var showUi by remember { mutableStateOf(false) }

    ReaderSystemEffects(prefs, showUi)
    DisposableEffect(Unit) { onDispose { vm.saveNow() } }

    Box(Modifier.fillMaxSize().background(prefs.bg.color)) {
        when (val s = st) {
            ReaderState.Loading -> Column(
                Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator()
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.opening), color = prefs.bg.content)
            }
            is ReaderState.Error -> Column(
                Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(stringResource(s.res), color = prefs.bg.content, textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                Button(onClick = onBack) { Text(stringResource(R.string.back)) }
            }
            is ReaderState.Ready -> ReaderContent(s, prefs, vm, showUi, { showUi = it }, onBack, onChapter)
        }
    }
}

@Composable
private fun ReaderSystemEffects(prefs: Prefs, showBars: Boolean) {
    val activity = LocalContext.current.findActivity() ?: return
    val window = activity.window
    DisposableEffect(Unit) {
        onDispose {
            window.attributes = window.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            WindowCompat.getInsetsController(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
        }
    }
    LaunchedEffect(prefs.brightness) {
        window.attributes = window.attributes.apply {
            screenBrightness = if (prefs.brightness < 0f) WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE else prefs.brightness
        }
    }
    LaunchedEffect(prefs.orientation) {
        activity.requestedOrientation = when (prefs.orientation) {
            OrientationPref.AUTO -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            OrientationPref.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            OrientationPref.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
    }
    LaunchedEffect(prefs.keepOn) {
        if (prefs.keepOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
    // The system ignores show()/hide() that lands mid-animation or while the window has no focus, which left the
    // status/navigation bars hidden while the reader bars were visible. So apply it, apply it again shortly
    // after, and apply it again whenever the window regains focus.
    val wanted by rememberUpdatedState(showBars)
    fun applyBars() {
        val c = WindowCompat.getInsetsController(window, window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (wanted) c.show(WindowInsetsCompat.Type.systemBars()) else c.hide(WindowInsetsCompat.Type.systemBars())
    }
    DisposableEffect(Unit) {
        val l = android.view.ViewTreeObserver.OnWindowFocusChangeListener { if (it) applyBars() }
        window.decorView.viewTreeObserver.addOnWindowFocusChangeListener(l)
        onDispose { window.decorView.viewTreeObserver.removeOnWindowFocusChangeListener(l) }
    }
    LaunchedEffect(showBars) {
        applyBars()
        kotlinx.coroutines.delay(300)
        applyBars()
    }
}

private enum class Sheet { SETTINGS, BOOKMARKS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderContent(
    s: ReaderState.Ready, prefs: Prefs, vm: ReaderViewModel,
    showUi: Boolean, setUi: (Boolean) -> Unit, onBack: () -> Unit, onChapter: (Long, Int) -> Unit,
) {
    val page by vm.currentPage.collectAsStateWithLifecycle()
    val bookmarks by vm.bookmarks.collectAsStateWithLifecycle()
    val active by vm.active.collectAsStateWithLifecycle()
    val merged by vm.segs.collectAsStateWithLifecycle()
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    val rtl = prefs.direction == ReadingDirection.RTL
    // Long-strip chapters are shown as webtoon (full width) unless auto-detect is switched off.
    val mode = if (s.webtoon && prefs.autoWebtoon) ReaderMode.WEBTOON else prefs.mode
    val vertical = mode == ReaderMode.VERTICAL || mode == ReaderMode.WEBTOON
    val barColor = Color(0xFF15141A).copy(alpha = 0.92f)
    // With continuous reading the next chapter is appended below, so a tap must only scroll: "last page" there
    // is true for every appended chapter and a tap used to open the next chapter (skipping ahead).
    val continuousOn = prefs.continuous && vertical
    val atEnd = !continuousOn && (page >= s.pageCount - 1 || (mode == ReaderMode.TWO_PAGE && page + 1 >= s.pageCount - 1))
    // While reading an appended chapter, prev/next are relative to it, not to the chapter that was opened.
    val next = if (active != null) vm.neighbor(1) else s.next
    val prev = if (active != null) vm.neighbor(-1) else s.prev
    val aState by vm.appendState.collectAsStateWithLifecycle()
    val autoMerging = prefs.continuous && vertical && aState != Append.FAILED

    // Hardware volume keys (Settings > Keybind). Registered only while enabled and the reader is on screen, so the
    // system volume works normally everywhere else. Returning false hands the key back to the system.
    val keyAct by rememberUpdatedState({ code: Int ->
        val a = if (code == KeyEvent.KEYCODE_VOLUME_UP) prefs.volUp else prefs.volDown
        if (sheet != null) false else when (a) {
            KeyAction.NONE -> false
            KeyAction.NEXT_PAGE -> { vm.step(1); true }
            KeyAction.PREV_PAGE -> { vm.step(-1); true }
            KeyAction.SCROLL_DOWN -> { vm.scroll(0.4f); true }
            KeyAction.SCROLL_UP -> { vm.scroll(-0.4f); true }
            KeyAction.NEXT_CHAPTER -> { next?.let { onChapter(it.id, 0) }; true }
            KeyAction.PREV_CHAPTER -> { prev?.let { onChapter(it.id, -1) }; true }
        }
    })
    DisposableEffect(prefs.keybind) {
        if (prefs.keybind) KeyRouter.handler = { keyAct(it) }
        onDispose { KeyRouter.handler = null }
    }

    // Tap zones: 30% / 40% / 30%. Center toggles the controls. Forward tap on the last page opens the next chapter.
    val onTap: (Offset, IntSize) -> Unit = { p, size ->
        val f = if (vertical) p.y / size.height else p.x / size.width
        val forward = if (vertical || !rtl) 1 else -1
        val delta = when {
            f < 0.3f -> -forward
            f > 0.7f -> forward
            else -> 0
        }
        when {
            delta == 0 -> setUi(!showUi)
            delta > 0 && atEnd && next != null -> onChapter(next.id, 0)
            else -> vm.step(delta)
        }
    }

    Box(Modifier.fillMaxSize()) {
        key(mode, prefs.direction) { ReaderBody(mode, s, prefs, vm, onTap) { next?.let { onChapter(it.id, 0) } } }

        AnimatedVisibility(showUi, Modifier.align(Alignment.TopCenter), enter = fadeIn(), exit = fadeOut()) {
            Row(
                Modifier.fillMaxWidth().background(barColor).statusBarsPadding().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), tint = Color.White) }
                Text(
                    (active?.manga ?: s.manga).label(), Modifier.weight(1f), color = Color.White, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium,
                )
                val marked = bookmarks.any { it.page == page }
                IconButton({ vm.toggleBookmark() }) {
                    Icon(
                        if (marked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                        stringResource(R.string.bookmark), tint = Color.White,
                    )
                }
                IconButton({ sheet = Sheet.BOOKMARKS }) { Icon(Icons.Filled.FormatListBulleted, stringResource(R.string.bookmarks), tint = Color.White) }
                IconButton({ sheet = Sheet.SETTINGS }) { Icon(Icons.Filled.Tune, stringResource(R.string.reader_settings), tint = Color.White) }
            }
        }

        AnimatedVisibility(showUi, Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
            Column(
                Modifier.fillMaxWidth().background(barColor).navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                var drag by remember { mutableStateOf<Float?>(null) }
                val sliderCount = active?.count ?: s.pageCount // the appended chapter being read, not the first one
                if (sliderCount > 1) {
                    Slider(
                        value = drag ?: (active?.page ?: page).toFloat(), onValueChange = { drag = it },
                        onValueChangeFinished = { drag?.let { vm.goIn(it.toInt()) }; drag = null },
                        valueRange = 0f..(sliderCount - 1).toFloat(),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (prev != null || next != null) {
                        IconButton({ prev?.let { onChapter(it.id, -1) } }, enabled = prev != null) {
                            Icon(Icons.Filled.SkipPrevious, stringResource(R.string.prev_chapter), tint = Color.White.copy(alpha = if (prev != null) 1f else 0.3f))
                        }
                    }
                    Text(
                        "${active?.let { it.page + 1 } ?: ((drag?.toInt() ?: page) + 1)} / ${active?.count ?: s.pageCount}", Modifier.weight(1f),
                        color = Color.White, textAlign = TextAlign.Center,
                    )
                    if (prev != null || next != null) {
                        IconButton({ next?.let { onChapter(it.id, 0) } }, enabled = next != null) {
                            Icon(Icons.Filled.SkipNext, stringResource(R.string.next_chapter), tint = Color.White.copy(alpha = if (next != null) 1f else 0.3f))
                        }
                    }
                }
            }
        }

        if (!showUi && atEnd && next != null && merged.isEmpty() && !autoMerging) {
            Button(
                onClick = { onChapter(next.id, 0) },
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 40.dp),
            ) {
                Text(stringResource(R.string.next_chapter_title, next.label(false)), maxLines = 1)
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Filled.SkipNext, null)
            }
        }

        if (!showUi) {
            Text(
                "${active?.let { it.page + 1 } ?: (page + 1)} / ${active?.count ?: s.pageCount}", color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 6.dp)
                    .background(Color(0xFF15141A).copy(alpha = 0.8f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 2.dp),
            )
        }
    }

    sheet?.let { sh ->
        ModalBottomSheet(onDismissRequest = { sheet = null }) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp)) {
                when (sh) {
                    Sheet.SETTINGS -> ReaderPrefsPanel(prefs, vm)
                    Sheet.BOOKMARKS -> {
                        Text(stringResource(R.string.bookmarks), style = MaterialTheme.typography.titleMedium)
                        if (bookmarks.isEmpty()) {
                            Text(stringResource(R.string.no_bookmarks_reader), Modifier.padding(vertical = 16.dp))
                        }
                        bookmarks.forEach { b ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                TextButton({ vm.go(b.page); sheet = null }, Modifier.weight(1f)) {
                                    Text(stringResource(R.string.page_n, b.page + 1), Modifier.fillMaxWidth())
                                }
                                IconButton({ vm.deleteBookmark(b.page) }) { Icon(Icons.Filled.Delete, stringResource(R.string.delete)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderBody(
    mode: ReaderMode, s: ReaderState.Ready, prefs: Prefs, vm: ReaderViewModel,
    onTap: (Offset, IntSize) -> Unit, onNext: () -> Unit,
) {
    when (mode) {
        ReaderMode.SINGLE -> Paged(false, false, s, prefs, vm, onTap)
        ReaderMode.TWO_PAGE -> Paged(false, true, s, prefs, vm, onTap)
        ReaderMode.VERTICAL -> Paged(true, false, s, prefs, vm, onTap)
        ReaderMode.HORIZONTAL -> Continuous(false, s, prefs, vm, onTap, onNext)
        ReaderMode.WEBTOON -> Continuous(true, s, prefs, vm, onTap, onNext)
    }
}

@Composable
private fun Paged(
    vertical: Boolean, two: Boolean, s: ReaderState.Ready, prefs: Prefs, vm: ReaderViewModel,
    onTap: (Offset, IntSize) -> Unit,
) {
    val total = s.pageCount
    val div = if (two) 2 else 1
    val count = (total + div - 1) / div
    val rtl = prefs.direction == ReadingDirection.RTL
    val state = rememberPagerState(initialPage = (vm.currentPage.value / div).coerceIn(0, count - 1)) { count }

    LaunchedEffect(state) { snapshotFlow { state.currentPage }.collect { vm.onPage(it * div) } }
    LaunchedEffect(state) {
        vm.cmds.collect { c ->
            when (c) {
                is ReaderCmd.Go -> state.scrollToPage((c.page / div).coerceIn(0, count - 1))
                is ReaderCmd.GoIn -> state.scrollToPage((c.page / div).coerceIn(0, count - 1))
                is ReaderCmd.Step -> state.animateScrollToPage((state.currentPage + c.delta).coerceIn(0, count - 1))
                is ReaderCmd.Scroll -> state.animateScrollToPage((state.currentPage + if (c.fraction > 0) 1 else -1).coerceIn(0, count - 1))
            }
        }
    }
    LaunchedEffect(state.currentPage) { // warm the next pages
        for (d in 1..2) {
            val first = (state.currentPage + d) * div
            for (p in first until minOf(first + div, total)) launch { s.loader.load(p) }
        }
    }

    val content: @Composable PagerScope.(Int) -> Unit = { i ->
        ZoomBox(Modifier.fillMaxSize(), onTap = onTap) {
            if (two) Spread(i * div, total, s.loader, rtl, prefs.bg.content)
            else PageView(
                i, s.loader, if (prefs.fit == FitMode.WIDTH) PageLayout.SCROLL_WIDTH else PageLayout.BOX,
                tint = prefs.bg.content,
            )
        }
    }
    if (vertical) VerticalPager(state, Modifier.fillMaxSize(), pageSpacing = prefs.gap.dp, pageContent = content)
    else HorizontalPager(state, Modifier.fillMaxSize(), reverseLayout = rtl, pageSpacing = prefs.gap.dp, pageContent = content)
}

@Composable
private fun Spread(first: Int, total: Int, loader: PageLoader, rtl: Boolean, tint: Color) {
    Row(Modifier.fillMaxSize()) {
        val order = if (rtl) listOf(first + 1, first) else listOf(first, first + 1)
        order.forEachIndexed { pos, p ->
            Box(Modifier.weight(1f).fillMaxHeight()) {
                if (p < total) PageView(
                    p, loader, PageLayout.BOX, alignment = if (pos == 0) Alignment.CenterEnd else Alignment.CenterStart,
                    tint = tint,
                )
            }
        }
    }
}

@Composable
private fun Continuous(
    vertical: Boolean, s: ReaderState.Ready, prefs: Prefs, vm: ReaderViewModel,
    onTap: (Offset, IntSize) -> Unit, onNext: () -> Unit,
) {
    val total = s.pageCount
    val rtl = prefs.direction == ReadingDirection.RTL
    val list = rememberLazyListState(initialFirstVisibleItemIndex = vm.currentPage.value.coerceIn(0, total - 1))
    val goNext by rememberUpdatedState(onNext)
    val segs by vm.segs.collectAsStateWithLifecycle()
    val aState by vm.appendState.collectAsStateWithLifecycle()
    val merge = vertical && prefs.continuous // following chapters are appended below, no button needed
    val segsNow by rememberUpdatedState(segs)
    // Global item index -> (appended chapter or null for the main one, page inside it).
    fun locate(idx: Int): Pair<Seg?, Int> {
        if (idx < total) return null to idx
        var start = total
        for (sg in segsNow) {
            if (idx <= start + sg.count) return sg to (idx - start - 1).coerceAtLeast(0)
            start += sg.count + 1
        }
        // Past the last page = the loading/error row: still inside the last appended chapter.
        return segsNow.lastOrNull()?.let { it to it.count - 1 } ?: (null to total - 1)
    }
    val pullPx = with(LocalDensity.current) { 96.dp.toPx() }
    // Webtoon: keep dragging up past the end of the chapter -> open the next one (once).
    val autoNext = remember(list) {
        object : NestedScrollConnection {
            var pull = 0f
            var fired = false
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                if (available.y < 0f && !list.canScrollForward && segsNow.isEmpty() && !merge) {
                    pull -= available.y
                    if (pull > pullPx && !fired) { fired = true; goNext() }
                } else pull = 0f
                return Offset.Zero
            }
        }
    }

    LaunchedEffect(list) {
        snapshotFlow {
            val info = list.layoutInfo
            if (info.visibleItemsInfo.isNotEmpty() && !list.canScrollForward) info.totalItemsCount - 1 else list.firstVisibleItemIndex
        }.collect { idx ->
            val (sg, pg) = locate(idx)
            if (sg == null) vm.onPage(pg) else vm.onPage(total - 1)
            vm.onSeg(sg, pg)
            if (merge && idx >= list.layoutInfo.totalItemsCount - 4) vm.appendNext()
        }
    }
    LaunchedEffect(list) {
        vm.cmds.collect { c ->
            when (c) {
                is ReaderCmd.Go -> list.scrollToItem(c.page.coerceIn(0, total - 1))
                is ReaderCmd.GoIn -> {
                    val a = vm.active.value
                    var start = total // index of the first page of the chapter being read
                    var count = total
                    if (a != null) for (sg in segsNow) {
                        start += 1 // header row
                        if (sg.manga.id == a.manga.id) { count = sg.count; break }
                        start += sg.count
                    }
                    list.scrollToItem(if (a == null) c.page.coerceIn(0, total - 1) else start + c.page.coerceIn(0, count - 1))
                }
                is ReaderCmd.Step ->
                    if (vertical) list.animateScrollBy(c.delta * list.layoutInfo.viewportSize.height * 0.85f)
                    else list.animateScrollToItem((list.firstVisibleItemIndex + c.delta).coerceIn(0, total - 1))
                is ReaderCmd.Scroll ->
                    if (vertical) list.animateScrollBy(c.fraction * list.layoutInfo.viewportSize.height)
                    else list.animateScrollToItem((list.firstVisibleItemIndex + if (c.fraction > 0) 1 else -1).coerceIn(0, total - 1))
            }
        }
    }

    if (vertical) {
        ZoomBox(Modifier.fillMaxSize(), scroll = list, onTap = onTap) {
            LazyColumn(Modifier.fillMaxSize().nestedScroll(autoNext), state = list, verticalArrangement = Arrangement.spacedBy(prefs.gap.dp)) {
                items(total, key = { it }) { i ->
                    PageView(i, s.loader, PageLayout.WEBTOON, Modifier.fillMaxWidth(), tint = prefs.bg.content)
                }
                segs.forEach { sg ->
                    item(key = "h${sg.manga.id}") {
                        Column(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            HorizontalDivider(Modifier.padding(horizontal = 48.dp), color = prefs.bg.content.copy(alpha = 0.35f))
                            Text(
                                sg.manga.label(), Modifier.padding(top = 20.dp, start = 16.dp, end = 16.dp), color = prefs.bg.content,
                                textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium,
                            )
                        }
                    }
                    items(sg.count, key = { "${sg.manga.id}:$it" }) { i ->
                        PageView(i, sg.loader, PageLayout.WEBTOON, Modifier.fillMaxWidth(), tint = prefs.bg.content)
                    }
                }
                if (merge && aState != Append.IDLE) item(key = "append-state") {
                    Column(Modifier.fillMaxWidth().padding(vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (aState == Append.LOADING) {
                            CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                            Text(stringResource(R.string.chapter_loading), Modifier.padding(top = 12.dp), color = prefs.bg.content)
                        } else {
                            Text(stringResource(R.string.chapter_load_failed), color = prefs.bg.content)
                            Button({ vm.appendNext(retry = true) }, Modifier.padding(top = 12.dp)) { Text(stringResource(R.string.retry)) }
                        }
                    }
                }
            }
        }
    } else {
        LazyRow(
            Modifier.fillMaxSize(), state = list, reverseLayout = rtl,
            horizontalArrangement = Arrangement.spacedBy(prefs.gap.dp),
        ) {
            items(total, key = { it }) { i ->
                ZoomBox(Modifier.fillParentMaxSize(), onTap = onTap) {
                    PageView(
                        i, s.loader, if (prefs.fit == FitMode.WIDTH) PageLayout.SCROLL_WIDTH else PageLayout.BOX,
                        tint = prefs.bg.content,
                    )
                }
            }
        }
    }
}

private enum class PageLayout { BOX, SCROLL_WIDTH, WEBTOON }

private sealed interface PageState {
    data object Loading : PageState
    data object Failed : PageState
    class Ok(val img: androidx.compose.ui.graphics.ImageBitmap) : PageState
}

@Composable
private fun PageView(
    index: Int, loader: PageLoader, layout: PageLayout, modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.Center, tint: Color,
) {
    val st by produceState<PageState>(PageState.Loading, index, loader) {
        value = loader.load(index)?.let { PageState.Ok(it.asImageBitmap()) } ?: PageState.Failed
    }
    when (val p = st) {
        is PageState.Ok -> when (layout) {
            PageLayout.BOX -> Image(p.img, null, modifier.fillMaxSize(), alignment = alignment, contentScale = ContentScale.Fit)
            PageLayout.SCROLL_WIDTH -> Box(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Image(p.img, null, Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
            }
            PageLayout.WEBTOON -> Image(p.img, null, modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
        }
        else -> Box(
            if (layout == PageLayout.WEBTOON) modifier.fillMaxWidth().aspectRatio(loader.ratio(index)) else modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            if (p == PageState.Loading) CircularProgressIndicator(Modifier.size(28.dp), color = tint, strokeWidth = 2.dp)
            else Text(stringResource(R.string.page_error, index + 1), color = tint, textAlign = TextAlign.Center, modifier = Modifier.padding(16.dp))
        }
    }
}
