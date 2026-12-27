package com.hesaplarimdijital.kitapbulucu.ui.wishes

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.focus.FocusTargetModifierNode
import androidx.compose.ui.focus.Focusability
import androidx.compose.ui.focus.getFocusedRect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hesaplarimdijital.kitapbulucu.R
import com.hesaplarimdijital.kitapbulucu.model.Book
import com.hesaplarimdijital.kitapbulucu.model.BookColumn
import com.hesaplarimdijital.kitapbulucu.model.OwnedBooks
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.store.LibraryState
import com.hesaplarimdijital.kitapbulucu.store.LibraryStore
import com.hesaplarimdijital.kitapbulucu.text.TurkishText
import com.hesaplarimdijital.kitapbulucu.ui.AppIcons
import com.hesaplarimdijital.kitapbulucu.ui.AppSheet
import com.hesaplarimdijital.kitapbulucu.ui.LibraryTexts
import com.hesaplarimdijital.kitapbulucu.ui.PhoneEmptyState
import com.hesaplarimdijital.kitapbulucu.ui.TouchIcons
import com.hesaplarimdijital.kitapbulucu.ui.WideSegmentedChoice
import com.hesaplarimdijital.kitapbulucu.ui.library.Message
import com.hesaplarimdijital.kitapbulucu.ui.library.SheetRow
import com.hesaplarimdijital.kitapbulucu.ui.library.TitleStyle
import com.hesaplarimdijital.kitapbulucu.ui.library.turkishCollator
import com.hesaplarimdijital.kitapbulucu.ui.theme.AppFonts
import desktopkit.components.BannerTone
import desktopkit.components.ColumnWidth
import desktopkit.components.DenseTable
import desktopkit.components.DeskButton
import desktopkit.components.DeskIcons
import desktopkit.components.HorizontalRule
import desktopkit.components.MenuEntry
import desktopkit.components.MenuPopup
import desktopkit.components.PullToRefresh
import desktopkit.components.SegmentedChoice
import desktopkit.components.StatusBanner
import desktopkit.components.TableColumn
import desktopkit.components.TableSort
import desktopkit.components.animatedStateBackground
import desktopkit.components.collectState
import desktopkit.components.focusRing
import desktopkit.components.listAppear
import desktopkit.components.rememberListAppear
import desktopkit.screens.MessageScreen
import desktopkit.screens.PageHeader
import desktopkit.shell.ShellPrimaryAction
import desktopkit.shell.WidthClass
import desktopkit.shell.currentWidthClass
import desktopkit.shell.rememberShellContentPadding
import desktopkit.theme.DeskTheme
import desktopkit.theme.InputMode
import kotlinx.coroutines.launch
import java.text.Collator

/** One row of a to-buy list: the wish, where it sits in the file, and the library rows that are the same book. */
class WishRow(val owner: Owner, val position: Int, val wish: Book, val owned: List<OwnedBooks.Owned>) {
    val key: String get() = "${owner.name}:$position"
}

/** What can be done with a wish; the shell opens the forms and [com.hesaplarimdijital.kitapbulucu.ui.BookActions] deletes. */
class WishActions(
    val onAdd: () -> Unit,
    val onBought: (Owner, Book) -> Unit,
    val onEdit: (Owner, Book) -> Unit,
    val onDelete: (Owner, Book) -> Unit,
)

/**
 * What the Alınacaklar screen shows, kept by the shell: a form replaces the screen while it is
 * open, and closing it has to come back to the same person's list, scrolled and sorted as it was.
 */
@Stable
class WishesView(owner: Owner) {
    var owner by mutableStateOf(owner)
    var sort by mutableStateOf(TableSort(0, ascending = true))
    private val lists = Owner.entries.associateWith { LazyListState() }

    fun list(owner: Owner): LazyListState = lists.getValue(owner)

    companion object {
        val Saver = Saver<WishesView, String>(save = { it.owner.name }, restore = { WishesView(Owner.valueOf(it)) })
    }
}

@Composable
fun rememberWishesView(me: Owner?): WishesView = rememberSaveable(saver = WishesView.Saver) { WishesView(me ?: Owner.DAD) }

