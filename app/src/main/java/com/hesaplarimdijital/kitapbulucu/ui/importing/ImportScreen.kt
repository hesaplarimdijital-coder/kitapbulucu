package com.hesaplarimdijital.kitapbulucu.ui.importing

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hesaplarimdijital.kitapbulucu.R
import com.hesaplarimdijital.kitapbulucu.importing.MergePlan
import com.hesaplarimdijital.kitapbulucu.model.Book
import com.hesaplarimdijital.kitapbulucu.model.BookTable
import com.hesaplarimdijital.kitapbulucu.model.ColumnMapping
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.model.Wishes
import com.hesaplarimdijital.kitapbulucu.store.AppSettings
import com.hesaplarimdijital.kitapbulucu.store.DocumentException
import com.hesaplarimdijital.kitapbulucu.store.DocumentFailure
import com.hesaplarimdijital.kitapbulucu.store.LibraryStore
import com.hesaplarimdijital.kitapbulucu.store.LoadFailure
import com.hesaplarimdijital.kitapbulucu.ui.AdaptiveButton
import com.hesaplarimdijital.kitapbulucu.ui.BottomActionBar
import com.hesaplarimdijital.kitapbulucu.ui.PhoneForm
import com.hesaplarimdijital.kitapbulucu.ui.isKeyboardOpen
import com.hesaplarimdijital.kitapbulucu.ui.BottomActions
import com.hesaplarimdijital.kitapbulucu.ui.BottomPrimaryButton
import com.hesaplarimdijital.kitapbulucu.ui.ButtonRow
import com.hesaplarimdijital.kitapbulucu.ui.ConfirmDialog
import com.hesaplarimdijital.kitapbulucu.ui.DialogAction
import com.hesaplarimdijital.kitapbulucu.ui.FilePicker
import com.hesaplarimdijital.kitapbulucu.ui.FormState
import com.hesaplarimdijital.kitapbulucu.ui.LibraryTexts
import desktopkit.components.verticalScrollbar
import androidx.compose.foundation.lazy.rememberLazyListState
import desktopkit.components.BannerTone
import desktopkit.components.StatusBanner
import com.hesaplarimdijital.kitapbulucu.ui.PhoneTextButton
import com.hesaplarimdijital.kitapbulucu.ui.ResumedNote
import com.hesaplarimdijital.kitapbulucu.ui.SettingLine
import com.hesaplarimdijital.kitapbulucu.ui.library.FocusSpot
import com.hesaplarimdijital.kitapbulucu.ui.library.FocusStop
import com.hesaplarimdijital.kitapbulucu.ui.setup.MappingEditor
import com.hesaplarimdijital.kitapbulucu.xlsx.Sheet
import com.hesaplarimdijital.kitapbulucu.xlsx.SpreadsheetException
import com.hesaplarimdijital.kitapbulucu.xlsx.SpreadsheetReader
import com.hesaplarimdijital.kitapbulucu.xlsx.Workbook
import desktopkit.components.DeskButton
import desktopkit.components.SegmentedChoice
import desktopkit.screens.PageHeader
import desktopkit.settings.SettingsSection
import desktopkit.theme.DeskTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import desktopkit.shell.currentWidthClass
import desktopkit.shell.WidthClass
import desktopkit.components.MenuEntry
import desktopkit.components.MenuButton
import desktopkit.components.CheckboxRow

/** A picked file as read: its name and sheets. */
class PickedFile(val name: String, val workbook: Workbook) {
    /** The filled sheets there is something to merge from: a to-buy list ("Alınacaklar") is not a list of owned books. */
    val sheets: List<Sheet> = workbook.filledSheets.filterNot { Wishes.isSheetName(it.name) }
}

