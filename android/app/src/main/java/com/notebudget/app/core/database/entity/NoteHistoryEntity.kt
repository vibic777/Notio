package com.notebudget.app.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Table `note_history` (schema v15, D376): a state a note was in before an edit of its text or structure. It goes
 * with the note when the note is deleted for good, and only the newest few of a note are kept.
 */
@Entity(
    tableName = "note_history",
    foreignKeys = [
        ForeignKey(
            entity = NoteEntity::class,
            parentColumns = ["id"],
            childColumns = ["note_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["note_id"])],
)
data class NoteHistoryEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "note_id") val noteId: String,
    @ColumnInfo(name = "saved_at") val at: Long,
    val title: String,
    @ColumnInfo(name = "content_text") val content: String?,
    val extras: String?,
)
