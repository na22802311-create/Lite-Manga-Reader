package com.litemanga.reader.ui.screens

import android.text.format.DateUtils
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.litemanga.reader.R
import com.litemanga.reader.ui.AppViewModel
import com.litemanga.reader.ui.components.*

@Composable
fun HistoryScreen(vm: AppViewModel, onOpen: (Long, Int) -> Unit) {
    val lib by vm.lib.collectAsStateWithLifecycle()
    val actions = MangaActions(vm::toggleFavorite, vm::remove)
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.tab_history), Modifier.weight(1f),
                style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
            )
            if (lib.history.isNotEmpty()) TextButton({ confirm = true }) { Text(stringResource(R.string.clear_history)) }
        }
        if (lib.history.isEmpty()) {
            EmptyState(R.string.history_empty, Modifier.weight(1f), Icons.Outlined.History)
        } else {
            val now = System.currentTimeMillis()
            LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                items(lib.history, key = { it.id }) { m ->
                    val whenRead = DateUtils.getRelativeTimeSpanString(m.lastReadAt ?: now, now, DateUtils.MINUTE_IN_MILLIS).toString()
                    val sub = stringResource(R.string.history_sub, m.lastPage + 1, m.pageCount, whenRead)
                    MangaRow(m, actions, subtitle = sub) { onOpen(m.id, -1) }
                }
            }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.clear_history)) },
            text = { Text(stringResource(R.string.clear_history_confirm)) },
            confirmButton = { TextButton({ confirm = false; vm.clearHistory() }) { Text(stringResource(R.string.clear)) } },
            dismissButton = { TextButton({ confirm = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
