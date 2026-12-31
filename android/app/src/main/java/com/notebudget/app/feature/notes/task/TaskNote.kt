package com.notebudget.app.feature.notes.task

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LocalContentColor
import com.notebudget.app.core.ui.tip.DropdownMenu
import com.notebudget.app.core.ui.tip.DropdownMenuItem
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import com.notebudget.app.core.ui.tip.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import com.notebudget.app.core.ui.tip.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.platform.LocalContext
import com.notebudget.app.core.ui.tip.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.notebudget.app.R
import com.notebudget.app.core.ui.LocalDateTimeFormats
import com.notebudget.app.core.ui.rememberAppContainer
import com.notebudget.app.domain.model.Note
import com.notebudget.app.domain.model.TaskDocument
import com.notebudget.app.domain.model.TaskState
import com.notebudget.app.feature.notes.ViewEditTabs
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Opens the reminders of a note (the note screen provides it; `null` elsewhere). */
val LocalOpenReminders = staticCompositionLocalOf<((String) -> Unit)?> { null }

/**
 * A task (D239): View shows its state, start and end, comment, reminders and description; Edit changes them. The name is the
 * note's title in the bar above. Saved through [onEdit]: the description as the note's text, the rest in its extras.
 */
@Composable
fun TaskEditor(note: Note, content: String, extras: String?, onEdit: (String, String?) -> Unit, modifier: Modifier = Modifier) {
    var editing by rememberSaveable { mutableStateOf(false) }
    val task = remember(extras) { TaskDocument.decode(extras) }
    Column(modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ViewEditTabs(editing, { editing = it })
        if (editing) TaskEdit(task, content, onChange = { t, text -> onEdit(text, t.encode()) }, noteId = note.id)
        else TaskView(task, content, note.id, onTask = { t -> onEdit(content, t.encode()) })
    }
}

/** Changes the task of a note from its card (D337; the main screen provides it, `null` elsewhere: the card only shows). */
val LocalTaskChange = staticCompositionLocalOf<((String, TaskDocument) -> Unit)?> { null }

/** Asks to delete the note of a task, by its id (D361): the bin on its card and in View. `null` - no bin (the trash). */
val LocalTaskDelete = staticCompositionLocalOf<((String) -> Unit)?> { null }

/** How the tests find the bin of a task. */
const val TASK_DELETE = "task_delete"

/** How the tests find the button of the status, the lines of its list and the field of the priority. */
const val TASK_STATE_BUTTON = "task-state"
const val TASK_STATE_ITEM = "task-state-item-"
const val TASK_PRIORITY_FIELD = "task-priority"
const val TASK_STATE_CHIP = "task-chip-"
const val TASK_DONE_BOX = "task-done"
const val TASK_DONE_CHIP = "task-done-chip-"

@Composable
fun TaskStateIcon(state: TaskState, tint: Color = LocalContentColor.current, modifier: Modifier = Modifier) {
    androidx.compose.material3.Icon(com.notebudget.app.core.ui.AppIcons.byName(state.icon) ?: com.notebudget.app.core.ui.AppIcons.TaskAlt, contentDescription = null, modifier = modifier.size(20.dp), tint = tint)
}

/** The section of the help the hints of a task lead to (D343). */
private const val TASK_HELP = "tasks"

/**
 * The status of a task: its icon alone (D343), its word is the hint of the icon — and a press on the hint opens the help, as with
 * every hint. "Overdue" stands in red beside it when the end of the task has passed. With [onPick] the icon is a button: a press
 * opens the list of all statuses, each with its icon and its word.
 */
