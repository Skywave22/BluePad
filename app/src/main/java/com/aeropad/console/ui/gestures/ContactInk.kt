package com.aeropad.console.ui.gestures

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

val LocalContactInk = staticCompositionLocalOf { true }
private val contactColors = listOf(Color(0xFFAD86FD), Color(0xFF62C6B0), Color(0xFFFF9A70), Color(0xFF749FFF), Color(0xFFF0BB55))

/** Visual feedback only: never consumes, stores, logs or transmits a pointer location. */
@Composable
fun Modifier.contactInk(active: Boolean = true): Modifier {
    if (!LocalContactInk.current || !active) return this
    val dots = remember { mutableStateMapOf<Long, Offset>() }
    return this.pointerInput(Unit) {
        try {
            awaitPointerEventScope {
                while (true) {
                    val e = awaitPointerEvent(PointerEventPass.Initial)
                    for (p in e.changes) {
                        if (p.pressed) dots[p.id.value] = p.position else dots.remove(p.id.value)
                    }
                }
            }
        } finally { dots.clear() }
    }.drawWithContent {
        drawContent()
        dots.forEach { (id, pt) ->
            val ink = contactColors[((id and Long.MAX_VALUE) % contactColors.size).toInt()]
            drawCircle(ink.copy(alpha=.22f), 19.dp.toPx(), pt)
            drawCircle(ink, 17.dp.toPx(), pt, style=Stroke(1.6.dp.toPx()))
            drawCircle(Color.White, 3.4.dp.toPx(), pt)
            drawCircle(ink, 2.3.dp.toPx(), pt)
        }
    }
}
