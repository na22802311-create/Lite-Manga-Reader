package com.litemanga.reader.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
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
import com.litemanga.reader.utils.NaturalOrder

@Composable
fun LibraryScreen(vm: AppViewModel, onOpen: (Long, Int) -> Unit) {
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
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
            )
            IconButton({ if (searchOpen) { vm.searchOpen.value = false; vm.query.value = "" } else vm.openSearch() }) {
                Icon(if (searchOpen) Icons.Filled.Close else Icons.Filled.Search, stringResource(R.string.search))
            }
            IconButton({ vm.set(K.GROUP, !p.groupByFolder) }) {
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
            )
        }
        if (lib.loaded && lib.visible.isEmpty()) {
            EmptyState(if (lib.all.isEmpty()) R.string.library_empty else R.string.no_results, Modifier.weight(1f))
        } else {
            MangaCollection(lib.visible, p.grid, p.groupByFolder, actions, onOpen)
        }
    }
}

/** Grid or list of manga, optionally grouped under folder headers. Shared by Library and Favorites. */
@Composable
fun MangaCollection(
    list: List<MangaEntity>, grid: Boolean, grouped: Boolean, actions: MangaActions, onOpen: (Long, Int) -> Unit,
) {
    val importedLabel = stringResource(R.string.folder_imported)
    val sections: List<Pair<String?, List<MangaEntity>>> =
        if (!grouped) listOf(null to list)
        else list.groupBy { it.folder.ifBlank { importedLabel } }.toList()
            .sortedWith { a, b -> NaturalOrder.compare(a.first, b.first) }

    if (grid) {
        LazyVerticalGrid(
            GridCells.Adaptive(108.dp), contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            sections.forEach { (title, group) ->
                if (title != null) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "h:$title") {
                        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
                items(group, key = { it.id }) { m -> MangaCard(m, actions) { onOpen(m.id, -1) } }
            }
        }
    } else {
        LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
            sections.forEach { (title, group) ->
                if (title != null) {
                    item(key = "h:$title") {
                        Text(
                            title, Modifier.padding(top = 12.dp, bottom = 4.dp),
                            style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                items(group, key = { it.id }) { m -> MangaRow(m, actions) { onOpen(m.id, -1) } }
            }
        }
    }
}
