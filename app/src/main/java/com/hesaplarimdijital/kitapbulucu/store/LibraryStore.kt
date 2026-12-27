package com.hesaplarimdijital.kitapbulucu.store

import android.net.Uri
import com.hesaplarimdijital.kitapbulucu.model.Book
import com.hesaplarimdijital.kitapbulucu.model.BookList
import com.hesaplarimdijital.kitapbulucu.model.BookTable
import com.hesaplarimdijital.kitapbulucu.model.ColumnMapping
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.model.Shelves
import com.hesaplarimdijital.kitapbulucu.model.Wishes
import com.hesaplarimdijital.kitapbulucu.search.SearchIndex
import com.hesaplarimdijital.kitapbulucu.text.TurkishText
import com.hesaplarimdijital.kitapbulucu.xlsx.FileKind
import com.hesaplarimdijital.kitapbulucu.xlsx.FileKinds
import com.hesaplarimdijital.kitapbulucu.xlsx.Sheet
import com.hesaplarimdijital.kitapbulucu.xlsx.SheetSpec
import com.hesaplarimdijital.kitapbulucu.xlsx.SpreadsheetException
import com.hesaplarimdijital.kitapbulucu.xlsx.SpreadsheetReader
import com.hesaplarimdijital.kitapbulucu.xlsx.Workbook
import com.hesaplarimdijital.kitapbulucu.xlsx.XlsxReader
import com.hesaplarimdijital.kitapbulucu.xlsx.XlsxWriter
import com.hesaplarimdijital.kitapbulucu.xlsx.XmlText
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The two libraries as the screens see them (ARCHITECTURE 7, 8). [start] shows the cached
 * copies at once and then reads the files; [refresh] reads them again (on every return to the
 * foreground and on F5; [refreshInBackground] on window focus and every minute, see
 * [AutoRefresh]) and writes whatever changes are still pending. A read that finds the
 * same bytes changes nothing on screen; a read that fails keeps the last good list and says
 * why. The table a screen sees is the file's table with the pending changes already applied.
 * State changes happen on [scope]'s thread.
 */