/**
 * The books one person wants to buy ("Alınacaklar"), MKE / Barış as in the Library, each with a
 * note when a library already has it ([owned]).
 *
 * DeX and tablets: a dense table in Turkish order with a menu per row (Aldım…, edit, delete,
 * copy); Enter or F2 edits, Del deletes; a tap opens the wish's sheet as on the phone. Phone: a two-line list, a tap opens the wish with its
 * actions in a bottom sheet, "Alınacak ekle" floats bottom right.
 */
@Composable
fun WishesScreen(
    store: LibraryStore,
    owned: OwnedBooks,
    view: WishesView,
    actions: WishActions,
    title: String,
    /** For screenshots (phone): the wish whose action sheet starts open, by its place in the file. */
    previewSheet: Int? = null,
) {
    val states by store.states.collectAsState()
    val resources = LocalContext.current.resources
    val dimens = DeskTheme.dimens
    val owner = view.owner
    val state = states.getValue(owner)
    val wishes = state.wishes?.books
    val rows = remember(wishes, owner, owned) { wishes.orEmpty().mapIndexed { index, wish -> WishRow(owner, index, wish, owned.find(wish)) } }
    val blocked = WishTexts.blocked(resources, state)
    val now = System.currentTimeMillis()

    if (currentWidthClass() == WidthClass.Compact) {
        val refreshing by store.userRefreshing.collectAsState()
        PhoneWishes(state, rows, blocked, view, actions, title, WishTexts.subtitle(resources, state, now), refreshing, store::refresh, previewSheet)
        return
    }

    var sheet by remember { mutableStateOf<WishRow?>(null) }
    Column(Modifier.fillMaxSize()) {
        PageHeader(title, subtitle = WishTexts.subtitle(resources, state, now))
        Row(Modifier.fillMaxWidth().padding(horizontal = dimens.pagePadding).padding(bottom = dimens.gapS), verticalAlignment = Alignment.CenterVertically) {
            SegmentedChoice(
                options = Owner.entries.map { it to LibraryTexts.ownerLabel(resources, it) },
                selected = owner,
                onSelect = { view.owner = it },
            )
            Spacer(Modifier.weight(1f))
            DeskButton(stringResource(R.string.wishes_add), actions.onAdd, icon = DeskIcons.Plus, primary = true, enabled = blocked == null)
        }
        if (blocked != null && state.isLinked) BlockedBanner(blocked)
        when {
            !state.isLinked -> Message(stringResource(R.string.library_not_linked))
            wishes == null -> Message(LibraryTexts.status(resources, state))
            rows.isNotEmpty() -> {
                WishTable(rows, view, actions, canChange = blocked == null, onOpen = { sheet = it }, Modifier.weight(1f))
                if (DeskTheme.inputMode == InputMode.Pointer && blocked == null) {
                    Text(
                        stringResource(R.string.wishes_hint),
                        style = DeskTheme.type.labelSmall,
                        color = DeskTheme.colors.textTertiary,
                        modifier = Modifier.padding(horizontal = dimens.pagePadding, vertical = dimens.gapS),
                    )
                }
            }
            blocked == null -> MessageScreen(
                title = stringResource(R.string.wishes_empty_title),
                icon = AppIcons.Bag,
                description = stringResource(R.string.wishes_empty_text),
                actionLabel = stringResource(R.string.wishes_add),
                onAction = actions.onAdd,
            )
        }
    }
    sheet?.let { row -> WishSheet(row, canChange = blocked == null, actions, onDismiss = { sheet = null }) }
}

@Composable
private fun BlockedBanner(text: String) {
    val dimens = DeskTheme.dimens
    StatusBanner(
        tone = BannerTone.Warning,
        title = stringResource(R.string.wishes_blocked_title),
        text = text,
        modifier = Modifier.padding(horizontal = dimens.pagePadding, vertical = dimens.gapS).widthIn(max = 760.dp),
    )
}

// ------------------------------------------------------------------------------------ phone

