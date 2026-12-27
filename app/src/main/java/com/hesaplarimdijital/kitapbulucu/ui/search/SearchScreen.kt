package com.hesaplarimdijital.kitapbulucu.ui.search

import android.content.res.Resources
import desktopkit.shell.keepsKeyboardOpen
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hesaplarimdijital.kitapbulucu.R
import com.hesaplarimdijital.kitapbulucu.model.BookColumn
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.search.BookGroup
import com.hesaplarimdijital.kitapbulucu.search.BookGroups
import com.hesaplarimdijital.kitapbulucu.search.SearchHit
import com.hesaplarimdijital.kitapbulucu.search.SearchIndex
import com.hesaplarimdijital.kitapbulucu.store.LibraryStore
import com.hesaplarimdijital.kitapbulucu.text.TurkishText
import com.hesaplarimdijital.kitapbulucu.ui.AppIcons
import com.hesaplarimdijital.kitapbulucu.ui.LibraryTexts
import com.hesaplarimdijital.kitapbulucu.ui.PhoneEmptyState
import com.hesaplarimdijital.kitapbulucu.ui.TouchIcons
import com.hesaplarimdijital.kitapbulucu.ui.PhoneTextButton
import com.hesaplarimdijital.kitapbulucu.ui.theme.AppFonts
import desktopkit.components.ChipRow
import desktopkit.components.DeskButton
import desktopkit.components.DeskChip
import desktopkit.components.DeskIconButton
import desktopkit.components.DeskIcons
import desktopkit.components.MenuEntry
import desktopkit.components.SegmentedChoice
import desktopkit.components.collectState
import desktopkit.components.deskClickable
import desktopkit.components.stateBackground
import desktopkit.input.ContextMenuArea
import desktopkit.shell.KeyCap
import desktopkit.theme.DeskTheme
import desktopkit.theme.InputMode
import kotlinx.coroutines.delay
import desktopkit.shell.currentWidthClass
import desktopkit.shell.WidthClass
import androidx.compose.foundation.layout.PaddingValues
import desktopkit.shell.rememberShellContentPadding
import desktopkit.components.PullToRefresh
import desktopkit.components.verticalScrollbar

/** Literata for book titles (Draft A). */
private val Serif = AppFonts.Literata

/** The shelf code in a result: bold, accent, large enough to read at a glance (S-30: 20 sp). */
private val ShelfSize = 20.sp

/** How wide the libraries and shelves of a result may get: a long shelf name wraps and leaves the title its room. */
private val HoldingsWidthPhone = 160.dp
private val HoldingsWidth = 280.dp

/** How long a result row takes to open or close. */
private const val OPEN_MILLIS = 180

/**
 * How far a list must scroll (positive: down) so that an item from [start] to [end] is whole in
 * the viewport from [viewStart] to [viewEnd]: nothing when it already is; the least that shows it
 * otherwise; an item taller than the viewport is shown from its top.
 */
internal fun revealDelta(start: Int, end: Int, viewStart: Int, viewEnd: Int): Int = when {
    start < viewStart -> start - viewStart
    end > viewEnd -> minOf(end - viewEnd, start - viewStart)
    else -> 0
}

/**
 * Scrolls the least that shows item [index] whole, without moving it to the top. An item just
 * past the edge (one arrow press) is brought in from that edge; one far away is jumped to.
 */
internal suspend fun LazyListState.reveal(index: Int) {
    repeat(3) {
        val info = layoutInfo
        val visible = info.visibleItemsInfo
        if (visible.isEmpty()) return
        val item = visible.firstOrNull { it.index == index }
        if (item != null) {
            // the padded ends (the phone's glass bottom bar) do not count as visible
            val delta = revealDelta(
                item.offset, item.offset + item.size,
                info.viewportStartOffset + info.beforeContentPadding, info.viewportEndOffset - info.afterContentPadding,
            )
            if (delta != 0) animateScrollBy(delta.toFloat())
            return
        }
        val first = visible.first().index
        val last = visible.last().index
        val step = visible.sumOf { it.size } / visible.size
        when {
            index < first - 3 || index > last + 3 -> {
                scrollToItem(index)
                return
            }
            index < first -> animateScrollBy(-(step * (first - index)).toFloat())
            else -> animateScrollBy((step * (index - last)).toFloat())
        }
    }
}