@Composable
fun TaskStateButton(task: TaskDocument, onPick: ((TaskState) -> Unit)?, now: Long = System.currentTimeMillis()) {
    var open by remember { mutableStateOf(false) }
    val state = task.state
    val color = when {
        state == TaskState.DONE -> MaterialTheme.colorScheme.primary
        state.ended -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onSurface
    }
    val word = stringResource(state.textRes())
    val choose = stringResource(R.string.task_state)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box {
            com.notebudget.app.core.ui.tip.HintBox(word, topic = TASK_HELP) {
                Box(
                    Modifier.clip(MaterialTheme.shapes.small)
                        .then(
                            if (onPick == null) Modifier
                            else Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)
                                .clickable(onClickLabel = choose, role = Role.DropdownList) { open = true },
                        )
                        .padding(6.dp)
                        .semantics { contentDescription = word }
                        .testTag(TASK_STATE_BUTTON),
                    contentAlignment = Alignment.Center,
                ) { TaskStateIcon(state, color) }
            }
            if (onPick != null) DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                TaskState.entries.forEach { s ->
                    DropdownMenuItem(
                        text = { Text(stringResource(s.textRes()), fontWeight = if (s == state) FontWeight.Bold else null) },
                        onClick = { open = false; if (s != state) onPick(s) },
                        leadingIcon = { TaskStateIcon(s, if (s == state) MaterialTheme.colorScheme.primary else LocalContentColor.current) },
                        modifier = Modifier.testTag(TASK_STATE_ITEM + s.name),
                    )
                }
            }
        }
        if (task.overdue(now)) Text(stringResource(R.string.task_overdue), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

/**
 * The priority of a task (D337, D343): a small field for the number and nothing else — digits alone, 0..65535, empty for none.
 * What it is says its hint. With [onLeave] the number is handed on when the field is left or Done is pressed (the card of a task:
 * a list sorted by priority must not move under the fingers that type), else at every change.
 */
@Composable
fun TaskPriorityField(priority: Int?, onChange: (Int?) -> Unit, modifier: Modifier = Modifier, onLeave: Boolean = false) {
    var text by remember(priority) { mutableStateOf(priority?.toString().orEmpty()) }
    var focused by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val label = stringResource(R.string.task_priority)
    fun commit() { text.toIntOrNull().let { if (it != priority) onChange(it) } }
    com.notebudget.app.core.ui.tip.HintBox(label, topic = TASK_HELP) {
        BasicTextField(
            value = text,
            onValueChange = { typed ->
                text = TaskDocument.priorityText(typed)
                if (!onLeave) commit()
            },
            singleLine = true,
            textStyle = MaterialTheme.typography.labelLarge.copy(color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (onLeave) commit(); focus.clearFocus() }),
            modifier = modifier.width(64.dp)
                .border(1.dp, if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)
                .onFocusChanged { now -> if (focused && !now.isFocused && onLeave) commit(); focused = now.isFocused }
                .padding(horizontal = 8.dp, vertical = 8.dp)
                .semantics { contentDescription = label }
                .testTag(TASK_PRIORITY_FIELD),
        )
    }
}

/**
 * The tick "completed" of a task (D358): on its card, in View and in Edit. Set — the task is Done; cleared — it has the status
 * it had before it ended. A task that is Closed or Cancelled is ticked too. Without [onTask] it is only shown.
 */
@Composable
fun TaskDoneBox(task: TaskDocument, onTask: ((TaskDocument) -> Unit)?) {
    val word = stringResource(R.string.task_completed)
    com.notebudget.app.core.ui.tip.HintBox(word, topic = TASK_HELP) {
        androidx.compose.material3.Checkbox(
            checked = task.ended,
            onCheckedChange = onTask?.let { change -> { on: Boolean -> change(task.ticked(on)) } },
            enabled = onTask != null,
            modifier = Modifier.size(32.dp).semantics { contentDescription = word }.testTag(TASK_DONE_BOX),
        )
    }
}

/**
 * The tick, the status and the priority of a task in one line: in View, in Edit and on its card. Without [onTask] they are only shown.
 * With [onDelete] the line ends with the bin (D361): on the card and in View. With [copy] the icon of two sheets copies that text (D362).
 */