@Composable
private fun PhoneWishes(
    state: LibraryState,
    rows: List<WishRow>,
    blocked: String?,
    view: WishesView,
    actions: WishActions,
    title: String,
    subtitle: String,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    previewSheet: Int?,
) {
    val resources = LocalContext.current.resources
    val dimens = DeskTheme.dimens
    val columns = rememberColumns()
    val sorted = remember(rows) { sortWishes(rows, columns[0], ascending = true) }
    var sheet by remember { mutableStateOf<WishRow?>(null) }
    // screenshots: the sheet opens once the list has been read
    val previewShown = remember { booleanArrayOf(false) }
    LaunchedEffect(rows) {
        if (previewSheet != null && !previewShown[0] && rows.isNotEmpty()) {
            previewShown[0] = true
            sheet = rows.getOrNull(previewSheet)
        }
    }
    Column(Modifier.fillMaxSize()) {
        PageHeader(title, subtitle = subtitle)
        WideSegmentedChoice(
            options = Owner.entries.map { it to LibraryTexts.ownerLabel(resources, it) },
            selected = view.owner,
            onSelect = { view.owner = it },
            modifier = Modifier.padding(horizontal = dimens.pagePadding).padding(bottom = dimens.gapS),
        )
        if (blocked != null && state.isLinked) BlockedBanner(blocked)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                !state.isLinked -> Message(stringResource(R.string.library_not_linked))
                state.wishes == null -> Message(LibraryTexts.status(resources, state))
                rows.isNotEmpty() -> WishList(sorted, view.list(view.owner), view.owner, canChange = blocked == null, actions, refreshing, onRefresh, onOpen = { sheet = it })
                blocked == null -> PhoneEmptyState(
                    icon = AppIcons.Bag,
                    title = stringResource(R.string.wishes_empty_title),
                    modifier = Modifier.padding(horizontal = dimens.pagePadding),
                    text = stringResource(R.string.wishes_empty_text),
                ) {
                    DeskButton(
                        stringResource(R.string.wishes_add),
                        actions.onAdd,
                        modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp).defaultMinSize(minHeight = 52.dp),
                        icon = DeskIcons.Plus,
                        primary = true,
                    )
                }
            }
        }
    }
    // the empty list has the button in its middle already
    if (blocked == null && rows.isNotEmpty()) ShellPrimaryAction(stringResource(R.string.wishes_add), DeskIcons.Plus, actions.onAdd)
    sheet?.let { row -> WishSheet(row, canChange = blocked == null, actions, onDismiss = { sheet = null }) }
}

@Composable
private fun WishList(
    rows: List<WishRow>,
    listState: LazyListState,
    owner: Owner,
    canChange: Boolean,
    actions: WishActions,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onOpen: (WishRow) -> Unit,
) {
    // as the Library's list: the rows run on under the glass bottom bar, the last ones clear of the floating button
    val shellPadding = rememberShellContentPadding()
    val appear = rememberListAppear(owner)
    PullToRefresh(refreshing, onRefresh, enabled = DeskTheme.inputMode == InputMode.Touch) {
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = shellPadding.calculateBottomPadding())) {
            itemsIndexed(rows, key = { _, row -> row.key }, contentType = { _, _ -> "wish" }) { index, row ->
                PhoneWishRow(row, canChange, actions, onClick = { onOpen(row) }, modifier = Modifier.listAppear(appear, index))
            }
        }
    }
}