/** The merge while it is open, held by the shell: the picked file and what the user answered and ticked so far. */
@Stable
class ImportFormState(target: Owner, file: PickedFile? = null) : FormState {
    var target by mutableStateOf(target)
    var file by mutableStateOf(file)
        private set
    var sheetName by mutableStateOf<String?>(null)
        private set
    var mapping by mutableStateOf<ColumnMapping?>(null)
    var editingMapping by mutableStateOf(false)
    var result by mutableStateOf<MergePlan.Result?>(null)
    override var resumed by mutableStateOf(false)

    var plan by mutableStateOf<MergePlan.Plan?>(null)
        private set
    var addedOff by mutableStateOf(emptySet<Int>())
    var changedOff by mutableStateOf(emptySet<Int>())
    var missingOn by mutableStateOf(emptySet<Int>())
    var sameBook by mutableStateOf(emptyMap<String, Boolean>())
    private var planFor: Any? = null
    private var planBooks: List<Book>? = null

    override val changed: Boolean
        get() = file != null && result == null &&
            (mapping != null || addedOff.isNotEmpty() || changedOff.isNotEmpty() || missingOn.isNotEmpty() || sameBook.isNotEmpty())

    fun open(picked: PickedFile) {
        file = picked
        chooseSheet(null)
        editingMapping = false
        result = null
        plan = null
        addedOff = emptySet()
        changedOff = emptySet()
        missingOn = emptySet()
        sameBook = emptyMap()
    }

    fun chooseSheet(name: String?) {
        sheetName = name
        mapping = null
    }

    /**
     * Works out the plan for the file, sheet, columns and list chosen now with [work], unless it is
     * there already. When the merge comes back after the list [books] changed, the plan is made
     * again and the ticks and answers move over to the same books.
     */
    suspend fun compare(sheet: String, books: List<Book>, work: suspend () -> MergePlan.Plan) {
        val key = listOf(file, sheet, mapping, target)
        val old = plan.takeIf { key == planFor }
        if (old != null && books == planBooks) return
        val unwanted = old?.added.orEmpty().filterIndexedTo(HashSet()) { index, _ -> index in addedOff }
        val unchanged = old?.changed.orEmpty().filterIndexed { index, _ -> index in changedOff }.mapTo(HashSet()) { it.existing }
        val deleted = old?.missing.orEmpty().filterIndexedTo(HashSet()) { index, _ -> index in missingOn }
        val answers = if (old != null) sameBook else emptyMap()
        plan = null
        val made = work()
        addedOff = made.added.indices.filterTo(HashSet()) { made.added[it] in unwanted }
        changedOff = made.changed.indices.filterTo(HashSet()) { made.changed[it].existing in unchanged }
        missingOn = made.missing.indices.filterTo(HashSet()) { made.missing[it] in deleted }
        sameBook = answers.filterKeys { answered -> made.ambiguous.any { it.key == answered } }
        planFor = key
        planBooks = books
        plan = made
    }
}

/**
 * "Excel birleştir" (S-23): another Excel or CSV file is read, cleaned with the first cleaning's
 * rules and compared with one list; the user sees new, changed and missing books and the pairs
 * only they can judge, ticks what to take, and nothing is written before "Uygula".
 */
