package com.litemanga.reader.ui.screens

import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.litemanga.reader.R
import com.litemanga.reader.models.SortOrder
import com.litemanga.reader.ui.AppViewModel
import com.litemanga.reader.ui.components.*

@Composable
fun FavoritesScreen(vm: AppViewModel, onOpen: (Long, Int) -> Unit) {
    val lib by vm.lib.collectAsStateWithLifecycle()
    val bookmarks by vm.bookmarks.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val actions = MangaActions(vm::toggleFavorite, vm::remove)
    var tab by rememberSaveable { mutableIntStateOf(0) }

    Column(Modifier.fillMaxSize()) {
        Text(
            stringResource(R.string.tab_favorites), Modifier.padding(start = 16.dp, top = 8.dp, bottom = 4.dp),
            style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
        )
        TabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.background) {
            Tab(tab == 0, { tab = 0 }, text = { Text(stringResource(R.string.favorite_manga)) })
            Tab(tab == 1, { tab = 1 }, text = { Text(stringResource(R.string.bookmarks)) })
        }
        if (tab == 0) {
            if (lib.favorites.isEmpty()) EmptyState(R.string.favorites_empty, Modifier.weight(1f), Icons.Outlined.FavoriteBorder)
            else MangaCollection(lib.favorites, prefs?.grid ?: true, false, SortOrder.NAME, actions, onOpen, {}, {})
        } else {
            if (bookmarks.isEmpty()) {
                EmptyState(R.string.bookmarks_empty, Modifier.weight(1f), Icons.Outlined.BookmarkBorder)
            } else {
                val now = System.currentTimeMillis()
                LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                    items(bookmarks, key = { it.id }) { b ->
                        ListItem(
                            headlineContent = { Text(b.title, maxLines = 1) },
                            supportingContent = {
                                Text(
                                    stringResource(R.string.page_n, b.page + 1) + " • " +
                                        DateUtils.getRelativeTimeSpanString(b.createdAt, now, DateUtils.MINUTE_IN_MILLIS),
                                )
                            },
                            trailingContent = {
                                IconButton({ vm.deleteBookmark(b) }) { Icon(Icons.Filled.Delete, stringResource(R.string.delete)) }
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable { onOpen(b.mangaId, b.page) },
                        )
                    }
                }
            }
        }
    }
}
