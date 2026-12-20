package com.litemanga.reader.update

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.litemanga.reader.R

/** Update prompt. Shown on the main screens only, so it never interrupts reading. */
@Composable
fun UpdateDialog(updater: Updater) {
    val st by updater.state.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    when (val s = st) {
        is UpdateUi.Available -> AlertDialog(
            onDismissRequest = updater::later,
            title = { Text(stringResource(R.string.update_available)) },
            text = {
                Column {
                    Text(stringResource(R.string.update_versions, s.info.current, s.info.version))
                    if (s.info.notes.isNotBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Text(stringResource(R.string.update_changelog), style = MaterialTheme.typography.titleSmall)
                        Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                            Text(s.info.notes, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = { TextButton(updater::download) { Text(stringResource(R.string.update_now)) } },
            dismissButton = { TextButton(updater::later) { Text(stringResource(R.string.update_later)) } },
        )

        is UpdateUi.Downloading -> AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.update_available)) },
            text = {
                Column {
                    Text(stringResource(R.string.update_downloading, (s.progress * 100).toInt()))
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(updater::later) { Text(stringResource(R.string.update_cancel)) } },
        )

        is UpdateUi.Ready -> AlertDialog(
            onDismissRequest = updater::later,
            title = { Text(stringResource(R.string.update_ready)) },
            text = { Text(stringResource(R.string.update_versions, s.info.current, s.info.version)) },
            confirmButton = { TextButton({ updater.install(ctx, s.file) }) { Text(stringResource(R.string.update_install)) } },
            dismissButton = { TextButton(updater::later) { Text(stringResource(R.string.update_later)) } },
        )

        is UpdateUi.DownloadFailed -> AlertDialog(
            onDismissRequest = updater::later,
            title = { Text(stringResource(R.string.update_available)) },
            text = { Text(stringResource(R.string.update_failed)) },
            confirmButton = { TextButton(updater::download) { Text(stringResource(R.string.update_now)) } },
            dismissButton = { TextButton(updater::later) { Text(stringResource(R.string.update_later)) } },
        )

        else -> Unit
    }
}