@Composable
fun ImportScreen(
    store: LibraryStore,
    settings: AppSettings?,
    /** Every way out but a finished merge; asks first when something was answered or ticked. */
    onClose: () -> Unit,
    form: ImportFormState = remember { ImportFormState(settings?.me ?: Owner.DAD) },
) {
    val scope = rememberCoroutineScope()
    val states by store.states.collectAsState()
    val me = settings?.me
    var reading by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<LoadFailure?>(null) }
    var onlyWishes by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            reading = true
            failure = null
            onlyWishes = false
            try {
                val bytes = store.readDocument(uri)
                val name = store.documentName(uri) ?: uri.lastPathSegment.orEmpty()
                val workbook = withContext(Dispatchers.Default) { SpreadsheetReader.read(bytes, name) }
                if (workbook.filledSheets.isEmpty()) {
                    failure = LoadFailure.NOT_A_SPREADSHEET
                } else {
                    val picked = PickedFile(name, workbook)
                    if (picked.sheets.isEmpty()) onlyWishes = true else form.open(picked)
                }
            } catch (e: DocumentException) {
                failure = when (e.failure) {
                    DocumentFailure.NOT_FOUND -> LoadFailure.NOT_FOUND
                    DocumentFailure.NO_PERMISSION -> LoadFailure.NO_PERMISSION
                    DocumentFailure.TOO_LARGE -> LoadFailure.TOO_LARGE
                    DocumentFailure.IO -> LoadFailure.IO
                }
            } catch (e: SpreadsheetException) {
                failure = when (e.reason) {
                    SpreadsheetException.Reason.OLD_XLS -> LoadFailure.OLD_XLS
                    SpreadsheetException.Reason.NOT_A_SPREADSHEET -> LoadFailure.NOT_A_SPREADSHEET
                    SpreadsheetException.Reason.DAMAGED -> LoadFailure.DAMAGED
                    SpreadsheetException.Reason.TOO_LARGE -> LoadFailure.TOO_LARGE
                }
            } finally {
                reading = false
            }
        }
    }
    val pick = { launcher.launch(FilePicker.OPEN_TYPES) }

    val resources = LocalContext.current.resources
    val title = stringResource(R.string.import_title)
    val problem = failure?.let { LibraryTexts.failure(resources, it) } ?: if (onlyWishes) stringResource(R.string.import_only_wishes) else null
    val picked = form.file
    val done = form.result
    // the file has just been read: the button that had the focus is gone, and Esc must still reach the page
    val stop = remember { FocusSpot() }
    FocusStop(stop)
    LaunchedEffect(picked != null && done == null, form.editingMapping) { if (form.file != null && form.result == null) stop.take() }
    when {
        done != null -> Done(title, done, onClose)
        picked == null -> Start(title, form.target, { form.target = it }, reading, problem, pick, onClose)
        else -> {
            val sheet = picked.sheets.firstOrNull { it.name == form.sheetName } ?: picked.sheets.first()
            val sheetNames = picked.sheets.map { it.name }.takeIf { it.size > 1 }.orEmpty()
            val mapping = form.mapping
            val parsed = remember(sheet, mapping) { BookTable.parse(sheet, mapping) }
            // Back on the column step returns to the review it was opened from
            BackHandler(enabled = form.editingMapping && parsed != null) { form.editingMapping = false }
            if (parsed == null || form.editingMapping) {
                MappingEditor(
                    sheet = sheet,
                    sheetNames = sheetNames,
                    initial = mapping?.takeIf { it.fits(sheet, BookTable.detectHeaderRow(sheet)) } ?: ColumnMapping.guess(sheet),
                    onChooseSheet = form::chooseSheet,
                    onSave = {
                        form.mapping = it
                        form.editingMapping = false
                    },
                    onCancel = { if (parsed == null) onClose() else form.editingMapping = false },
                    header = {
                        PageHeader(title, subtitle = picked.name)
                        Text(
                            stringResource(R.string.import_mapping_intro),
                            style = DeskTheme.type.body,
                            color = DeskTheme.colors.textSecondary,
                            modifier = Modifier.padding(horizontal = DeskTheme.dimens.pagePadding).widthIn(max = 760.dp),
                        )
                    },
                )
            } else {
                Review(
                    store = store,
                    title = title,
                    fileName = picked.name,
                    incoming = parsed.table,
                    form = form,
                    targetTable = states.getValue(form.target).table,
                    me = me,
                    sheetNames = sheetNames,
                    sheetName = sheet.name,
                    problem = problem,
                    onOtherFile = pick,
                    onClose = onClose,
                )
            }
        }
    }
}

