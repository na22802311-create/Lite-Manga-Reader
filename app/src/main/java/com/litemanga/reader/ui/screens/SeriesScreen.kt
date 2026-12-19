package com.litemanga.reader.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.litemanga.reader.R
import com.litemanga.reader.library.chapterOrder
import com.litemanga.reader.library.isFinished
import com.litemanga.reader.library.label
import com.litemanga.reader.ui.AppViewModel
import com.litemanga.reader.ui.components.MangaActions
import com.litemanga.reader.ui.components.MangaRow
import com.litemanga.reader.ui.components.infoLine

/** Chapter list of one series (= one folder). */
@Composable
fun SeriesScreen(name: String, vm: AppViewModel, onBack: () -> Unit, onOpen: (Long, Int) -> Unit) {
    val lib by vm.lib.collectAsStateWithLifecycle()
    val actions = MangaActions(vm::toggleFavorite, vm::remove)
    var desc by rememberSaveable { mutableStateOf(false) }
    val asc = remember(lib.all, name) { chapterOrder(lib.all.filter { it.folder == name }) }

    BackHandler(onBack = onBack)
    LaunchedEffect(asc.isEmpty(), lib.loaded) { if (lib.loaded && asc.isEmpty()) onBack() }
    if (asc.isEmpty()) return

    val chapters = if (desc) asc.reversed() else asc
    val last = asc.filter { it.lastReadAt != null }.maxByOrNull { it.lastReadAt ?: 0L }
    // Resume the last chapter, or the one after it when it is finished.
    val target = when {
        last == null -> asc.first()
        last.isFinished() -> asc.getOrNull(asc.indexOf(last) + 1) ?: last
        else -> last
    }
    val resume = last != null && target.id == last.id

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
            Text(
                name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
            )
            IconButton({ desc = !desc }) { Icon(Icons.Filled.Sort, stringResource(R.string.sort)) }
        }
        LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
            item {
                Button(
                    { onOpen(target.id, if (resume) -1 else 0) },
                    Modifier.fillMaxWidth().padding(bottom = 8.dp).height(52.dp), shape = MaterialTheme.shapes.large,
                ) {
                    Icon(Icons.Filled.PlayArrow, null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(if (last == null) R.string.start_with else R.string.continue_with, target.label(false)),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            items(chapters, key = { it.id }) { m ->
                val status = when {
                    m.isFinished() -> stringResource(R.string.chapter_finished)
                    m.maxPage >= 0 -> stringResource(R.string.chapter_progress, m.lastPage + 1, m.pageCount)
                    else -> stringResource(R.string.chapter_unread)
                }
                MangaRow(m, actions, subtitle = "$status • ${infoLine(m)}", showSeries = false) { onOpen(m.id, -1) }
            }
        }
    }
}
