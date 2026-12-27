package com.hesaplarimdijital.kitapbulucu.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import com.hesaplarimdijital.kitapbulucu.R
import com.hesaplarimdijital.kitapbulucu.model.OwnedBooks
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.store.AppSettings
import com.hesaplarimdijital.kitapbulucu.store.LibraryStore
import com.hesaplarimdijital.kitapbulucu.store.LoadFailure
import com.hesaplarimdijital.kitapbulucu.store.LoadStatus
import com.hesaplarimdijital.kitapbulucu.store.StoreNotice
import com.hesaplarimdijital.kitapbulucu.store.WriteFailure
import com.hesaplarimdijital.kitapbulucu.ui.add.AddBookScreen
import com.hesaplarimdijital.kitapbulucu.ui.add.AddFormState
import com.hesaplarimdijital.kitapbulucu.ui.importing.ImportFormState
import com.hesaplarimdijital.kitapbulucu.ui.importing.ImportScreen
import com.hesaplarimdijital.kitapbulucu.ui.library.LibraryScreen
import com.hesaplarimdijital.kitapbulucu.ui.shelves.ShelfTarget
import com.hesaplarimdijital.kitapbulucu.ui.shelves.ShelvesScreen
import com.hesaplarimdijital.kitapbulucu.ui.wishes.WishActions
import com.hesaplarimdijital.kitapbulucu.ui.wishes.WishFormScreen
import com.hesaplarimdijital.kitapbulucu.ui.wishes.WishFormState
import com.hesaplarimdijital.kitapbulucu.ui.wishes.WishesScreen
import com.hesaplarimdijital.kitapbulucu.ui.wishes.rememberWishesView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.key
import androidx.compose.foundation.background
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import com.hesaplarimdijital.kitapbulucu.ui.search.SearchScreen
import desktopkit.components.verticalScrollbar
import androidx.compose.foundation.lazy.rememberLazyListState
import desktopkit.components.BannerTone
import desktopkit.components.DeskButton
import desktopkit.components.StatusBanner
import desktopkit.components.DeskIcons
import desktopkit.components.MenuButton
import desktopkit.components.MenuEntry
import desktopkit.components.SegmentedChoice
import desktopkit.components.ToastResult
import desktopkit.components.ToastState
import desktopkit.components.rememberToastState
import desktopkit.input.CommonShortcuts
import desktopkit.screens.MessageScreen
import desktopkit.screens.PageHeader
import desktopkit.settings.AppearanceSection
import desktopkit.settings.DeskPreferences
import desktopkit.settings.InputSection
import desktopkit.settings.SettingsSection
import desktopkit.settings.ShortcutListSection
import desktopkit.shell.CompactTopBar
import desktopkit.shell.DesktopShell
import desktopkit.shell.HideBottomNavigation
import desktopkit.shell.KeyCap
import desktopkit.shell.NavItem
import desktopkit.shell.OnReselect
import desktopkit.shell.ShellNavigator
import desktopkit.shell.currentWidthClass
import desktopkit.shell.NavSection
import desktopkit.shell.ShellSpec
import desktopkit.shell.TopBarBackIcon
import desktopkit.shell.WidthClass
import desktopkit.shell.rememberShellContentPadding
import desktopkit.theme.DeskMotion
import desktopkit.theme.DeskTheme
import desktopkit.theme.InputMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Top-level screens. The route names never reach the user. */
object Routes {
    const val SEARCH = "search"
    const val LIBRARY = "library"
    const val SHELVES = "shelves"
    const val WISHES = "wishes"
    const val SETTINGS = "settings"
}

/** The form shown over the current screen: a new book (with a title to start from) or an edit. */
sealed class FormRequest {
    /** [owner]: the list on screen, preset as "Kimin"; null is this device's own. */
    data class Add(val title: String = "", val owner: Owner? = null) : FormRequest()
    data class Edit(val owner: Owner, val book: com.hesaplarimdijital.kitapbulucu.model.Book) : FormRequest()
    /** "Alınacak ekle": a new wish on [owner]'s to-buy list. */
    data class Wish(val owner: Owner, val title: String = "") : FormRequest()
    data class EditWish(val owner: Owner, val wish: com.hesaplarimdijital.kitapbulucu.model.Book) : FormRequest()
    /** "Aldım": the book form filled from the wish, which leaves its list when the book is saved. */
    data class Bought(val owner: Owner, val wish: com.hesaplarimdijital.kitapbulucu.model.Book) : FormRequest()
    /** "Excel birleştir" (Ctrl+Shift+O, or from Settings). */
    object Import : FormRequest()
}

