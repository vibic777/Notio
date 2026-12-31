package com.notio.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.notio.shared.domain.HistoryDepth
import com.notio.shared.domain.HistoryEntry
import com.notio.shared.domain.Note
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The states a note was in before its last edits (D167, Android D376), newest first: the moment of each, what the note held at
 * it, and "Return". A return goes through a save, so the state it replaces is kept as a record too and a return can be returned
 * from. The records live only on this computer: the window exports nothing and clears nothing.
 *
 * [stamp] is the note's last change. The screen has already asked for what stands in the editor to be saved, and the record of
 * the state that save replaces lands with it, so the list is read again when the note shows a new moment.
 */
@Composable
internal fun NoteHistoryView(
    controller: NotioController, noteId: String, noteTitle: String, stamp: Long,
    onBack: () -> Unit, onReturned: (Note) -> Unit, modifier: Modifier = Modifier,
) {
    val depth by controller.appSettings.historyDepth.collectAsState()
    val entries by produceState(emptyList<HistoryEntry>(), noteId, stamp) {
        value = withContext(Dispatchers.IO) { controller.noteHistory(noteId) }
    }
    // A note that hides its content (D144, Android D363) hides it here too: the states of its text stay covered until the eye is pressed.
    val masked = LocalNoteHide.current?.masked == true
    var returning by remember { mutableStateOf<HistoryEntry?>(null) }
    LazyColumn(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item(key = "history-header") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text(stringResource("action_back")) }
                Column(Modifier.weight(1f)) {
                    Text(stringResource("note_history_title"), style = MaterialTheme.typography.titleLarge)
                    Text(
                        if (depth > HistoryDepth.OFF) stringResource("note_history_kept", depth) else stringResource("note_history_off"),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (entries.isEmpty()) item(key = "history-empty") { Text(stringResource("note_history_empty"), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(entries, key = { it.id }) { entry ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(Format.dateTime(entry.at), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    // A state kept under another title is worth saying so; today's title next to every line is only noise.
                    if (entry.title != noteTitle) Text(entry.title, style = MaterialTheme.typography.titleSmall)
                    if (masked) HiddenLine() else Text(historyPreview(entry), style = MaterialTheme.typography.bodyLarge)
                    TextButton(onClick = { returning = entry }) { Text(stringResource("note_history_restore")) }
                }
            }
        }
    }
    returning?.let { entry ->
        AlertDialog(
            onDismissRequest = { returning = null },
            title = { Text(stringResource("note_history_restore_title")) },
            text = { Text(stringResource("note_history_restore_body")) },
            confirmButton = {
                TextButton(onClick = { returning = null; controller.returnNoteTo(noteId, entry.id, onReturned) }) {
                    Text(stringResource("note_history_restore"))
                }
            },
            dismissButton = { TextButton(onClick = { returning = null }) { Text(stringResource("action_cancel")) } },
        )
    }
}

/** What the note held at that moment, as two lines of it (Android D376): enough to know the state without unrolling a whole note. */
internal fun historyPreview(entry: HistoryEntry): String =
    entry.content.orEmpty().lineSequence().filter { it.isNotBlank() }.take(2).joinToString("\n").take(160)