class LibraryStore(
    private val links: FileLinks,
    private val documents: Documents,
    private val cache: LibraryCache,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = System::currentTimeMillis,
    private val pending: PendingChanges = PendingChanges(cache.dir.resolve("pending.json")),
    private val backups: Backups = Backups(cache.dir.resolve("backups")),
    private val journal: WriteJournal = WriteJournal(cache.dir),
    /** The shelves created on this device (S-33); never written to the Excel files. */
    val shelfCatalog: ShelfCatalog = ShelfCatalog(cache.dir.resolve("shelves.json")),
) {
    private val _states = MutableStateFlow(Owner.entries.associateWith { LibraryState.notLinked(it) })
    val states: StateFlow<Map<Owner, LibraryState>> = _states.asStateFlow()

    private val _index = MutableStateFlow<SearchIndex?>(null)
    /** Search over both libraries; null until anything was read. */
    val index: StateFlow<SearchIndex?> = _index.asStateFlow()

    private val _warning = MutableStateFlow<StrayFileWarning?>(null)
    val warning: StateFlow<StrayFileWarning?> = _warning.asStateFlow()

    private val _notices = MutableStateFlow<List<StoreNotice>>(emptyList())
    /** Things the user should know about writing, newest last; each is dismissed by hand. */
    val notices: StateFlow<List<StoreNotice>> = _notices.asStateFlow()

    private val _previews = MutableStateFlow<Map<Owner, WorkbookPreview>>(emptyMap())
    /** The first rows of every filled sheet of each file, for choosing a sheet and mapping columns. */
    val previews: StateFlow<Map<Owner, WorkbookPreview>> = _previews.asStateFlow()

    /** Hash of the bytes behind each shown table. */
    private val hashes = HashMap<Owner, String>()
    /** Goes up when a list gets another file, sheet or mapping: a read or write begun before that is about the old one. */
    private val linkVersions = HashMap<Owner, Int>()
    /** The table as the file (or its cached copy) holds it, before pending changes. */
    private val baseTables = HashMap<Owner, BookTable?>()
    /** The to-buy list of the same read, before pending changes. */
    private val baseWishes = HashMap<Owner, BookTable?>()
    private val indexed = HashMap<Owner, BookTable?>()
    private val otherSheetsWarned = HashSet<Owner>()
    /** Changed only through [setUndoSteps], which keeps [undoLabel] in step. */
    private var undoStack: List<UndoStep> = emptyList()

    private class UndoStep(val label: String, val ids: List<String>, val inverses: List<Change>, val onUndo: (() -> Unit)?)

    /** Pending changes that a write is bringing, or may have brought, into their file: undoing them takes a change back. */
    private val maybeWritten = HashSet<String>()

    /** The step just made, for the "Geri al" bar; null once undone or dismissed. */
    data class LastStep(val label: String, val at: Long)

    private val _lastStep = MutableStateFlow<LastStep?>(null)
    val lastStep: StateFlow<LastStep?> = _lastStep.asStateFlow()

    /** Lists whose file was changed outside the app, seen by a read at [at]; for a short quiet note. */
    data class ListsUpdated(val owners: Set<Owner>, val at: Long)

    private val _updated = MutableStateFlow<ListsUpdated?>(null)
    /**
     * Set when a read finds new content in a file this store had already read (or had a cached
     * copy of); never on the first read after linking, choosing a sheet or mapping columns, and
     * never for the app's own writes. Lists updated before [dismissUpdated] are gathered in one.
     */
    val updated: StateFlow<ListsUpdated?> = _updated.asStateFlow()

    private var refreshing = false
    /** Held while one list's document is read or written, and while a backup is put back: the two never mix. */
    private val files = Mutex()
    private val _refreshing = MutableStateFlow(false)

    /**
     * True while a pass someone asked for runs (a pull on a phone list, F5, "Tekrar dene"): the kit's
     * refresh disc turns while it is. The start and the background checks leave it false.
     */
    val userRefreshing: StateFlow<Boolean> = _refreshing.asStateFlow()
    private var refreshAgain = false
    /** The running pass was asked for in the background only: lists already shown do not say "reading". */
    private var quietPass = false

    fun state(owner: Owner): LibraryState = _states.value.getValue(owner)

    /** Cached copies first, then the files. */
    fun start() {
        if (pending.unreadable) notice(StoreNotice.PendingUnreadable)
        scope.launch {
            loadCache()
            refreshNow()
        }
    }

    /** Reads both files again and writes pending changes; calls while a pass runs are folded into one more pass. */
    fun refresh() {
        _refreshing.value = true
        scope.launch { refreshNow() }
    }

    /**
     * The same reading and writing as [refresh], asked for by a timer or by the window getting
     * focus: dropped when a pass is already running (it is reading the files right now), and a
     * list already on screen does not switch to "reading" for it.
     */
    fun refreshInBackground() {
        scope.launch { if (!refreshing) refreshNow(quiet = true) }
    }

    /** Forgets the "list updated" note. */
    fun dismissUpdated() {
        _updated.value = null
    }

    // ------------------------------------------------------------------ changes

    /**
     * Records what the user did and shows it at once; the file is written right after, or on the
     * next refresh when that fails. Text fields are tidied the way a read would tidy them, so
     * the write can be checked against what the file reads back as.
     */
    fun submit(change: Change, label: String? = null): Boolean = submitAll(listOf(change), label)

    /**
     * Records changes made together (a move is an Add and a Remove, a shelf given to many books
     * is many Edits) as one step: shown at once, written right after, undone together. A Remove
     * in the group waits for the group's Add to the other file, so a moved book is never missing
     * from both. [label] is what the undo bar says; null keeps the step out of the undo history.
     * [onUndo] runs when the step is undone, for state kept outside the files (the shelf list).
     *
     * False when nothing was recorded: one of the changes is for a to-buy list that cannot be
     * changed now ([LibraryState.wishesBlocked]), or books would move between two lists that are one
     * file. The whole step is refused then, not a part of it.
     */
    fun submitAll(changes: List<Change>, label: String? = null, onUndo: (() -> Unit)? = null): Boolean {
        if (changes.isEmpty()) return true
        if (changes.any(::isRefused)) return false
        if (movesWithinOneFile(changes)) return false
        val now = clock()
        var tidy = changes.map { change ->
            when (change) {
                is Change.Add -> change.copy(book = tidyFor(change, change.book), at = now)
                is Change.Edit -> change.copy(after = tidyFor(change, change.after), at = now)
                is Change.Remove -> change.copy(at = now)
            }
        }
        val firstAdd = tidy.filterIsInstance<Change.Add>().groupBy { it.owner to it.list }.mapValues { it.value.first() }
        tidy = tidy.map { change ->
            if (change is Change.Remove && change.waitFor == null) {
                val elsewhere = firstAdd.filterKeys { it.first != change.owner }
                // the same list first; a wish bought into its own file has nothing in the other file to wait for
                val add = elsewhere.entries.firstOrNull { it.key.second == change.list }?.value
                    ?: elsewhere.values.firstOrNull().takeIf { elsewhere.size == firstAdd.size }
                if (add != null) change.copy(waitFor = add.id) else change
            } else {
                change
            }
        }
        if (label != null) {
            val inverses = inverses(tidy)
            setUndoSteps((undoStack + UndoStep(label, tidy.map { it.id }, inverses, onUndo)).takeLast(UNDO_LIMIT))
            _lastStep.value = LastStep(label, now)
        }
        pending.addAll(tidy)
        if (!links.formatNoticeShown) {
            links.formatNoticeShown = true
            notice(StoreNotice.FirstWrite)
        }
        tidy.map { it.owner }.distinct().forEach(::refreshShown)
        scope.launch {
            rebuildIndex()
            refreshNow()
        }
        return true
    }

    /** Both lists may have been linked to one file by an older version; see [relink] for what a move would do there. */
    private fun movesWithinOneFile(changes: List<Change>): Boolean {
        val uri = links.link(Owner.DAD)?.uri ?: return false
        return uri == links.link(Owner.ME)?.uri && changes.any { it is Change.Add } && changes.distinctBy { it.owner }.size > 1
    }

    /** A change to a to-buy list that cannot be written back as it is; see [LibraryState.wishesBlocked]. */
    private fun isRefused(change: Change): Boolean = change.list == BookList.WISHES && state(change.owner).wishesBlocked != null

    /** [book] tidied for the list [change] goes to: a wish keeps only a wish's fields and has a cell for every column of its sheet. */
    private fun tidyFor(change: Change, book: Book): Book {
        if (change.list == BookList.LIBRARY) return tidy(book)
        val columns = state(change.owner).wishes?.extraHeaders?.size ?: 0
        val wish = Wishes.wish(tidy(book))
        return if (wish.extra.size >= columns) wish else wish.copy(extra = List(columns) { wish.extra.getOrNull(it).orEmpty() })
    }

    /** Takes back the last step (Ctrl+Z, "Geri al"); false when there is nothing to undo or it cannot be undone now. */
    fun undo(): Boolean {
        val step = undoStack.lastOrNull() ?: return false
        if (step.inverses.any(::isRefused)) return false // the step stays, for when the to-buy sheet is readable again
        setUndoSteps(undoStack.dropLast(1))
        _lastStep.value = null
        step.onUndo?.invoke()
        if (isUnwritten(step)) {
            pending.discard(step.ids)
            Owner.entries.forEach(::refreshShown)
            scope.launch {
                rebuildIndex()
                refreshNow()
            }
        } else {
            submitAll(step.inverses, label = null)
        }
        return true
    }

    /** True when no part of [step] can be in a file yet: then it is simply dropped, and a file that cannot be written keeps nothing waiting. */
    private fun isUnwritten(step: UndoStep): Boolean {
        val waiting = pending.all().mapTo(HashSet()) { it.id }
        return step.ids.all { it in waiting && it !in maybeWritten }
    }

    /**
     * Renames shelf [from] of [owner]'s list to [to] (S-33): the created shelf (a shelf only the
     * books named joins the list) and the Raf of every book on it, as one undoable step that also
     * puts the old name back on the list. [label] is what the undo bar says.
     */
    fun renameShelf(owner: Owner, from: String, to: String, note: String, label: String) {
        val before = shelfCatalog.list(owner).firstOrNull { Shelves.key(it.code) == Shelves.key(from) }
        val changes = ShelfPlacement.rename(owner, state(owner).table?.books.orEmpty(), from, to)
        shelfCatalog.rename(owner, from, to, note)
        if (changes.isEmpty()) return
        val restoredCode = before?.code ?: Shelves.clean(from)
        val restoredNote = before?.note.orEmpty()
        val renamedTo = Shelves.clean(to)
        submitAll(changes, label, onUndo = { shelfCatalog.rename(owner, renamedTo, restoredCode, restoredNote) })
    }

    /**
     * What fixing titles and authors typed in capitals ([TitleCaseFix]) would change in the lists
     * as shown now; worked out on the background dispatcher (thousands of books).
     */
    suspend fun planTitleCase(): TitleCaseFix.Plan {
        val books = Owner.entries.associateWith { state(it).table?.books.orEmpty() }
        return withContext(io) { TitleCaseFix.plan(books) }
    }

    /**
     * Fixes titles and authors typed in capitals in both lists as ONE undoable step named by
     * [label]. The edits are worked out again from the lists as they are now (a re-read may have
     * come in since the question was asked); each list is then written once, through the usual
     * safe write (read again, back up, write, read back). [onDone] gets what was applied.
     */
    fun fixTitleCase(label: (TitleCaseFix.Plan) -> String, onDone: (TitleCaseFix.Plan) -> Unit = {}) {
        scope.launch {
            val plan = planTitleCase()
            submitAll(plan.changes, label(plan))
            onDone(plan)
        }
    }

    val canUndo: Boolean get() = undoStack.isNotEmpty()

    private val _undoLabel = MutableStateFlow<String?>(null)
    /** What the step [undo] would take back says ("Sefiller eklendi"); null when there is none. Outlives the "Geri al" bar. */
    val undoLabel: StateFlow<String?> = _undoLabel.asStateFlow()

    private fun setUndoSteps(steps: List<UndoStep>) {
        undoStack = steps
        _undoLabel.value = steps.lastOrNull()?.label
    }

    /**
     * Forgets the steps that changed [owner]'s list: it is another list now (a backup, another file or
     * sheet), and what undid them would change that one instead. Steps of the other list alone stay.
     */
    private fun forgetSteps(owner: Owner) {
        val kept = undoStack.filter { step -> step.inverses.none { it.owner == owner } }
        if (kept.lastOrNull() !== undoStack.lastOrNull()) _lastStep.value = null
        setUndoSteps(kept)
    }

    /** Forgets the "Geri al" bar (the step can still be undone with Ctrl+Z). */
    fun dismissLastStep() {
        _lastStep.value = null
    }

    /** What undoes [changes], computed against what the screens show right now. */
    private fun inverses(changes: List<Change>): List<Change> {
        val tables = HashMap<Pair<Owner, BookList>, ChangeApplier.Rows?>()
        val inverseIds = HashMap<String, String>()
        val result = ArrayList<Change?>(changes.size) // in step with changes; null when there is nothing to take back
        for (change in changes) {
            val list = change.list
            val table = state(change.owner).let { if (list == BookList.WISHES) it.wishes else it.table }
            val rows = tables.getOrPut(change.owner to list) { table?.let { ChangeApplier.Rows(it.books, it.extraHeaders.size, list) } }
            val inverse = when (change) {
                is Change.Add -> {
                    // the same row, changed the same way, as when the change is applied
                    val existing = rows?.foldTarget(change.book)?.takeIf { it >= 0 }?.let { rows.books[it] }
                    val book = rows?.shaped(change.book) ?: change.book
                    when {
                        existing == null || change.headings != null -> Change.Remove(change.owner, book, list = list)
                        list == BookList.WISHES -> null // it was on the list already, so nothing was added
                        else -> Change.Edit(change.owner, ChangeApplier.folded(existing, book), existing)
                    }
                }
                is Change.Edit -> Change.Edit(change.owner, change.after, change.before, list = list)
                is Change.Remove -> Change.Add(change.owner, change.before, list = list, headings = table?.extraHeaders.orEmpty())
            }
            result.add(inverse)
            if (inverse != null) inverseIds[change.id] = inverse.id
            rows?.apply(change)
        }
        // what a change waited for is taken back only after the change itself is: a book going back is
        // in its old file before it leaves the new one. Of several waiters the first one counts: its
        // inverse is written last.
        val waiters = HashMap<String, String>()
        for (change in changes) change.waitFor?.let { awaited -> inverseIds[change.id]?.let { waiters.putIfAbsent(awaited, it) } }
        if (waiters.isNotEmpty()) changes.forEachIndexed { i, change ->
            val wait = waiters[change.id] ?: return@forEachIndexed
            result[i] = when (val inverse = result[i]) {
                null, is Change.Add -> inverse
                is Change.Edit -> inverse.copy(waitFor = wait)
                is Change.Remove -> inverse.copy(waitFor = wait)
            }
        }
        return result.filterNotNull().reversed()
    }

    /** Changes still waiting to be written to [owner]'s file. */
    fun pendingChanges(owner: Owner): List<Change> = pending.forOwner(owner)

    /** Copies of [owner]'s file taken right before each write, newest first. */
    fun backups(owner: Owner): List<Backups.Backup> = backups.list(owner)

    fun dismiss(notice: StoreNotice) {
        _notices.value = _notices.value - notice
    }

    // ------------------------------------------------------------------ links

    /**
     * Links [owner]'s list to the document [uri]. False, and nothing changes, when it is the other
     * list's file already: a book moved between the two would be added to and then removed from the same row.
     */
    fun relink(owner: Owner, uri: Uri, displayName: String?): Boolean {
        if (isOtherList(owner, uri)) return false
        documents.keepPermission(uri)
        links.set(owner, uri, displayName)
        links.setSheetName(owner, null)
        links.setMapping(owner, null)
        forgetSteps(owner)
        linkChanged(owner)
        _previews.value = _previews.value - owner
        cache.clear(owner)
        baseTables.remove(owner)
        baseWishes.remove(owner)
        update(LibraryState(owner, LoadStatus.LOADING, displayName = displayName, pendingChanges = pending.forOwner(owner).size))
        Owner.entries.filter { it != owner }.forEach(::refreshShown) // see [shownChanges]
        refresh()
        return true
    }

    /** The next read parses the file even when its bytes are the known ones, and what is under way does not count any more. */
    private fun linkChanged(owner: Owner) {
        hashes.remove(owner)
        linkVersions[owner] = linkVersion(owner) + 1
    }

    private fun linkVersion(owner: Owner): Int = linkVersions[owner] ?: 0

    private fun isOtherList(owner: Owner, uri: Uri): Boolean = Owner.entries.any { it != owner && links.link(it)?.uri == uri }

    private fun isLinked(uri: Uri): Boolean = Owner.entries.any { links.link(it)?.uri == uri }

    fun unlink(owner: Owner) {
        links.clear(owner)
        forgetSteps(owner)
        linkChanged(owner)
        _previews.value = _previews.value - owner
        cache.clear(owner)
        baseTables.remove(owner)
        baseWishes.remove(owner)
        update(LibraryState.notLinked(owner).copy(pendingChanges = pending.forOwner(owner).size))
        Owner.entries.filter { it != owner }.forEach(::refreshShown)
        scope.launch { rebuildIndex() }
    }

    fun chooseSheet(owner: Owner, sheetName: String?) {
        if (sheetName != links.sheetName(owner)) forgetSteps(owner)
        links.setSheetName(owner, sheetName)
        linkChanged(owner)
        refresh()
    }

    fun setMapping(owner: Owner, mapping: ColumnMapping?) {
        links.setMapping(owner, mapping)
        linkChanged(owner)
        refresh()
    }

    /** The folder next to the files, only used to notice lock files and conflicted copies. */
    fun setTree(uri: Uri?) {
        if (uri != null) documents.keepPermission(uri)
        links.treeUri = uri
        refresh()
    }

    /**
     * Fills a document the user has just created with an empty list (headers only) and links it.
     * [onResult] gets false when the document could not be written.
     */
    fun createEmpty(owner: Owner, uri: Uri, onResult: (Boolean) -> Unit = {}) {
        if (isLinked(uri)) return onResult(false) // an existing file can be picked too, and this would empty it
        scope.launch {
            val bytes = XlsxWriter.write(listOf(BookTable(emptyList()).toSheetSpec(owner.label)))
            val written = withContext(io) {
                try {
                    documents.writeBytes(uri, bytes)
                    true
                } catch (e: DocumentException) {
                    false
                }
            }
            onResult(written && relink(owner, uri, null))
        }
    }

    // ------------------------------------------------------------------ backups, export, import

    /**
     * Puts a backup back (S-24): the file as it is now is backed up first (when that fails nothing is
     * written), then the backup's bytes are written and read back. Changes still pending for that
     * list are dropped, since they were made on top of what is being replaced; so are changes to the
     * other list that wait for one of them ([Change.waitFor]). [onResult] gets false on any failure.
     */
    fun restore(owner: Owner, backup: java.io.File, onResult: (Boolean) -> Unit = {}) {
        val replaced = pending.forOwner(owner).map { it.id } // what is done from now on is meant for the restored list
        scope.launch {
            val ok = files.withLock {
                val link = links.link(owner) ?: return@withLock false
                val written = withContext(io) {
                    try {
                        val bytes = backup.readBytes()
                        backups.save(owner, documents.readBytes(link.uri), clock(), keeping = backup)
                        documents.writeBytes(link.uri, bytes)
                        LibraryCache.hashOf(documents.readBytes(link.uri)) == LibraryCache.hashOf(bytes)
                    } catch (e: Exception) {
                        false
                    }
                }
                if (written) {
                    pending.discard(replaced)
                    journal.clear(owner)
                    forgetSteps(owner)
                    // a move's other half, waiting for one of these, went with them: its list shows the book again
                    Owner.entries.filter { it != owner }.forEach(::refreshShown)
                    hashes.remove(owner)
                }
                written
            }
            if (ok) refreshNow()
            onResult(ok)
        }
    }

    /**
     * Both lists in one workbook with MKE and Barış sheets (S-25); the app never reads it as a list. The
     * file picker may have outlived the app, so linked lists not read yet are waited for. False when one
     * of them cannot be read (no empty sheet for a list that has books) or the file does not hold the sheets.
     */
    fun exportTo(uri: Uri, onResult: (Boolean) -> Unit = {}) {
        if (isLinked(uri)) return onResult(false) // the picker offers to replace an existing file, and this one is a list
        scope.launch {
            fun unread() = Owner.entries.filter { links.link(it) != null && state(it).table == null }
            if (unread().isNotEmpty()) {
                refreshNow()
                // a pass was running already: until it has read or given up on each of them
                states.first { unread().all { owner -> state(owner).status == LoadStatus.FAILED } }
                if (unread().isNotEmpty()) return@launch onResult(false)
            }
            val sheets = Owner.entries.map { owner -> (state(owner).table ?: BookTable(emptyList())).toSheetSpec(owner.exportSheet) }
            val ok = withContext(io) {
                try {
                    val bytes = XlsxWriter.write(sheets)
                    documents.writeBytes(uri, bytes)
                    documents.readBytes(uri).contentEquals(bytes)
                } catch (e: Exception) {
                    false
                }
            }
            onResult(ok)
        }
    }

    /** Reads a document the user picked for merging; throws [DocumentException]. */
    suspend fun readDocument(uri: Uri): ByteArray = withContext(io) { documents.readBytes(uri) }

    /** How many books a backup holds, read the way the list itself is read; null when unreadable. */
    suspend fun backupBookCount(owner: Owner, backup: java.io.File): Int? = withContext(io) {
        try {
            (parse(backup.readBytes(), backup.name, view(owner)) as? Parsed.Ok)?.table?.books?.size
        } catch (e: java.io.IOException) {
            null
        }
    }

    /** The picked document's name ("Eski liste.xlsx"), when the provider tells it. */
    suspend fun documentName(uri: Uri): String? = withContext(io) { documents.info(uri)?.displayName }

    /** Remembered answers to "is this the same book?" from earlier merges. */
    var mergeDecisions: Map<String, Boolean>
        get() = links.mergeDecisions
        set(value) {
            links.mergeDecisions = value
        }

    /** The user's column mapping for [owner]'s file, if one was made. */
    fun mapping(owner: Owner): ColumnMapping? = links.mapping(owner)

    /** The folder chosen next to the files, if any. */
    val treeUri: Uri? get() = links.treeUri

    fun dismissWarning() {
        val names = _warning.value?.names ?: return
        links.warnedFileNames = links.warnedFileNames + names
        _warning.value = null
    }

    // ------------------------------------------------------------------ reading

    private suspend fun loadCache() {
        for (owner in Owner.entries) {
            val link = links.link(owner) ?: continue
            val version = linkVersion(owner)
            val entry = withContext(io) { cache.load(owner) }
            if (linkVersion(owner) != version) continue
            if (entry == null) {
                update(LibraryState(owner, LoadStatus.LOADING, displayName = link.displayName, pendingChanges = pending.forOwner(owner).size))
                continue
            }
            val view = view(owner)
            val parsed = withContext(io) { parse(entry.bytes, entry.meta.displayName ?: link.displayName, view) }
            if (linkVersion(owner) != version) continue
            when (parsed) {
                is Parsed.Ok -> {
                    hashes[owner] = entry.meta.hash
                    setPreview(owner, parsed.preview)
                    // an older version noted no sheet, and a read that finds the same bytes would not either
                    if (links.sheetName(owner) == null) followSheet(owner, parsed)
                    setBase(owner, parsed.table, parsed.wishes.table)
                    update(
                        LibraryState(
                            owner, LoadStatus.LOADING, shown(owner), fromCache = true, displayName = entry.meta.displayName ?: link.displayName,
                            readAt = entry.meta.readAt, updatedAt = latest(entry.meta.fileModifiedAt, entry.meta.changedAt),
                            problems = parsed.problems, sheetNames = parsed.sheetNames, pendingChanges = pending.forOwner(owner).size,
                            wishes = shownWishes(owner), wishesBlocked = parsed.wishes.blocked,
                        ),
                    )
                }
                is Parsed.Failed -> update(LibraryState(owner, LoadStatus.LOADING, displayName = link.displayName, pendingChanges = pending.forOwner(owner).size))
            }
        }
        rebuildIndex()
    }

    private suspend fun refreshNow(quiet: Boolean = false) {
        if (refreshing) {
            refreshAgain = true
            if (!quiet) quietPass = false
            return
        }
        refreshing = true
        quietPass = quiet
        try {
            do {
                refreshAgain = false
                val pendingBefore = pending.all().size
                for (owner in Owner.entries) files.withLock {
                    if (readyChanges(owner).isNotEmpty() && links.link(owner) != null) {
                        // a file that cannot be written now is still read: what others change in it must show
                        if (!write(owner)) read(owner)
                    } else {
                        read(owner)
                        // wishes held back by an unreadable sheet go as soon as a read finds it readable again
                        if (readyChanges(owner).isNotEmpty() && links.link(owner) != null) write(owner)
                    }
                }
                scanStrayFiles()
                rebuildIndex()
                // a change held back for another file can go once what it waits for is written
                val released = pending.all().size < pendingBefore && Owner.entries.any { readyChanges(it).isNotEmpty() && links.link(it) != null }
                if (released) refreshAgain = true
            } while (refreshAgain)
        } finally {
            refreshing = false
            quietPass = false
            // a request made during the pass was folded into it (refreshAgain), so it is over too
            _refreshing.value = false
        }
    }

    private suspend fun read(owner: Owner) {
        val link = links.link(owner)
        if (link == null) {
            hashes.remove(owner)
            baseTables.remove(owner)
            baseWishes.remove(owner)
            update(LibraryState.notLinked(owner).copy(pendingChanges = pending.forOwner(owner).size))
            return
        }
        val before = state(owner)
        if (!quietPass || before.table == null) update(before.copy(status = LoadStatus.LOADING, displayName = before.displayName ?: link.displayName))
        val knownHash = hashes[owner]
        val hadRows = hadRows(owner)
        val view = view(owner)
        val version = linkVersion(owner)
        val outcome = withContext(io) {
            try {
                fetch(link, knownHash, hadRows, view)
            } catch (e: RuntimeException) {
                Fetched.Failed(LoadFailure.IO)
            }
        }
        if (linkVersion(owner) != version) return // another file was chosen meanwhile; the pass that follows reads it
        val now = clock()
        when (outcome) {
            is Fetched.Failed -> update(state(owner).copy(status = LoadStatus.FAILED, failure = outcome.failure))
            is Fetched.Unchanged -> {
                val current = state(owner)
                val updatedAt = latest(current.updatedAt, outcome.info?.lastModified)
                withContext(io) { cache.saveMeta(owner, LibraryCache.Meta(outcome.hash, now, current.updatedAt, outcome.info?.lastModified, outcome.info?.displayName ?: current.displayName)) }
                update(current.copy(status = LoadStatus.READY, fromCache = false, failure = null, readAt = now, updatedAt = updatedAt, displayName = outcome.info?.displayName ?: current.displayName))
            }
            is Fetched.Changed -> when (val parsed = outcome.parsed) {
                is Parsed.Failed -> {
                    setPreview(owner, parsed.preview)
                    val current = state(owner)
                    update(
                        current.copy(
                            status = LoadStatus.FAILED, failure = parsed.failure, sheetNames = sheetNames(parsed), fromCache = current.table != null,
                            wishesBlocked = if (parsed.failure == LoadFailure.OLD_XLS) WishesBlocked.NOT_XLSX else current.wishesBlocked,
                        ),
                    )
                }
                is Parsed.Ok -> {
                    setPreview(owner, parsed.preview)
                    followSheet(owner, parsed)
                    val current = state(owner)
                    val changedAt = if (knownHash != null) now else null // the first read is not a change
                    val updatedAt = latest(latest(current.updatedAt, outcome.info?.lastModified), changedAt)
                    val displayName = outcome.info?.displayName ?: current.displayName ?: link.displayName
                    hashes[owner] = outcome.hash
                    if (displayName != link.displayName && displayName != null) links.set(owner, link.uri, displayName)
                    // new bytes that hold the same books (saved again unchanged) are not worth a note
                    val sameBooks = sameRows(baseTables[owner], parsed.table) && sameRows(baseWishes[owner], parsed.wishes.table)
                    if (knownHash != null && !sameBooks) announceUpdate(owner, now)
                    setBase(owner, parsed.table, parsed.wishes.table)
                    update(
                        LibraryState(
                            owner, LoadStatus.READY, shown(owner), fromCache = false, displayName = displayName, readAt = now,
                            updatedAt = updatedAt, problems = parsed.problems, sheetNames = parsed.sheetNames,
                            pendingChanges = pending.forOwner(owner).size, writeFailure = current.writeFailure,
                            wishes = shownWishes(owner), wishesBlocked = parsed.wishes.blocked,
                        ),
                    )
                    saveCopy(owner, version, outcome.bytes, LibraryCache.Meta(outcome.hash, now, changedAt, outcome.info?.lastModified, displayName))
                }
            }
        }
    }

    /**
     * The sheet the list was read from stays its sheet, chosen by the user or not: one put in front of it in
     * Excel is not taken for the list, and a renamed one is followed. An empty sheet is not settled on yet.
     */
    private fun followSheet(owner: Owner, parsed: Parsed.Ok) {
        val isText = parsed.wishes.blocked == WishesBlocked.NOT_XLSX // named after its file
        if (!isText && parsed.workbook.sheets.any { it.name == parsed.sheetName && !it.isEmpty }) followSheet(owner, parsed.sheetName)
    }

    private fun followSheet(owner: Owner, sheetName: String) {
        if (links.sheetName(owner) != sheetName) links.setSheetName(owner, sheetName)
    }

    /** The sheets to choose from after a failed read; when the chosen one is gone even a single other one has to be offered. */
    private fun sheetNames(parsed: Parsed.Failed): List<String> =
        if (parsed.failure == LoadFailure.SHEET_GONE) parsed.preview?.sheets.orEmpty().map { it.name } else parsed.preview?.filledSheetNames.orEmpty()

    /** Keeps the cached copy, last of all so that the screens never wait for it; a copy of a file no longer linked goes again. */
    private suspend fun saveCopy(owner: Owner, version: Int, bytes: ByteArray, meta: LibraryCache.Meta) {
        withContext(io) { cache.save(owner, bytes, meta) }
        if (linkVersion(owner) != version) cache.clear(owner)
    }

    private sealed class Fetched {
        class Failed(val failure: LoadFailure) : Fetched()
        class Unchanged(val hash: String, val info: DocumentInfo?) : Fetched()
        class Changed(val bytes: ByteArray, val hash: String, val info: DocumentInfo?, val parsed: Parsed) : Fetched()
    }

    private sealed class Parsed {
        class Ok(
            val table: BookTable,
            val problems: List<BookTable.Problem>,
            val sheetNames: List<String>,
            val preview: WorkbookPreview,
            val workbook: Workbook,
            val sheetName: String,
            val wishes: FoundWishes,
        ) : Parsed()
        class Failed(val failure: LoadFailure, val preview: WorkbookPreview? = null) : Parsed()
    }

    /** The to-buy list of a file: the sheet that holds it (null when there is none), its rows and why they cannot be changed. */
    private class FoundWishes(val sheet: Sheet?, val table: BookTable, val blocked: WishesBlocked?)

    /** On the IO thread: the bytes, their hash, and the parsed table when the bytes are new. */
    private fun fetch(link: FileLinks.Link, knownHash: String?, hadRows: Boolean, view: View): Fetched {
        val bytes = try {
            documents.readBytes(link.uri)
        } catch (e: DocumentException) {
            return Fetched.Failed(loadFailure(e))
        }
        if (bytes.isEmpty() && hadRows) return Fetched.Failed(LoadFailure.DAMAGED)
        val info = documents.info(link.uri)
        val hash = LibraryCache.hashOf(bytes)
        if (hash == knownHash) return Fetched.Unchanged(hash, info)
        return Fetched.Changed(bytes, hash, info, parse(bytes, info?.displayName ?: link.displayName, view))
    }

    /**
     * How [parse] is to look at a file: the list's sheet, the sheets it had when last read and the user's columns.
     * Taken once, before a read or write starts: a sheet chosen while it runs must not lead the write into that one.
     */
    private class View(val sheetName: String?, val knownSheets: Set<String>?, val mapping: ColumnMapping?)

    private fun view(owner: Owner) = View(links.sheetName(owner), _previews.value[owner]?.sheets?.mapTo(HashSet()) { it.name }, links.mapping(owner))

    /** Whatever a file holds, reading it ends in a result: an error nobody foresaw would close the app at every start. */
    private fun parse(bytes: ByteArray, displayName: String?, view: View): Parsed = try {
        parseWorkbook(bytes, displayName, view)
    } catch (e: RuntimeException) {
        Parsed.Failed(LoadFailure.DAMAGED)
    }

    private fun parseWorkbook(bytes: ByteArray, displayName: String?, view: View): Parsed {
        val workbook = try {
            SpreadsheetReader.read(bytes, displayName)
        } catch (e: SpreadsheetException) {
            return Parsed.Failed(
                when (e.reason) {
                    SpreadsheetException.Reason.OLD_XLS -> LoadFailure.OLD_XLS
                    SpreadsheetException.Reason.NOT_A_SPREADSHEET -> LoadFailure.NOT_A_SPREADSHEET
                    SpreadsheetException.Reason.DAMAGED -> LoadFailure.DAMAGED
                    SpreadsheetException.Reason.TOO_LARGE -> LoadFailure.TOO_LARGE
                },
            )
        }
        val isText = FileKinds.detect(bytes) == FileKind.CSV
        val wishes = if (isText) FoundWishes(null, BookTable(emptyList()), WishesBlocked.NOT_XLSX) else findWishes(workbook)
        // the to-buy sheet is never the library, whatever its place in the workbook (a text file is named after itself)
        val candidates = if (isText) workbook.sheets else workbook.sheets.filterNot { Wishes.isSheetName(it.name) }
        val filled = candidates.filter { !it.isEmpty }
        val wanted = view.sheetName?.takeIf { isText || !Wishes.isSheetName(it) } // chosen before the to-buy list existed
        val sheet = if (wanted != null && !isText && candidates.isNotEmpty()) {
            // a chosen sheet stays the list even when it was emptied; renamed, it is the one sheet not seen before
            val named = candidates.firstOrNull { it.name == wanted }
            val unseen = filled.singleOrNull { view.knownSheets == null || it.name !in view.knownSheets }
            // emptied while one new sheet with book columns came: the list was moved there
            val moved = unseen?.takeIf { named != null && named.isEmpty && view.knownSheets != null && BookTable.detectHeaderRow(it) >= 0 }
            moved ?: named ?: unseen
                ?: return Parsed.Failed(LoadFailure.SHEET_GONE, filled.takeIf { it.isNotEmpty() }?.let { WorkbookPreview(it.map(::firstRows), wanted) })
        } else {
            filled.firstOrNull { it.name == wanted } ?: filled.firstOrNull() ?: candidates.firstOrNull()
        } ?: return Parsed.Failed(LoadFailure.NO_HEADER)
        val preview = WorkbookPreview(
            sheets = filled.ifEmpty { listOf(sheet) }.map(::firstRows),
            selected = sheet.name,
        )
        if (sheet.isEmpty) return Parsed.Ok(BookTable(emptyList()), emptyList(), preview.filledSheetNames, preview, workbook, sheet.name, wishes)
        val parsed = BookTable.parse(sheet, view.mapping) ?: return Parsed.Failed(LoadFailure.NO_HEADER, preview)
        return Parsed.Ok(parsed.table, parsed.problems, preview.filledSheetNames, preview, workbook, sheet.name, wishes)
    }

    private fun firstRows(sheet: Sheet) = Sheet(sheet.name, sheet.rows.take(WorkbookPreview.ROWS))

    /** The to-buy list of [workbook]. Two filled sheets of that name ("Alınacaklar", "Alinacaklar") are not guessed between: neither is changed. */
    private fun findWishes(workbook: Workbook): FoundWishes {
        val named = workbook.sheets.filter { Wishes.isSheetName(it.name) }
        val filled = named.filter { !it.isEmpty }
        val sheet = filled.firstOrNull() ?: named.firstOrNull() ?: return FoundWishes(null, BookTable(emptyList()), null)
        val parsed = Wishes.parse(sheet)
        return FoundWishes(sheet, parsed.table, if (parsed.rewritable && filled.size <= 1) null else WishesBlocked.UNREADABLE_SHEET)
    }

    /** A document with nothing in it yet is an empty list on a sheet named after its owner. */
    private fun emptyParsed(owner: Owner): Parsed.Ok {
        val sheet = Sheet(owner.label, emptyList())
        return Parsed.Ok(BookTable(emptyList()), emptyList(), emptyList(), WorkbookPreview(listOf(sheet), sheet.name), Workbook(listOf(sheet)), sheet.name, FoundWishes(null, BookTable(emptyList()), null))
    }

    // ------------------------------------------------------------------ writing

    private sealed class Written {
        class Ok(
            val bytes: ByteArray,
            val hash: String,
            val parsed: Parsed.Ok,
            val info: DocumentInfo?,
            val table: BookTable,
            val wishes: BookTable,
            /** The changes that are in the file now; wishes stay pending while their sheet cannot be written. */
            val landed: List<Change>,
            val surprises: List<ChangeApplier.Note>,
            val otherSheets: List<String>,
        ) : Written()

        /** Only wishes were waiting and their sheet cannot be changed: nothing was written, they stay pending. */
        class WishesHeld(val blocked: WishesBlocked) : Written()

        /** [touched]: the document may not be as it was any more. */
        class Failed(val failure: WriteFailure, val detail: LoadFailure? = null, val touched: Boolean = false) : Written()
    }

    /**
     * ARCHITECTURE 7: read the file again, apply the pending changes to what it holds now, build
     * the new workbook and check it reads back as intended, keep a backup of the old bytes,
     * write, read the document back and compare. Only then are the changes dropped.
     */
    /**
     * [owner]'s pending changes that can be written now: all but those waiting for another file, and
     * what was done later to the same books. A move stuck on the other person's file holds back that book only.
     */
    private fun readyChanges(owner: Owner): List<Change> {
        val all = pending.all()
        val ids = all.mapTo(HashSet()) { it.id }
        val mine = all.filter { it.owner == owner }
        fun waits(change: Change) = change.waitFor.let { it != null && it in ids }
        val held = HashSet<String>()
        val ready = if (mine.none(::waits)) mine else mine.filter { change ->
            val books = booksOf(change)
            val holds = waits(change) || books.any { it in held }
            if (holds) held.addAll(books)
            !holds
        }
        return ready.filterNot(::isRefused) // wishes wait for a readable sheet without holding the library back
    }

    /** The books [change] is about, by what tells the rows of its list apart. */
    private fun booksOf(change: Change): List<String> {
        val books = when (change) {
            is Change.Add -> listOf(change.book)
            is Change.Edit -> listOf(change.before, change.after)
            is Change.Remove -> listOf(change.before)
        }
        return books.map { bookKey(change.list, it) }
    }

    private fun bookKey(list: BookList, book: Book): String = list.name + (if (list == BookList.WISHES) Wishes.key(book) else ChangeApplier.identity(book))

    /**
     * Writes [owner]'s ready changes. False when they could not be written and the document was not
     * touched, so that a read shows it as it is. While the end of a write is not known, this one or an earlier
     * one, the document is left to the next attempt: read now, a change could show twice, in the file and still waiting.
     */
    private suspend fun write(owner: Owner): Boolean {
        val link = links.link(owner) ?: return true
        val changes = readyChanges(owner)
        if (changes.isEmpty()) return true
        val before = state(owner)
        update(before.copy(status = LoadStatus.LOADING, displayName = before.displayName ?: link.displayName, pendingChanges = pending.forOwner(owner).size))
        val now = clock()
        val hadRows = hadRows(owner)
        val view = view(owner)
        val version = linkVersion(owner)
        val fresh = changes.map { it.id }.filter { it !in maybeWritten }
        maybeWritten.addAll(fresh)
        val outcome = withContext(io) {
            try {
                commit(owner, link, changes, now, hadRows, view)
            } catch (e: RuntimeException) {
                Written.Failed(WriteFailure.CANNOT_WRITE, touched = true) // for all that is known
            }
        }
        when (outcome) {
            is Written.Ok -> maybeWritten.removeAll(changes.mapTo(HashSet()) { it.id })
            is Written.WishesHeld -> maybeWritten.removeAll(fresh.toSet())
            is Written.Failed -> if (!outcome.touched) maybeWritten.removeAll(fresh.toSet())
        }
        if (linkVersion(owner) != version) {
            // another file was chosen meanwhile: what this write brought in is done, the rest is about the new file
            if (outcome is Written.Ok) settle(owner, outcome.landed)
            refreshShown(owner)
            return true
        }
        when (outcome) {
            is Written.Failed -> {
                val current = state(owner)
                // a file that cannot even be read shows that too
                val failure = outcome.detail
                update(
                    current.copy(
                        status = if (failure != null) LoadStatus.FAILED else if (current.table != null) LoadStatus.READY else LoadStatus.FAILED,
                        failure = failure ?: current.failure,
                        writeFailure = outcome.failure,
                        pendingChanges = pending.forOwner(owner).size,
                        wishesBlocked = if (outcome.failure == WriteFailure.NOT_XLSX) WishesBlocked.NOT_XLSX else current.wishesBlocked,
                    ),
                )
                // a file that could not be read needs no second try, except to show its sheets and columns to choose from
                if (outcome.failure == WriteFailure.CANNOT_READ) return outcome.detail !in setOf(LoadFailure.NO_HEADER, LoadFailure.SHEET_GONE)
                return outcome.touched || withContext(io) { unfinishedWrite(owner, link) } != null
            }
            is Written.WishesHeld -> {
                update(state(owner).copy(wishesBlocked = outcome.blocked, writeFailure = null, pendingChanges = pending.forOwner(owner).size))
                read(owner)
            }
            is Written.Ok -> {
                settle(owner, outcome.landed)
                val current = state(owner)
                val displayName = outcome.info?.displayName ?: current.displayName ?: link.displayName
                hashes[owner] = outcome.hash
                setPreview(owner, outcome.parsed.preview)
                followSheet(owner, outcome.parsed.sheetName)
                setBase(owner, outcome.table, outcome.wishes)
                update(
                    LibraryState(
                        owner, LoadStatus.READY, shown(owner), fromCache = false, displayName = displayName, readAt = now,
                        updatedAt = now, problems = emptyList(), // the cells were written as the app understood them
                        sheetNames = outcome.parsed.sheetNames,
                        pendingChanges = pending.forOwner(owner).size, writeFailure = null,
                        wishes = shownWishes(owner), wishesBlocked = outcome.parsed.wishes.blocked,
                    ),
                )
                if (outcome.surprises.isNotEmpty()) notice(StoreNotice.ChangesLanded(owner, outcome.surprises))
                if (outcome.otherSheets.isNotEmpty() && otherSheetsWarned.add(owner)) notice(StoreNotice.OtherSheetsKept(owner, outcome.otherSheets))
                saveCopy(owner, version, outcome.bytes, LibraryCache.Meta(outcome.hash, now, now, outcome.info?.lastModified, displayName))
            }
        }
        return true
    }

    /** The changes [landed] are in the file. Only when the pending file says so too is the note of their write done with. */
    private fun settle(owner: Owner, landed: List<Change>) {
        if (pending.remove(landed.map { it.id })) journal.clear(owner)
    }

    /** On the IO thread. */
    private fun commit(owner: Owner, link: FileLinks.Link, changes: List<Change>, now: Long, hadRows: Boolean, view: View): Written {
        if (!pending.onDisk()) return Written.Failed(WriteFailure.BACKUP)
        repeat(COMMIT_TRIES) { commitOnce(owner, link, changes, now, hadRows, view)?.let { return it } }
        return Written.Failed(WriteFailure.CANNOT_WRITE)
    }

    /** One try at [commit]; null, with nothing written, when somebody saved the document after step 1. */
    private fun commitOnce(owner: Owner, link: FileLinks.Link, changes: List<Change>, now: Long, hadRows: Boolean, view: View): Written? {
        // 1. the file as it is right now
        val document = try {
            documents.readBytes(link.uri)
        } catch (e: DocumentException) {
            return Written.Failed(WriteFailure.CANNOT_READ, loadFailure(e))
        }
        // the app's own last write may have been cut short: then the file from before it is where to start again
        val unfinished = unfinishedWrite(owner, link)
        val halfWritten = unfinished != null && isHalf(document, unfinished.after, view)
        val original = if (halfWritten) unfinished!!.before else document
        if (original.isEmpty() && hadRows) return Written.Failed(WriteFailure.CANNOT_READ, LoadFailure.DAMAGED)
        val info = documents.info(link.uri)
        when (FileKinds.detect(original)) {
            FileKind.XLSX -> Unit
            FileKind.XLS, FileKind.CSV ->
                return if (changes.all { it.list == BookList.WISHES }) Written.WishesHeld(WishesBlocked.NOT_XLSX) else Written.Failed(WriteFailure.NOT_XLSX)
            FileKind.UNKNOWN -> if (original.isNotEmpty()) return Written.Failed(WriteFailure.CANNOT_READ, LoadFailure.DAMAGED)
        }
        val parsed = if (original.isEmpty()) {
            emptyParsed(owner)
        } else {
            when (val p = parse(original, info?.displayName ?: link.displayName, view)) {
                is Parsed.Ok -> p
                is Parsed.Failed -> return Written.Failed(WriteFailure.CANNOT_READ, p.failure)
            }
        }
        // changes the last write did bring in, though nobody saw it end, are not made again
        val landed = when {
            unfinished == null -> emptyList()
            halfWritten -> changes.filter { it.id in unfinished.done }
            else -> landed(unfinished, document, parsed, changes, view)
        }
        val open = if (landed.isEmpty()) changes else changes - landed.toSet()
        // 2. the changes on top of that; a to-buy sheet that cannot be read is carried as it is and its changes wait
        val found = parsed.wishes
        val landing = if (found.blocked == null) open else open.filter { it.list == BookList.LIBRARY }
        // changes found in the file are settled before anything else is tried: the rest follows in the next pass,
        // and when that is refused the list can still be read
        if (landing.isEmpty() || landed.isNotEmpty() && !halfWritten) {
            if (landed.isEmpty()) return Written.WishesHeld(found.blocked!!)
            return Written.Ok(document, LibraryCache.hashOf(document), parsed, info, parsed.table, found.table, landed, emptyList(), emptyList())
        }
        val applied = ChangeApplier.apply(parsed.table, landing.filter { it.list == BookList.LIBRARY })
        val wished = ChangeApplier.apply(found.table, landing.filter { it.list == BookList.WISHES }, BookList.WISHES)
        val wishes = if (found.blocked == null) Wishes.asRead(wished.table) else found.table
        val wishSheet = if (found.blocked == null) Wishes.toSheetSpec(wishes, found.sheet?.name ?: Wishes.SHEET_NAME) else null
        val table = withoutEmptyColumns(applied.table)
        // 3. the new workbook, checked by reading it back before anything is touched
        val sheets = parsed.workbook.sheets.mapNotNull { sheet ->
            when {
                sheet.name == parsed.sheetName -> table.toSheetSpec(sheet.name)
                sheet === found.sheet && found.blocked == null -> wishSheet // an emptied list leaves the file
                else -> SheetSpec.plain(sheet.name, sheet.rows)
            }
        } + listOfNotNull(wishSheet.takeIf { found.sheet == null })
        val bytes = XlsxWriter.write(sheets)
        val expected = Expected(parsed.sheetName, table, wishes, carriedWishes = found.sheet.takeIf { found.blocked != null })
        if (!readsBackAs(bytes, expected)) return Written.Failed(WriteFailure.VERIFY)
        val otherSheets = parsed.workbook.sheets.filter { it.name != parsed.sheetName && !Wishes.isSheetName(it.name) && !it.isEmpty }.map { it.name }
        // 4. the old bytes are kept; a write retried on every refresh (timer, focus) keeps one copy, not ten
        try {
            val newest = backups.list(owner).firstOrNull()?.file
            if (newest == null || !newest.readBytes().contentEquals(original)) backups.save(owner, original, now)
            // a damaged file about to be replaced is kept too, but not the beginning of our own write: one every retry would push out the real backups
            if (halfWritten && !isStartOf(document, unfinished!!.after)) backups.save(owner, document, now)
        } catch (e: Exception) {
            return Written.Failed(WriteFailure.BACKUP)
        }
        // 5. the write itself, noted first, unless somebody saved the document while the new workbook was being made
        try {
            journal.open(owner, link.uri.toString(), landing.map { it.id }, landed.map { it.id }, original, bytes)
        } catch (e: java.io.IOException) {
            return Written.Failed(WriteFailure.BACKUP)
        }
        /** Nothing was written: the note goes, unless it still says how an earlier write ended. */
        fun untouched(result: Written?): Written? {
            if (halfWritten || landed.isNotEmpty()) journal.notBegun(owner) else journal.clear(owner)
            return result
        }
        val latest = try {
            documents.readBytes(link.uri)
        } catch (e: DocumentException) {
            return untouched(Written.Failed(WriteFailure.CANNOT_READ, loadFailure(e)))
        }
        if (!latest.contentEquals(document)) return untouched(null)
        try {
            documents.writeBytes(link.uri, bytes)
        } catch (e: DocumentException) {
            return when (e.failure) {
                // refused before the first byte
                DocumentFailure.NO_PERMISSION -> untouched(Written.Failed(WriteFailure.NO_PERMISSION))
                DocumentFailure.NOT_FOUND -> untouched(Written.Failed(WriteFailure.CANNOT_WRITE))
                else -> Written.Failed(WriteFailure.CANNOT_WRITE, touched = true)
            }
        }
        // 6. what the document holds now
        val readBack = try {
            documents.readBytes(link.uri)
        } catch (e: DocumentException) {
            return Written.Failed(WriteFailure.READ_BACK, touched = true)
        }
        val readBackHash = LibraryCache.hashOf(readBack)
        if (readBackHash != LibraryCache.hashOf(bytes) && !readsBackAs(readBack, expected)) {
            return Written.Failed(WriteFailure.READ_BACK, touched = true)
        }
        // what the document holds is what the next read compares with, so the app's own write is never "updated"
        return Written.Ok(readBack, readBackHash, parsed, info, table, wishes, landed + landing, applied.surprises + wished.surprises, otherSheets)
    }

    /**
     * The note of a write whose end nobody saw. One none of whose changes waits any more is of a write
     * settled right before the app was killed: its old bytes are history.
     */
    private fun unfinishedWrite(owner: Owner, link: FileLinks.Link): WriteJournal.Entry? {
        val waiting = pending.all().mapTo(HashSet()) { it.id }
        return journal.load(owner, link.uri.toString())?.takeIf { note -> (note.ids + note.done).let { ids -> ids.isEmpty() || ids.any { it in waiting } } }
    }

    /**
     * True for a [document] a write of [meant] cut short leaves behind: the beginning of it, nothing at all
     * included, or a workbook that is not whole. Any other file is somebody's and is not replaced.
     */
    private fun isHalf(document: ByteArray, meant: ByteArray, view: View): Boolean {
        if (isStartOf(document, meant)) return true
        return FileKinds.detect(document) == FileKind.XLSX && (parse(document, null, view) as? Parsed.Failed)?.failure == LoadFailure.DAMAGED
    }

    private fun isStartOf(document: ByteArray, meant: ByteArray): Boolean = document.size < meant.size && document.indices.all { document[it] == meant[it] }

    /** Those of [changes] that the [unfinished] write did bring into the [document], which reads as [now]. */
    private fun landed(unfinished: WriteJournal.Entry, document: ByteArray, now: Parsed.Ok, changes: List<Change>, view: View): List<Change> {
        val done = changes.filter { it.id in unfinished.done }
        val written = changes.filter { it.id in unfinished.ids }
        when (LibraryCache.hashOf(document)) {
            unfinished.afterHash -> return done + written
            unfinished.beforeHash -> return done
        }
        // Somebody saved the file since, on top of the write or instead of it: what became of each book tells which.
        val was = parse(unfinished.before, null, view) as? Parsed.Ok ?: return done
        val meant = parse(unfinished.after, null, view) as? Parsed.Ok ?: return done
        val library = written.filter { it.list == BookList.LIBRARY }
        val wishes = written.filter { it.list == BookList.WISHES && now.wishes.blocked == null }
        return done + arrived(library, was.table, meant.table, now.table) + arrived(wishes, was.wishes.table, meant.wishes.table, now.wishes.table)
    }

    /**
     * Those of [changes], all to one list, that are in its table [now]; [was] is the table before the write
     * and [meant] the one it was to leave. The changes to one book are in the file together or not at all.
     */
    private fun arrived(changes: List<Change>, was: BookTable, meant: BookTable, now: BookTable): List<Change> {
        if (changes.isEmpty()) return changes
        // a book and every title it had on the way make one group: each key points to another one of it, the last to itself
        val group = HashMap<String, String>()
        fun groupOf(key: String): String {
            var at = key
            while (true) at = group.getOrPut(at) { at }.also { if (it == at) return at }
        }
        for (change in changes) booksOf(change).map(::groupOf).let { group[it.last()] = it.first() }
        fun rows(table: BookTable): Map<String, List<Book>> =
            table.books.groupBy { book -> bookKey(changes[0].list, book).let { if (it in group) groupOf(it) else "" } }
        val before = rows(was)
        val after = rows(meant)
        val here = rows(now)
        fun count(rows: List<Book>?) = rows.orEmpty().groupingBy { it }.eachCount()
        val answers = HashMap<String, Boolean>()
        return changes.filter { change ->
            val book = groupOf(booksOf(change)[0])
            answers.getOrPut(book) { arrived(count(before[book]), count(after[book]), count(here[book])) }
        }
    }

    /**
     * Whether the rows of one book are [now] what a write [meant] to make of the rows that [were] there.
     * When somebody changed these very rows as well, the number of copies decides, else whether the rows the
     * write was to bring are there. In doubt the answer is no: a copy counted twice shows, a lost one does not.
     */
    private fun arrived(were: Map<Book, Int>, meant: Map<Book, Int>, now: Map<Book, Int>): Boolean {
        fun copies(rows: Map<Book, Int>) = rows.entries.sumOf { it.key.copies * it.value }
        return when {
            meant == were -> false // nothing to tell them apart by, and nothing changes when they are made again
            now == meant -> true
            now == were -> false
            copies(meant) > copies(were) -> copies(now) >= copies(meant)
            copies(meant) < copies(were) -> copies(now) <= copies(meant)
            else -> meant.keys.filter { it !in were }.let { brought -> brought.isNotEmpty() && brought.all { it in now } }
        }
    }

    /**
     * What a written workbook must read back as: [table] on sheet [sheetName] and [wishes] as the
     * to-buy list, or [carriedWishes] cell for cell when that sheet could not be read as a list.
     */
    private class Expected(val sheetName: String, val table: BookTable, val wishes: BookTable, val carriedWishes: Sheet?)

    /** True when [bytes] hold both lists the way the app's own reader sees them. */
    private fun readsBackAs(bytes: ByteArray, expected: Expected): Boolean {
        val workbook = try {
            XlsxReader.read(bytes.inputStream())
        } catch (e: SpreadsheetException) {
            return false
        }
        val sheet = workbook.sheets.firstOrNull { it.name == expected.sheetName } ?: return false
        val parsed = BookTable.parse(sheet) ?: return false
        if (!sameRows(parsed.table, expected.table)) return false
        val found = findWishes(workbook)
        return if (expected.carriedWishes != null) found.sheet != null && sameCells(found.sheet, expected.carriedWishes)
        else found.blocked == null && sameRows(found.table, expected.wishes)
    }

    // ------------------------------------------------------------------ index and stray files

    private suspend fun rebuildIndex() {
        val tables = Owner.entries.associateWith { state(it).table }
        if (indexed.isNotEmpty() && Owner.entries.all { indexed[it] === tables[it] }) return
        val built = withContext(io) { SearchIndex.build(tables.mapValues { it.value?.books.orEmpty() }) }
        indexed.clear()
        indexed.putAll(tables)
        _index.value = built
    }

    private suspend fun scanStrayFiles() {
        val tree = links.treeUri ?: return
        val names = withContext(io) { documents.childNames(tree) }.filter(::isStrayFile)
        val fresh = names.filter { it !in links.warnedFileNames }
        if (fresh.isNotEmpty()) _warning.value = StrayFileWarning(fresh)
    }

    // ------------------------------------------------------------------ helpers

    /** A list that holds the same rows as before stays the same object: a changed wish does not rebuild the library's index. */
    private fun setBase(owner: Owner, table: BookTable, wishes: BookTable) {
        if (!sameRows(baseTables[owner], table)) baseTables[owner] = table
        if (!sameRows(baseWishes[owner], wishes)) baseWishes[owner] = wishes
    }

    /**
     * True when books or wishes were read from [owner]'s file before. A document with nothing in it is then
     * not a new list but one that lost its content (a write cut short, a sync gone wrong), and must not be
     * taken for an empty one: the next change would be written as the whole list. Only the backups help.
     */
    private fun hadRows(owner: Owner): Boolean = listOf(baseTables[owner], baseWishes[owner]).any { it != null && it.books.isNotEmpty() }

    /** The file's table with the pending changes applied: what the screens show. */
    private fun shown(owner: Owner): BookTable? = ChangeApplier.preview(baseTables[owner], shownChanges(owner, BookList.LIBRARY))

    /** The same for the to-buy list. */
    private fun shownWishes(owner: Owner): BookTable? =
        ChangeApplier.preview(baseWishes[owner], shownChanges(owner, BookList.WISHES), BookList.WISHES)

    /**
     * The pending changes to show. One that waits for a list without a file is left out: a book moved there
     * would be on no screen at all, "not there" to the search, while it stands in its old file.
     */
    private fun shownChanges(owner: Owner, list: BookList): List<Change> {
        val all = pending.all()
        val unreachable = all.filter { links.link(it.owner) == null }.mapTo(HashSet()) { it.id }
        return all.filter { it.owner == owner && it.list == list && it.waitFor !in unreachable }
    }

    private fun refreshShown(owner: Owner) {
        val current = state(owner)
        val waiting = pending.forOwner(owner).size
        update(
            current.copy(
                table = shown(owner) ?: current.table, wishes = shownWishes(owner) ?: current.wishes, pendingChanges = waiting,
                writeFailure = current.writeFailure.takeIf { waiting > 0 },
            ),
        )
    }

    private fun announceUpdate(owner: Owner, at: Long) {
        _updated.value = ListsUpdated(_updated.value?.owners.orEmpty() + owner, at)
    }

    private fun notice(notice: StoreNotice) {
        _notices.value = _notices.value + notice
    }

    private fun setPreview(owner: Owner, preview: WorkbookPreview?) {
        _previews.value = if (preview == null) _previews.value - owner else _previews.value + (owner to preview)
    }

    private fun update(state: LibraryState) {
        _states.value = _states.value + (state.owner to state)
    }

    companion object {
        const val UNDO_LIMIT = 50

        /** How often a write starts over because the document changed while it was being prepared. */
        private const val COMMIT_TRIES = 3

        /** Excel's lock file, Drive's and Dropbox's conflicted copies. */
        fun isStrayFile(name: String): Boolean {
            val lower = name.lowercase()
            return name.startsWith("~$") || "çakışan kopya" in lower || "conflicted copy" in lower || "çakisan kopya" in lower
        }

        /** Text fields without what a file cannot carry, trimmed and squeezed: as a read would deliver them. */
        fun tidy(book: Book): Book = book.copy(
            title = tidy(book.title),
            author = tidy(book.author),
            shelf = tidy(book.shelf),
            copies = book.copies.coerceAtLeast(1),
            publisher = tidy(book.publisher),
            year = tidy(book.year),
            isbn = tidy(book.isbn),
            note = tidy(book.note),
            extra = book.extra.map(XmlText::writable),
        )

        private fun tidy(text: String): String = TurkishText.squeeze(XmlText.writable(text))

        /** [table] without the unnamed columns that hold nothing any more: a read does not see them, so the check would not either. */
        private fun withoutEmptyColumns(table: BookTable): BookTable {
            val kept = table.extraHeaders.indices.filter { i -> table.extraHeaders[i].isNotBlank() || table.books.any { it.extra.getOrNull(i).orEmpty().isNotBlank() } }
            if (kept.size == table.extraHeaders.size) return table
            return BookTable(table.books.map { book -> book.copy(extra = kept.map { book.extra.getOrNull(it).orEmpty() }) }, kept.map { table.extraHeaders[it] })
        }

        private fun sameRows(a: BookTable?, b: BookTable): Boolean = a != null && a.books == b.books && a.extraHeaders == b.extraHeaders

        /** True when both sheets hold the same text in the same cells; empty cells at the end of a row or sheet do not count. */
        private fun sameCells(a: Sheet, b: Sheet): Boolean = cells(a) == cells(b)

        private fun cells(sheet: Sheet): List<List<String>> =
            sheet.rows.map { row -> row.map { it.replace("\r\n", "\n").replace('\r', '\n') }.dropLastWhile { it.isEmpty() } }.dropLastWhile { it.isEmpty() }

        private fun loadFailure(e: DocumentException): LoadFailure = when (e.failure) {
            DocumentFailure.NOT_FOUND -> LoadFailure.NOT_FOUND
            DocumentFailure.NO_PERMISSION -> LoadFailure.NO_PERMISSION
            DocumentFailure.IO -> LoadFailure.IO
            DocumentFailure.TOO_LARGE -> LoadFailure.TOO_LARGE
        }

        private fun latest(a: Long?, b: Long?): Long? = when {
            a == null -> b
            b == null -> a
            else -> maxOf(a, b)
        }
    }
}