@Composable
fun rememberAppSpec(): ShellSpec {
    val appName = stringResource(R.string.app_name)
    val section = stringResource(R.string.nav_section_library)
    val search = stringResource(R.string.nav_search)
    val library = stringResource(R.string.nav_library)
    val shelves = stringResource(R.string.nav_shelves)
    val wishes = stringResource(R.string.nav_wishes)
    val settings = stringResource(R.string.nav_settings)
    return remember(appName, section, search, library, shelves, wishes, settings) {
        ShellSpec(
            appTitle = appName,
            sections = listOf(
                NavSection(
                    section,
                    listOf(
                        NavItem(Routes.SEARCH, search, DeskIcons.Search),
                        NavItem(Routes.LIBRARY, library, AppIcons.Book),
                        NavItem(Routes.SHELVES, shelves, AppIcons.Shelf),
                        NavItem(Routes.WISHES, wishes, AppIcons.Bag),
                    ),
                ),
            ),
            footer = NavItem(Routes.SETTINGS, settings, DeskIcons.Settings),
            // The kit's bar takes four; Settings goes behind its own "Daha fazla" tab. As a page, not
            // as the small sheet (MoreStyle.Sheet): in kit 2.9.0 the closed sheet takes the focus once
            // when the shell appears, and the search field would open without its cursor.
            bottomBar = listOf(Routes.SEARCH, Routes.LIBRARY, Routes.SHELVES, Routes.WISHES),
        )
    }
}

/**
 * The whole interface inside desktop-kit's shell: menu bar and sidebar on DeX, a rail on medium
 * windows, a bottom bar on phones. [onShortcut] runs a shortcut from [AppShortcuts.registry].
 * Without a [store] (some screenshot tests) the screens show their placeholders only.
 */
