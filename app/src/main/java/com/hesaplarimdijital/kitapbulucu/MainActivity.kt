package com.hesaplarimdijital.kitapbulucu

import android.content.pm.ActivityInfo
import android.graphics.Point
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.KeyboardShortcutGroup
import android.view.Menu
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.compose.rememberNavController
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.store.AutoRefresh
import com.hesaplarimdijital.kitapbulucu.ui.AppShell
import com.hesaplarimdijital.kitapbulucu.ui.FormHost
import com.hesaplarimdijital.kitapbulucu.ui.TextEdits
import com.hesaplarimdijital.kitapbulucu.ui.rememberFilePicker
import com.hesaplarimdijital.kitapbulucu.ui.setup.MappingScreen
import com.hesaplarimdijital.kitapbulucu.ui.setup.SetupScreen
import com.hesaplarimdijital.kitapbulucu.ui.AppShortcuts
import desktopkit.DesktopKitRoot
import com.hesaplarimdijital.kitapbulucu.ui.theme.AppFonts
import com.hesaplarimdijital.kitapbulucu.ui.theme.LargeWindowText
import com.hesaplarimdijital.kitapbulucu.ui.theme.AppPalette
import desktopkit.settings.rememberDeskPreferences
import desktopkit.shell.ShellNavigator
import desktopkit.shell.WidthClass
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    /** Set by the composition; runs a shortcut's action. */
    private var perform: (String) -> Boolean = { false }

    /** Set by the composition; true while the undo toast can be on screen: the shell is there and no phone form hides it. */
    private var toastsShown: () -> Boolean = { false }

    /** Reads both files again on start, on window focus and every minute (ARCHITECTURE 7). */
    private val autoRefresh by lazy {
        val store = App.store(this)
        AutoRefresh(store::refresh, store::refreshInBackground, SystemClock::elapsedRealtime)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // the timer runs only while the activity is resumed and stops on its own when it is not
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.RESUMED) { autoRefresh.whileResumed() } }
        // Phones are used upright only; tablets and DeX windows stay free.
        val screen = screenSizePx()
        if (isPhoneSized(screen.x, screen.y, resources.displayMetrics.density)) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        // noted in the moment of the change, before the next key: undoKey asks what was typed after it
        lifecycleScope.launch { App.store(this@MainActivity).lastStep.collect { step -> step?.let(TextEdits::libraryChanged) } }
        enableEdgeToEdge()
        setContent {
            val prefs = rememberDeskPreferences(accents = AppPalette.accents)
            val navController = rememberNavController()
            val navigator = remember(navController) { ShellNavigator(navController) }
            val store = App.store(this)
            val settings = App.settings(this)
            // the owner whose columns are being mapped; the mapping screen covers everything else
            var mapping by rememberSaveable { mutableStateOf<Owner?>(null) }
            // every Ctrl+K puts the cursor in the search field again, even when the search screen is already open
            var searchFocus by remember { mutableIntStateOf(0) }
            var addFocus by remember { mutableIntStateOf(0) }
            var wishFocus by remember { mutableIntStateOf(0) }
            var mergeFocus by remember { mutableIntStateOf(0) }
            var undoCount by remember { mutableIntStateOf(0) }
            var shortcutsFocus by remember { mutableIntStateOf(0) }
            // here, not in the shell: setup and column mapping replace the shell for a while
            val forms = remember { FormHost() }
            var openFile by remember { mutableIntStateOf(0) }
            perform = { id ->
                // the shell's navigation does not exist yet while setup is open for the first time,
                // and behind setup or column mapping nobody would see what a shortcut did
                if ((mapping != null || !settings.setupDone) && id !in AppShortcuts.outsideShell) {
                    true
                } else {
                    AppShortcuts.perform(
                        id, navigator, prefs,
                        onRefresh = store::refresh,
                        onSearch = { searchFocus++ },
                        onAdd = { addFocus++ },
                        onAddWish = { wishFocus++ },
                        onUndo = { undoCount++ },
                        onOpen = { openFile++ },
                        onMerge = { mergeFocus++ },
                        onScreen = forms::leave,
                        onShortcutList = { shortcutsFocus++ },
                    )
                }
            }
            DesktopKitRoot(prefs, fonts = AppFonts.desk, colors = { AppPalette.warm(it, prefs.accent) }) { widthClass ->
                toastsShown = { mapping == null && settings.setupDone && !forms.hidesToasts(phone = widthClass == WidthClass.Compact) }
                val picker = rememberFilePicker(store)
                // Ctrl+O: choose the file of this device's own list again; before setup asked whose it is there is none
                LaunchedEffect(openFile) { if (openFile > 0) settings.me?.let(picker::pick) }
                val mappingOwner = mapping
                when {
                    // outside the shell: the same larger text on tablet and DeX as the shell sets
                    mappingOwner != null -> LargeWindowText(widthClass) { MappingScreen(mappingOwner, store, onClose = { mapping = null }) }
                    !settings.setupDone -> LargeWindowText(widthClass) {
                        SetupScreen(store, settings, picker, onMap = { mapping = it }, onDone = { settings.updateSetupDone(true) })
                    }
                    else -> AppShell(
                        prefs, widthClass, navController, store, settings, picker, onMap = { mapping = it }, onShortcut = { perform(it) },
                        searchFocus = searchFocus, addFocus = addFocus, wishFocus = wishFocus, mergeFocus = mergeFocus,
                        undoCount = undoCount, shortcutsFocus = shortcutsFocus, forms = forms,
                    )
                }
            }
        }
    }

    /** Every return to the foreground reads both files again (ARCHITECTURE 7). */
    override fun onStart() {
        super.onStart()
        autoRefresh.onStart()
    }

    /** On DeX and in split screen the activity stays started while other windows are used: focus reads again too. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) autoRefresh.onFocusGained()
    }

    /** Ctrl/Alt/Meta chords and F keys only: plain keys must keep typing into text fields. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val shortcut = AppShortcuts.registry.matchNative(event)
        if (shortcut?.id == AppShortcuts.UNDO) return undoKey(event)
        return shortcut?.let { perform(it.id) } == true || super.dispatchKeyEvent(event)
    }

    /**
     * While the toast offers Ctrl+Z for the last library change and nothing has been typed since that
     * change, the key takes the change back at once, also with the cursor in a text field: on Ara it
     * never leaves the search field. As soon as something is typed after the change, the key belongs
     * to the text field with the cursor and takes back typing; only when the field had nothing to
     * take back, and the toast is still up, the change is undone. After the toast has gone a field
     * keeps the key. Without a field the key always means the library.
     */
    private fun undoKey(event: KeyEvent): Boolean {
        val offered = App.store(this).lastStep.value.takeIf { toastsShown() }
        if (offered != null && TextEdits.noneSince(offered)) return perform(AppShortcuts.UNDO)
        val edits = TextEdits.count
        val taken = super.dispatchKeyEvent(event)
        if (taken && (TextEdits.count != edits || offered == null)) return true
        return perform(AppShortcuts.UNDO)
    }

    /** Meta+/ (or the system's keyboard shortcuts screen) lists the same table. */
    override fun onProvideKeyboardShortcuts(data: MutableList<KeyboardShortcutGroup>, menu: Menu?, deviceId: Int) {
        data.addAll(AppShortcuts.registry.keyboardShortcutGroups(resources))
    }

    /** Size of the whole display, not of the (possibly resized) window. */
    private fun screenSizePx(): Point {
        val bounds = windowManager.maximumWindowMetrics.bounds
        return Point(bounds.width(), bounds.height())
    }
}

/** A device whose display is narrower than 600 dp on its short side is a phone. */
fun isPhoneSized(widthPx: Int, heightPx: Int, density: Float): Boolean = minOf(widthPx, heightPx) / density < 600f
