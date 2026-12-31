package com.notio.shared.domain

/**
 * One state a note was in before an edit of its text or structure (D167, Android D376). [at] is the moment the edit replaced
 * this state, [title], [content] and [extras] are what the note held at it. A note keeps the newest few of these on this
 * computer, so an edit can be returned to long after the note was closed — unlike the Undo / Redo of Android D197 (desktop
 * D42), which lives only while the editor is open. The records are not part of a backup, a sync or a note file.
 */
data class HistoryEntry(
    val id: String,
    val noteId: String,
    val at: Long,
    val title: String,
    val content: String?,
    val extras: String?,
)

/** How many states a note keeps (Android D376), and which notes have a history of edits at all. */
object HistoryDepth {
    /** Nothing is remembered; the states kept so far stay readable. */
    const val OFF = 0

    /** The step the person asked for: seven of the last edits of a note. */
    const val DEFAULT = 7
    /** The ceiling of what the person types for the depth (D168, Android D377); the steps of Settings stay below it. */
    const val MAX = 999

    /** What Settings offers as steps: off, the default step of seven and the same step on up to fifty; between them and up to [MAX] a person types their own number (Android D377). */
    val CHOICES = listOf(0, 7, 14, 21, 28, 50)

    fun clamp(value: Int): Int = value.coerceIn(OFF, MAX)

    /**
     * The longest text and structure of a note a state of which is kept (Android D376). Above it the note is left without a
     * record instead of storing several copies of a megabyte; the undo still works while the note is open.
     */
    const val MAX_SNAPSHOT_CHARS = 1_000_000

    /**
     * The kinds whose whole content lives in the note row (Android D376). A budget keeps its own log with a way back (desktop
     * D19), a drawing, a blueprint and a media note live in files that a record of the text cannot bring back.
     */
    val SUPPORTED = setOf(NoteType.TEXT.id, NoteType.WORD.id, NoteType.LIST.id, NoteType.SCHEDULE.id, NoteType.TASK.id)

    fun supports(type: NoteType): Boolean = type.id in SUPPORTED
}
