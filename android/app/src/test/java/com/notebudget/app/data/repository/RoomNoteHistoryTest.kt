package com.notebudget.app.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.notebudget.app.core.database.AppDatabase
import com.notebudget.app.domain.model.DomainResult
import com.notebudget.app.domain.model.HistoryDepth
import com.notebudget.app.domain.model.HistoryEntry
import com.notebudget.app.domain.model.NoteType
import com.notebudget.app.domain.usecase.FakeScheduler
import com.notebudget.app.domain.usecase.FolderUseCases
import com.notebudget.app.domain.usecase.NoteUseCases
import com.notebudget.app.domain.repository.NoteDataCleaner
import com.notebudget.app.domain.usecase.TestClock
import com.notebudget.app.domain.usecase.TrashUseCases
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The states of a note against the REAL Room database: the order and the trimming are decided by SQLite (D376). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RoomNoteHistoryTest {
    private lateinit var db: AppDatabase
    private lateinit var history: RoomNoteHistoryRepository
    private lateinit var notes: NoteUseCases
    private lateinit var trash: TrashUseCases
    private lateinit var folders: FolderUseCases
    /** Folder names are unique (D52); the one folder all the notes of a test live in is made on the first note. */
    private var folderId: String? = null

    @Before
    fun open() {
        val context: Context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        val folderRepo = RoomFolderRepository(db)
        val noteRepo = RoomNoteRepository(db)
        val reminderRepo = RoomReminderRepository(db)
        val clock = TestClock(1_000_000L)
        history = RoomNoteHistoryRepository(db)
        folders = FolderUseCases(folderRepo, noteRepo, reminderRepo, FakeScheduler(), clock)
        notes = NoteUseCases(noteRepo, folderRepo, reminderRepo, FakeScheduler(), clock)
        trash = TrashUseCases(folderRepo, noteRepo, reminderRepo, FakeScheduler(), NoteDataCleaner.None, clock)
    }

    @After
    fun close() = db.close()

    private suspend fun note(): String {
        val folder = folderId ?: (folders.create("F", "#3366FF", "SOFT") as DomainResult.Success).value.id.also { folderId = it }
        return (notes.create(folder, "N", NoteType.TEXT, contentText = "") as DomainResult.Success).value.id
    }

    private fun entry(id: String, noteId: String, at: Long, content: String?) = HistoryEntry(id, noteId, at, "T", content, null)

    @Test
    fun `entries come back newest first, and entries of the same moment in the order they were written reversed`() = runBlocking {
        val n = note()
        history.add(entry("a", n, 10, "one"), keep = HistoryDepth.MAX)
        history.add(entry("b", n, 20, "two"), keep = HistoryDepth.MAX)
        history.add(entry("c", n, 20, "three"), keep = HistoryDepth.MAX)

        assertEquals(listOf("c", "b", "a"), history.getByNote(n).map { it.id })
        assertEquals(listOf("c", "b", "a"), history.observe(n).first().map { it.id })
    }

    /** The depth of Settings -> Notes -> "History" is what drops the older states of a note. */
    @Test
    fun `adding past the depth drops the oldest`() = runBlocking {
        val n = note()
        history.add(entry("a", n, 1, "one"), keep = 2)
        history.add(entry("b", n, 2, "two"), keep = 2)
        history.add(entry("c", n, 3, "three"), keep = 2)

        assertEquals(listOf("c", "b"), history.getByNote(n).map { it.id })
        assertNull(history.getById("a"))
        // The state itself is kept whole: text, structure and title of that moment.
        val back = history.getById("b")!!
        assertEquals(n, back.noteId)
        assertEquals(2L, back.at)
        assertEquals("two", back.content)
        assertEquals("T", back.title)
    }

    @Test
    fun `the depth of one note leaves another note alone`() = runBlocking {
        val one = note()
        val two = note()
        history.add(entry("a", one, 1, "of one"), keep = 1)
        history.add(entry("b", two, 2, "of two"), keep = 1)
        history.add(entry("c", one, 3, "again"), keep = 1)

        assertEquals(listOf("c"), history.getByNote(one).map { it.id })
        assertEquals(listOf("b"), history.getByNote(two).map { it.id })
    }

    @Test
    fun `an entry keeps no text and no structure when the note had none`() = runBlocking {
        val n = note()
        history.add(HistoryEntry("e", n, 5, "Title", null, null), keep = HistoryDepth.DEFAULT)

        val back = history.getById("e")!!
        assertNull(back.content)
        assertNull(back.extras)
    }

    /** A note deleted for good leaves no record of its states behind: the database drops them with the row (D376). */
    @Test
    fun `a note deleted for good takes its records with it`() = runBlocking {
        val n = note()
        val other = note()
        history.add(entry("a", n, 1, "one"), keep = HistoryDepth.MAX)
        history.add(entry("b", n, 2, "two"), keep = HistoryDepth.MAX)
        history.add(entry("c", other, 3, "of another"), keep = HistoryDepth.MAX)

        notes.delete(n)
        assertTrue(trash.purgeNote(n) is DomainResult.Success)

        assertTrue(history.getByNote(n).isEmpty())
        assertEquals(listOf("c"), history.getByNote(other).map { it.id })
    }
}