/** Title over author as in the Library's list, then who already has the book. */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun PhoneWishRow(row: WishRow, canChange: Boolean, actions: WishActions, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val resources = LocalContext.current.resources
    val colors = DeskTheme.colors
    val dimens = DeskTheme.dimens
    val interaction = remember { MutableInteractionSource() }
    val state = interaction.collectState()
    val background by animatedStateBackground(state, false)
    Column(modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(background)
                .focusRing(state, RectangleShape)
                .hoverable(interaction)
                .combinedClickable(interactionSource = interaction, indication = null, role = Role.Button, onLongClick = onClick, onClick = onClick)
                // a keyboard on the phone layout (a narrow DeX window): F2 edits, Del deletes, as in the table
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown || !canChange) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.F2 -> { actions.onEdit(row.owner, row.wish); true }
                        Key.Delete -> { actions.onDelete(row.owner, row.wish); true }
                        else -> false
                    }
                }
                .defaultMinSize(minHeight = 64.dp)
                .padding(horizontal = dimens.pagePadding, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        ) {
            Text(row.wish.title, style = TitleStyle, color = colors.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (row.wish.author.isNotBlank()) {
                Text(
                    TurkishText.upper(row.wish.author),
                    style = DeskTheme.type.labelSmall.copy(letterSpacing = 0.4.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val holders = row.owned.map { it.owner }.distinct()
            if (holders.isNotEmpty()) {
                FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    holders.forEach { OwnedTag(WishTexts.has(resources, it)) }
                }
            }
        }
        Box(Modifier.fillMaxWidth().padding(start = dimens.pagePadding).height(1.dp).background(colors.border))
    }
}

/** "MKE'de var": outlined like the Library's "İmzalı", in the accent colour because it is worth noticing in a shop. */
@Composable
private fun OwnedTag(text: String) {
    val colors = DeskTheme.colors
    Text(
        text,
        style = DeskTheme.type.caption,
        color = colors.accentText,
        maxLines = 1,
        modifier = Modifier.border(1.dp, colors.accentText, RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 1.dp),
    )
}

/** A wish's details and everything that can be done with it, from a tap on its row (phone). */
@Composable
private fun WishSheet(row: WishRow, canChange: Boolean, actions: WishActions, onDismiss: () -> Unit) {
    val resources = LocalContext.current.resources
    val clipboard = LocalClipboardManager.current
    val colors = DeskTheme.colors
    val dimens = DeskTheme.dimens
    val wish = row.wish
    AppSheet(onDismiss = onDismiss) { close ->
        Column {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = dimens.pagePadding).padding(top = dimens.gapXs, bottom = dimens.gapM),
                verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
            ) {
                Text(wish.title, style = TitleStyle.copy(fontSize = 20.sp, lineHeight = 26.sp), color = colors.text, maxLines = 4, overflow = TextOverflow.Ellipsis)
                if (wish.author.isNotBlank()) {
                    Text(TurkishText.upper(wish.author), style = DeskTheme.type.label.copy(letterSpacing = 0.4.sp), color = colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(dimens.gapS))
                WishTexts.sentences(resources, row.owned).forEach { FormNote(it) }
                if (row.owned.isNotEmpty()) Spacer(Modifier.height(dimens.gapXs))
                listOf(
                    stringResource(R.string.touchlist_list) to LibraryTexts.ownerLabel(resources, row.owner),
                    BookColumn.PUBLISHER.header to wish.publisher,
                    BookColumn.NOTE.header to wish.note,
                ).filter { it.second.isNotBlank() }.forEach { (label, value) ->
                    Row {
                        Text(label, style = DeskTheme.type.label, color = colors.textTertiary, modifier = Modifier.width(88.dp))
                        Text(value, style = DeskTheme.type.body, color = colors.text)
                    }
                }
            }
            HorizontalRule()
            if (canChange) {
                SheetRow(stringResource(R.string.wish_bought), DeskIcons.Check, tint = colors.accentText) { close { actions.onBought(row.owner, wish) } }
                SheetRow(stringResource(R.string.action_edit), TouchIcons.Pencil) { close { actions.onEdit(row.owner, wish) } }
            }
            SheetRow(stringResource(R.string.action_copy), TouchIcons.Copy) {
                clipboard.setText(AnnotatedString(WishTexts.copy(wish)))
                close {}
            }
            if (canChange) {
                HorizontalRule()
                SheetRow(stringResource(R.string.action_delete), DeskIcons.Delete, tint = colors.danger) { close { actions.onDelete(row.owner, wish) } }
            }
        }
    }
}

// ------------------------------------------------------------------------------------ DeX / tablet

/**
 * The table of wishes. Deleting asks nothing, so the keys must act on the row the user sees marked.
 * The kit's rows do not take the focus from a click, and once Tab has put it on one, the arrows move
 * it without telling the app; so a click gives the focus to the table itself, and the arrows, Home
 * and End move the one marked row here. A row reached with Tab (the focus ring) counts as marked.
 * With a finger there is no such row: a tap opens the wish's sheet ([onOpen]), as on the phone.
 */
