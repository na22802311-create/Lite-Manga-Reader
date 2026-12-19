package com.litemanga.reader.ui.components

import android.text.format.Formatter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.litemanga.reader.R
import com.litemanga.reader.database.MangaEntity
import com.litemanga.reader.library.SeriesGroup
import com.litemanga.reader.library.label
import com.litemanga.reader.models.MangaFormat
import com.litemanga.reader.ui.AppViewModel
import com.litemanga.reader.utils.Thumbs
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts

class MangaActions(val toggleFav: (MangaEntity) -> Unit, val remove: (MangaEntity) -> Unit)

/** Clickable with a ripple and a light press-in scale. Visual only. */
@Composable
fun Modifier.pressable(onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, tween(120), label = "press")
    return graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interactionSource = source, indication = LocalIndication.current, onClick = onClick)
}

@Composable
fun Cover(m: MangaEntity, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val bmp by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, m.id, m.hasCover) {
        value = if (m.hasCover) Thumbs.load(ctx, m.id)?.asImageBitmap() else null
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) Image(b, null, Modifier.fillMaxSize(), alignment = Alignment.TopCenter, contentScale = ContentScale.Crop)
        else Icon(Icons.Filled.FolderOpen, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

fun progressOf(m: MangaEntity): Float =
    if (m.pageCount > 0 && m.maxPage >= 0) ((m.maxPage + 1f) / m.pageCount).coerceIn(0f, 1f) else 0f

@Composable
fun infoLine(m: MangaEntity): String {
    val ctx = LocalContext.current
    val fmt = MangaFormat.valueOf(m.format).short
    val pages = if (m.pageCount > 0) stringResource(R.string.pages_n, m.pageCount) else "—"
    val size = if (m.sizeBytes > 0) " • " + Formatter.formatShortFileSize(ctx, m.sizeBytes) else ""
    return "$fmt • $pages$size"
}

@Composable
fun MangaMenu(m: MangaEntity, actions: MangaActions, modifier: Modifier = Modifier, tint: Color = Color.Unspecified) {
    var open by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    Box(modifier) {
        IconButton({ open = true }, Modifier.size(36.dp)) { Icon(Icons.Filled.MoreVert, null, tint = tint) }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(if (m.favorite) R.string.unfavorite else R.string.favorite)) },
                onClick = { open = false; actions.toggleFav(m) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.remove_from_library)) },
                onClick = { open = false; confirm = true },
            )
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.remove_from_library)) },
            text = { Text(stringResource(R.string.remove_confirm)) },
            confirmButton = { TextButton({ confirm = false; actions.remove(m) }) { Text(stringResource(R.string.remove)) } },
            dismissButton = { TextButton({ confirm = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
fun MangaCard(m: MangaEntity, actions: MangaActions, modifier: Modifier = Modifier, showSeries: Boolean = true, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).pressable(onClick)) {
        Box {
            Cover(m, Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(16.dp)))
            if (m.favorite) {
                Icon(
                    Icons.Filled.Favorite, null, tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp).size(18.dp),
                )
            }
            MangaMenu(
                m, actions,
                Modifier.align(Alignment.TopEnd).padding(2.dp).background(Color.Black.copy(alpha = 0.45f), CircleShape),
                tint = Color.White,
            )
            val p = progressOf(m)
            if (p > 0f) {
                LinearProgressIndicator(
                    progress = { p },
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp),
                )
            }
        }
        Text(
            m.label(showSeries), Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp), maxLines = 2,
            overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
fun MangaRow(m: MangaEntity, actions: MangaActions, subtitle: String? = null, showSeries: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).pressable(onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(m, Modifier.width(56.dp).height(80.dp).clip(RoundedCornerShape(12.dp)))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(m.label(showSeries), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle ?: infoLine(m), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val p = progressOf(m)
            if (p > 0f) {
                LinearProgressIndicator(progress = { p }, modifier = Modifier.padding(top = 6.dp).fillMaxWidth().height(3.dp))
            }
        }
        if (m.favorite) Icon(Icons.Filled.Favorite, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        MangaMenu(m, actions)
    }
}

@Composable
fun ImportButton(vm: AppViewModel, modifier: Modifier = Modifier) {
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { vm.importFiles(it) }
    val tree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { it?.let(vm::scanFolder) }
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Button({ open = true }, Modifier.fillMaxWidth().height(52.dp), shape = MaterialTheme.shapes.large) {
            Icon(Icons.Filled.Add, null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.import_manga))
        }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.import_files)) },
                onClick = { open = false; files.launch(arrayOf("*/*")) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.scan_folder)) },
                onClick = { open = false; tree.launch(null) },
            )
        }
    }
}

@Composable
fun EmptyState(text: Int, modifier: Modifier = Modifier, icon: ImageVector = Icons.Outlined.FolderOpen) {
    Box(modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(
                icon, null, Modifier.size(56.dp),
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
            )
            Text(
                stringResource(text), color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}

@Composable
private fun SeriesMenu(g: SeriesGroup, onRemove: (List<MangaEntity>) -> Unit, modifier: Modifier = Modifier, tint: Color = Color.Unspecified) {
    var open by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    Box(modifier) {
        IconButton({ open = true }, Modifier.size(36.dp)) { Icon(Icons.Filled.MoreVert, null, tint = tint) }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.remove_series)) },
                onClick = { open = false; confirm = true },
            )
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(g.name) },
            text = { Text(stringResource(R.string.remove_series_confirm, g.chapters.size)) },
            confirmButton = { TextButton({ confirm = false; onRemove(g.chapters) }) { Text(stringResource(R.string.remove)) } },
            dismissButton = { TextButton({ confirm = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** One card for a whole folder of chapters. */
@Composable
fun SeriesCard(g: SeriesGroup, onRemove: (List<MangaEntity>) -> Unit, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).pressable(onClick)) {
        Box {
            Cover(g.cover, Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(16.dp)))
            Text(
                stringResource(R.string.chapters_n, g.chapters.size),
                Modifier.align(Alignment.BottomStart).padding(8.dp)
                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 3.dp),
                color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelMedium,
            )
            SeriesMenu(
                g, onRemove,
                Modifier.align(Alignment.TopEnd).padding(2.dp).background(Color.Black.copy(alpha = 0.45f), CircleShape),
                tint = Color.White,
            )
            if (g.progress > 0f) {
                LinearProgressIndicator(
                    progress = { g.progress },
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp),
                )
            }
        }
        Text(
            g.name, Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp), maxLines = 2,
            overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
fun SeriesRow(g: SeriesGroup, onRemove: (List<MangaEntity>) -> Unit, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).pressable(onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(g.cover, Modifier.width(56.dp).height(80.dp).clip(RoundedCornerShape(12.dp)))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(g.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(R.string.series_info, g.chapters.size, g.finished),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (g.progress > 0f) {
                LinearProgressIndicator(progress = { g.progress }, modifier = Modifier.padding(top = 6.dp).fillMaxWidth().height(3.dp))
            }
        }
        SeriesMenu(g, onRemove)
    }
}
