package com.litemanga.reader.reader

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.litemanga.reader.R
import com.litemanga.reader.models.*
import com.litemanga.reader.settings.K
import com.litemanga.reader.settings.PrefSetter
import com.litemanga.reader.settings.Prefs

@Composable
fun <E : Enum<E>> EnumChips(values: List<E>, selected: E, label: (E) -> Int, onSelect: (E) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        values.forEach { v ->
            FilterChip(selected = v == selected, onClick = { onSelect(v) }, label = { Text(stringResource(label(v))) })
        }
    }
}

@Composable
fun PrefTitle(text: Int) {
    Text(
        stringResource(text), style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
    )
}

/** Reading options, shared by the reader's bottom sheet and the Settings screen. */
@Composable
fun ReaderPrefsPanel(prefs: Prefs, setter: PrefSetter) {
    Column {
        PrefTitle(R.string.reading_mode)
        EnumChips(ReaderMode.entries, prefs.mode, { it.label }) { setter.setEnum(K.MODE, it) }
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.auto_webtoon), Modifier.weight(1f))
            Switch(prefs.autoWebtoon, { setter.set(K.AUTO_WEBTOON, it) })
        }
        PrefTitle(R.string.reading_direction)
        EnumChips(ReadingDirection.entries, prefs.direction, { it.label }) { setter.setEnum(K.DIR, it) }
        PrefTitle(R.string.fit_title)
        EnumChips(FitMode.entries, prefs.fit, { it.label }) { setter.setEnum(K.FIT, it) }
        PrefTitle(R.string.background)
        EnumChips(ReaderBg.entries, prefs.bg, { it.label }) { setter.setEnum(K.BG, it) }
        PrefTitle(R.string.orientation)
        EnumChips(OrientationPref.entries, prefs.orientation, { it.label }) { setter.setEnum(K.ORIENT, it) }

        PrefTitle(R.string.page_gap)
        var gap by remember(prefs.gap) { mutableFloatStateOf(prefs.gap.toFloat()) }
        Slider(gap, { gap = it }, valueRange = 0f..32f, onValueChangeFinished = { setter.set(K.GAP, gap.toInt()) })

        PrefTitle(R.string.brightness)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.brightness_system), Modifier.weight(1f))
            Switch(prefs.brightness < 0f, { sys -> setter.set(K.BRIGHT, if (sys) -1f else 0.6f) })
        }
        if (prefs.brightness >= 0f) {
            var b by remember(prefs.brightness) { mutableFloatStateOf(prefs.brightness) }
            Slider(b, { b = it }, valueRange = 0.05f..1f, onValueChangeFinished = { setter.set(K.BRIGHT, b) })
        }

        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.keep_screen_on), Modifier.weight(1f))
            Switch(prefs.keepOn, { setter.set(K.KEEP_ON, it) })
        }
    }
}