/** Whether one of the opened result's buttons has the keyboard focus. */
private class ButtonFocus {
    var focused = false
}

/** What a result is known by while the list around it changes: its title and author, folded. */
private val BookGroup.key: String get() = holdings.first().groupKey

/**
 * Type, see whose shelf the book is on: a search field, the All / MKE / Barış filter and one
 * row per book, with the library above the shelf on the right. A row opens in place to show the
 * details (copies, signed, publisher, year, ISBN, note). The cursor stays in the field: arrow
 * keys move the selection, Enter opens and closes it, Tab goes on to its buttons, F2 edits the
 * book, Esc closes the row or clears the search.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun SearchScreen(
    store: LibraryStore,
    initialQuery: String = "",
    focusKey: Int = 0,
    openFirst: Boolean = false,
    /** For screenshots: this result row starts opened. */
    openAt: Int = -1,
    actions: com.hesaplarimdijital.kitapbulucu.ui.BookActions? = null,
    onAdd: ((String) -> Unit)? = null,
    /** "Alınacaklara ekle" under "Kitap ekle" when nothing was found: the wish form with this title. */
    onAddWish: ((String) -> Unit)? = null,
) {
    val index by store.index.collectAsState()
    val states by store.states.collectAsState()
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    var filter by rememberSaveable { mutableStateOf<Owner?>(null) }
    val dimens = DeskTheme.dimens
    val colors = DeskTheme.colors
    val type = DeskTheme.type
    val resources = LocalContext.current.resources
    val pointer = DeskTheme.inputMode == InputMode.Pointer
    val phone = currentWidthClass() == WidthClass.Compact
    val keyboard = LocalSoftwareKeyboardController.current

    val currentIndex = index
    val groups = remember(currentIndex, query, filter) {
        if (currentIndex == null || query.isBlank()) emptyList() else BookGroups.group(currentIndex.search(query, filter, limit = Int.MAX_VALUE))
    }
    val suggestions = remember(currentIndex, query, filter, groups) {
        if (currentIndex == null || query.isBlank() || groups.isNotEmpty()) emptyList() else BookGroups.group(currentIndex.suggest(query, filter, count = Int.MAX_VALUE)).take(SearchIndex.SUGGESTION_COUNT)
    }
    val shown = if (groups.isNotEmpty()) groups else suggestions
    // for screenshots a row can start opened (and highlighted)
    val startOpen = if (openAt >= 0) openAt else if (openFirst) 0 else -1
    var preview by rememberSaveable { mutableStateOf(startOpen >= 0) }
    // The highlighted and the opened result, by book and not by place: they survive a form over the
    // screen and a list that changed meanwhile. A highlighted book that is gone (deleted, renamed)
    // leaves the highlight to the row now in its place.
    var selectedKey by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedAt by rememberSaveable { mutableIntStateOf(0) }
    var openedKey by rememberSaveable { mutableStateOf<String?>(null) }
    fun placeOf(key: String?) = if (key == null) -1 else shown.indexOfFirst { it.key == key }
    fun highlighted(): Int = placeOf(selectedKey).let { if (it < 0 && pointer && shown.isNotEmpty()) selectedAt.coerceIn(0, shown.lastIndex) else it }
    fun highlight(position: Int) {
        selectedKey = shown[position].key
        selectedAt = position
    }
    val list = rememberLazyListState()
    // another search starts at its first result, with nothing opened
    fun startOver() {
        selectedKey = null
        selectedAt = 0
        openedKey = null
        // a list left scrolled down would hide the best matches of the new search
        list.requestScrollToItem(0)
    }
    fun search(text: String) {
        if (text == query) return
        query = text
        startOver()
    }
    fun filterBy(owner: Owner?) {
        if (owner == filter) return
        filter = owner
        startOver()
    }
    LaunchedEffect(shown) {
        if (preview && startOpen in shown.indices) {
            highlight(startOpen)
            openedKey = shown[startOpen].key
            preview = false
        }
    }
    val selected = remember(shown, selectedKey, selectedAt, pointer) { highlighted() }
    val opened = remember(shown, openedKey) { placeOf(openedKey) }
    fun onKey(key: Key): Boolean = when (key) {
        Key.DirectionDown -> if (shown.isNotEmpty()) { highlight((highlighted() + 1).coerceIn(0, shown.lastIndex)); true } else false
        Key.DirectionUp -> if (shown.isNotEmpty()) { highlight((highlighted() - 1).coerceIn(0, shown.lastIndex)); true } else false
        Key.Enter, Key.NumPadEnter -> shown.getOrNull(highlighted())?.let { openedKey = if (openedKey == it.key) null else it.key; true } ?: false
        // with several holdings the key cannot know which one is meant: their buttons do
        Key.F2 -> shown.getOrNull(highlighted())?.holdings?.singleOrNull()?.let { actions?.edit(it.owner, it.book); true } ?: false
        Key.Escape -> when {
            placeOf(openedKey) >= 0 -> { openedKey = null; true }
            query.isNotEmpty() -> { search(""); true }
            else -> false
        }
        else -> false
    }
    val field = remember { FocusRequester() }
    // Tab takes the focus to the opened result's buttons. The search goes on from there: the keys
    // the field knows work the same, and a letter goes to the field with the cursor behind it.
    fun onButtonKey(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown || event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) return false
        // 0 for keys that type nothing, negative for an accent waiting for its letter; Space presses the button
        val typed = event.utf16CodePoint
        return when {
            event.key == Key.Escape || event.key == Key.F2 -> onKey(event.key)
            event.key == Key.DirectionDown || event.key == Key.DirectionUp -> onKey(event.key).also { field.requestFocus() }
            event.key == Key.Backspace || (typed > 32 && !typed.toChar().isISOControl()) -> {
                search(if (event.key == Key.Backspace) query.dropLast(1) else query + typed.toChar())
                field.requestFocus()
                true
            }
            else -> false
        }
    }
    // The buttons go away when the row closes or its book is deleted, and with them the focus: the
    // cursor returns to the field, so typing always reaches it.
    val buttons = remember { ButtonFocus() }
    val focusLeaves = remember(shown, openedKey) { buttons.focused }
    LaunchedEffect(shown, openedKey) {
        if (focusLeaves) {
            buttons.focused = false
            runCatching { field.requestFocus() }
        }
    }
    // the header items before the first result row
    val firstRowItem = if (groups.isEmpty() && suggestions.isNotEmpty()) 1 else 0
    // A row opens where it is: the list never jumps to put it on top. It scrolls only as far as
    // needed to show the highlighted row whole, and once an opened row has grown, all of it.
    LaunchedEffect(selected) { if (selected >= 0) list.reveal(selected + firstRowItem) }
    LaunchedEffect(opened) {
        if (opened >= 0) {
            delay(OPEN_MILLIS + 40L)
            list.reveal(opened + firstRowItem)
        }
    }
    // on a phone, dragging the results puts the keyboard away so they can be read
    if (phone) LaunchedEffect(list.isScrollInProgress) { if (list.isScrollInProgress) keyboard?.hide() }

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = dimens.pagePadding).padding(top = dimens.pagePadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 760.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(dimens.gapM)) {
                SearchField(
                    query = query,
                    focus = field,
                    focusKey = focusKey,
                    onQueryChange = ::search,
                    // the results are there already: the keyboard's Search key only puts it away, on a tablet too
                    onSearchAction = { keyboard?.hide() },
                    onKey = ::onKey,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val filters = listOf<Pair<Owner?, String>>(
                        null to stringResource(R.string.search_filter_all),
                        Owner.DAD to LibraryTexts.ownerLabel(resources, Owner.DAD),
                        Owner.ME to LibraryTexts.ownerLabel(resources, Owner.ME),
                    )
                    if (phone) {
                        // phone: Android's filter chips, one of the three chosen (as the segments on DeX)
                        ChipRow(Modifier.weight(1f), wrap = false, contentPadding = 0.dp) {
                            filters.forEach { (value, label) ->
                                DeskChip(
                                    text = label,
                                    selected = filter == value,
                                    onClick = { filterBy(value) },
                                    // the filter never takes the cursor away from the search field, nor the keyboard
                                    modifier = Modifier.focusProperties { canFocus = false }.keepsKeyboardOpen(),
                                )
                            }
                        }
                    } else {
                        SegmentedChoice(
                            options = filters,
                            selected = filter,
                            onSelect = ::filterBy,
                            // the filter never takes the cursor away from the search field
                            modifier = Modifier.focusProperties { canFocus = false },
                        )
                        Spacer(Modifier.weight(1f))
                    }
                    if (groups.isNotEmpty()) {
                        Text(
                            if (groups.size == 1) stringResource(R.string.search_found_one) else stringResource(R.string.search_found, groups.size),
                            style = type.label,
                            color = colors.textSecondary,
                        )
                    }
                }
            }
        }
        // on the phone the results run on under the glass bottom bar; a pull from their top reads
        // both files again (touch only; F5 and the automatic checks stay)
        val shellPadding = rememberShellContentPadding()
        val refreshing by store.userRefreshing.collectAsState()
        PullToRefresh(refreshing, store::refresh, Modifier.fillMaxSize().onKeyEvent(::onButtonKey)) {
            LazyColumn(
                // with a mouse (DeX) a thin scrollbar shows where the list is
                Modifier.fillMaxSize().verticalScrollbar(list),
                state = list,
                contentPadding = PaddingValues(bottom = shellPadding.calculateBottomPadding()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val rowModifier = Modifier.padding(horizontal = dimens.pagePadding).widthIn(max = 760.dp).fillMaxWidth()
                when {
                    currentIndex == null -> item { Message(stringResource(R.string.search_loading), null, rowModifier) }
                    query.isBlank() -> item {
                        val now = System.currentTimeMillis()
                        val updates = Owner.entries.filter { states.getValue(it).isLinked }
                            .joinToString("\n") { LibraryTexts.updated(resources, it, states.getValue(it), now) }
                        Message(stringResource(R.string.search_empty_title), stringResource(R.string.search_empty_text) + if (updates.isEmpty()) "" else "\n\n$updates", rowModifier)
                    }
                    else -> {
                        if (groups.isEmpty()) {
                            item {
                                val title = when (filter) {
                                    null -> stringResource(R.string.search_none_both)
                                    Owner.DAD -> stringResource(R.string.search_none_dad)
                                    Owner.ME -> stringResource(R.string.search_none_me)
                                }
                                if (phone) {
                                    Column(rowModifier, horizontalAlignment = Alignment.CenterHorizontally) {
                                        PhoneEmptyState(
                                            icon = DeskIcons.Search,
                                            title = title,
                                            text = stringResource(R.string.phone_screens_search_none_hint),
                                        ) {
                                            DeskButton(
                                                stringResource(R.string.search_add),
                                                { onAdd?.invoke(query) },
                                                modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp).defaultMinSize(minHeight = 52.dp),
                                                icon = DeskIcons.Plus,
                                                primary = true,
                                                enabled = onAdd != null,
                                            )
                                            if (onAddWish != null) {
                                                DeskButton(
                                                    stringResource(R.string.search_add_wish),
                                                    { onAddWish(query) },
                                                    modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp).defaultMinSize(minHeight = 52.dp),
                                                    icon = AppIcons.Bag,
                                                )
                                            }
                                        }
                                        if (onAdd == null) Text(stringResource(R.string.search_add_later), style = type.labelSmall, color = colors.textTertiary)
                                        if (suggestions.isNotEmpty()) {
                                            Text(
                                                stringResource(R.string.search_suggestions),
                                                style = type.label,
                                                color = colors.textSecondary,
                                                modifier = Modifier.fillMaxWidth().padding(top = dimens.gapL, start = dimens.gapM),
                                            )
                                        }
                                    }
                                } else {
                                    Column(rowModifier.padding(top = dimens.gapL), verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                                        Text(title, style = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 20.sp), color = colors.text)
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                                            DeskButton(stringResource(R.string.search_add), { onAdd?.invoke(query) }, icon = DeskIcons.Plus, primary = true, enabled = onAdd != null)
                                            if (onAddWish != null) DeskButton(stringResource(R.string.search_add_wish), { onAddWish(query) }, icon = AppIcons.Bag)
                                            if (onAdd == null) Text(stringResource(R.string.search_add_later), style = type.labelSmall, color = colors.textTertiary)
                                        }
                                        if (suggestions.isNotEmpty()) {
                                            Spacer(Modifier.height(dimens.gapS))
                                            Text(stringResource(R.string.search_suggestions), style = type.label, color = colors.textSecondary)
                                        }
                                    }
                                }
                            }
                        }
                        itemsIndexed(shown, key = { position, group -> "$position:" + group.key }) { position, group ->
                            ResultRow(
                                actions = actions,
                                group = group,
                                selected = position == selected,
                                opened = position == opened,
                                buttons = buttons,
                                modifier = rowModifier,
                                onHighlight = { highlight(position) },
                                onClick = {
                                    val closing = openedKey == group.key
                                    openedKey = if (closing) null else group.key
                                    // the highlight is the arrow keys' place; a finger needs none on a row it closed
                                    if (closing && !pointer) selectedKey = null else highlight(position)
                                },
                            )
                        }
                        if (pointer && shown.isNotEmpty()) item { KeyHints(opened >= 0, rowModifier.padding(vertical = dimens.gapM)) }
                    }
                }
                item { Spacer(Modifier.height(dimens.gapL)) }
            }
        }
    }
}

