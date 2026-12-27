package com.hesaplarimdijital.kitapbulucu.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.hesaplarimdijital.kitapbulucu.R
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.ui.add.AddFormState
import com.hesaplarimdijital.kitapbulucu.ui.add.EditTarget
import com.hesaplarimdijital.kitapbulucu.ui.importing.ImportFormState
import com.hesaplarimdijital.kitapbulucu.ui.wishes.WishFormState
import desktopkit.theme.DeskTheme

/** What a form holds. It lives outside the form's composition, so neither a redraw nor leaving the screen loses it. */
interface FormState {
    /** Something typed or chosen would be lost if the form went now. */
    val changed: Boolean

    /** The form was left half-filled and came back; it says so until it is saved or emptied. */
    var resumed: Boolean
}

/** A form open over the screen [route]: what was asked for and what it holds so far. */
class OpenForm(val request: FormRequest, val state: FormState, val route: String)

/**
 * The form over the current screen, and the ones left half-filled. There are two ways out of a form:
 *
 * - closing it ([requestClose]: Back, ×, Esc, "Vazgeç", "Kapat") or opening another form in its place
 *   asks first when something was typed;
 * - going to another screen ([leave]: sidebar, bottom bar, Ctrl+K, Ctrl+,) cannot be held back in the
 *   kit, so what was typed is kept and comes back when that form is opened again.
 *
 * The activity holds it: column mapping and setup replace the whole shell for a while.
 */
@Stable
class FormHost {
    var open by mutableStateOf<OpenForm?>(null)
        private set
    private var question by mutableStateOf<Question?>(null)
    private val drafts = HashMap<Any, OpenForm>()
    private val handled = HashMap<String, Int>()

    /** [kept]: the text in question is not on screen but left over from before. */
    private class Question(val merge: Boolean, val kept: Boolean, val onDiscard: () -> Unit, val onKeep: () -> Unit)

    /** Opens the form for [request] over [route]; [create] makes it when no half-filled one waits. */
    fun open(request: FormRequest, route: String, create: (FormRequest) -> FormState) {
        val current = open
        if (current != null && current.state.changed) {
            ask(current, kept = false, onDiscard = {
                open = null
                open(request, route, create)
            })
            return
        }
        // Ctrl+N on a form that is still empty: the caller puts the cursor back, list and shelf stay
        if (current != null && current.route == route && current.request.draftKey == request.draftKey && request.title.isBlank() && current.request.title.isBlank()) return
        val draft = drafts[request.draftKey]
        if (draft == null) {
            open = OpenForm(request, create(request), route)
        } else if (request.title.isBlank() || request.title.trim().equals(draft.request.title.trim(), ignoreCase = true)) {
            resume(draft, route)
        } else {
            // a title from the search, while another book is half-typed
            ask(draft, kept = true, onDiscard = {
                drafts.remove(request.draftKey)
                open = OpenForm(request, create(request), route)
            }, onKeep = { resume(draft, route) })
        }
    }

    private fun resume(draft: OpenForm, route: String) {
        drafts.remove(draft.request.draftKey)
        draft.state.resumed = true
        open = OpenForm(draft.request, draft.state, route)
    }

    /** Closes the form, after a question when something typed would be lost. */
    fun requestClose() {
        val current = open ?: return
        if (current.state.changed) ask(current, kept = false, onDiscard = { open = null }) else open = null
    }

    /** Closes the form without asking: it was saved. */
    fun close() {
        open = null
    }

    /**
     * On the [phone] a form hides the bottom navigation and the kit's toasts would lie on its own
     * "Vazgeç / Kaydet" bar, where a tap meant for "Kaydet" hit "Geri al" instead (R-U1). So there is
     * no toast while a form is open there, and Ctrl+Z does not act on one nobody sees.
     */
    fun hidesToasts(phone: Boolean): Boolean = phone && open != null

    /** Screen [route] is left, or chosen again: a form open there goes, what was typed in it is kept. */
    fun leave(route: String) {
        val current = open?.takeIf { it.route == route } ?: return
        if (current.state.changed) drafts[current.request.draftKey] = current
        question = null
        open = null
    }

    /**
     * Runs [action] when the counter [name] has gone up since it was last seen, wherever that was: a
     * shell that is composed anew must not act again on a key pressed long ago.
     */
    fun once(name: String, count: Int, action: (times: Int) -> Unit) {
        val times = count - (handled[name] ?: 0)
        handled[name] = count
        if (times > 0) action(times)
    }

    private fun ask(form: OpenForm, kept: Boolean, onDiscard: () -> Unit, onKeep: () -> Unit = {}) {
        question = Question(form.request == FormRequest.Import, kept, onDiscard, onKeep)
    }

    /** Going on is the main button: Enter and Esc keep the text, only "Sil" drops it. */
    @Composable
    fun Dialogs() {
        val asked = question ?: return
        ConfirmDialog(
            title = stringResource(if (asked.merge) R.string.discard_merge_title else R.string.discard_title),
            text = stringResource(
                when {
                    asked.merge -> R.string.discard_merge_text
                    asked.kept -> R.string.discard_kept_text
                    else -> R.string.discard_text
                },
            ),
            actions = listOf(
                DialogAction(stringResource(if (asked.merge) R.string.discard_merge_keep else R.string.discard_keep), primary = true) { asked.onKeep() },
                DialogAction(stringResource(R.string.discard_confirm)) { asked.onDiscard() },
            ),
            onDismiss = { question = null },
        )
    }
}

/** Forms of one key share one half-filled form: there is one "Kitap ekle", but every edited book has its own. */
private val FormRequest.draftKey: Any
    get() = when (this) {
        is FormRequest.Add -> "add"
        is FormRequest.Wish -> "wish"
        else -> this
    }

private val FormRequest.title: String
    get() = when (this) {
        is FormRequest.Add -> title
        is FormRequest.Wish -> title
        else -> ""
    }

/** A new form for this request on the device of [me]. */
internal fun FormRequest.newState(me: Owner?): FormState = when (this) {
    is FormRequest.Add -> AddFormState.adding(owner ?: me ?: Owner.DAD, title)
    is FormRequest.Edit -> AddFormState.editing(EditTarget(owner, book))
    is FormRequest.Bought -> AddFormState.bought(EditTarget(owner, wish))
    is FormRequest.Wish -> WishFormState.adding(owner, title)
    is FormRequest.EditWish -> WishFormState.editing(EditTarget(owner, wish))
    FormRequest.Import -> ImportFormState(me ?: Owner.DAD)
}

/** Says that a half-filled form came back, at the top of the form. */
@Composable
internal fun ResumedNote(state: FormState, modifier: Modifier = Modifier) {
    if (state.resumed) Text(stringResource(R.string.form_resumed), modifier, style = DeskTheme.type.body, color = DeskTheme.colors.textSecondary)
}