@Composable
fun AppShell(
    prefs: DeskPreferences,
    widthClass: WidthClass,
    navController: NavHostController = rememberNavController(),
    store: LibraryStore? = null,
    settings: AppSettings? = null,
    picker: FilePicker? = null,
    onMap: (Owner) -> Unit = {},
    onShortcut: (String) -> Unit = {},
    /** For screenshots: what the search field starts with. */
    initialSearch: String = "",
    /** Changes on every Ctrl+K: the search field takes the cursor again. */
    searchFocus: Int = 0,
    /** For screenshots: the first result starts opened. */
    initialSearchOpen: Boolean = false,
    /** For screenshots: this result row starts opened. */
    initialSearchOpenAt: Int = -1,
    /** Changes on every Ctrl+N: the add form takes the cursor again. */
    addFocus: Int = 0,
    /** Changes on every Ctrl+Shift+N: the wish form opens and takes the cursor. */
    wishFocus: Int = 0,
    /** Changes on every Ctrl+Shift+O: the merge screen opens. */
    mergeFocus: Int = 0,
    /** Changes on every "Geri al" (Ctrl+Z, the Edit menu): the last library change is taken back. */
    undoCount: Int = 0,
    /** Changes on every Ctrl+/: Settings scrolls to the shortcut list. */
    shortcutsFocus: Int = 0,
    /** The open form and the half-filled ones; held outside so that setup and column mapping do not lose them. */
    forms: FormHost = remember { FormHost() },
    /** For screenshots: the form shown from the start. */
    initialForm: FormRequest? = null,
    /** For screenshots: the merge screen's file and target. */
    importPreview: Pair<com.hesaplarimdijital.kitapbulucu.ui.importing.PickedFile, Owner>? = null,
    /** For screenshots: the shelf the Shelves screen opens on, and the add-books search text. */
    initialShelf: ShelfTarget? = null,
    initialShelfQuery: String? = null,
    /** For screenshots: the "Rafa koy…" picker open for these books. */
    initialPlace: Pair<Owner, List<com.hesaplarimdijital.kitapbulucu.model.Book>>? = null,
    /** For screenshots (phone): the wish whose action sheet starts open. */
    initialWishSheet: Int? = null,
) {
    val spec = rememberAppSpec()
    val resources = LocalContext.current.resources
    remember {
        initialForm?.let { asked ->
            forms.open(asked, Routes.SEARCH) { if (importPreview != null && it == FormRequest.Import) ImportFormState(importPreview.second, importPreview.first) else it.newState(settings?.me) }
        }
    }
    // the form goes over the screen that is shown; the phone's "Daha fazla" page is not one of ours
    val openForm = { request: FormRequest ->
        val route = navController.currentDestination?.route
        if (route != null && spec.item(route) == null) ShellNavigator(navController).navigate(Routes.SEARCH)
        forms.open(request, route?.takeIf { spec.item(it) != null } ?: Routes.SEARCH) { it.newState(settings?.me) }
    }
    // whose list Kütüphane shows: Ctrl+N there adds to it, as the button does
    var libraryOwner by remember { mutableStateOf<Owner?>(null) }
    var shelfTarget by remember { mutableStateOf(initialShelf) }
    val actions = store?.let { rememberBookActions(it, settings) { owner, book -> openForm(FormRequest.Edit(owner, book)) } }
    LaunchedEffect(actions, initialPlace) { if (actions != null && initialPlace != null) actions.placeOnShelf(initialPlace.first, initialPlace.second) }
    // whose to-buy list is shown, and both libraries by title, for telling which wishes are already owned
    val wishesView = rememberWishesView(settings?.me)
    val owned = store?.let { rememberOwnedBooks(it) } ?: OwnedBooks.EMPTY
    // a new wish goes to the list on screen; from any other screen to this device's own
    val newWish = { title: String ->
        val onWishes = navController.currentDestination?.route == Routes.WISHES
        FormRequest.Wish(if (onWishes) wishesView.owner else settings?.me ?: Owner.DAD, title)
    }
    LaunchedEffect(addFocus) {
        // Ctrl+N adds what the screen lists: a wish on Alınacaklar, a book everywhere else
        forms.once("add", addFocus) {
            openForm(
                when (navController.currentDestination?.route) {
                    Routes.WISHES -> newWish("")
                    Routes.LIBRARY -> FormRequest.Add(owner = libraryOwner)
                    else -> FormRequest.Add()
                },
            )
        }
    }
    LaunchedEffect(wishFocus) { forms.once("wish", wishFocus) { openForm(newWish("")) } }
    LaunchedEffect(mergeFocus) { forms.once("merge", mergeFocus) { openForm(FormRequest.Import) } }
    val phone = widthClass == WidthClass.Compact
    // "“X” silindi · Geri al" and "MKE'nin listesi güncellendi": the kit's toasts, above the bars
    val toasts = rememberToastState()
    val quiet = forms.hidesToasts(phone)
    val undo = store?.let { rememberUndo(it, toasts, quiet) } ?: {}
    if (store != null) {
        LaunchedEffect(undoCount) { forms.once("undo", undoCount) { times -> repeat(times) { undo() } } }
        // the one asked for last is shown: when both have waited for a form to close, the undo wins
        RefreshToasts(store, toasts, quiet)
        UndoToasts(store, toasts, quiet, undo)
        // the two above take their own toast away, this one "Geri alındı: …"
        LaunchedEffect(quiet) { if (quiet) toasts.dismissCurrent() }
    }
    DesktopShell(
        spec = spec,
        widthClass = widthClass,
        navController = navController,
        sidebarCollapsed = prefs.sidebarCollapsed,
        onSidebarCollapsedChange = prefs::updateSidebarCollapsed,
        menus = AppShortcuts.registry.menus(resources, perform = onShortcut),
        onSearch = { onShortcut(CommonShortcuts.SEARCH) },
        searchHint = stringResource(R.string.shortcut_search),
        toasts = toasts,
        // the book dialogs and sheets over the whole shell: phone sheets are drawn in the shell's window
        overlays = {
            actions?.Dialogs()
            forms.Dialogs()
        },
    ) { route, navigator ->
        DisposableEffect(route) { onDispose { forms.leave(route) } }
        val form = forms.open?.takeIf { it.route == route }
        // before the form itself: what is open in there (the merge's column step) goes first
        BackHandler(enabled = form != null, onBack = forms::requestClose)
        OnReselect { forms.leave(route) }
        // what the screen under a form had saved (search text, list, sort, scroll, open shelf) is there when it closes
        val screen = rememberSaveableStateHolder()
        // On the phone the content fills the window and the glass bars lie over it: the notices and
        // the screen start below the top bar, lists run on under the bottom bar (they pad their own
        // ends) and everything else ends above it. Zero on tablet and DeX.
        val shellPadding = rememberShellContentPadding()
        val clearOfBars = Modifier.padding(bottom = shellPadding.calculateBottomPadding())
        Column(Modifier.fillMaxSize().padding(top = shellPadding.calculateTopPadding())) {
            if (store != null && picker != null) LibraryNotices(store, picker, onMap, onChooseSheet = { navigator.navigate(Routes.SETTINGS) })
            Box(Modifier.weight(1f)) {
                // the add, edit and merge forms open over the screen: slide up and fade on the phone, fade on DeX
                AnimatedContent(
                    targetState = form,
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = { overlayTransition(phone) },
                    contentKey = { it?.request?.overlayKey() ?: 0 },
                    label = "form overlay",
                ) { currentForm ->
                    if (store != null && currentForm != null) {
                        OverlayPage(phone, stringResource(currentForm.request.pageTitle()), onClose = forms::requestClose, clearOfBars) {
                            // another form of the same kind starts from the beginning, cursor and all
                            key(currentForm.state) {
                                when (val state = currentForm.state) {
                                    is ImportFormState -> ImportScreen(store, settings, onClose = forms::requestClose, form = state)
                                    is WishFormState -> WishFormScreen(store, settings, owned, state, onSaved = forms::close, onClose = forms::requestClose, focusKey = addFocus + wishFocus)
                                    is AddFormState -> AddBookScreen(store, settings, state, focusKey = addFocus, actions = actions, onSaved = forms::close, onClose = forms::requestClose)
                                }
                            }
                        }
                    } else screen.SaveableStateProvider(route) {
                        when (route) {
                            Routes.SEARCH -> if (store != null) {
                                // the search field is on the screen; the top bar's search button would only repeat it
                                if (phone) CompactTopBar(showSearch = false)
                                SearchScreen(
                                    store,
                                    initialQuery = initialSearch,
                                    focusKey = searchFocus,
                                    openFirst = initialSearchOpen,
                                    openAt = initialSearchOpenAt,
                                    actions = actions,
                                    onAdd = { title -> openForm(FormRequest.Add(title)) },
                                    onAddWish = { title -> openForm(newWish(title)) },
                                )
                            } else {
                                MessageScreen(
                                    title = stringResource(R.string.placeholder_search_title),
                                    icon = DeskIcons.Search,
                                    modifier = clearOfBars,
                                    pageTitle = spec.item(route)?.label,
                                    description = stringResource(R.string.placeholder_search_text),
                                )
                            }
                            Routes.LIBRARY -> if (store != null && actions != null) {
                                LibraryScreen(
                                    store, settings, actions, spec.item(route)?.label.orEmpty(),
                                    onAdd = { owner -> openForm(FormRequest.Add(owner = owner)) },
                                    onOwner = { libraryOwner = it },
                                    onShelf = { owner, shelf ->
                                        shelfTarget = ShelfTarget(owner, shelf)
                                        navigator.navigate(Routes.SHELVES)
                                    },
                                )
                            } else {
                                MessageScreen(
                                    title = stringResource(R.string.placeholder_library_title),
                                    icon = AppIcons.Book,
                                    modifier = clearOfBars,
                                    pageTitle = spec.item(route)?.label,
                                    description = stringResource(R.string.placeholder_library_text),
                                )
                            }
                            Routes.SHELVES -> if (store != null && actions != null) {
                                ShelvesScreen(store, settings, actions, spec.item(route)?.label.orEmpty(), shelfTarget, initialAddQuery = initialShelfQuery)
                            } else {
                                MessageScreen(
                                    title = stringResource(R.string.placeholder_shelves_title),
                                    icon = AppIcons.Shelf,
                                    modifier = clearOfBars,
                                    pageTitle = spec.item(route)?.label,
                                    description = stringResource(R.string.placeholder_shelves_text),
                                )
                            }
                            Routes.WISHES -> if (store != null && actions != null) {
                                val wishActions = WishActions(
                                    onAdd = { openForm(newWish("")) },
                                    onBought = { owner, wish -> openForm(FormRequest.Bought(owner, wish)) },
                                    onEdit = { owner, wish -> openForm(FormRequest.EditWish(owner, wish)) },
                                    onDelete = actions::deleteWish,
                                )
                                WishesScreen(store, owned, wishesView, wishActions, spec.item(route)?.label.orEmpty(), previewSheet = initialWishSheet)
                            } else {
                                MessageScreen(
                                    title = stringResource(R.string.placeholder_wishes_title),
                                    icon = AppIcons.Bag,
                                    modifier = clearOfBars,
                                    pageTitle = spec.item(route)?.label,
                                    description = stringResource(R.string.placeholder_wishes_text),
                                )
                            }
                            Routes.SETTINGS -> SettingsScreen(prefs, spec.item(route)?.label.orEmpty(), store, settings, picker, onMerge = { openForm(FormRequest.Import) }, undo, forms, shortcutsFocus)
                        }
                    }
                }
            }
        }
    }
}

