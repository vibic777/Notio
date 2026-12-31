package com.notebudget.app.domain.model

import kotlinx.coroutines.flow.Flow

/**
 * One state a note was in before an edit of its text or structure (D376). [at] is the moment the edit replaced
 * this state, [title], [content] and [extras] are what the note held at it. A note keeps the newest few of these
 * on the device, so an edit can be returned to long after the note was closed — unlike the undo of D197, which
 * lives only while the editor is open.
 */
data class HistoryEntry(
    val id: String,
    val noteId: String,
    val at: Long,
    val title: String,
    val content: String?,
    val extras: String?,
)

/** The stored states of the notes (D376). [add] keeps the newest [keep] of the note and drops the older ones. */
interface NoteHistoryRepository {
    /** Newest first. */
    fun observe(noteId: String): Flow<List<HistoryEntry>>

    /** Newest first. */
    suspend fun getByNote(noteId: String): List<HistoryEntry>
    suspend fun getById(id: String): HistoryEntry?
    suspend fun add(entry: HistoryEntry, keep: Int)
}

/** How many states a note keeps (D376), and which notes have a history of edits at all. */
object HistoryDepth {
    /** Nothing is remembered; the states kept so far stay readable. */
    const val OFF = 0

    /** The step the person asked for: seven of the last edits of a note. */
    const val DEFAULT = 7
    /** The most a person may type for themselves (D377); the steps Settings offers stay their own. */
    const val MAX = 999

    /** What Settings offers as steps: off, the default step of seven, and the same step on up to fifty; between them and up to [MAX] a person types their own number. */
    val CHOICES = listOf(0, 7, 14, 21, 28, 50)

    fun clamp(value: Int): Int = value.coerceIn(OFF, MAX)

    /**
     * The longest text and structure of a note a state of which is kept (D376). Above it the note is left without a
     * record instead of storing several copies of a megabyte; the undo of D197 still works while the note is open.
     */
    const val MAX_SNAPSHOT_CHARS = 1_000_000

    /**
     * The kinds whose whole content lives in the note row (D376). A budget keeps its own log with a way back (D166),
     * a drawing, a blueprint and a media note live in files that a record of the text cannot bring back.
     */
    val SUPPORTED = setOf(NoteType.TEXT.id, NoteType.WORD.id, NoteType.LIST.id, NoteType.SCHEDULE.id, NoteType.TASK.id)

    fun supports(type: NoteType): Boolean = type.id in SUPPORTED
}
