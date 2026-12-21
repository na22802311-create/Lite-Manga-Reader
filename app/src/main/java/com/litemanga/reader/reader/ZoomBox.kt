package com.litemanga.reader.reader

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize

/**
 * Pinch zoom + double tap + pan. At scale 1 single-finger gestures pass through untouched
 * (so pagers/lists scroll normally). When [scroll] is set (webtoon), vertical pan while zoomed
 * scrolls that list instead of moving the image.
 */
@Composable
fun ZoomBox(
    modifier: Modifier = Modifier,
    scroll: ScrollableState? = null,
    onTap: (Offset, IntSize) -> Unit = { _, _ -> },
    content: @Composable BoxScope.() -> Unit,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val tap by rememberUpdatedState(onTap)

    fun clamp(o: Offset, s: Float): Offset {
        val mx = size.width * (s - 1f) / 2f
        val my = if (scroll != null) 0f else size.height * (s - 1f) / 2f
        return Offset(o.x.coerceIn(-mx, mx), o.y.coerceIn(-my, my))
    }

    Box(
        modifier
            .clipToBounds()
            .onSizeChanged { size = it }
            // Double tap only RESETS a zoom. It no longer zooms in: two quick taps (toggling the bars) used to
            // trigger a 2.5x zoom by accident. Without a double-tap handler a tap is also delivered instantly.
            .pointerInput(scale > 1f) {
                val zoomed = scale > 1f
                detectTapGestures(
                    onTap = { tap(it, size) },
                    onDoubleTap = if (zoomed) ({ _: Offset -> scale = 1f; offset = Offset.Zero }) else null,
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    do {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        if (ev.changes.count { it.pressed } >= 2 || scale > 1f) {
                            val zoom = ev.calculateZoom()
                            val pan = ev.calculatePan()
                            val ns = (scale * zoom).coerceIn(1f, 5f)
                            if (scroll != null && ns > 1f) scroll.dispatchRawDelta(-pan.y / ns)
                            offset = if (ns == 1f) Offset.Zero else clamp(offset + pan, ns)
                            scale = ns
                            ev.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (ev.changes.any { it.pressed })
                }
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            },
        content = content,
    )
}