/** Both libraries by title (OwnedBooks), built again off the main thread when one of the two tables changes. */
@Composable
private fun rememberOwnedBooks(store: LibraryStore): OwnedBooks {
    val states by store.states.collectAsState()
    val dad = states.getValue(Owner.DAD).table
    val me = states.getValue(Owner.ME).table
    val owned by produceState(OwnedBooks.EMPTY, dad, me) { value = withContext(Dispatchers.Default) { OwnedBooks.of(mapOf(Owner.DAD to dad, Owner.ME to me)) } }
    return owned
}

/** Which kind of form a request is: forms of one kind swap in place, a different kind fades through. */
private fun FormRequest.overlayKey(): Int = when (this) {
    is FormRequest.Add -> 1
    is FormRequest.Edit -> 2
    FormRequest.Import -> 3
    is FormRequest.Wish -> 4
    is FormRequest.EditWish -> 5
    is FormRequest.Bought -> 6
}

private fun FormRequest.pageTitle(): Int = when (this) {
    is FormRequest.Add, is FormRequest.Bought -> R.string.add_title
    is FormRequest.Edit -> R.string.edit_title
    FormRequest.Import -> R.string.import_title
    is FormRequest.Wish -> R.string.wish_add_title
    is FormRequest.EditWish -> R.string.wish_edit_title
}

