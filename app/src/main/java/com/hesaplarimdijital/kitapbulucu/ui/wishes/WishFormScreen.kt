package com.hesaplarimdijital.kitapbulucu.ui.wishes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.hesaplarimdijital.kitapbulucu.R
import com.hesaplarimdijital.kitapbulucu.model.OwnedBooks
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.model.Suggestions
import com.hesaplarimdijital.kitapbulucu.store.AppSettings
import com.hesaplarimdijital.kitapbulucu.store.LibraryStore
import com.hesaplarimdijital.kitapbulucu.ui.BottomActions
import com.hesaplarimdijital.kitapbulucu.ui.BottomPrimaryButton
import com.hesaplarimdijital.kitapbulucu.ui.FormField
import com.hesaplarimdijital.kitapbulucu.ui.LibraryTexts
import com.hesaplarimdijital.kitapbulucu.ui.PhoneForm
import com.hesaplarimdijital.kitapbulucu.ui.PhoneTextButton
import com.hesaplarimdijital.kitapbulucu.ui.SuggestField
import com.hesaplarimdijital.kitapbulucu.ui.add.EditTarget
import com.hesaplarimdijital.kitapbulucu.ui.add.FormKeyHints
import desktopkit.components.BannerTone
import desktopkit.components.DeskButton
import desktopkit.components.DeskIcons
import desktopkit.components.SegmentedChoice
import desktopkit.components.StatusBanner
import desktopkit.screens.PageHeader
import desktopkit.shell.WidthClass
import desktopkit.shell.currentWidthClass
import desktopkit.theme.DeskTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Adding a book to a to-buy list, or editing one ([editing]): title, author, publisher, note and
 * whose list. Under the title it says at once when a library already has the book (he may still
 * want his own copy) and when that list already has it (that one cannot be saved). Saving closes
 * the form ([onClose]); a list that cannot be changed keeps it open and says why.
 */