@Composable
private fun SearchField(query: String, focus: FocusRequester, focusKey: Int, onQueryChange: (String) -> Unit, onSearchAction: () -> Unit, onKey: (Key) -> Boolean) {
    val colors = DeskTheme.colors
    val dimens = DeskTheme.dimens
    val touch = DeskTheme.inputMode == InputMode.Touch
    val shape = RoundedCornerShape(dimens.radiusCard)
    var focused by remember { mutableStateOf(false) }
    // The field keeps its own cursor (as FormField does): a text from outside, such as the search
    // that is still there on return, has it at the end.
    var field by remember { mutableStateOf(TextFieldValue(query, TextRange(query.length))) }
    val shown = if (field.text == query) field else TextFieldValue(query, TextRange(query.length))
    // Back on the screen with a search in it: the results are what the user came back for, and on
    // the phone the cursor would bring the keyboard over them.
    val phone = currentWidthClass() == WidthClass.Compact
    var focusedFor by rememberSaveable { mutableStateOf<Int?>(null) }
    LaunchedEffect(focusKey) {
        if (!(phone && focusedFor == focusKey && query.isNotEmpty())) runCatching { focus.requestFocus() }
        focusedFor = focusKey
    }
    Row(
        Modifier
            .fillMaxWidth()
            .height(if (touch) 56.dp else 48.dp)
            .background(colors.surfaceRaised, shape)
            .border(if (focused) 2.dp else 1.dp, if (focused) colors.accent else colors.controlBorder, shape)
            .padding(horizontal = dimens.gapM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(DeskIcons.Search, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(if (touch) 22.dp else 18.dp))
        Spacer(Modifier.width(dimens.gapM))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(stringResource(R.string.search_hint), style = fieldStyle(touch), color = colors.textTertiary, maxLines = 1)
            }
            BasicTextField(
                value = shown,
                onValueChange = {
                    if (it.text != query) com.hesaplarimdijital.kitapbulucu.ui.TextEdits.noted()
                    field = it
                    onQueryChange(it.text)
                },
                singleLine = true,
                textStyle = fieldStyle(touch).copy(color = colors.text),
                cursorBrush = SolidColor(colors.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearchAction() }),
                modifier = Modifier
                    .fillMaxWidth()
                    // counted as one of the kit's fields: a tap on it keeps the keyboard open
                    .keepsKeyboardOpen()
                    .focusRequester(focus)
                    .onFocusChanged { focused = it.isFocused }
                    .onPreviewKeyEvent { event -> event.type == KeyEventType.KeyDown && onKey(event.key) },
            )
        }
        if (query.isNotEmpty()) {
            if (touch) {
                // Esc does it on a keyboard: Tab goes straight to the opened result
                DeskIconButton(DeskIcons.Close, stringResource(R.string.search_clear), { onQueryChange("") }, Modifier.focusProperties { canFocus = false }, shortcut = "Esc")
            } else {
                KeyCap("Esc")
                Spacer(Modifier.width(dimens.gapS))
                Text(stringResource(R.string.search_keys_clear), style = DeskTheme.type.labelSmall, color = colors.textTertiary)
            }
        }
    }
}