/**
 * Opening a form: the new page slides up a little and fades in over the screen (phone, the kit's
 * emphasized curves, 300 ms) or just fades in (DeX, 150 ms). Closing: the form slides down and
 * fades out over the screen that is already there (200 ms).
 */
private fun AnimatedContentTransitionScope<OpenForm?>.overlayTransition(phone: Boolean): ContentTransform {
    val opening = initialState == null && targetState != null
    val closing = initialState != null && targetState == null
    return when {
        opening -> {
            val enter = if (phone) {
                slideInVertically(tween(DeskMotion.LONG_MS, easing = DeskMotion.EmphasizedDecelerate)) { it / 10 } +
                    fadeIn(tween(DeskMotion.MEDIUM_MS, easing = DeskMotion.StandardDecelerate))
            } else {
                fadeIn(tween(150, easing = DeskMotion.Standard))
            }
            (enter togetherWith ExitTransition.None).apply { targetContentZIndex = 1f }
        }
        closing -> {
            val exit = if (phone) {
                slideOutVertically(tween(DeskMotion.MEDIUM_MS, easing = DeskMotion.EmphasizedAccelerate)) { it / 10 } +
                    fadeOut(tween(DeskMotion.MEDIUM_MS, easing = DeskMotion.StandardAccelerate))
            } else {
                fadeOut(tween(150, easing = DeskMotion.Standard))
            }
            (EnterTransition.None togetherWith exit).apply { targetContentZIndex = 0f }
        }
        else -> fadeIn(tween(150)) togetherWith fadeOut(tween(150))
    }
}

/**
 * A form page. On the phone and in the rail layout (a narrower tablet window) it gets its own top
 * bar: a close button and the form's title; the sidebar layout has the title in the page. Esc
 * goes the way of the system's Back, once nothing inside the form (an open suggestion list) wants
 * it. On the phone it is a full-screen form with an opaque background, so the screen below never
 * shows through, and the shell's bottom navigation is not shown under its
 * own "Vazgeç / Kaydet" bar (it used to slide in and out under it while the form scrolled, S-41),
 * so [clearOfBars] only keeps the form above the system bar.
 */
@Composable
private fun OverlayPage(phone: Boolean, title: String, onClose: () -> Unit, clearOfBars: Modifier, content: @Composable () -> Unit) {
    val back = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    Column(
        Modifier
            .fillMaxSize()
            .background(DeskTheme.colors.background)
            .onKeyEvent { event ->
                val esc = event.key == Key.Escape && event.type == KeyEventType.KeyDown
                if (esc && event.nativeKeyEvent.repeatCount == 0) back?.onBackPressed() ?: onClose()
                esc
            },
    ) {
        CompactTopBar(title = title, onBack = onClose, backIcon = TopBarBackIcon.Close, showSearch = false, showOnRail = true)
        if (phone) HideBottomNavigation()
        Box(Modifier.weight(1f).then(clearOfBars)) { content() }
    }
}

/**
 * Takes back the last library change and says which one it was: once the toast that offered it has
 * gone, nothing else on the screen would. Says so too when there is nothing to take back. While
 * [quiet] (see [UndoToasts]) it says nothing.
 */
