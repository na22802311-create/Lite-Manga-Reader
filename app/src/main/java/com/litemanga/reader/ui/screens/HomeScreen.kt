package com.litemanga.reader.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.litemanga.reader.R
import com.litemanga.reader.database.MangaEntity
import com.litemanga.reader.ui.AppViewModel
import com.litemanga.reader.ui.components.*

@Composable
fun HomeScreen(vm: AppViewModel, onOpen: (Long, Int) -> Unit, onSearch: () -> Unit) {
    val lib by vm.lib.collectAsStateWithLifecycle()
    val actions = MangaActions(vm::toggleFavorite, vm::remove)
    LazyColumn(
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.app_name), Modifier.weight(1f),
                    style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                )
                FilledTonalIconButton(onSearch) { Icon(Icons.Filled.Search, stringResource(R.string.search)) }
            }
        }
        item { ImportButton(vm, Modifier.fillMaxWidth()) }
        if (lib.loaded && lib.all.isEmpty()) {
            item { EmptyState(R.string.library_empty) }
        } else {
            shelf(R.string.continue_reading, lib.history.take(10), actions) { onOpen(it.id, -1) }
            shelf(R.string.recently_added, lib.recent, actions) { onOpen(it.id, -1) }
            shelf(R.string.tab_favorites, lib.favorites.take(10), actions) { onOpen(it.id, -1) }
        }
    }
}

private fun LazyListScope.shelf(
    @StringRes title: Int, list: List<MangaEntity>, actions: MangaActions, onClick: (MangaEntity) -> Unit,
) {
    if (list.isEmpty()) return
    item {
        Column {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 12.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(list, key = { it.id }) { m -> MangaCard(m, actions, Modifier.width(112.dp)) { onClick(m) } }
            }
        }
    }
}
