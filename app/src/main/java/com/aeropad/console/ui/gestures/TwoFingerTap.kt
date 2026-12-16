package com.aeropad.console.ui.gestures

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope

/** Each contact has its own origin: finger separation is not finger travel. */
suspend fun PointerInputScope.detectTwoFingerGestures(onTap: () -> Unit, onPan: (Float, Float) -> Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass=PointerEventPass.Initial)
        val origins = mutableMapOf(down.id to down.position)
        var peak = 1
        var travel = 0f
        var pan = false
        var pending = Offset.Zero
        var end = down.uptimeMillis
        do {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            val live = e.changes.filter { it.pressed }
            peak = maxOf(peak, live.size)
            for (p in e.changes) {
                val origin = origins.getOrPut(p.id) { p.position }
                travel = maxOf(travel, (p.position - origin).getDistance())
                end = maxOf(end, p.uptimeMillis)
            }
            if (peak >= 2) {
                // Cancel the single-finger tap/drag recognizers before the Main pass.
                if (peak == 2 && live.size == 2 && live.all { it.previousPressed }) {
                    val delta = (live[0].position - live[0].previousPosition + live[1].position - live[1].previousPosition) / 2f
                    pending += delta
                    if (pending.getDistance() >= viewConfiguration.touchSlop) pan = true
                    if (pan && pending != Offset.Zero) { onPan(pending.x,pending.y); pending=Offset.Zero }
                }
                e.changes.forEach { it.consume() }
            }
        } while (live.isNotEmpty())
        if (!pan && end-down.uptimeMillis < viewConfiguration.longPressTimeoutMillis && isTwoFingerTap(peak,travel,viewConfiguration.touchSlop)) onTap()
    }
}

suspend fun PointerInputScope.detectTwoFingerTap(onTap: () -> Unit) = detectTwoFingerGestures(onTap) { _,_ -> }
internal fun isTwoFingerTap(maxPointers: Int, maxMovedPx: Float, touchSlopPx: Float): Boolean = maxPointers >= 2 && maxMovedPx <= touchSlopPx * 2f
internal fun AwaitPointerEventScope.touchSlopPx(): Float = viewConfiguration.touchSlop