@Composable
private fun WishTable(rows: List<WishRow>, view: WishesView, actions: WishActions, canChange: Boolean, onOpen: (WishRow) -> Unit, modifier: Modifier = Modifier) {
    val resources = LocalContext.current.resources
    val clipboard = LocalClipboardManager.current
    val touch = DeskTheme.inputMode == InputMode.Touch
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(rows) { selected = null }
    val focus = remember { TableFocus() }
    val collator = remember { turkishCollator() }
    val columns = rememberColumns()
    val listState = view.list(view.owner)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val narrow = maxWidth < 640.dp
        val shown = if (narrow) listOf(columns.first(), columns.last()) else columns
        val sorted = remember(rows, view.sort, narrow) { sortWishes(rows, shown.getOrNull(view.sort.column) ?: shown[0], view.sort.ascending, collator) }

        val menuFor = { row: WishRow ->
            listOf(
                MenuEntry.Item(resources.getString(R.string.wish_bought_menu), { actions.onBought(row.owner, row.wish) }, enabled = canChange),
                MenuEntry.Item(resources.getString(R.string.action_edit), { actions.onEdit(row.owner, row.wish) }, shortcut = "F2", enabled = canChange),
                MenuEntry.Item(resources.getString(R.string.action_delete), { actions.onDelete(row.owner, row.wish) }, shortcut = "Del", enabled = canChange, destructive = true),
                MenuEntry.Separator,
                MenuEntry.Item(resources.getString(R.string.action_copy), { clipboard.setText(AnnotatedString(WishTexts.copy(row.wish))) }),
            )
        }
        // the marked row's menu from the keyboard; the kit opens it only on a row with its focus ring
        var keyMenu by remember { mutableStateOf<WishRow?>(null) }

        fun mark(index: Int) {
            val row = sorted.getOrNull(index.coerceIn(0, sorted.lastIndex)) ?: return
            val at = sorted.indexOf(row)
            selected = row.key
            focus.last = at
            focus.take()
            scope.launch { listState.showRow(at) }
        }

        Box(
            Modifier
                .fillMaxSize()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown || event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) return@onPreviewKeyEvent false
                    val menuKey = event.key == Key.Menu || event.key == Key.F10 && event.isShiftPressed
                    if (event.isShiftPressed && !menuKey) return@onPreviewKeyEvent false
                    val onTable = focus.onTable
                    // a column title has the focus: its keys are its own
                    val key = (if (onTable) selected else focus.rowKey(listState)) ?: if (onTable) null else return@onPreviewKeyEvent false
                    val at = sorted.indexOfFirst { it.key == key }
                    val row = sorted.getOrNull(at)
                    if (menuKey) {
                        if (onTable) keyMenu = row
                        return@onPreviewKeyEvent onTable
                    }
                    when (event.key) {
                        // after a deletion nothing is marked, and the arrows go on from where it was
                        Key.DirectionDown -> mark(if (row != null) at + 1 else focus.last)
                        Key.DirectionUp -> mark(if (row != null) at - 1 else focus.last - 1)
                        Key.MoveHome -> mark(0)
                        Key.MoveEnd -> mark(sorted.lastIndex)
                        Key.Enter, Key.NumPadEnter, Key.F2 -> if (row != null && canChange) actions.onEdit(row.owner, row.wish)
                        Key.Delete, Key.Backspace -> if (row != null && canChange) {
                            focus.last = at
                            actions.onDelete(row.owner, row.wish)
                            focus.take()
                        }
                        Key.Escape -> if (onTable && selected != null) selected = null else return@onPreviewKeyEvent false
                        else -> return@onPreviewKeyEvent false
                    }
                    true
                }
                .then(TableFocusElement(focus)),
        ) {
            DenseTable(
                columns = shown,
                rows = sorted,
                key = { it.key },
                onRowClick = { row, index ->
                    if (touch) {
                        onOpen(row)
                    } else {
                        selected = row.key
                        focus.last = index
                        focus.take()
                    }
                },
                state = listState,
                selectedKey = selected,
                sort = view.sort,
                onSortChange = {
                    view.sort = it
                    // the new order is read from its start, not from the row that was on top
                    listState.requestScrollToItem(0)
                },
                rowMenu = { row, _ ->
                    selected = row.key
                    menuFor(row)
                },
            )
            val top = keyMenu?.let { row -> listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == row.key } }
            MenuPopup(
                visible = keyMenu != null,
                onDismiss = { keyMenu = null },
                entries = keyMenu?.let(menuFor).orEmpty(),
                offset = IntOffset(with(LocalDensity.current) { DeskTheme.dimens.pagePadding.roundToPx() }, top?.let { listState.layoutInfo.beforeContentPadding + it.offset + it.size } ?: 0),
            )
        }
    }
}

