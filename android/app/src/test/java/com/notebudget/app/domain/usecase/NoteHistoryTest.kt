package com.notebudget.app.domain.usecase

import com.notebudget.app.domain.model.DomainResult
import com.notebudget.app.domain.model.HistoryDepth
import com.notebudget.app.domain.model.Note
import com.notebudget.app.domain.model.NoteType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The states a note keeps before its edits (D376): what makes a record and what does not, and the way back to one of them.
 * The fakes do not trim, so the depth of the setting is checked here only for what it records; the keeping of the newest
 * few rows is the Room repository's job (`RoomNoteHistoryTest`).
 */
class NoteHistoryTest {
    private val env = TestEnv()

    /** Folder names are unique (D52), so the one folder all the notes of a test live in is made once. */
    private var folderId: String? = null

    private suspend fun folder(): String {
        folderId?.let { return it }
        val made = (env.folders.create("F", "#3366FF", "SOFT") as DomainResult.Success).value
        folderId = made.id
        return made.id
    }

    private suspend fun note(
        type: NoteType = NoteType.TEXT,
        title: String = "N",
        content: String? = "",
        extras: String? = null,
    ): Note {
        val made = (env.notes.create(folder(), title, type, contentText = content) as DomainResult.Success).value
        // A created note carries the extras of its kind only; the structure of a list is written by an edit.
        return if (extras == null) made else (env.notes.save(made.copy(extras = extras), withExtras = true) as DomainResult.Success).value
    }

    @Test
    fun `an edit of the text records the state it replaced`() = runTest {
        val n = note(content = "first")
        assertTrue(env.history.rows.value.isEmpty())

        env.notes.save(n.copy(contentText = "second"))

        val recorded = env.history.rows.value.single()
        assertEquals(n.id, recorded.noteId)
        assertEquals("first", recorded.content)
        assertEquals("N", recorded.title)
        assertEquals(env.clock.current, recorded.at)
    }

    @Test
    fun `an edit of the structure alone records nothing, an edit together with the text records once`() = runBlocking {
        val made = note(NoteType.LIST, content = "- [ ] Milk")

        env.notes.save(made.copy(extras = "{\"v\":1}"), withExtras = true)
        env.notes.save(made.copy(extras = "{\"v\":2}"), withExtras = true)
        assertTrue(env.history.rows.value.isEmpty())

        env.notes.save(made.copy(contentText = "- [x] Milk", extras = "{\"v\":3}"), withExtras = true)
        val recorded = env.history.rows.value.single()
        // One record for a change of both: the text and the structure as they stood before that save.
        assertEquals("- [ ] Milk", recorded.content)
        assertEquals("{\"v\":2}", recorded.extras)
    }

    @Test
    fun `a mark is not an edit, so colour, pin, bold title and comment add no record`() = runTest {
        val n = note(content = "body")

        env.notes.save(n.copy(colorHex = "#FF0000", isPinned = true, pinnedAt = 5, isTitleBold = true))
        env.notes.setComment(n.id, "mine")
        env.notes.setHidden(n.id, true)
        env.notes.touch(n.id)

        assertTrue(env.history.rows.value.isEmpty())
    }

    @Test
    fun `a title-only change adds no record`() = runTest {
        val n = note(content = "body")

        env.notes.save(n.copy(title = "Renamed"))

        assertTrue(env.history.rows.value.isEmpty())
        assertEquals("Renamed", env.noteRepo.getById(n.id)!!.title)
    }

    @Test
    fun `a kind whose content lives outside the note row has no history`() = runBlocking {
        val budget = note(NoteType.BUDGET)
        val drawing = note(NoteType.DRAWING, content = null)

        env.notes.save(budget.copy(contentText = "text of a budget"))
        env.notes.save(drawing.copy(extras = "{\"strokes\":1}"), withExtras = true)

        assertTrue(env.history.rows.value.isEmpty())
        assertFalse(HistoryDepth.supports(NoteType.BUDGET))
        assertFalse(HistoryDepth.supports(NoteType.DRAWING))
        assertTrue(HistoryDepth.supports(NoteType.TASK))
    }

    @Test
    fun `a return brings back the text, the structure and the title, and is itself returnable`() = runBlocking {
        val n = note(NoteType.LIST, content = "- [ ] Milk")
        env.notes.save(n.copy(title = "Old name", extras = "{\"v\":1}"), withExtras = true)
        // The state to come back to: this title, this text and this structure together.
        env.notes.save(n.copy(title = "New name", contentText = "- [x] Milk", extras = "{\"v\":2}"), withExtras = true)
        // The rows are newest last in the fake; the state wanted is the one before the last edit.
        val wanted = env.history.rows.value.last()

        val back = (env.noteHistory.returnTo(n.id, wanted.id) as DomainResult.Success).value
        assertEquals("Old name", back.title)
        assertEquals("- [ ] Milk", back.contentText)
        assertEquals("{\"v\":1}", env.noteRepo.getById(n.id)!!.extras)
        // The state before the return became a record of its own (the return changed the text), so the return can be
        // returned from; the first save above changed only the title and the structure, so it added nothing.
        assertEquals(2, env.history.rows.value.size)
        assertEquals("- [x] Milk", env.noteHistory.entries(n.id).first().content)
        val again = (env.noteHistory.returnTo(n.id, env.noteHistory.entries(n.id).first().id) as DomainResult.Success).value
        assertEquals("- [x] Milk", again.contentText)
    }

