package com.naeemhashmi.pdfeditor.ui.components

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/** Distances are dp and velocity dp/s, independent of device density. */
internal fun horizontalDestination(distance: Float, velocity: Float): Int = when {
    abs(distance) >= 48f || (abs(distance) >= 16f && abs(velocity) >= 400f && distance * velocity > 0) -> if (distance < 0) 1 else -1
    else -> 0
}

/** Touch slop is platform-owned. Vertical scroll/selection and TalkBack gestures stay native. */
@Composable
internal fun Modifier.horizontalNavigation(identity: Any?,canPrevious: Boolean,canNext: Boolean,
    previousLabel: String = "Previous page",nextLabel: String = "Next page",onPrevious: () -> Unit,onNext: () -> Unit): Modifier {
    val previous by rememberUpdatedState(onPrevious)
    val next by rememberUpdatedState(onNext)
    return semantics {
        customActions = buildList {
            if (canPrevious) add(CustomAccessibilityAction(previousLabel) { previous();true })
            if (canNext) add(CustomAccessibilityAction(nextLabel) { next();true })
        }
    }.pointerInput(identity,canPrevious,canNext) {
        var distance = 0f
        val tracker = VelocityTracker()
        detectHorizontalDragGestures(onDragStart = { distance = 0f;tracker.resetTracking() },
            onDragCancel = { distance = 0f;tracker.resetTracking() },
            onHorizontalDrag = { change,amount -> distance += amount;tracker.addPosition(change.uptimeMillis,change.position);change.consume() },
            onDragEnd = {
                when (horizontalDestination(distance/density,tracker.calculateVelocity().x/density)) {
                    -1 -> if (canPrevious) previous()
                    1 -> if (canNext) next()
                }
            })
    }
}

@Composable
internal fun <T> Modifier.swipeTabs(choices: List<T>,selected: T,onSelect: (T) -> Unit): Modifier {
    val index = choices.indexOf(selected)
    return horizontalNavigation(selected,index > 0,index < choices.lastIndex,"Previous tab","Next tab",
        { onSelect(choices[index-1]) },{ onSelect(choices[index+1]) })
}
