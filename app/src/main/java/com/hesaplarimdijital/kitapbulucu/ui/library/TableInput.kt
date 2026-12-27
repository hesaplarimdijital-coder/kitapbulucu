package com.hesaplarimdijital.kitapbulucu.ui.library

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.layout.LayoutCoordinates

/** Scrolls the row at [index] into view when it is not: just as far as needed, as the arrow keys do in a list. */
internal suspend fun LazyListState.reveal(index: Int) {
    fun row() = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
    // the rows start under the table's heading, which is the list's top padding
    fun below(row: LazyListItemInfo) = row.offset + row.size - (layoutInfo.viewportSize.height - layoutInfo.beforeContentPadding - layoutInfo.afterContentPadding)
    val before = row()
    if (before == null) {
        val down = index > firstVisibleItemIndex
        scrollToItem(index)
        if (down) row()?.let { if (below(it) < 0) scrollBy(below(it).toFloat()) }
    } else if (before.offset < 0) {
        scrollBy(before.offset.toFloat())
    } else if (below(before) > 0) {
        scrollBy(below(before).toFloat())
    }
}

/** What the keys of a table remember between two of them; nothing is drawn from it. */
internal class TableKeys {
    /** Where the last mark was in the order shown, to go on from there when nothing is marked. */
    var last: Int? = null

    /** Whether the mark was last moved by a key: the list then keeps it in view. */
    var follow = false

    /** Enter went down here: only then does its release open the form (it may have closed a dialog). */
    var enterDown = false
    var menuRow: LibraryRow? = null
}

/** The last press on a table, which the kit's callbacks do not tell about; nothing is drawn from it. */
internal class TablePointer {
    var table: LayoutCoordinates? = null
    var inset = 0

    /** The row the press was on; null on the headings and below the rows. */
    var pressed: Any? = null
        private set
    var shift = false
        private set
    var command = false
        private set

    /** Whether the click that follows is a finger's (or a pen's) or the mouse's; null when nothing was pressed (TalkBack). */
    var isFinger: Boolean? = null
        private set

    /** The mouse's main button is down: a click that is not over yet, or the kit's selection frame. */
    var dragging = false
        private set
    private var at = 0L
    private var lastKey: Any? = null
    private var lastAt = 0L

    /** Notes [event]; true when the table is to take the keys: a mouse click has ended on it, or its menu is about to open. */
    fun see(event: PointerEvent, list: LazyListState): Boolean {
        val change = event.changes.firstOrNull() ?: return false
        val mouse = change.type == PointerType.Mouse
        when (event.type) {
            PointerEventType.Press -> {
                val y = change.position.y
                val secondary = event.buttons.isSecondaryPressed
                pressed = if (y < list.layoutInfo.beforeContentPadding) null else rowAt(y, list)
                shift = event.keyboardModifiers.isShiftPressed && !secondary
                command = (event.keyboardModifiers.isCtrlPressed || event.keyboardModifiers.isMetaPressed) && !secondary
                isFinger = !mouse
                dragging = mouse && !secondary && y >= list.layoutInfo.beforeContentPadding
                at = change.uptimeMillis
                return mouse && secondary && pressed != null
            }
            PointerEventType.Release -> {
                val ended = dragging && !event.buttons.isPrimaryPressed
                if (ended) dragging = false
                return ended
            }
            else -> return false
        }
    }

    /** Whether this click on [key] and the one before it are a double-click. */
    fun isSecondClick(key: Any): Boolean {
        val second = isFinger == false && key == lastKey && at - lastAt <= DOUBLE_CLICK_MILLIS
        lastKey = if (second) null else key
        lastAt = at
        return second
    }

    fun clicked() {
        pressed = null
        isFinger = null
    }

    /** The row [focused] is, or null when the focus is on one of the headings: only a row is as wide as the table. */
    fun rowOf(focused: LayoutCoordinates, list: LazyListState): Any? {
        val table = table?.takeIf { it.isAttached } ?: return null
        if (!focused.isAttached || focused.size.width < table.size.width - 2 * inset) return null
        return rowAt(table.localPositionOf(focused, Offset.Zero).y + focused.size.height / 2f, list)
    }

    private fun rowAt(y: Float, list: LazyListState): Any? {
        val at = y - list.layoutInfo.beforeContentPadding
        return list.layoutInfo.visibleItemsInfo.firstOrNull { at >= it.offset && at < it.offset + it.size }?.key
    }
}

/** Two clicks on a row within this time open the book (the usual 500 ms of a desktop). */
private const val DOUBLE_CLICK_MILLIS = 500L

/** A place in the focus order that takes the focus only when it is asked to: Tab and the arrows pass it by. */
internal class FocusSpot {
    val requester = FocusRequester()
    var focused = false
    private var asked = false
    val open: Boolean get() = asked || focused

    fun take() {
        asked = true
        try {
            runCatching { requester.requestFocus() }
        } finally {
            asked = false
        }
    }
}

/** The [spot] itself: no size, nothing to see or read. */
@Composable
internal fun FocusStop(spot: FocusSpot, onLeft: () -> Unit = {}) {
    Box(
        Modifier
            .focusRequester(spot.requester)
            .onFocusChanged {
                spot.focused = it.isFocused
                if (!it.isFocused) onLeft()
            }
            .focusProperties { canFocus = spot.open }
            .focusTarget(),
    )
}