@Composable
private fun rememberUndo(store: LibraryStore, toasts: ToastState, quiet: Boolean): () -> Unit {
    val scope = rememberCoroutineScope()
    val resources = LocalContext.current.resources
    return remember(store, toasts, resources, quiet) {
        {
            val label = store.undoLabel.value
            val text = when {
                label == null -> resources.getString(R.string.undo_nothing)
                store.undo() -> resources.getString(R.string.undo_done, label)
                else -> resources.getString(R.string.undo_refused)
            }
            if (!quiet) scope.launch { toasts.show(text, durationMillis = UNDONE_TOAST_MILLIS) }
        }
    }
}

/**
 * "“X” silindi · Geri al" as the kit's toast after every change, with Ctrl+Z beside the button when
 * a keyboard or mouse is there. While it is up and nothing has been typed since the change, Ctrl+Z
 * takes the change back at once, also from a text field (MainActivity.undoKey); outside a text field
 * and from the Edit menu it works on after the toast has gone. On the phone it sits just above the
 * bottom bar, on tablet and DeX at the bottom of the window.
 *
 * [quiet]: a form is open on the phone, where the toast would lie on "Kaydet"
 * ([FormHost.hidesToasts]). A toast that is up goes at once, and the offer waits: when the form
 * closes (saved or not) the last change's toast comes, for its whole time.
 */
@Composable
private fun UndoToasts(store: LibraryStore, toasts: ToastState, quiet: Boolean, onUndo: () -> Unit) {
    val step by store.lastStep.collectAsState()
    val undo = stringResource(R.string.action_undo)
    LaunchedEffect(step, quiet) {
        if (quiet) return@LaunchedEffect
        val current = step ?: return@LaunchedEffect
        // a form that opens cancels this here: the toast goes, the step is not dismissed
        val result = toasts.show(current.label, actionLabel = undo, shortcut = "Ctrl+Z", durationMillis = UNDO_TOAST_MILLIS)
        if (result == ToastResult.ActionPerformed) {
            onUndo()
        } else if (store.lastStep.value === current) {
            // timed out, closed or replaced by another toast: the bar is over, the step stays undoable
            store.dismissLastStep()
        }
    }
}

/** How long the undo toast stays (8 s, as before kit 2.3.0); the kit pauses it under the pointer and the focus. */
private const val UNDO_TOAST_MILLIS = 8_000L

/** How long "Geri alındı: …" stays (5 s). */
private const val UNDONE_TOAST_MILLIS = 5_000L

/** How long the "list updated" note stays (5 s). */
private const val REFRESH_TOAST_MILLIS = 5_000L

/**
 * "MKE'nin listesi güncellendi" as a short toast when a re-read finds a list changed outside the
 * app (LibraryStore.updated). Nothing to answer. While [quiet] it waits, as in [UndoToasts].
 */
@Composable
private fun RefreshToasts(store: LibraryStore, toasts: ToastState, quiet: Boolean) {
    val updated by store.updated.collectAsState()
    val resources = LocalContext.current.resources
    LaunchedEffect(updated, quiet) {
        if (quiet) return@LaunchedEffect
        val current = updated ?: return@LaunchedEffect
        val text = resources.getString(
            when {
                current.owners.size > 1 -> R.string.refresh_updated_both
                Owner.DAD in current.owners -> R.string.refresh_updated_dad
                else -> R.string.refresh_updated_me
            },
        )
        toasts.show(text, durationMillis = REFRESH_TOAST_MILLIS)
        if (store.updated.value === current) store.dismissUpdated()
    }
}

