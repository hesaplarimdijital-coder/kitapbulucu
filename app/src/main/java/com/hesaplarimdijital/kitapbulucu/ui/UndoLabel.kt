package com.hesaplarimdijital.kitapbulucu.ui

import com.hesaplarimdijital.kitapbulucu.store.LibraryStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Until the store itself names the step that undo would take back: its own property then wins over this one. */
internal val LibraryStore.undoLabel: StateFlow<String?>
    get() = MutableStateFlow(lastStep.value?.label ?: if (canUndo) "…" else null)