@Composable
private fun Start(
    title: String,
    target: Owner,
    onTarget: (Owner) -> Unit,
    reading: Boolean,
    problem: String?,
    onPick: () -> Unit,
    onClose: () -> Unit,
) {
    val resources = LocalContext.current.resources
    val colors = DeskTheme.colors
    val dimens = DeskTheme.dimens
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val pickLabel = stringResource(if (reading) R.string.import_reading else R.string.import_pick)
    val body: @Composable () -> Unit = {
        PageHeader(title)
        Text(
            stringResource(R.string.import_intro),
            style = DeskTheme.type.body,
            color = colors.textSecondary,
            modifier = Modifier.padding(horizontal = dimens.pagePadding).widthIn(max = 760.dp),
        )
        Spacer(Modifier.height(dimens.gapS))
        SettingsSection(stringResource(R.string.import_target_section)) {
            SettingLine(stringResource(R.string.import_target), subtitle = stringResource(R.string.import_target_text)) {
                SegmentedChoice(Owner.entries.map { it to LibraryTexts.ownerLabel(resources, it) }, target, onTarget)
            }
        }
    }
    if (currentWidthClass() == WidthClass.Compact) {
        // phone: "Dosya seç…" is the main button at the bottom
        PhoneForm(
            bar = {
                BottomActions(
                    primary = { modifier ->
                        BottomPrimaryButton(pickLabel, onPick, modifier.focusRequester(focus), icon = desktopkit.components.DeskIcons.Folder, enabled = !reading)
                    },
                    secondary = { PhoneTextButton(stringResource(R.string.mapping_cancel), onClose) },
                )
            },
        ) {
            body()
            if (problem != null) {
                StatusBanner(
                    tone = BannerTone.Error,
                    title = stringResource(R.string.import_failed),
                    text = problem,
                    modifier = Modifier.padding(horizontal = dimens.pagePadding, vertical = dimens.gapM),
                )
            }
        }
        return
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        body()
        Column(
            Modifier.padding(horizontal = dimens.pagePadding, vertical = dimens.gapM).widthIn(max = 760.dp),
            verticalArrangement = Arrangement.spacedBy(dimens.gapS),
        ) {
            if (problem != null) {
                StatusBanner(BannerTone.Error, problem, title = stringResource(R.string.import_failed))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                DeskButton(
                    pickLabel,
                    onPick,
                    modifier = Modifier.focusRequester(focus),
                    icon = desktopkit.components.DeskIcons.Folder,
                    primary = true,
                    enabled = !reading,
                )
                DeskButton(stringResource(R.string.mapping_cancel), onClose)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Review(
    store: LibraryStore,
    title: String,
    fileName: String,
    incoming: BookTable,
    form: ImportFormState,
    targetTable: BookTable?,
    me: Owner?,
    sheetNames: List<String>,
    sheetName: String,
    /** Another file was picked and could not be used; this one stays. */
    problem: String?,
    onOtherFile: () -> Unit,
    onClose: () -> Unit,
) {
    val resources = LocalContext.current.resources
    val colors = DeskTheme.colors
    val type = DeskTheme.type
    val dimens = DeskTheme.dimens
    val phone = currentWidthClass() == WidthClass.Compact
    val target = form.target
    // the plan is worked out once per file, sheet and list; a list that changes meanwhile is
    // picked up when the user returns, not while they are ticking rows
    val tableReady = targetTable != null
    LaunchedEffect(incoming, target, tableReady) {
        val table = targetTable ?: return@LaunchedEffect
        val decisions = store.mergeDecisions
        val work = { MergePlan.plan(target, table.books, MergePlan.fitTo(incoming, table), decisions) }
        // small comparisons are done at once; large ones away from the screen's thread
        form.compare(sheetName, table.books) { if (incoming.books.size + table.books.size <= QUICK_ROWS) work() else withContext(Dispatchers.Default) { work() } }
    }
    var confirmOther by remember { mutableStateOf(false) }

    val current = form.plan
    val outcome = current?.let { MergePlan.changes(it, MergePlan.Choices(form.addedOff, form.changedOff, form.missingOn, form.sameBook)) }
    val applyPlan = applyPlan@{
        val (changes, counts) = outcome ?: return@applyPlan
        store.mergeDecisions = store.mergeDecisions + form.sameBook
        store.submitAll(changes, ImportTexts.result(resources, counts))
        form.result = counts
    }

    // the decision stays in sight however long the lists are
    val counts = outcome?.second
    val line = when {
        current == null || current.isEmpty -> null
        counts == null -> stringResource(R.string.import_answer_first)
        else -> ImportTexts.preview(resources, counts)
    }
    val applyClick = { if (me != null && target != me) confirmOther = true else applyPlan() }
    // an answer alone is worth applying: it is remembered, so the next merge does not ask again
    val canApply = outcome != null && (outcome.first.isNotEmpty() || form.sameBook.isNotEmpty())
    val phoneBar: @Composable ColumnScope.() -> Unit = {
        if (line != null) Text(line, style = type.body, color = if (counts == null) colors.warning else colors.textSecondary)
        BottomActions(
            primary = { modifier -> BottomPrimaryButton(stringResource(R.string.import_apply), applyClick, modifier, enabled = canApply) },
            secondary = { PhoneTextButton(stringResource(R.string.mapping_cancel), onClose) },
        )
    }
    // on the phone the bar is pinned at the bottom, or ends the list while the keyboard is open
    val barInList = phone && isKeyboardOpen()

    val reviewList = rememberLazyListState()
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth().verticalScrollbar(reviewList), state = reviewList) {
            item {
                PageHeader(title, subtitle = stringResource(R.string.import_from, fileName, LibraryTexts.listName(resources, target)))
                ResumedNote(form, Modifier.padding(horizontal = dimens.pagePadding).padding(bottom = dimens.gapS))
                SettingsSection(stringResource(R.string.import_file_section)) {
                    SettingLine(stringResource(R.string.import_target), subtitle = stringResource(R.string.import_target_text)) {
                        SegmentedChoice(Owner.entries.map { it to LibraryTexts.ownerLabel(resources, it) }, target, { form.target = it })
                    }
                    if (sheetNames.isNotEmpty()) {
                        SettingLine(stringResource(R.string.setup_sheet)) {
                            MenuButton(sheetName, { sheetNames.map { name -> MenuEntry.Item(name, { form.chooseSheet(name) }, checked = name == sheetName) } })
                        }
                    }
                    if (problem != null) StatusBanner(BannerTone.Error, problem, title = stringResource(R.string.import_failed))
                    if (phone) {
                        ButtonRow(endAligned = false, reverseInRow = false) {
                            PhoneTextButton(stringResource(R.string.import_map_columns), { form.editingMapping = true }, primary = true)
                            PhoneTextButton(stringResource(R.string.import_other_file), onOtherFile, icon = desktopkit.components.DeskIcons.Folder, primary = true)
                        }
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(dimens.gapS), verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                            DeskButton(stringResource(R.string.import_map_columns), { form.editingMapping = true })
                            DeskButton(stringResource(R.string.import_other_file), onOtherFile, icon = desktopkit.components.DeskIcons.Folder)
                        }
                    }
                }
            }
            when {
                targetTable == null -> item { Message(LibraryTexts.status(resources, store.state(target))) }
                current == null -> item { Message(stringResource(R.string.import_comparing)) }
                current.isEmpty -> item { Message(stringResource(R.string.import_nothing_new)) }
                else -> {
                    item {
                        Message(ImportTexts.summary(resources, current))
                    }
                    if (current.ambiguous.isNotEmpty()) {
                        section(resources.getString(R.string.import_questions, current.ambiguous.size), resources.getString(R.string.import_questions_text))
                        items(current.ambiguous.size, key = { "q$it" }) { index ->
                            val pair = current.ambiguous[index]
                            Question(pair, form.sameBook[pair.key]) { same -> form.sameBook = form.sameBook + (pair.key to same) }
                        }
                    }
                    if (current.added.isNotEmpty()) {
                        section(resources.getString(R.string.import_added, current.added.size), null) {
                            SelectAll(current.added.size - form.addedOff.size, current.added.size) { on ->
                                form.addedOff = if (on) emptySet() else current.added.indices.toSet()
                            }
                        }
                        items(current.added.size, key = { "a$it" }) { index ->
                            val book = current.added[index]
                            CheckboxRow(
                                book.title, index !in form.addedOff, { on -> form.addedOff = if (on) form.addedOff - index else form.addedOff + index },
                                Modifier.padding(horizontal = dimens.pagePadding - dimens.gapS),
                                subtitle = ImportTexts.details(resources, book).ifEmpty { null },
                            )
                        }
                    }
                    if (current.changed.isNotEmpty()) {
                        section(resources.getString(R.string.import_changed, current.changed.size), resources.getString(R.string.import_changed_text)) {
                            SelectAll(current.changed.size - form.changedOff.size, current.changed.size) { on ->
                                form.changedOff = if (on) emptySet() else current.changed.indices.toSet()
                            }
                        }
                        items(current.changed.size, key = { "c$it" }) { index ->
                            val change = current.changed[index]
                            // the changed fields one per line under the book, as the subtitle
                            val details = ImportTexts.details(resources, change.existing)
                            CheckboxRow(
                                change.existing.title, index !in form.changedOff, { on -> form.changedOff = if (on) form.changedOff - index else form.changedOff + index },
                                Modifier.padding(horizontal = dimens.pagePadding - dimens.gapS),
                                subtitle = (listOf(details).filter { it.isNotEmpty() } + change.fields.map { ImportTexts.field(resources, it) }).joinToString("\n").ifEmpty { null },
                            )
                        }
                    }
                    if (current.missing.isNotEmpty()) {
                        section(resources.getString(R.string.import_missing, current.missing.size), resources.getString(R.string.import_missing_text)) {
                            SelectAll(form.missingOn.size, current.missing.size) { on ->
                                form.missingOn = if (on) current.missing.indices.toSet() else emptySet()
                            }
                        }
                        items(current.missing.size, key = { "m$it" }) { index ->
                            val book = current.missing[index]
                            CheckboxRow(
                                book.title, index in form.missingOn, { on -> form.missingOn = if (on) form.missingOn + index else form.missingOn - index },
                                Modifier.padding(horizontal = dimens.pagePadding - dimens.gapS),
                                subtitle = ImportTexts.details(resources, book).ifEmpty { null },
                            )
                        }
                    }
                    item { Spacer(Modifier.height(dimens.gapL)) }
                }
            }
            if (barInList) item(key = "bar") { BottomActionBar(content = phoneBar) }
        }
        if (phone) {
            if (!barInList) BottomActionBar(content = phoneBar)
        } else {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = dimens.pagePadding, vertical = dimens.gapS),
                verticalArrangement = Arrangement.spacedBy(dimens.gapS),
            ) {
                if (line != null) Text(line, style = type.body, color = if (counts == null) colors.warning else colors.textSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(dimens.gapS), verticalAlignment = Alignment.CenterVertically) {
                    DeskButton(
                        stringResource(R.string.import_apply),
                        applyClick,
                        primary = true,
                        enabled = canApply,
                    )
                    DeskButton(stringResource(R.string.mapping_cancel), onClose)
                }
            }
        }
    }
    if (confirmOther) {
        ConfirmDialog(
            title = stringResource(R.string.import_other_title),
            text = stringResource(R.string.import_other_text, LibraryTexts.listName(resources, target)),
            actions = listOf(
                DialogAction(stringResource(R.string.import_apply), primary = true) { applyPlan() },
                DialogAction(stringResource(R.string.mapping_cancel)) {},
            ),
            onDismiss = { confirmOther = false },
        )
    }
}

