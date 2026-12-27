package com.hesaplarimdijital.kitapbulucu.ui.add

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.key
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.hesaplarimdijital.kitapbulucu.ui.ConfirmDialog
import com.hesaplarimdijital.kitapbulucu.ui.DialogAction
import com.hesaplarimdijital.kitapbulucu.ui.ResumedNote
import com.hesaplarimdijital.kitapbulucu.ui.library.FocusSpot
import com.hesaplarimdijital.kitapbulucu.ui.library.FocusStop
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.hesaplarimdijital.kitapbulucu.R
import com.hesaplarimdijital.kitapbulucu.model.BookList
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.model.Shelves
import com.hesaplarimdijital.kitapbulucu.model.Suggestions
import com.hesaplarimdijital.kitapbulucu.store.AppSettings
import com.hesaplarimdijital.kitapbulucu.store.Change
import com.hesaplarimdijital.kitapbulucu.store.LibraryStore
import com.hesaplarimdijital.kitapbulucu.ui.PhoneForm
import com.hesaplarimdijital.kitapbulucu.ui.BottomPrimaryButton
import com.hesaplarimdijital.kitapbulucu.ui.BottomActions
import com.hesaplarimdijital.kitapbulucu.ui.FormField
import com.hesaplarimdijital.kitapbulucu.ui.PhoneTextButton
import com.hesaplarimdijital.kitapbulucu.ui.SuggestField
import com.hesaplarimdijital.kitapbulucu.ui.LibraryTexts
import com.hesaplarimdijital.kitapbulucu.ui.shelves.ShelfField
import desktopkit.components.DeskButton
import desktopkit.components.DeskIcons
import desktopkit.components.SegmentedChoice
import desktopkit.screens.PageHeader
import desktopkit.shell.KeyCap
import desktopkit.theme.DeskTheme
import desktopkit.theme.InputMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import desktopkit.shell.currentWidthClass
import desktopkit.shell.WidthClass