@Composable
internal fun TaskStateLine(task: TaskDocument, onTask: ((TaskDocument) -> Unit)?, card: Boolean = false, onDelete: (() -> Unit)? = null, copy: String? = null) {
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TaskDoneBox(task, onTask)
                if (onTask != null) TaskPriorityField(task.priority, { onTask(task.copy(priority = it)) }, onLeave = card)
                else task.priority?.let { number ->
                    com.notebudget.app.core.ui.tip.HintBox(stringResource(R.string.task_priority), topic = TASK_HELP) {
                        Text(number.toString(), style = MaterialTheme.typography.labelLarge)
                    }
                }
                TaskStateButton(task, onTask?.let { change -> { s: TaskState -> change(task.with(s)) } })
            }
        }
        // Copy and the bin stand one under the other at the side, like the actions of a note card (owner, 2026-11-07).
        if (copy != null || onDelete != null) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (copy != null) com.notebudget.app.core.ui.CopyIcon(small = true) { copy }
                if (onDelete != null) {
                    com.notebudget.app.core.ui.tip.IconButton(onClick = onDelete, helpTopic = TASK_HELP, modifier = Modifier.testTag(TASK_DELETE)) {
                        com.notebudget.app.core.ui.tip.Icon(com.notebudget.app.core.ui.AppIcons.Delete, contentDescription = stringResource(R.string.action_delete), tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

/** The status and the priority on the card of a task (D337): both are set there, the note is not opened by that. */
@Composable
internal fun TaskCardLine(task: TaskDocument, onTask: ((TaskDocument) -> Unit)?, onDelete: (() -> Unit)? = null, copy: String? = null) =
    TaskStateLine(task, onTask, card = true, onDelete = onDelete, copy = copy)

/** A task as text (D362): its name, status, dates, comment and description, each on a line of its own. */
@Composable
internal fun taskCopyText(title: String, task: TaskDocument, content: String): String = listOfNotNull(
    title.takeIf { it.isNotBlank() }, stringResource(task.state.textRes()), taskSpan(task), task.comment.takeIf { it.isNotBlank() }, content.takeIf { it.isNotBlank() },
).joinToString("\n")

/**
 * The statuses as chips (D338): the filter above a folder of tasks ([counts]: only the statuses its tasks have, each with how
 * many) and the one of the search (no counts: every status). A chip is the icon of its status (D343), the word is its hint.
 * The chosen ones are always shown, so that they can be let go. Before them stand the two chips of the tick (D358), icons as
 * well (D359): an empty box "Not completed" and a ticked box "Completed".
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskStateChips(
    chosen: Set<TaskState>, onToggle: (TaskState) -> Unit, modifier: Modifier = Modifier, counts: Map<TaskState, Int>? = null,
    done: Boolean? = null, onDone: ((Boolean?) -> Unit)? = null,
) {
    val shown = TaskState.entries.filter { counts == null || it in chosen || (counts[it] ?: 0) > 0 }
    // Completed or not (D358): two chips before the statuses; a press on the chosen one lets it go. A box, empty or ticked, and
    // the number of its tasks; the words are its hint (D359: the words took too much room).
    val total = counts?.values?.sum()
    val doneChips = onDone != null && (total == null || total > 0 || done != null)
    if (shown.isEmpty() && !doneChips) return
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (doneChips && onDone != null) {
            val completed = counts?.let { com.notebudget.app.domain.model.TaskFilter.doneOf(it) }
            listOf(false to total?.minus(completed ?: 0), true to completed).forEach { (value, count) ->
                val word = if (value) stringResource(R.string.task_filter_done) else stringResource(R.string.task_filter_open)
                com.notebudget.app.core.ui.tip.HintBox(word, topic = TASK_HELP) {
                    FilterChip(
                        selected = done == value,
                        onClick = { onDone(if (done == value) null else value) },
                        label = {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                androidx.compose.material3.Icon(
                                    if (value) com.notebudget.app.core.ui.AppIcons.CheckBox else com.notebudget.app.core.ui.AppIcons.CheckBoxBlank,
                                    contentDescription = null, modifier = Modifier.size(20.dp),
                                )
                                if (count != null) Text(count.toString())
                            }
                        },
                        modifier = Modifier.semantics { contentDescription = word }.testTag(TASK_DONE_CHIP + value),
                    )
                }
            }
        }
        shown.forEach { s ->
            val word = stringResource(s.textRes())
            com.notebudget.app.core.ui.tip.HintBox(word, topic = TASK_HELP) {
                FilterChip(
                    selected = s in chosen,
                    onClick = { onToggle(s) },
                    label = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TaskStateIcon(s)
                            if (counts != null) Text((counts[s] ?: 0).toString())
                        }
                    },
                    modifier = Modifier.semantics { contentDescription = word }.testTag(TASK_STATE_CHIP + s.name),
                )
            }
        }
    }
}

/** The words of a status. Named one by one: the release build drops a string that is asked for by its name alone (D336). */
fun TaskState.textRes(): Int = when (this) {
    TaskState.CREATED -> R.string.task_state_created
    TaskState.QUEUED -> R.string.task_state_queued
    TaskState.PLANNED -> R.string.task_state_planned
    TaskState.IN_PROGRESS -> R.string.task_state_in_progress
    TaskState.PAUSED -> R.string.task_state_paused
    TaskState.POSTPONED -> R.string.task_state_postponed
    TaskState.WAITING -> R.string.task_state_waiting
    TaskState.REVIEW -> R.string.task_state_review
    TaskState.DONE -> R.string.task_state_done
    TaskState.CLOSED -> R.string.task_state_closed
    TaskState.CANCELLED -> R.string.task_state_cancelled
}

/** "12 Sep 2026, 09:00 – 15 Sep 2026, 18:00", or only what is set. */
@Composable
fun taskSpan(task: TaskDocument): String? {
    val formats = LocalDateTimeFormats.current
    val start = task.start?.let { formats.format(it) }
    val end = task.end?.let { formats.format(it) }
    return when {
        start != null && end != null -> "$start – $end"
        start != null -> stringResource(R.string.task_from, start)
        end != null -> stringResource(R.string.task_until, end)
        else -> null
    }
}

@Composable
private fun TaskView(task: TaskDocument, content: String, noteId: String, onTask: ((TaskDocument) -> Unit)? = null) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TaskStateLine(task, onTask)
        taskSpan(task)?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
        if (task.comment.isNotBlank()) Text(task.comment, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Reminders(noteId)
        Text(stringResource(R.string.task_description), style = MaterialTheme.typography.labelLarge)
        if (content.isBlank()) Text(stringResource(R.string.task_no_description), color = MaterialTheme.colorScheme.onSurfaceVariant)
        else Text(content, style = MaterialTheme.typography.bodyLarge)
        com.notebudget.app.core.ui.NoteFooter()
    }
}

/** The reminders of the task and the way to add or change them (set here, not through the note menu). */
@Composable
private fun Reminders(noteId: String) {
    val container = rememberAppContainer()
    val reminders by remember(noteId) { container.reminderRepository.observeByNote(noteId) }.collectAsStateWithLifecycle(initialValue = emptyList())
    val formats = LocalDateTimeFormats.current
    val open = LocalOpenReminders.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            if (reminders.isEmpty()) stringResource(R.string.task_no_reminder)
            else "🔔 " + reminders.sortedBy { it.triggerAt }.joinToString(", ") { formats.format(it.triggerAt) },
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        if (open != null) TextButton(onClick = { open(noteId) }) { Text(stringResource(R.string.task_reminder)) }
    }
}

@Composable
private fun TaskEdit(task: TaskDocument, content: String, onChange: (TaskDocument, String) -> Unit, noteId: String) {
    var comment by remember { mutableStateOf(task.comment) }
    var description by remember { mutableStateOf(content) }
    var picking by remember { mutableStateOf<String?>(null) } // "start" or "end"
    var endBeforeStart by remember { mutableStateOf(false) }

    fun save(t: TaskDocument, text: String = description) {
        if (!t.valid) { endBeforeStart = true; return }
        endBeforeStart = false
        onChange(t, text)
    }

    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TaskStateLine(task, { save(it) })
        OutlinedTextField(
            value = comment,
            onValueChange = { v -> comment = v.take(TaskDocument.MAX_COMMENT); save(task.copy(comment = comment)) },
            label = { Text(stringResource(R.string.task_comment)) },
            modifier = Modifier.fillMaxWidth(),
        )
        DateLine(R.string.task_start, task.start, onPick = { picking = "start" }, onClear = { save(task.copy(start = null)) })
        DateLine(R.string.task_end, task.end, onPick = { picking = "end" }, onClear = { save(task.copy(end = null)) })
        if (endBeforeStart) Text(stringResource(R.string.task_end_before_start), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        Reminders(noteId)
        OutlinedTextField(
            value = description,
            onValueChange = { v -> description = v; save(task, v) },
            label = { Text(stringResource(R.string.task_description)) },
            minLines = 6,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    picking?.let { which ->
        DateTimePicker(
            initial = if (which == "start") task.start else task.end ?: task.start,
            onPicked = { at -> picking = null; save(if (which == "start") task.copy(start = at) else task.copy(end = at)) },
            onDismiss = { picking = null },
        )
    }
}

@Composable
private fun DateLine(label: Int, at: Long?, onPick: () -> Unit, onClear: () -> Unit) {
    val formats = LocalDateTimeFormats.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(label), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(0.3f))
        OutlinedButton(onClick = onPick, modifier = Modifier.weight(0.7f)) { Text(at?.let { formats.format(it) } ?: stringResource(R.string.task_not_set)) }
        if (at != null) TextButton(onClick = onClear) { Text("✕") }
    }
}

/** A day, then a time; [onPicked] gets the moment in this time zone. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateTimePicker(initial: Long?, onPicked: (Long) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var day by remember { mutableStateOf<LocalDate?>(null) }
    val zone = ZoneId.systemDefault()
    val chosen = day
    if (chosen == null) {
        val start = initial?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() } ?: LocalDate.now()
        val state = rememberDatePickerState(initialSelectedDateMillis = start.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = {
                TextButton(onClick = {
                    day = state.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() } ?: start
                }) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        ) { DatePicker(state = state) }
    } else {
        val time = initial?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalTime() } ?: LocalTime.of(9, 0)
        val state = rememberTimePickerState(time.hour, time.minute, DateFormat.is24HourFormat(context))
        AlertDialog(
            onDismissRequest = onDismiss,
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    onPicked(LocalDateTime.of(chosen, LocalTime.of(state.hour, state.minute)).atZone(zone).toInstant().toEpochMilli())
                }) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