@Composable
private fun fieldStyle(touch: Boolean): TextStyle = DeskTheme.type.body.copy(fontSize = if (touch) 18.sp else 16.sp)

/**
 * One book: title and author on the left, each library holding it on the right with the shelf
 * under the library's name. Opens in place to show the details.
 */
@Composable
private fun ResultRow(actions: com.hesaplarimdijital.kitapbulucu.ui.BookActions?, group: BookGroup, selected: Boolean, opened: Boolean, buttons: ButtonFocus, modifier: Modifier, onHighlight: () -> Unit, onClick: () -> Unit) {
    val colors = DeskTheme.colors
    val resources = LocalContext.current.resources
    val clipboard = LocalClipboardManager.current
    val dimens = DeskTheme.dimens
    val touch = DeskTheme.inputMode == InputMode.Touch
    val interaction = remember { MutableInteractionSource() }
    val state = interaction.collectState()
    val shape = RoundedCornerShape(dimens.radiusControl)
    val background = when {
        opened -> colors.surface
        selected -> colors.selection
        else -> stateBackground(state)
    }
    // a right click offers the details' buttons as a menu; a book held in two places has them only
    // in its details, one set per place
    val single = group.holdings.singleOrNull()
    ContextMenuArea(
        entries = { if (single == null || actions == null) emptyList() else menuOf(resources, single, actions) { clipboard.setText(AnnotatedString(it)) } },
        modifier = modifier,
        enabled = !touch && single != null && actions != null,
        accessibilityLabel = stringResource(R.string.search_actions),
        onOpen = onHighlight,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                // opening a row grows it in place
                .animateContentSize(tween(OPEN_MILLIS))
                .background(background, shape)
                .then(if (opened) Modifier.border(1.dp, colors.border, shape) else Modifier)
                // the cursor stays in the search field; the row is reached with the arrow keys, the
                // buttons of an opened one with Tab
                .focusProperties { canFocus = false }
                .semantics { this.selected = selected }
                .deskClickable(interaction, onClick, role = Role.Button),
        ) {
            Row(
                Modifier.fillMaxWidth().defaultMinSize(minHeight = if (touch) 64.dp else 52.dp).padding(horizontal = dimens.gapM, vertical = dimens.gapS),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        group.title,
                        style = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 22.sp),
                        color = if (selected && !opened) colors.onSelection else colors.text,
                        maxLines = if (opened) 4 else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (group.author.isNotBlank()) {
                        Text(
                            TurkishText.upper(group.author),
                            style = DeskTheme.type.labelSmall.copy(letterSpacing = 0.4.sp),
                            color = colors.textSecondary,
                            maxLines = if (opened) 3 else 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(dimens.gapM))
                Column(
                    Modifier.widthIn(max = if (currentWidthClass() == WidthClass.Compact) HoldingsWidthPhone else HoldingsWidth),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (hit in group.holdings) HoldingSummary(hit)
                }
            }
            if (opened) Details(group, actions, Modifier.padding(start = dimens.gapM, end = dimens.gapM, bottom = dimens.gapM).onFocusChanged { buttons.focused = it.hasFocus })
            Box(Modifier.fillMaxWidth().height(1.dp).background(if (opened) colors.surface else colors.border))
        }
    }
}

