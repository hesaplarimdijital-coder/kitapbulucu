package com.hesaplarimdijital.kitapbulucu.ui

import androidx.compose.ui.input.key.Key
import com.hesaplarimdijital.kitapbulucu.R
import desktopkit.input.CommonShortcuts
import desktopkit.input.KeyChord
import desktopkit.input.Shortcut
import desktopkit.input.ShortcutGroup
import desktopkit.input.ShortcutRegistry
import desktopkit.settings.DeskPreferences
import desktopkit.shell.ShellNavigator

/**
 * Every keyboard shortcut of the app in one table: the menu bar, the Meta+/ list and the list in
 * Settings are all built from it: the kit's common ones (Ctrl+K, Ctrl+, Ctrl+B, Ctrl+/) plus the
 * app's own. Single keys (F2, Del) live in the table itself, never here.
 */
object AppShortcuts {
    const val REFRESH = "kb.refresh"
    const val ADD = "kb.add"
    const val ADD_WISH = "kb.addWish"
    const val UNDO = "kb.undo"
    const val OPEN = "kb.open"
    const val MERGE = "kb.merge"

    val FileGroup = ShortcutGroup("file", R.string.menu_file)
    val EditGroup = ShortcutGroup("edit", R.string.menu_edit)

    val Refresh = Shortcut(REFRESH, CommonShortcuts.ViewGroup, R.string.shortcut_refresh, KeyChord(Key.F5))
    val Add = Shortcut(ADD, FileGroup, R.string.shortcut_add, KeyChord(Key.N, ctrl = true))
    val AddWish = Shortcut(ADD_WISH, FileGroup, R.string.shortcut_wish, KeyChord(Key.N, ctrl = true, shift = true))
    val Undo = Shortcut(UNDO, EditGroup, R.string.shortcut_undo, KeyChord(Key.Z, ctrl = true))
    val Open = Shortcut(OPEN, FileGroup, R.string.shortcut_open, KeyChord(Key.O, ctrl = true))
    val Merge = Shortcut(MERGE, FileGroup, R.string.shortcut_merge, KeyChord(Key.O, ctrl = true, shift = true))

    /** The kit's Ctrl+K under an own name: its label promises commands the app does not have. */
    val Search = CommonShortcuts.Search.copy(label = R.string.shortcut_search)

    val registry = ShortcutRegistry(
        groups = listOf(FileGroup, EditGroup, CommonShortcuts.ViewGroup, CommonShortcuts.HelpGroup),
        shortcuts = listOf(Add, AddWish, Open, Merge, Undo, Refresh) + CommonShortcuts.all.map { if (it.id == Search.id) Search else it },
    )

    /** What still acts on the setup and column-mapping screens, which are drawn instead of the shell. */
    val outsideShell = setOf(REFRESH, OPEN)

    /**
     * Runs the action of shortcut [id]; false when the id is unknown. [onScreen] hears which screen a
     * shortcut goes to, also when it is the one already open.
     */
    fun perform(
        id: String,
        navigator: ShellNavigator,
        prefs: DeskPreferences,
        onRefresh: () -> Unit = {},
        onSearch: () -> Unit = {},
        onAdd: () -> Unit = {},
        onAddWish: () -> Unit = {},
        onUndo: () -> Unit = {},
        onOpen: () -> Unit = {},
        onMerge: () -> Unit = {},
        onScreen: (String) -> Unit = {},
        onShortcutList: () -> Unit = {},
    ): Boolean {
        when (id) {
            CommonShortcuts.SEARCH -> {
                navigator.navigate(Routes.SEARCH)
                onScreen(Routes.SEARCH)
                onSearch()
            }
            CommonShortcuts.SETTINGS, CommonShortcuts.SHORTCUT_LIST -> {
                navigator.navigate(Routes.SETTINGS)
                onScreen(Routes.SETTINGS)
                if (id == CommonShortcuts.SHORTCUT_LIST) onShortcutList()
            }
            CommonShortcuts.TOGGLE_SIDEBAR -> prefs.updateSidebarCollapsed(!prefs.sidebarCollapsed)
            REFRESH -> onRefresh()
            ADD -> onAdd()
            ADD_WISH -> onAddWish()
            UNDO -> onUndo()
            OPEN -> onOpen()
            MERGE -> onMerge()
            else -> return false
        }
        return true
    }
}