/**
 * The add form (S-17): title, author, whose list, shelf, then the optional details. Enter saves;
 * the form stays open with the same list and shelf and the cursor back in the title, so a whole
 * shelf can be typed in one go. A book already in that list and a book for the other person's
 * list are confirmed first.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddBookScreen(
    store: LibraryStore,
    settings: AppSettings?,
    /** What the form holds, and whether it adds, edits or files a bought wish. */
    state: AddFormState = remember { AddFormState.adding(settings?.me ?: Owner.DAD) },
    focusKey: Int = 0,
    /** Saves an edit. */
    actions: com.hesaplarimdijital.kitapbulucu.ui.BookActions? = null,
    /** An edit or a bought wish was saved: the form is over. */
    onSaved: () -> Unit = {},
    /** "Vazgeç" and "Kapat"; null hides "Kapat". */
    onClose: (() -> Unit)? = null,
) {
    val states by store.states.collectAsState()
    val catalog by store.shelfCatalog.entries.collectAsState()
    val resources = LocalContext.current.resources
    val colors = DeskTheme.colors
    val type = DeskTheme.type
    val dimens = DeskTheme.dimens
    val me = settings?.me
    val editing = state.editing
    val bought = state.bought
    val fields = state.fields
    val titleFocus = remember { FocusRequester() }
    val shelfFocus = remember { FocusRequester() }
    val copiesFocus = remember { FocusRequester() }
    // authors and publishers of both lists, collected again only when a list changes, and not on the main thread
    val tables = states.values.mapNotNull { it.table }
    val authorSuggestions by produceState(Suggestions.EMPTY, tables) { value = withContext(Dispatchers.Default) { Suggestions.authors(tables) } }
    val publisherSuggestions by produceState(Suggestions.EMPTY, tables) { value = withContext(Dispatchers.Default) { Suggestions.publishers(tables) } }
    val ownerBooks = states.getValue(fields.owner).table?.books.orEmpty()
    val ownerSaved = catalog[fields.owner].orEmpty()
    val shelves = remember(ownerBooks, ownerSaved) { Shelves.overview(ownerBooks, ownerSaved).filterNot { it.isUnshelved } }
    val phone = currentWidthClass() == WidthClass.Compact
    LaunchedEffect(focusKey, state) {
        // a bought wish only lacks its shelf; on the phone the keyboard would cover the filled form
        if (bought == null) runCatching { titleFocus.requestFocus() } else if (!phone) runCatching { shelfFocus.requestFocus() }
    }
    // a field that keeps the book from being saved takes the cursor, opened first when it is folded away
    LaunchedEffect(state.attempts) {
        when (state.check) {
            AddBookForm.Check.NeedTitle -> runCatching { titleFocus.requestFocus() }
            AddBookForm.Check.BadCopies -> {
                if (!state.showMore) {
                    state.showMore = true
                    repeat(2) { withFrameNanos {} }
                }
                runCatching { copiesFocus.requestFocus() }
            }
            else -> Unit
        }
    }

    fun submit(confirmedDuplicate: Boolean = false) {
        if (state.finished) return
        val typed = state.fields
        state.attempts++
        if (editing != null) {
            val result = AddBookForm.edited(typed, editing.book)
            state.check = result
            if (result is AddBookForm.Check.Ready && actions != null) {
                actions.saveEdit(editing.owner, editing.book, typed.owner, result.book) {
                    state.finish()
                    onSaved()
                }
            }
            return
        }
        val target = store.state(typed.owner)
        val result = AddBookForm.check(typed, me, target.table, state.confirmedOther, confirmedDuplicate, bought?.owner, target.isLinked)
        state.check = result
        if (result !is AddBookForm.Check.Ready) return
        if (bought != null) {
            // one step: the book joins the library and the wish leaves the to-buy list, undone together
            val changes = listOf(Change.Add(typed.owner, result.book), Change.Remove(bought.owner, bought.book, list = BookList.WISHES))
            state.refused = !store.submitAll(changes, resources.getString(R.string.undo_wish_bought, result.book.title))
            if (!state.refused) {
                state.finish()
                onSaved()
            }
            return
        }
        store.submit(Change.Add(typed.owner, result.book), resources.getString(R.string.undo_added, result.book.title))
        state.next(resources.getString(R.string.add_done, result.book.title, toList(resources, typed.owner)))
        runCatching { titleFocus.requestFocus() }
    }

    Questions(state, submit = { duplicate -> submit(confirmedDuplicate = duplicate) })

    val needTitle: @Composable () -> Unit = {
        if (state.check == AddBookForm.Check.NeedTitle) FormProblem(stringResource(R.string.add_need_title), state.attempts)
    }
    val badCopies: @Composable () -> Unit = {
        if (state.check == AddBookForm.Check.BadCopies) FormProblem(stringResource(R.string.add_bad_copies), state.attempts)
    }
    val refused: @Composable () -> Unit = {
        if (state.refused) FormProblem(stringResource(R.string.wish_refused), state.attempts)
    }
    // the fold was closed over a field with the cursor: the keys (Esc) still reach the form
    val fold = remember { FocusSpot() }
    val toggleMore = {
        state.showMore = !state.showMore
        if (!state.showMore) fold.take()
    }
    // the shelf is the last field while the details are folded away
    val shelfAction = if (state.showMore) ImeAction.Next else ImeAction.Done
    val clear = {
        state.clear()
        runCatching { titleFocus.requestFocus() }
        Unit
    }

    if (phone) {
        // phone: fields one under the other; Kaydet is pinned at the bottom, and while the keyboard
        // is open it ends the scrolling form instead of riding on the keyboard
        PhoneForm(
            bar = {
                BottomActions(
                    primary = { modifier -> BottomPrimaryButton(stringResource(R.string.add_save), { submit() }, modifier, icon = DeskIcons.Check) },
                    secondary = {
                        if (editing != null || bought != null) {
                            PhoneTextButton(stringResource(R.string.action_cancel), { onClose?.invoke() })
                        } else {
                            PhoneTextButton(stringResource(R.string.add_clear), clear)
                        }
                    },
                )
            },
        ) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = dimens.pagePadding, vertical = dimens.gapM),
                verticalArrangement = Arrangement.spacedBy(dimens.gapM),
            ) {
                ResumedNote(state)
                state.done?.let { Text(it, style = type.body, color = colors.success) }
                if (bought != null) Text(stringResource(R.string.wish_bought_note), style = type.body, color = colors.textSecondary)
                FormField(
                    stringResource(R.string.add_field_title), fields.title, { state.fields = state.fields.copy(title = it); state.done = null },
                    focusRequester = titleFocus, error = state.check == AddBookForm.Check.NeedTitle, onEnter = { submit() },
                )
                needTitle()
                SuggestField(stringResource(R.string.add_field_author), fields.author, { state.fields = state.fields.copy(author = it) }, authorSuggestions, modifier = Modifier.testTag("field-author"), onEnter = { submit() })
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.add_field_owner), style = type.label, color = colors.textSecondary)
                    SegmentedChoice(
                        options = listOf(Owner.DAD to LibraryTexts.ownerLabel(resources, Owner.DAD), Owner.ME to LibraryTexts.ownerLabel(resources, Owner.ME)),
                        selected = fields.owner,
                        onSelect = { state.fields = state.fields.copy(owner = it) },
                    )
                }
                ShelfField(
                    stringResource(R.string.add_field_shelf), fields.shelf, { state.fields = state.fields.copy(shelf = it) },
                    shelves = shelves,
                    modifier = Modifier.fillMaxWidth(), imeAction = shelfAction, onEnter = { submit() },
                )
                PhoneTextButton(
                    stringResource(R.string.add_more),
                    toggleMore,
                    icon = if (state.showMore) DeskIcons.ChevronUp else DeskIcons.ChevronDown,
                    primary = true,
                )
                AnimatedVisibility(state.showMore, enter = expandVertically(tween(200)) + fadeIn(tween(200)), exit = shrinkVertically(tween(150)) + fadeOut(tween(150))) {
                    Column(verticalArrangement = Arrangement.spacedBy(dimens.gapM)) {
                        FormField(
                            stringResource(R.string.add_field_copies), fields.copies, { state.fields = state.fields.copy(copies = it.filter(Char::isDigit).take(4)) },
                            focusRequester = copiesFocus, keyboardType = KeyboardType.Number, error = state.check == AddBookForm.Check.BadCopies, onEnter = { submit() },
                        )
                        badCopies()
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(stringResource(R.string.add_field_signed), style = type.label, color = colors.textSecondary)
                            SegmentedChoice(
                                options = listOf(false to stringResource(R.string.add_no), true to stringResource(R.string.add_yes)),
                                selected = fields.signed,
                                onSelect = { state.fields = state.fields.copy(signed = it) },
                            )
                        }
                        SuggestField(stringResource(R.string.add_field_publisher), fields.publisher, { state.fields = state.fields.copy(publisher = it) }, publisherSuggestions, modifier = Modifier.testTag("field-publisher"), onEnter = { submit() })
                        FormField(stringResource(R.string.add_field_year), fields.year, { state.fields = state.fields.copy(year = it) }, keyboardType = KeyboardType.Number, onEnter = { submit() })
                        FormField(stringResource(R.string.add_field_isbn), fields.isbn, { state.fields = state.fields.copy(isbn = it) }, keyboardType = KeyboardType.Ascii, capitalization = KeyboardCapitalization.Characters, monospace = true, onEnter = { submit() })
                        FormField(stringResource(R.string.add_field_note), fields.note, { state.fields = state.fields.copy(note = it) }, imeAction = ImeAction.Done, onEnter = { submit() })
                    }
                }
                refused()
            }
        }
        return
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PageHeader(stringResource(if (editing != null) R.string.edit_title else R.string.add_title))
        Column(
            Modifier.padding(horizontal = dimens.pagePadding).widthIn(max = 760.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(dimens.gapM),
        ) {
            ResumedNote(state)
            state.done?.let { Text(it, style = type.body, color = colors.success) }
            if (bought != null) Text(stringResource(R.string.wish_bought_note), style = type.body, color = colors.textSecondary)
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val wide = maxWidth >= 560.dp
                Column(verticalArrangement = Arrangement.spacedBy(dimens.gapM)) {
                    FormField(
                        stringResource(R.string.add_field_title), fields.title, { state.fields = state.fields.copy(title = it); state.done = null },
                        focusRequester = titleFocus, error = state.check == AddBookForm.Check.NeedTitle, onEnter = { submit() },
                    )
                    needTitle()
                    SuggestField(stringResource(R.string.add_field_author), fields.author, { state.fields = state.fields.copy(author = it) }, authorSuggestions, modifier = Modifier.testTag("field-author"), onEnter = { submit() })
                    Row(horizontalArrangement = Arrangement.spacedBy(dimens.gapM), verticalAlignment = Alignment.Bottom) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(stringResource(R.string.add_field_owner), style = type.label, color = colors.textSecondary)
                            SegmentedChoice(
                                options = listOf(Owner.DAD to LibraryTexts.ownerLabel(resources, Owner.DAD), Owner.ME to LibraryTexts.ownerLabel(resources, Owner.ME)),
                                selected = fields.owner,
                                onSelect = { state.fields = state.fields.copy(owner = it) },
                            )
                        }
                        ShelfField(
                            stringResource(R.string.add_field_shelf), fields.shelf, { state.fields = state.fields.copy(shelf = it) },
                            shelves = shelves,
                            modifier = Modifier.width(if (wide) 220.dp else 170.dp).focusRequester(shelfFocus), imeAction = shelfAction, onEnter = { submit() },
                        )
                    }
                    Box {
                        FocusStop(fold)
                        DeskButton(
                            stringResource(R.string.add_more),
                            toggleMore,
                            icon = if (state.showMore) DeskIcons.ChevronUp else DeskIcons.ChevronDown,
                        )
                    }
                    if (state.showMore) {
                        Row(horizontalArrangement = Arrangement.spacedBy(dimens.gapM), verticalAlignment = Alignment.Bottom) {
                            FormField(
                                stringResource(R.string.add_field_copies), fields.copies, { state.fields = state.fields.copy(copies = it.filter(Char::isDigit).take(4)) },
                                modifier = Modifier.width(96.dp), focusRequester = copiesFocus, keyboardType = KeyboardType.Number, error = state.check == AddBookForm.Check.BadCopies, onEnter = { submit() },
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(stringResource(R.string.add_field_signed), style = type.label, color = colors.textSecondary)
                                SegmentedChoice(
                                    options = listOf(false to stringResource(R.string.add_no), true to stringResource(R.string.add_yes)),
                                    selected = fields.signed,
                                    onSelect = { state.fields = state.fields.copy(signed = it) },
                                )
                            }
                        }
                        badCopies()
                        SuggestField(stringResource(R.string.add_field_publisher), fields.publisher, { state.fields = state.fields.copy(publisher = it) }, publisherSuggestions, modifier = Modifier.testTag("field-publisher"), onEnter = { submit() })
                        Row(horizontalArrangement = Arrangement.spacedBy(dimens.gapM)) {
                            FormField(stringResource(R.string.add_field_year), fields.year, { state.fields = state.fields.copy(year = it) }, modifier = Modifier.width(120.dp), keyboardType = KeyboardType.Number, onEnter = { submit() })
                            FormField(stringResource(R.string.add_field_isbn), fields.isbn, { state.fields = state.fields.copy(isbn = it) }, modifier = Modifier.weight(1f), keyboardType = KeyboardType.Ascii, capitalization = KeyboardCapitalization.Characters, monospace = true, onEnter = { submit() })
                        }
                        FormField(stringResource(R.string.add_field_note), fields.note, { state.fields = state.fields.copy(note = it) }, imeAction = ImeAction.Done, onEnter = { submit() })
                    }
                }
            }

            refused()

            FlowRow(horizontalArrangement = Arrangement.spacedBy(dimens.gapS), verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                DeskButton(stringResource(R.string.add_save), { submit() }, icon = DeskIcons.Check, primary = true)
                if (editing != null || bought != null) {
                    DeskButton(stringResource(R.string.action_cancel), { onClose?.invoke() })
                } else {
                    DeskButton(stringResource(R.string.add_clear), clear)
                    if (onClose != null) DeskButton(stringResource(R.string.form_close), onClose)
                }
            }
            FormKeyHints()
            Spacer(Modifier.height(dimens.gapL))
        }
    }
}

