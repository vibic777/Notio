package com.notebudget.app.feature.notes

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notebudget.app.R
import com.notebudget.app.core.ui.HiddenLine
import com.notebudget.app.core.ui.LocalDateTimeFormats
import com.notebudget.app.core.ui.LocalNoteHide
import com.notebudget.app.core.ui.messageRes
import com.notebudget.app.core.ui.rememberAppContainer
import com.notebudget.app.core.ui.tip.HelpTopic
import com.notebudget.app.core.ui.tip.TextButton
import com.notebudget.app.core.ui.tip.stringResource
import com.notebudget.app.domain.model.DomainResult
import com.notebudget.app.domain.model.HistoryDepth
import com.notebudget.app.domain.model.HistoryEntry
import com.notebudget.app.domain.model.Note
import kotlinx.coroutines.launch

/**
 * The states a note was in before its last edits (D376), newest first: the moment of each and a few lines of what the
 * note held then. "Return" puts the note back into one of them; the state before the return becomes a record of its own,
 * so a return can be returned from. Nothing is exported and nothing is cleared here — the records live only on this device.
 */
@Composable
fun NoteHistoryView(noteId: String, onBack: () -> Unit, onReturned: (Note) -> Unit, modifier: Modifier = Modifier) {
    val container = rememberAppContainer()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val formats = LocalDateTimeFormats.current
    val entries by remember(noteId) { container.noteHistory.observe(noteId) }.collectAsStateWithLifecycle(initialValue = emptyList())
    // How many states Settings keeps: 0 says the history is off, though what was kept so far stays readable.
    val depth by container.settings.historyDepth.collectAsStateWithLifecycle(initialValue = HistoryDepth.DEFAULT)
    val note by remember(noteId) { container.noteRepository.observeById(noteId) }.collectAsStateWithLifecycle(initialValue = null)
    // A note that hides its content (D363) hides it here too: the states of its text stay covered until the eye is pressed.
    val masked = LocalNoteHide.current?.masked == true
    var returning by remember { mutableStateOf<HistoryEntry?>(null) }
    BackHandler(onBack = onBack)

    // The hints of this screen lead to the history section (D376); a button whose own words say where it lives keeps them.
    HelpTopic("history") {
        Column(modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text(stringResource(R.string.action_back)) }
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.note_history_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        if (depth > HistoryDepth.OFF) stringResource(R.string.note_history_kept, depth) else stringResource(R.string.note_history_off),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (entries.isEmpty()) {
                    item(key = "empty") {
                        Text(stringResource(R.string.note_history_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                items(entries, key = { it.id }) { entry ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                formats.format(entry.at),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            // A record made under another title is worth saying so; otherwise the title of today is noise.
                            val held = note
                            if (held != null && entry.title != held.title) {
                                Text(entry.title, style = MaterialTheme.typography.titleSmall)
                            }
                            if (masked) HiddenLine() else Text(preview(entry), style = MaterialTheme.typography.bodyLarge)
                            TextButton(onClick = { returning = entry }) { Text(stringResource(R.string.note_history_restore)) }
                        }
                    }
                }
            }
        }
    }

    returning?.let { entry ->
        AlertDialog(
            onDismissRequest = { returning = null },
            title = { Text(stringResource(R.string.note_history_restore_title)) },
            text = { Text(stringResource(R.string.note_history_restore_body)) },
            confirmButton = {
                TextButton(onClick = {
                    returning = null
                    scope.launch {
                        when (val result = container.noteHistory.returnTo(noteId, entry.id)) {
                            is DomainResult.Success -> onReturned(result.value)
                            // The note or its record is gone (another screen took the note away): nothing was changed.
                            is DomainResult.Failure -> Toast.makeText(
                                context, context.getString(result.error.messageRes()), Toast.LENGTH_LONG,
                            ).show()
                        }
                    }
                }) { Text(stringResource(R.string.note_history_restore)) }
            },
            dismissButton = { TextButton(onClick = { returning = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

/** What the note held at that moment, as two lines of it: enough to recognise the state without unrolling a whole note. */
private fun preview(entry: HistoryEntry): String =
    entry.content.orEmpty().lineSequence().filter { it.isNotBlank() }.take(2).joinToString("\n").take(160)