@Composable
fun WishFormScreen(
    store: LibraryStore,
    settings: AppSettings?,
    owned: OwnedBooks,
    initialTitle: String,
    initialOwner: Owner,
    editing: EditTarget?,
    onClose: () -> Unit,
    focusKey: Int = 0,
) {
    val states by store.states.collectAsState()
    val resources = LocalContext.current.resources
    val colors = DeskTheme.colors
    val type = DeskTheme.type
    val dimens = DeskTheme.dimens
    val me = settings?.me
    var fields by remember(initialTitle, editing) { mutableStateOf(if (editing != null) WishFields.of(editing) else WishFields(title = initialTitle, owner = initialOwner)) }
    var check by remember { mutableStateOf<WishForm.Check?>(null) }
    var refused by remember { mutableStateOf(false) }
    val titleFocus = remember { FocusRequester() }
    val tables = states.values.mapNotNull { it.table }
    val authorSuggestions by produceState(Suggestions.EMPTY, tables) { value = withContext(Dispatchers.Default) { Suggestions.authors(tables) } }
    val publisherSuggestions by produceState(Suggestions.EMPTY, tables) { value = withContext(Dispatchers.Default) { Suggestions.publishers(tables) } }
    LaunchedEffect(focusKey, initialTitle) { runCatching { titleFocus.requestFocus() } }

    val state = states.getValue(fields.owner)
    // the list left behind when an edit changes whose wish it is must be changeable too
    val blocked = WishTexts.blocked(resources, state) ?: editing?.let { WishTexts.blocked(resources, states.getValue(it.owner)) }
    val duplicate = remember(fields.title, fields.author, fields.owner, state.wishes, editing) { WishForm.duplicate(fields, state.wishes, editing) }
    val listed = duplicate != null && WishForm.isSame(fields, duplicate)
    val inLibraries = remember(owned, fields.title, fields.author) { owned.find(fields.title, fields.author) }

    fun submit(confirmedOther: Boolean = false) {
        if (blocked != null) return
        val result = WishForm.check(fields, me, state.wishes, editing, confirmedOther)
        check = result
        if (result !is WishForm.Check.Ready) return
        val changes = WishForm.changes(fields.owner, result.wish, editing)
        val label = when {
            editing == null -> R.string.undo_wish_added
            editing.owner != fields.owner -> R.string.undo_wish_moved
            else -> R.string.undo_edited
        }
        refused = !store.submitAll(changes, resources.getString(label, result.wish.title))
        if (!refused) onClose()
    }

    val fieldsContent: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
            FormField(
                stringResource(R.string.add_field_title), fields.title, { fields = fields.copy(title = it); check = null },
                focusRequester = titleFocus, error = check == WishForm.Check.NeedTitle || listed, onEnter = { submit() },
            )
            if (check == WishForm.Check.NeedTitle) Text(stringResource(R.string.add_need_title), style = type.body, color = colors.danger)
            if (listed) {
                FormNote(stringResource(if (fields.owner == Owner.DAD) R.string.wish_listed_dad else R.string.wish_listed_me), error = true)
            } else if (duplicate != null) {
                val name = if (duplicate.author.isBlank()) stringResource(R.string.wish_similar_no_author, duplicate.title) else WishTexts.copy(duplicate)
                FormNote(stringResource(R.string.wish_similar, name))
            }
            WishTexts.sentences(resources, inLibraries).forEach { FormNote(it) }
        }
        SuggestField(
            stringResource(R.string.add_field_author), fields.author, { fields = fields.copy(author = it); check = null }, authorSuggestions,
            modifier = Modifier.testTag("field-author"), onEnter = { submit() },
        )
        SuggestField(
            stringResource(R.string.add_field_publisher), fields.publisher, { fields = fields.copy(publisher = it) }, publisherSuggestions,
            modifier = Modifier.testTag("field-publisher"), onEnter = { submit() },
        )
        FormField(stringResource(R.string.add_field_note), fields.note, { fields = fields.copy(note = it) }, modifier = Modifier.testTag("field-note"), onEnter = { submit() })
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.add_field_owner), style = type.label, color = colors.textSecondary)
            SegmentedChoice(
                options = Owner.entries.map { it to LibraryTexts.ownerLabel(resources, it) },
                selected = fields.owner,
                onSelect = { fields = fields.copy(owner = it); check = null },
            )
        }
        (check as? WishForm.Check.OtherList)?.let { current ->
            // the question must be seen: on the phone it opens below the fields, perhaps under the keyboard
            val bring = remember { BringIntoViewRequester() }
            LaunchedEffect(current) { runCatching { bring.bringIntoView() } }
            StatusBanner(
                tone = BannerTone.Warning,
                title = current.wish.title,
                text = stringResource(if (current.owner == Owner.DAD) R.string.wish_other_list_dad else R.string.wish_other_list_me),
                modifier = Modifier.widthIn(max = 760.dp).bringIntoViewRequester(bring),
                actionLabel = stringResource(R.string.wish_confirm),
                onAction = { submit(confirmedOther = true) },
                secondaryActionLabel = stringResource(R.string.add_cancel),
                onSecondaryAction = { check = null },
            )
        }
        if (blocked != null) {
            StatusBanner(tone = BannerTone.Warning, title = stringResource(R.string.wishes_blocked_title), text = blocked, modifier = Modifier.widthIn(max = 760.dp))
        } else if (refused) {
            Text(stringResource(R.string.wish_refused), style = type.body, color = colors.danger)
        }
    }
    val canSave = blocked == null && !listed

    if (currentWidthClass() == WidthClass.Compact) {
        PhoneForm(
            bar = {
                BottomActions(
                    primary = { modifier -> BottomPrimaryButton(stringResource(R.string.add_save), { submit() }, modifier, icon = DeskIcons.Check, enabled = canSave) },
                    secondary = { PhoneTextButton(stringResource(R.string.action_cancel), onClose) },
                )
            },
        ) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = dimens.pagePadding, vertical = dimens.gapM),
                verticalArrangement = Arrangement.spacedBy(dimens.gapM),
            ) { fieldsContent() }
        }
        return
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PageHeader(stringResource(if (editing != null) R.string.wish_edit_title else R.string.wish_add_title))
        Column(
            Modifier.padding(horizontal = dimens.pagePadding).widthIn(max = 760.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(dimens.gapM),
        ) {
            fieldsContent()
            Row(horizontalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                DeskButton(stringResource(R.string.add_save), { submit() }, icon = DeskIcons.Check, primary = true, enabled = canSave)
                DeskButton(stringResource(R.string.action_cancel), onClose)
            }
            FormKeyHints()
            Spacer(Modifier.height(dimens.gapL))
        }
    }
}

/** A line under the title that comes and goes while typing: something to know, or ([error]) why it cannot be saved. */
@Composable
internal fun FormNote(text: String, error: Boolean = false) {
    val colors = DeskTheme.colors
    val dimens = DeskTheme.dimens
    Row(
        Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(dimens.gapS),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (error) DeskIcons.Error else DeskIcons.Info, contentDescription = null, tint = if (error) colors.danger else colors.accentText, modifier = Modifier.size(dimens.icon))
        Text(text, style = DeskTheme.type.body, color = if (error) colors.danger else colors.textSecondary)
    }
}