/** The actions of a result that is in one place, in the order of the library table's menu. */
private fun menuOf(resources: Resources, hit: SearchHit, actions: com.hesaplarimdijital.kitapbulucu.ui.BookActions, copy: (String) -> Unit): List<MenuEntry> = listOf(
    MenuEntry.Item(resources.getString(R.string.action_edit), { actions.edit(hit.owner, hit.book) }, shortcut = "F2"),
    MenuEntry.Item(resources.getString(R.string.action_delete), { actions.delete(hit.owner, hit.book) }, destructive = true),
    MenuEntry.Item(resources.getString(R.string.action_move), { actions.move(hit.owner, hit.book) }),
    MenuEntry.Item(resources.getString(R.string.action_place), { actions.placeOnShelf(hit.owner, listOf(hit.book)) }),
    MenuEntry.Separator,
    MenuEntry.Item(resources.getString(R.string.action_copy), { copy(LibraryTexts.copyLine(resources, hit.owner, hit.book)) }),
)

/** "MKE" (with "İmzalı" beside it) over "Raf C2" or "Raf yazılmamış". */
@Composable
private fun HoldingSummary(hit: SearchHit) {
    val colors = DeskTheme.colors
    val resources = LocalContext.current.resources
    val shelf = hit.book.shelf
    Column(horizontalAlignment = Alignment.End) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (hit.book.signed) Pill(stringResource(R.string.search_signed))
            Text(LibraryTexts.ownerLabel(resources, hit.owner), style = DeskTheme.type.label, color = colors.textSecondary)
        }
        if (shelf.isBlank()) {
            Text(
                stringResource(R.string.search_no_shelf),
                style = DeskTheme.type.labelSmall.copy(fontStyle = FontStyle.Italic),
                color = colors.textTertiary,
            )
        } else {
            val text = buildAnnotatedString {
                withStyle(SpanStyle(fontSize = 14.sp, color = colors.textSecondary)) { append(resources.getString(R.string.search_shelf) + " ") }
                withStyle(SpanStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = ShelfSize, color = colors.accentText)) { append(shelf) }
            }
            // the opened row's details have the whole name
            Text(text, style = TextStyle(lineHeight = 24.sp), textAlign = TextAlign.End, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Everything the row leaves out, one holding after another, each with what can be done with it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Details(group: BookGroup, actions: com.hesaplarimdijital.kitapbulucu.ui.BookActions?, modifier: Modifier) {
    val colors = DeskTheme.colors
    val dimens = DeskTheme.dimens
    val resources = LocalContext.current.resources
    val clipboard = LocalClipboardManager.current
    val yes = stringResource(R.string.search_detail_yes)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(dimens.gapM)) {
        for (hit in group.holdings) {
            val book = hit.book
            val shelf = book.shelf.ifBlank { resources.getString(R.string.search_no_shelf) }
            val rows = listOfNotNull(
                BookColumn.SHELF.header to shelf,
                BookColumn.COPIES.header to book.copies.toString(),
                (BookColumn.SIGNED.header to yes).takeIf { book.signed },
                (BookColumn.PUBLISHER.header to book.publisher).takeIf { book.publisher.isNotBlank() },
                (BookColumn.YEAR.header to book.year).takeIf { book.year.isNotBlank() },
                (BookColumn.ISBN.header to book.isbn).takeIf { book.isbn.isNotBlank() },
                (BookColumn.NOTE.header to book.note).takeIf { book.note.isNotBlank() },
            )
            Column(Modifier.fillMaxWidth().background(colors.background, RoundedCornerShape(dimens.radiusControl)).padding(dimens.gapM)) {
                Text(LibraryTexts.listName(resources, hit.owner), style = DeskTheme.type.title, color = colors.text)
                Spacer(Modifier.height(dimens.gapS))
                for ((label, value) in rows) {
                    Row(Modifier.padding(vertical = 2.dp)) {
                        Text(label, style = DeskTheme.type.label, color = colors.textTertiary, modifier = Modifier.width(96.dp))
                        Text(
                            value,
                            style = if (label == BookColumn.SHELF.header && book.shelf.isNotBlank()) {
                                DeskTheme.type.body.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                            } else {
                                DeskTheme.type.body
                            },
                            color = if (label == BookColumn.SHELF.header && book.shelf.isNotBlank()) colors.accentText else colors.text,
                        )
                    }
                }
                if (actions != null) {
                    val copy = { clipboard.setText(AnnotatedString(LibraryTexts.copyLine(resources, hit.owner, book))) }
                    Spacer(Modifier.height(dimens.gapS))
                    if (currentWidthClass() == WidthClass.Compact) {
                        // flat buttons in tidy columns, never wrapped big ones
                        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.border))
                        Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            PhoneTextButton(stringResource(R.string.action_edit), { actions.edit(hit.owner, book) }, Modifier.weight(1f), icon = TouchIcons.Pencil, contentPadding = 4.dp)
                            PhoneTextButton(stringResource(R.string.action_place), { actions.placeOnShelf(hit.owner, listOf(book)) }, Modifier.weight(1f), icon = AppIcons.Shelf, contentPadding = 4.dp)
                            PhoneTextButton(stringResource(R.string.phone_screens_move), { actions.move(hit.owner, book) }, Modifier.weight(1f), icon = DeskIcons.Convert, contentPadding = 4.dp)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            PhoneTextButton(stringResource(R.string.action_copy), copy, Modifier.weight(1f), icon = TouchIcons.Copy, contentPadding = 4.dp)
                            PhoneTextButton(stringResource(R.string.action_delete), { actions.delete(hit.owner, book) }, Modifier.weight(1f), icon = DeskIcons.Delete, danger = true, contentPadding = 4.dp)
                            Spacer(Modifier.weight(1f))
                        }
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(dimens.gapS), verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                            DeskButton(stringResource(R.string.action_edit), { actions.edit(hit.owner, book) })
                            DeskButton(stringResource(R.string.action_place), { actions.placeOnShelf(hit.owner, listOf(book)) })
                            DeskButton(stringResource(R.string.action_move), { actions.move(hit.owner, book) })
                            DeskButton(stringResource(R.string.action_copy), copy)
                            DeskButton(stringResource(R.string.action_delete), { actions.delete(hit.owner, book) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Pill(text: String) {
    val colors = DeskTheme.colors
    Text(
        text,
        style = DeskTheme.type.caption,
        color = colors.textSecondary,
        modifier = Modifier
            .border(1.dp, colors.borderStrong, RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 1.dp),
    )
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun KeyHints(opened: Boolean, modifier: Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        KeyHint(stringResource(R.string.search_keys_move), "↑", "↓")
        KeyHint(stringResource(R.string.search_keys_open), "Enter")
        if (opened) KeyHint(stringResource(R.string.search_keys_buttons), "Tab")
        KeyHint(stringResource(R.string.search_keys_edit), "F2")
        KeyHint(stringResource(R.string.search_keys_clear), "Esc")
    }
}

@Composable
private fun KeyHint(text: String, vararg keys: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        keys.forEach { KeyCap(it) }
        Text(text, style = DeskTheme.type.labelSmall, color = DeskTheme.colors.textTertiary)
    }
}

@Composable
private fun Message(title: String, text: String?, modifier: Modifier) {
    val colors = DeskTheme.colors
    val dimens = DeskTheme.dimens
    if (currentWidthClass() == WidthClass.Compact) {
        PhoneEmptyState(DeskIcons.Search, title, modifier, text)
        return
    }
    Column(modifier.padding(top = dimens.gapL * 2), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
        Text(title, style = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 20.sp), color = colors.text)
        if (text != null) Text(text, style = DeskTheme.type.body, color = colors.textSecondary, textAlign = TextAlign.Center)
    }
}