/** A list that could not be read and stray files next to the lists, above every screen. */
@Composable
private fun LibraryNotices(store: LibraryStore, picker: FilePicker, onMap: (Owner) -> Unit, onChooseSheet: () -> Unit) {
    val states by store.states.collectAsState()
    val warning by store.warning.collectAsState()
    val resources = LocalContext.current.resources
    val dimens = DeskTheme.dimens
    // the kit's banners, no wider than a line of text reads well on DeX
    val noticeWidth = Modifier.widthIn(max = 760.dp)
    val notices by store.notices.collectAsState()
    val failed = Owner.entries.map { states.getValue(it) }.filter { it.status == LoadStatus.FAILED }
    val unwritten = Owner.entries.map { states.getValue(it) }.filter { it.writeFailure != null && it.pendingChanges > 0 }
    val stray = warning
    val any = failed.isNotEmpty() || unwritten.isNotEmpty() || stray != null || notices.isNotEmpty()
    // a notice grows in when it appears and the space closes smoothly when it goes
    Column(
        Modifier
            .fillMaxWidth()
            .animateContentSize(tween(DeskMotion.MEDIUM_MS, easing = DeskMotion.Emphasized))
            .then(if (any) Modifier.padding(horizontal = dimens.pagePadding, vertical = dimens.gapS) else Modifier),
        verticalArrangement = Arrangement.spacedBy(dimens.gapS),
    ) {
        for (state in unwritten) {
            key("write-" + state.owner) {
                Appear {
                    val otherFile = state.writeFailure == WriteFailure.NOT_XLSX || state.writeFailure == WriteFailure.NO_PERMISSION
                    StatusBanner(
                        tone = BannerTone.Error,
                        title = stringResource(R.string.write_failed_title, LibraryTexts.listName(resources, state.owner), state.pendingChanges),
                        text = LibraryTexts.writeFailure(resources, state.writeFailure!!) + " " + stringResource(R.string.write_retry_note),
                        modifier = noticeWidth,
                        actionLabel = stringResource(R.string.action_retry),
                        onAction = store::refresh,
                        secondaryActionLabel = if (otherFile) stringResource(R.string.action_choose_other_file) else null,
                        onSecondaryAction = if (otherFile) ({ picker.pick(state.owner) }) else null,
                    )
                }
            }
        }
        for (notice in notices) {
            key(notice) {
                Appear {
                    val understood = stringResource(R.string.action_understood)
                    when (notice) {
                        StoreNotice.FirstWrite -> StatusBanner(
                            tone = BannerTone.Info,
                            title = stringResource(R.string.notice_first_write_title),
                            text = stringResource(R.string.notice_first_write_text),
                            modifier = noticeWidth,
                            actionLabel = understood,
                            onAction = { store.dismiss(notice) },
                        )
                        StoreNotice.PendingUnreadable -> StatusBanner(
                            tone = BannerTone.Error,
                            title = stringResource(R.string.notice_pending_unreadable_title),
                            text = stringResource(R.string.notice_pending_unreadable_text),
                            modifier = noticeWidth,
                            actionLabel = understood,
                            onAction = { store.dismiss(notice) },
                        )
                        is StoreNotice.OtherSheetsKept -> StatusBanner(
                            tone = BannerTone.Warning,
                            title = stringResource(R.string.notice_other_sheets_title, LibraryTexts.listName(resources, notice.owner)),
                            text = stringResource(R.string.notice_other_sheets_text, notice.names.joinToString(", ")),
                            modifier = noticeWidth,
                            actionLabel = understood,
                            onAction = { store.dismiss(notice) },
                        )
                        is StoreNotice.ChangesLanded -> StatusBanner(
                            tone = BannerTone.Warning,
                            title = stringResource(R.string.notice_changes_landed_title),
                            text = notice.notes.joinToString("\n") { LibraryTexts.landed(resources, it) },
                            modifier = noticeWidth,
                            actionLabel = understood,
                            onAction = { store.dismiss(notice) },
                        )
                    }
                }
            }
        }
        for (state in failed) {
            key("failed-" + state.owner) {
                Appear {
                    val needsMapping = state.failure == LoadFailure.NO_HEADER
                    // Settings has the sheets to choose from
                    val needsSheet = state.failure == LoadFailure.SHEET_GONE && state.sheetNames.isNotEmpty()
                    StatusBanner(
                        tone = BannerTone.Error,
                        title = LibraryTexts.listName(resources, state.owner),
                        text = LibraryTexts.failure(resources, state.failure ?: LoadFailure.IO),
                        modifier = noticeWidth,
                        actionLabel = stringResource(if (needsMapping) R.string.setup_map_columns else if (needsSheet) R.string.sheet_choose else R.string.action_retry),
                        onAction = { if (needsMapping) onMap(state.owner) else if (needsSheet) onChooseSheet() else store.refresh() },
                        secondaryActionLabel = stringResource(R.string.action_choose_other_file),
                        onSecondaryAction = { picker.pick(state.owner) },
                    )
                }
            }
        }
        if (stray != null) {
            Appear {
                StatusBanner(
                    tone = BannerTone.Warning,
                    title = stringResource(R.string.stray_files_title),
                    text = stringResource(R.string.stray_files_text, stray.names.joinToString(", ")),
                    modifier = noticeWidth,
                    actionLabel = stringResource(R.string.action_understood),
                    onAction = store::dismissWarning,
                )
            }
        }
    }
}

