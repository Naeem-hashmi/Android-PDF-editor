package com.naeemhashmi.pdfeditor.ui.components

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

/** Physical horizontal drags; TalkBack retains its own navigation and gets explicit actions. */
internal fun <T> Modifier.swipeTabs(choices: List<T>,selected: T,onSelect: (T) -> Unit): Modifier = semantics {
    customActions = listOf(
        CustomAccessibilityAction("Next tab") { val i = choices.indexOf(selected); if (i < choices.lastIndex) { onSelect(choices[i+1]);true } else false },
        CustomAccessibilityAction("Previous tab") { val i = choices.indexOf(selected); if (i > 0) { onSelect(choices[i-1]);true } else false },
    )
}.pointerInput(choices,selected) {
    var distance = 0f
    detectHorizontalDragGestures(onDragStart = { distance = 0f },onHorizontalDrag = { change,amount -> distance += amount;change.consume() },onDragEnd = {
        val current = choices.indexOf(selected)
        val next = if (distance < -64.dp.toPx()) current+1 else if (distance > 64.dp.toPx()) current-1 else current
        if (next != current && next in choices.indices) onSelect(choices[next])
    })
}