    /** A return is an edit of its own even when the text comes back as it was, so the state it replaces is not lost (D376). */
    @Test
    fun `a return whose text comes back identical keeps the state it replaces`() = runBlocking {
        val n = note(content = "same")
        env.notes.save(n.copy(contentText = "other"))
        // The oldest record is the state "same" that the first edit replaced.
        val oldest = env.history.rows.value.first()
        env.notes.save(n.copy(contentText = "same"))
        assertEquals(2, env.history.rows.value.size)

        // Coming back to that state writes the text the note already shows: without a record of its own the state of
        // "other" would be the last thing a reader could return from.
        env.noteHistory.returnTo(n.id, oldest.id)

        assertEquals(3, env.history.rows.value.size)
        assertEquals("same", env.history.rows.value.last().content)
    }

    @Test
    fun `a record of another note cannot be returned to`() = runTest {
        val one = note(content = "of one")
        env.notes.save(one.copy(contentText = "changed"))
        val two = note(content = "of two")
        val entry = env.history.rows.value.single()
        assertEquals(one.id, entry.noteId)

        assertTrue(env.noteHistory.returnTo(two.id, entry.id) is DomainResult.Failure)
        assertEquals("of two", env.noteRepo.getById(two.id)!!.contentText)
    }

    @Test
    fun `while the history is off nothing is recorded, what was kept stays readable`() = runTest {
        val n = note(content = "first")
        env.notes.save(n.copy(contentText = "second"))
        val kept = env.history.rows.value.single()

        env.depth = HistoryDepth.OFF
        env.notes.save(n.copy(contentText = "third"))

        assertEquals(1, env.history.rows.value.size)
        assertEquals(listOf(kept.id), env.noteHistory.entries(n.id).map { it.id })
        // Coming back to an older state still works while the history is off.
        assertEquals("first", (env.noteHistory.returnTo(n.id, kept.id) as DomainResult.Success).value.contentText)
    }

    @Test
    fun `the observed list is newest first`() = runTest {
        val n = note(content = "a")
        env.clock.current += 10
        env.notes.save(n.copy(contentText = "b"))
        env.clock.current += 10
        env.notes.save(n.copy(contentText = "c"))

        assertEquals(listOf("b", "a"), env.noteHistory.observe(n.id).first().map { it.content })
        assertEquals(listOf("b", "a"), env.noteHistory.entries(n.id).map { it.content })
        assertTrue(env.noteHistory.entries("no such note").isEmpty())
    }

    /** The depth of the setting (D376): every edit of the text is recorded while it is on; keeping only the newest is the repository's job. */
    @Test
    fun `a depth of two records every edit and hands the keeping of the newest two to the repository`() = runBlocking {
        env.depth = 2
        val n = note(content = "one")
        env.notes.save(n.copy(contentText = "two"))
        env.notes.save(n.copy(contentText = "three"))
        env.notes.save(n.copy(contentText = "four"))

        // The fake stores newest last and its readers give the newest first, as the repository interface promises.
        val seen = env.noteHistory.entries(n.id)
        assertEquals(listOf("three", "two", "one"), seen.map { it.content })
        // The fake ignores [keep] — `RoomNoteHistoryTest` checks the trimming against SQLite. What a reader keeps is the
        // newest [keep] of the list, which is what the Room repository leaves in the table.
        assertEquals(listOf("three", "two"), seen.take(2).map { it.content })

        assertEquals(HistoryDepth.DEFAULT, HistoryDepth.clamp(7))
        assertEquals(HistoryDepth.MAX, HistoryDepth.clamp(999))
        assertEquals(HistoryDepth.OFF, HistoryDepth.clamp(-3))
    }

    /** A depth typed by the person reaches far above the steps Settings offers (D377). */
    @Test
    fun `a depth of the ceiling records every edit of the sixty it asks for`() = runBlocking {
        env.depth = HistoryDepth.MAX
        val n = note(content = "state 0")
        repeat(60) { i -> env.notes.save(n.copy(contentText = "state ${i + 1}")) }

        // The fake does not trim, so all sixty edits are recorded; what matters here is the depth handed to the store: the
        // ceiling of 999 reaches it whole, where the old ceiling of 50 would have cut the newest edits off.
        assertEquals(60, env.history.rows.value.size)
        assertEquals("state 59", env.noteHistory.entries(n.id).first().content)
        assertEquals(999, HistoryDepth.MAX)
        assertEquals(HistoryDepth.MAX, env.history.lastKeep)
    }

    @Test
    fun `a depth above the ceiling is cut to it`() = runBlocking {
        assertEquals(HistoryDepth.MAX, HistoryDepth.clamp(1000))
        assertEquals(HistoryDepth.MAX, HistoryDepth.clamp(999_999))
        assertEquals(250, HistoryDepth.clamp(250))
    }
}