/** "Enter kaydet · Tab sonraki alan" under a form, with a keyboard and mouse. */
@Composable
internal fun FormKeyHints() {
    if (DeskTheme.inputMode != InputMode.Pointer) return
    val style = DeskTheme.type.labelSmall
    val color = DeskTheme.colors.textTertiary
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        KeyCap("Enter")
        Text(stringResource(R.string.add_keys_save), style = style, color = color)
        Spacer(Modifier.width(12.dp))
        KeyCap("Tab")
        Text(stringResource(R.string.add_keys_next), style = style, color = color)
    }
}

/**
 * What only the user can answer before a book is saved, as a dialog like the edit form's: it is seen
 * wherever the form is scrolled to, Enter agrees and Esc goes back to the form.
 */
@Composable
private fun Questions(state: AddFormState, submit: (confirmedDuplicate: Boolean) -> Unit) {
    val resources = LocalContext.current.resources
    val current = state.check
    val dismiss = { state.check = null }
    val cancel = DialogAction(stringResource(R.string.add_cancel)) {}
    val saveToOther = {
        state.confirmedOther = true
        submit(true)
    }
    // one question may follow another: each is a dialog of its own, with the focus on its button
    key(current) {
        when (current) {
            is AddBookForm.Check.NotLinked -> ConfirmDialog(
                title = stringResource(R.string.not_linked_title, LibraryTexts.listName(resources, current.owner)),
                text = stringResource(R.string.not_linked_text),
                actions = listOf(DialogAction(stringResource(R.string.not_linked_ok), primary = true) {}),
                onDismiss = dismiss,
            )
            is AddBookForm.Check.Exists -> ConfirmDialog(
                title = current.existing.title,
                text = existsText(resources, state.fields.owner, current),
                actions = listOf(DialogAction(stringResource(R.string.add_one_more), primary = true) { submit(true) }, cancel),
                onDismiss = dismiss,
            )
            is AddBookForm.Check.OtherList -> ConfirmDialog(
                title = current.book.title,
                text = stringResource(R.string.add_other_confirm, toList(resources, state.fields.owner)),
                actions = listOf(DialogAction(stringResource(R.string.add_confirm), primary = true, onClick = saveToOther), cancel),
                onDismiss = dismiss,
            )
            is AddBookForm.Check.OtherWishes -> ConfirmDialog(
                title = current.book.title,
                text = stringResource(if (state.bought?.owner == Owner.DAD) R.string.wish_other_list_dad else R.string.wish_other_list_me),
                actions = listOf(DialogAction(stringResource(R.string.wish_confirm), primary = true, onClick = saveToOther), cancel),
                onDismiss = dismiss,
            )
            else -> Unit
        }
    }
}