private fun LazyListScope.section(title: String, text: String?, trailing: (@Composable () -> Unit)? = null) {
    item(key = "s:$title") {
        val dimens = DeskTheme.dimens
        Column(Modifier.fillMaxWidth().padding(start = dimens.pagePadding, end = dimens.pagePadding, top = dimens.gapL, bottom = dimens.gapS)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = DeskTheme.type.title, color = DeskTheme.colors.text, modifier = Modifier.weight(1f))
                trailing?.invoke()
            }
            if (text != null) Text(text, style = DeskTheme.type.labelSmall, color = DeskTheme.colors.textTertiary)
        }
    }
}

@Composable
private fun SelectAll(selected: Int, total: Int, onSet: (Boolean) -> Unit) {
    val all = selected == total
    AdaptiveButton(stringResource(if (all) R.string.import_select_none else R.string.import_select_all), { onSet(!all) }, phoneAccent = true)
}

@Composable
private fun Question(pair: MergePlan.Ambiguous, answer: Boolean?, onAnswer: (Boolean) -> Unit) {
    val colors = DeskTheme.colors
    val type = DeskTheme.type
    val dimens = DeskTheme.dimens
    val resources = LocalContext.current.resources
    Column(
        Modifier.fillMaxWidth().padding(horizontal = dimens.pagePadding, vertical = dimens.gapS),
        verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
    ) {
        Text(stringResource(R.string.import_in_file, ImportTexts.short(resources, pair.incoming)), style = type.body, color = colors.text)
        Text(stringResource(R.string.import_in_list, ImportTexts.short(resources, pair.existing)), style = type.body, color = colors.text)
        SegmentedChoice(
            options = listOf<Pair<Boolean?, String>>(true to stringResource(R.string.import_same_book), false to stringResource(R.string.import_different_book)),
            selected = answer,
            onSelect = { if (it != null) onAnswer(it) },
        )
    }
}

