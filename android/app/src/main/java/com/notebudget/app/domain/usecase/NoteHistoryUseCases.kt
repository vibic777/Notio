package com.notebudget.app.domain.usecase

import com.notebudget.app.domain.model.DomainError
import com.notebudget.app.domain.model.DomainResult
import com.notebudget.app.domain.model.HistoryEntry
import com.notebudget.app.domain.model.Note
import com.notebudget.app.domain.model.NoteHistoryRepository
import com.notebudget.app.domain.model.asFailure
import com.notebudget.app.domain.repository.NoteRepository
import kotlinx.coroutines.flow.Flow

/**
 * The history of edits of a note (D376): the states the note was in before its last edits, newest first, and the way
 * back to one of them. A return is an ordinary edit through [NoteUseCases.save], so the state before it becomes a
 * record too — a return can be returned from. Records are made by `save`, not here.
 */
class NoteHistoryUseCases(
    private val history: NoteHistoryRepository,
    private val notes: NoteRepository,
    private val noteUseCases: NoteUseCases,
) {
    /** The states of a note, newest first. Empty for a kind without a history, and until its text changes. */
    fun observe(noteId: String): Flow<List<HistoryEntry>> = history.observe(noteId)

    suspend fun entries(noteId: String): List<HistoryEntry> = history.getByNote(noteId)

    /**
     * Puts [noteId] back into the state of the record [entryId] (D376). A record of another note or of a note that is
     * gone fails like a note that is not there; a record older than the depth of the setting is still returned.
     */
    suspend fun returnTo(noteId: String, entryId: String): DomainResult<Note> {
        val entry = history.getById(entryId)?.takeIf { it.noteId == noteId } ?: return DomainError.NOTE_NOT_FOUND.asFailure()
        val note = notes.getById(noteId) ?: return DomainError.NOTE_NOT_FOUND.asFailure()
        return noteUseCases.save(
            note.copy(title = entry.title, contentText = entry.content, extras = entry.extras),
            withExtras = true, record = true,
        )
    }
}
