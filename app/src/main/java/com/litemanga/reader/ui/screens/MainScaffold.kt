package com.litemanga.reader.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.litemanga.reader.R
import com.litemanga.reader.ui.AppViewModel
import kotlinx.coroutines.flow.receiveAsFlow

private enum class Tab(@StringRes val label: Int, val icon: ImageVector) {
    HOME(R.string.tab_home, Icons.Filled.Home),
    LIBRARY(R.string.tab_library, Icons.Filled.CollectionsBookmark),
    HISTORY(R.string.tab_history, Icons.Filled.History),
    FAVORITES(R.string.tab_favorites, Icons.Filled.Favorite),
    SETTINGS(R.string.tab_settings, Icons.Filled.Settings),
}

@Composable
fun MainScaffold(vm: AppViewModel, onOpen: (Long, Int) -> Unit) {
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var series by rememberSaveable { mutableStateOf<String?>(null) }
    val snack = remember { SnackbarHostState() }
    val ctx = LocalContext.current
    val busy by vm.busy.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        vm.messages.receiveAsFlow().collect { snack.showSnackbar(ctx.getString(it.res, *it.args.toTypedArray())) }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t, onClick = { tab = t; series = null },
                        icon = { Icon(t.icon, null) },
                        label = { Text(stringResource(t.label), maxLines = 1, style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            busy?.let {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(
                    stringResource(R.string.importing, it), Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            Box(Modifier.weight(1f)) {
                val openSeries = series
                if (openSeries != null) {
                    SeriesScreen(openSeries, vm, onBack = { series = null }, onOpen = onOpen)
                } else when (tab) {
                    Tab.HOME -> HomeScreen(vm, onOpen, onSearch = { vm.openSearch(); tab = Tab.LIBRARY })
                    Tab.LIBRARY -> LibraryScreen(vm, onOpen, onOpenSeries = { series = it })
                    Tab.HISTORY -> HistoryScreen(vm, onOpen)
                    Tab.FAVORITES -> FavoritesScreen(vm, onOpen)
                    Tab.SETTINGS -> SettingsScreen(vm)
                }
            }
        }
    }
}