@Composable
private fun Done(title: String, result: MergePlan.Result, onClose: () -> Unit) {
    val resources = LocalContext.current.resources
    val dimens = DeskTheme.dimens
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val texts: @Composable () -> Unit = {
        // an answer alone changes no list: nothing is written and there is nothing to undo
        val unchanged = result.added + result.changed + result.removed == 0
        Text(if (unchanged) stringResource(R.string.import_answers_kept) else ImportTexts.result(resources, result), style = DeskTheme.type.title, color = DeskTheme.colors.text)
        Text(stringResource(if (unchanged) R.string.import_answers_kept_text else R.string.import_done_text), style = DeskTheme.type.body, color = DeskTheme.colors.textSecondary)
    }
    if (currentWidthClass() == WidthClass.Compact) {
        PhoneForm(bar = { BottomPrimaryButton(stringResource(R.string.import_close), onClose, Modifier.focusRequester(focus)) }) {
            Column(Modifier.padding(horizontal = dimens.pagePadding, vertical = dimens.gapM), verticalArrangement = Arrangement.spacedBy(dimens.gapM)) { texts() }
        }
        return
    }
    Column(Modifier.fillMaxSize()) {
        PageHeader(title)
        Column(Modifier.padding(horizontal = dimens.pagePadding), verticalArrangement = Arrangement.spacedBy(dimens.gapM)) {
            texts()
            DeskButton(stringResource(R.string.import_close), onClose, modifier = Modifier.focusRequester(focus), primary = true)
        }
    }
}

@Composable
private fun Message(text: String) {
    Text(
        text,
        style = DeskTheme.type.body,
        color = DeskTheme.colors.textSecondary,
        modifier = Modifier.padding(horizontal = DeskTheme.dimens.pagePadding, vertical = DeskTheme.dimens.gapM).widthIn(max = 760.dp),
    )
}

private const val QUICK_ROWS = 2_000