@Composable
private fun SettingsScreen(prefs: DeskPreferences, title: String, store: LibraryStore?, settings: AppSettings?, picker: FilePicker?, onMerge: () -> Unit, onUndo: () -> Unit, forms: FormHost, shortcutsFocus: Int) {
    // on the phone the settings run on under the glass bottom bar
    val shellPadding = rememberShellContentPadding()
    val list = rememberLazyListState()
    // the phone has neither the keys nor a sidebar; a narrow DeX window has the keys
    val keyboard = currentWidthClass() != WidthClass.Compact || DeskTheme.inputMode == InputMode.Pointer
    LaunchedEffect(shortcutsFocus) {
        var asked = false
        forms.once("shortcuts", shortcutsFocus) { asked = true }
        if (asked && keyboard) {
            val items = snapshotFlow { list.layoutInfo.totalItemsCount }.first { it > 0 }
            list.animateScrollToItem(items - 1)
        }
    }
    // with a mouse (DeX) a thin scrollbar shows where the page is
    LazyColumn(Modifier.fillMaxSize().verticalScrollbar(list), state = list, contentPadding = PaddingValues(bottom = shellPadding.calculateBottomPadding())) {
        item { PageHeader(title) }
        if (store != null && settings != null && picker != null) item { LibrarySection(store, settings, picker) }
        if (store != null) item { DataSection(store, onMerge, onUndo) }
        item { AppearanceSection(prefs) }
        item { InputSection(prefs) }
        if (keyboard) {
            item {
                ShortcutListSection(AppShortcuts.registry)
                TableKeysSection()
            }
        }
    }
}

/** The table's single keys: they work in a list only, so they are not in [AppShortcuts]. */
@Composable
private fun TableKeysSection() {
    val keys = listOf(
        listOf("Enter", "F2") to R.string.table_key_edit,
        listOf("Del") to R.string.table_key_delete,
        listOf("Ctrl+A") to R.string.table_key_all,
        listOf("Esc") to R.string.table_key_none,
    )
    SettingsSection(stringResource(R.string.table_keys_title)) {
        keys.forEach { (caps, label) ->
            Row(Modifier.fillMaxWidth().heightIn(min = 28.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(label), style = DeskTheme.type.body, color = DeskTheme.colors.text, modifier = Modifier.weight(1f))
                caps.forEach { KeyCap(it) }
            }
        }
    }
}

/** Whose device this is, the two files and the optional folder. */
@Composable
private fun LibrarySection(store: LibraryStore, settings: AppSettings, picker: FilePicker) {
    val states by store.states.collectAsState()
    val resources = LocalContext.current.resources
    SettingsSection(stringResource(R.string.settings_library)) {
        SettingLine(stringResource(R.string.setup_who_title), subtitle = stringResource(R.string.setup_who_text)) {
            SegmentedChoice(
                options = listOf<Pair<Owner?, String>>(Owner.DAD to stringResource(R.string.setup_who_dad), Owner.ME to stringResource(R.string.setup_who_me)),
                selected = settings.me,
                onSelect = { owner -> if (owner != null) settings.updateMe(owner) },
            )
        }
        for (owner in Owner.entries) {
            val state = states.getValue(owner)
            val subtitle = listOfNotNull(state.displayName, LibraryTexts.status(resources, state)).joinToString(" · ")
            SettingLine(LibraryTexts.listName(resources, owner), subtitle = subtitle) {
                DeskButton(
                    stringResource(if (state.isLinked) R.string.setup_change else R.string.setup_pick),
                    { picker.pick(owner) },
                    icon = DeskIcons.Folder,
                )
            }
            if (state.failure == LoadFailure.SHEET_GONE && state.sheetNames.isNotEmpty()) {
                SettingLine(stringResource(R.string.setup_sheet)) {
                    MenuButton(stringResource(R.string.sheet_choose), { state.sheetNames.map { name -> MenuEntry.Item(name, { store.chooseSheet(owner, name) }) } })
                }
            }
        }
        val folderText = stringResource(R.string.settings_folder_text) +
            if (store.treeUri == null) " " + stringResource(R.string.settings_folder_none) + "." else ""
        SettingLine(stringResource(R.string.settings_folder), subtitle = folderText) {
            DeskButton(stringResource(R.string.settings_folder_pick), picker::pickFolder, icon = DeskIcons.Folder)
        }
        SettingLine(stringResource(R.string.setup_title)) {
            DeskButton(stringResource(R.string.settings_reopen_setup), { settings.updateSetupDone(false) })
        }
    }
}
