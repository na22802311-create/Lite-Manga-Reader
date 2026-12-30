package com.litemanga.reader.ui.screens

import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.litemanga.reader.R
import com.litemanga.reader.models.KeyAction
import com.litemanga.reader.models.ThemeMode
import com.litemanga.reader.reader.EnumChips
import com.litemanga.reader.reader.PrefTitle
import com.litemanga.reader.reader.ReaderPrefsPanel
import com.litemanga.reader.settings.K
import com.litemanga.reader.ui.AppViewModel
import com.litemanga.reader.update.UpdateUi

private fun currentLang(): String {
    val tags = AppCompatDelegate.getApplicationLocales().toLanguageTags()
    return when {
        tags.startsWith("id") || tags.startsWith("in") -> "id"
        tags.startsWith("en") -> "en"
        else -> ""
    }
}

@Composable
fun SettingsScreen(vm: AppViewModel) {
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val lib by vm.lib.collectAsStateWithLifecycle()
    val cache by vm.cacheBytes.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val p = prefs ?: return
    LaunchedEffect(Unit) { vm.refreshCache() }

    val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(vm::exportBackup) }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::importBackup) }
    var lang by remember { mutableStateOf(currentLang()) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
        Text(
            stringResource(R.string.tab_settings), Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
        )

        Section {
            PrefTitle(R.string.theme)
            EnumChips(ThemeMode.entries, p.theme, { it.label }) { vm.setEnum(K.THEME, it) }

            PrefTitle(R.string.language)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("" to R.string.lang_system, "id" to R.string.lang_id, "en" to R.string.lang_en).forEach { (tag, label) ->
                    FilterChip(lang == tag, {
                        lang = tag
                        AppCompatDelegate.setApplicationLocales(
                            if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag),
                        )
                    }, label = { Text(stringResource(label)) })
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(stringResource(R.string.show_adult))
                    Text(
                        stringResource(R.string.show_adult_note),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(p.showAdult, { vm.set(K.SHOW_ADULT, it) })
            }
        }

        Section {
            Text(stringResource(R.string.reader_settings), style = MaterialTheme.typography.titleMedium)
            ReaderPrefsPanel(p, vm)
            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(stringResource(R.string.continuous))
                    Text(
                        stringResource(R.string.continuous_note),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(p.continuous, { vm.set(K.CONTINUOUS, it) })
            }
        }

        Section {
            Text(stringResource(R.string.keybind_title), style = MaterialTheme.typography.titleMedium)
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(stringResource(R.string.keybind_enable))
                    Text(
                        stringResource(R.string.keybind_note),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(p.keybind, { vm.set(K.KEYBIND, it) })
            }
            // Dimmed while the feature is off; the choices are still saved so they are ready when it is switched on.
            Column(Modifier.alpha(if (p.keybind) 1f else 0.5f)) {
                PrefTitle(R.string.keybind_vol_up)
                EnumChips(KeyAction.entries, p.volUp, { it.label }) { vm.setEnum(K.VOL_UP, it) }
                PrefTitle(R.string.keybind_vol_down)
                EnumChips(KeyAction.entries, p.volDown, { it.label }) { vm.setEnum(K.VOL_DOWN, it) }
            }
            OutlinedButton(
                {
                    vm.set(K.KEYBIND, false)
                    vm.setEnum(K.VOL_UP, KeyAction.NEXT_PAGE)
                    vm.setEnum(K.VOL_DOWN, KeyAction.PREV_PAGE)
                },
                Modifier.padding(top = 12.dp),
            ) { Text(stringResource(R.string.keybind_reset)) }
        }

        Section {
            Text(stringResource(R.string.cache), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.cache_used, Formatter.formatShortFileSize(ctx, cache)),
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp),
            )
            PrefTitle(R.string.cache_limit)
            var limit by remember(p.cacheMb) { mutableFloatStateOf(p.cacheMb.toFloat()) }
            Text("${limit.toInt()} MB", style = MaterialTheme.typography.bodySmall)
            Slider(limit, { limit = it }, valueRange = 128f..2048f, steps = 14, onValueChangeFinished = { vm.set(K.CACHE_MB, limit.toInt()) })
            Text(stringResource(R.string.cache_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(vm::clearCache, Modifier.padding(top = 8.dp)) { Text(stringResource(R.string.clear_cache)) }
        }

        Section {
            Text(stringResource(R.string.backup), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.backup_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ backup.launch("lite-manga-reader-backup.json") }) { Text(stringResource(R.string.backup_export)) }
                OutlinedButton({ restore.launch(arrayOf("*/*")) }) { Text(stringResource(R.string.backup_restore)) }
            }
        }

        Section {
            Text(stringResource(R.string.statistics), style = MaterialTheme.typography.titleMedium)
            val s = lib.stats
            Stat(R.string.stat_manga, s.manga)
            Stat(R.string.stat_favorites, s.favorites)
            Stat(R.string.stat_started, s.started)
            Stat(R.string.stat_pages, s.pagesRead)
        }

        Section {
            Text(stringResource(R.string.about), style = MaterialTheme.typography.titleMedium)
            val appCtx = androidx.compose.ui.platform.LocalContext.current
            val version = remember {
                runCatching { appCtx.packageManager.getPackageInfo(appCtx.packageName, 0).versionName }.getOrNull() ?: "?"
            }
            Text(
                stringResource(R.string.about_version, version), Modifier.padding(top = 2.dp),
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
            )
            Text(
                stringResource(R.string.about_text), Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val upd by vm.updater.state.collectAsStateWithLifecycle()
            OutlinedButton({ vm.updater.checkForUpdate() }, Modifier.padding(top = 12.dp), enabled = upd !is UpdateUi.Checking) {
                Text(stringResource(R.string.update_check))
            }
            when (upd) {
                UpdateUi.Checking -> R.string.update_checking
                UpdateUi.UpToDate -> R.string.update_uptodate
                UpdateUi.CheckFailed -> R.string.update_check_failed
                else -> null
            }?.let {
                Text(
                    stringResource(it), Modifier.padding(top = 6.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** One settings group on a card. */
@Composable
private fun Section(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        Modifier.fillMaxWidth().padding(top = 16.dp),
        shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(Modifier.padding(16.dp), content = content)
    }
}

@Composable
private fun Stat(label: Int, value: Int) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), Modifier.weight(1f))
        Text(value.toString(), fontWeight = FontWeight.Bold)
    }
}