/**
 * Why the form was not saved, under the field it is about; scrolled into view on every [attempt],
 * because "Kaydet" is pinned to the phone's bottom and the field may be anywhere.
 */
@Composable
internal fun FormProblem(text: String, attempt: Int) {
    val bring = remember { BringIntoViewRequester() }
    LaunchedEffect(attempt) {
        // after the field has taken the cursor, which scrolls only the field itself into view
        withFrameNanos {}
        runCatching { bring.bringIntoView() }
    }
    Text(text, Modifier.bringIntoViewRequester(bring), style = DeskTheme.type.body, color = DeskTheme.colors.danger)
}

/** Where the book already is, and what adding it once more will do: raise the count there, or make a row of its own. */
private fun existsText(resources: android.content.res.Resources, owner: Owner, found: AddBookForm.Check.Exists): String {
    val there = found.existing
    if (!found.joins && there.shelf.isNotBlank() && found.book.shelf.isNotBlank() && Shelves.key(there.shelf) != Shelves.key(found.book.shelf)) {
        return resources.getString(R.string.exists_other_shelf, inList(resources, owner), there.shelf)
    }
    val where = if (there.shelf.isBlank()) resources.getString(R.string.add_exists_no_shelf) else resources.getString(R.string.add_exists_shelf, there.shelf)
    val then = if (found.joins) resources.getString(R.string.exists_joins, there.copies + found.book.copies) else resources.getString(R.string.exists_own_row)
    return resources.getString(R.string.add_exists, inList(resources, owner), where) + " " + then
}

private fun inList(resources: android.content.res.Resources, owner: Owner): String =
    resources.getString(if (owner == Owner.DAD) R.string.list_in_dad else R.string.list_in_me)

private fun toList(resources: android.content.res.Resources, owner: Owner): String =
    resources.getString(if (owner == Owner.DAD) R.string.list_to_dad else R.string.list_to_me)