/** [rows] in the Turkish order of [column]; empty cells last whichever way, equal ones in the order of the file. */
internal fun sortWishes(rows: List<WishRow>, column: TableColumn<WishRow>, ascending: Boolean, collator: Collator = turkishCollator()): List<WishRow> {
    val values = rows.associateWith { column.value(it).trim() }
    val order = Comparator<WishRow> { a, b -> collator.compare(values.getValue(a), values.getValue(b)) }
    return rows.sortedWith(compareBy<WishRow> { values.getValue(it).isEmpty() }.then(if (ascending) order else order.reversed()).thenBy { it.position })
}

/** Scrolls the least that shows the row at [index] whole, clear of the table's header. */
private suspend fun LazyListState.showRow(index: Int) {
    val info = layoutInfo
    val item = info.visibleItemsInfo.firstOrNull { it.index == index }
    if (item == null) {
        scrollToItem(index)
        return
    }
    val end = info.viewportEndOffset - info.afterContentPadding
    if (item.offset < 0) scrollBy(item.offset.toFloat()) else if (item.offset + item.size > end) scrollBy((item.offset + item.size - end).toFloat())
}

/**
 * Where the keyboard focus is in the table: on the table itself ([onTable], after [take]) or on one
 * of the kit's rows ([rowKey], worked out from the place of the focused element).
 */
private class TableFocus {
    var node: TableFocusNode? = null
    /** The place of the row marked last, for the arrows after it was deleted. */
    var last = 0

    val onTable: Boolean get() = node?.target?.focusState?.isFocused == true

    fun take() {
        node?.take()
    }

    fun rowKey(list: LazyListState): Any? {
        // the rows start under the table's header, which the kit counts as the list's top padding
        val y = (node?.target?.getFocusedRect() ?: return null).center.y - list.layoutInfo.beforeContentPadding
        if (y < 0) return null
        return list.layoutInfo.visibleItemsInfo.firstOrNull { y >= it.offset && y < it.offset + it.size }?.key
    }
}

/** Lets the table hold the focus. No stop of its own for Tab: it can be focused only while [take] asks for it. */
private class TableFocusNode(var focus: TableFocus) : DelegatingNode() {
    val target: FocusTargetModifierNode = delegate(FocusTargetModifierNode(Focusability.Never, ::changed))

    private fun changed(before: FocusState, now: FocusState) {
        if (before.isFocused && !now.isFocused) target.focusability = Focusability.Never
    }

    fun take() {
        target.focusability = Focusability.Always
        if (!target.requestFocus()) target.focusability = Focusability.Never
    }

    override fun onAttach() {
        focus.node = this
    }

    override fun onDetach() {
        if (focus.node === this) focus.node = null
    }
}

private data class TableFocusElement(val focus: TableFocus) : ModifierNodeElement<TableFocusNode>() {
    override fun create() = TableFocusNode(focus)

    override fun update(node: TableFocusNode) {
        node.focus = focus
        focus.node = node
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "tableFocus"
    }
}

@Composable
private fun rememberColumns(): List<TableColumn<WishRow>> {
    val resources = LocalContext.current.resources
    val owned = stringResource(R.string.wishes_column_owned)
    val titleStyle = DeskTheme.type.bodyStrong.copy(fontFamily = AppFonts.Literata, fontWeight = FontWeight.Bold)
    return remember(resources, owned, titleStyle) {
        listOf(
            TableColumn(BookColumn.TITLE.header, ColumnWidth.Weight(3f), textStyle = titleStyle) { it.wish.title },
            TableColumn(BookColumn.AUTHOR.header, ColumnWidth.Weight(2f)) { it.wish.author },
            // a tablet window with the rail (medium width) leaves the publisher out, as the Library does
            TableColumn(BookColumn.PUBLISHER.header, ColumnWidth.Weight(1.5f), hideBelow = WidthClass.Expanded) { it.wish.publisher },
            TableColumn(BookColumn.NOTE.header, ColumnWidth.Weight(2f)) { it.wish.note },
            TableColumn(owned, ColumnWidth.Weight(2f)) { WishTexts.tags(resources, it.owned).joinToString(", ") },
        )
    }
}
