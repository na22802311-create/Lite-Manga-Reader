package com.litemanga.reader.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.litemanga.reader.R
import com.litemanga.reader.database.MangaEntity
import com.litemanga.reader.models.SortOrder
import com.litemanga.reader.settings.K
import com.litemanga.reader.ui.AppViewModel
import com.litemanga.reader.ui.components.*
import com.litemanga.reader.library.LibItem
import com.litemanga.reader.library.buildItems
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun LibraryScreen(vm: AppViewModel, onOpen: (Long, Int) -> Unit, onOpenSeries: (String) -> Unit) {
    val lib by vm.lib.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val searchOpen by vm.searchOpen.collectAsStateWithLifecycle()
    val p = prefs ?: return
    val actions = MangaActions(vm::toggleFavorite, vm::remove)
    var sortMenu by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.tab_library), Modifier.weight(1f),
                style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
            )
            IconButton({ if (searchOpen) { vm.searchOpen.value = false; vm.query.value = "" } else vm.openSearch() }) {
                Icon(if (searchOpen) Icons.Filled.Close else Icons.Filled.Search, stringResource(R.string.search))
            }
            IconButton(
                { vm.set(K.GROUP, !p.groupByFolder) },
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = if (p.groupByFolder) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                ),
            ) {
                Icon(
                    Icons.Filled.Folder, stringResource(R.string.group_by_folder),
                    tint = if (p.groupByFolder) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton({ vm.set(K.GRID, !p.grid) }) {
                Icon(if (p.grid) Icons.Filled.ViewList else Icons.Filled.GridView, stringResource(R.string.toggle_view))
            }
            Box {
                IconButton({ sortMenu = true }) { Icon(Icons.Filled.Sort, stringResource(R.string.sort)) }
                DropdownMenu(sortMenu, { sortMenu = false }) {
                    SortOrder.entries.forEach { s ->
                        DropdownMenuItem(
                            text = { Text(stringResource(s.label)) },
                            leadingIcon = { RadioButton(p.sort == s, null) },
                            onClick = { sortMenu = false; vm.setEnum(K.SORT, s) },
                        )
                    }
                }
            }
        }
        if (searchOpen) {
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { focus.requestFocus() }
            OutlinedTextField(
                query, { vm.query.value = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp).focusRequester(focus),
                placeholder = { Text(stringResource(R.string.search_hint)) }, singleLine = true,
                shape = MaterialTheme.shapes.large,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedBorderColor = Color.Transparent,
                ),
            )
        }
        if (lib.loaded && lib.visible.isEmpty()) {
            EmptyState(if (lib.all.isEmpty()) R.string.library_empty else R.string.no_results, Modifier.weight(1f))
        } else {
            MangaCollection(lib.visible, p.grid, p.groupByFolder, p.sort, actions, onOpen, onOpenSeries, vm::removeSeries)
        }
    }
}

private class ItemsMemo(val list: List<MangaEntity>, val grouped: Boolean, val sort: SortOrder, val items: List<LibItem>)

private var lastItems: ItemsMemo? = null // main thread only

/** Grid or list of manga. With [grouped], folders holding several chapters collapse into one series card. */
@Composable
fun MangaCollection(
    list: List<MangaEntity>, grid: Boolean, grouped: Boolean, sort: SortOrder, actions: MangaActions,
    onOpen: (Long, Int) -> Unit, onOpenSeries: (String) -> Unit, onRemoveSeries: (List<MangaEntity>) -> Unit,
) {
    // Grouping + sorting ~2000 entries is heavy. It used to run on the main thread every time this tab opened,
    // which made switching tabs lag. Now it runs in the background, and the last result is kept so coming
    // back to the tab shows the list at once.
    val hit = lastItems?.takeIf { it.list === list && it.grouped == grouped && it.sort == sort }
    val entries by produceState(hit?.items ?: emptyList(), list, grouped, sort) {
        val cached = lastItems?.takeIf { it.list === list && it.grouped == grouped && it.sort == sort }
        value = cached?.items ?: withContext(Dispatchers.Default) { buildItems(list, grouped, sort) }
            .also { lastItems = ItemsMemo(list, grouped, sort, it) }
    }
    if (grid) {
        LazyVerticalGrid(
            GridCells.Adaptive(108.dp), contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            items(entries, key = { it.key }) { item ->
                when (item) {
                    is LibItem.Single -> MangaCard(item.m, actions) { onOpen(item.m.id, -1) }
                    is LibItem.Series -> SeriesCard(item.g, onRemoveSeries) { onOpenSeries(item.g.name) }
                }
            }
        }
    } else {
        LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
            items(entries, key = { it.key }) { item ->
                when (item) {
                    is LibItem.Single -> MangaRow(item.m, actions) { onOpen(item.m.id, -1) }
                    is LibItem.Series -> SeriesRow(item.g, onRemoveSeries) { onOpenSeries(item.g.name) }
                }
            }
        }
    }
}
