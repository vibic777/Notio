package com.notio.shared.data

import com.notio.shared.SequentialIds
import com.notio.shared.domain.Clock
import com.notio.shared.domain.HistoryDepth
import com.notio.shared.domain.NoteType
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** The states a note keeps before the edits of its text, and the way back to one of them (D167, Android D376). */
class NoteHistoryTest {
    private val dir = Files.createTempDirectory("notio-history").toFile()
    private var now = 1_000L
    private val db = NotioDatabase.inMemory()
    private val files = AttachmentStore(dir)

    /** The editor of the setting's default depth; every case below is written with it unless it needs another depth. */
    private val editor = NotioEditor(db, files, Clock { now }, SequentialIds(), historyDepth = { HistoryDepth.DEFAULT })
    private val folder by lazy { editor.createFolder("Дом", "#3366FF", "SOFT").id }

    @AfterTest
    fun cleanUp() {
        db.close()
        dir.deleteRecursively()
    }

    /** An editor that keeps [depth] of the last edited states of a note, writing into the same database. */
    private fun editorWith(depth: Int) = NotioEditor(db, files, Clock { now }, SequentialIds(), historyDepth = { depth })

    private fun note(type: NoteType = NoteType.TEXT, text: String = "первый текст") =
        editor.createNote(folder, "Записка", type, text)

    @Test
    fun anEditOfTheTextKeepsTheStateItReplaced() {
        val n = note()
        assertEquals(emptyList(), editor.noteHistory(n.id))
        now += 1_000
        editor.saveNote(n.copy(contentText = "второй текст"))
        val kept = editor.noteHistory(n.id)
        assertEquals(listOf("первый текст" to 2_000L), kept.map { it.content to it.at })
        assertEquals("Записка", kept.first().title)
        assertEquals(n.id, kept.first().noteId)
    }

    @Test
    fun aColourOrAPinIsAMarkAndNotAnEdit() {
        val n = note()
        editor.saveNote(n.copy(colorHex = "#FF0000"))
        editor.saveNote(n.copy(isPinned = true))
        editor.saveNote(n.copy(isTitleBold = true))
        editor.setNoteHidden(n.id, true)
        editor.setNoteComment(n.id, "комментарий")
        assertEquals(emptyList(), editor.noteHistory(n.id))
    }

    @Test
    fun aChangeOfTheTitleAloneKeepsNothing() {
        val n = note()
        editor.saveNote(n.copy(title = "Другая записка"))
        assertEquals(emptyList(), editor.noteHistory(n.id))
        // A title goes into the history of the edit whose text it stands beside, as on Android: after such an edit the record
        // holds the old title too.
        editor.saveNote(db.note(n.id)!!.copy(title = "Третье имя", contentText = "второй текст"))
        assertEquals(listOf("Другая записка"), editor.noteHistory(n.id).map { it.title })
    }

    @Test
    fun onlyANoteWhoseContentLivesInItsRowHasAHistory() {
        // A budget keeps its own log with a way back (Android D282, desktop D19); a drawing, a blueprint and a media note live in files.
        for (type in listOf(NoteType.BUDGET, NoteType.DRAWING, NoteType.BLUEPRINT, NoteType.AUDIO)) {
            val n = editor.createNote(folder, "Записка", type, "старый текст")
            editor.saveNote(n.copy(contentText = "новый текст"))
            assertEquals(emptyList(), editor.noteHistory(n.id))
        }
        assertTrue(!HistoryDepth.supports(NoteType.BUDGET))
        assertTrue(HistoryDepth.supports(NoteType.WORD) && HistoryDepth.supports(NoteType.LIST) &&
            HistoryDepth.supports(NoteType.SCHEDULE) && HistoryDepth.supports(NoteType.TASK))
    }

    @Test
    fun theDepthOfTheSettingKeepsTheNewestStatesOnly() {
        val keep = editorWith(2)
        val n = keep.createNote(folder, "Журнал", NoteType.TEXT, "раз")
        keep.saveNote(n.copy(contentText = "два"))
        keep.saveNote(n.copy(contentText = "три"))
        keep.saveNote(n.copy(contentText = "четыре"))
        // Newest first: the state the last edit replaced, then the one before it; "раз" went out of the history.
        assertEquals(listOf("три", "два"), keep.noteHistory(n.id).map { it.content })
    }

    @Test
    fun aDepthOfTheCeilingKeepsWellOverFiftyStates() {
        // The depth is typed up to 999 now (D168, Android D377): the old ceiling of 50 threw away the last edits of a note
        // the person still wanted to come back from.
        val keep = editorWith(HistoryDepth.MAX)
        val n = keep.createNote(folder, "Записка", NoteType.TEXT, "раз")
        for (i in 1..60) keep.saveNote(db.note(n.id)!!.copy(contentText = "текст $i"))
        assertEquals(60, keep.noteHistory(n.id).size)
        // Newest first is the state the last edit replaced, not the text the note holds now.
        assertEquals("текст 59", keep.noteHistory(n.id).first().content)
    }

    @Test
    fun aTypedDepthAboveTheCeilingIsCutToIt() {
        assertEquals(HistoryDepth.MAX, HistoryDepth.clamp(HistoryDepth.MAX + 1))
        assertEquals(HistoryDepth.MAX, HistoryDepth.clamp(100_000))
        assertEquals(HistoryDepth.OFF, HistoryDepth.clamp(-5))
        // The steps Settings offers are untouched under the new ceiling.
        assertEquals(50, HistoryDepth.CHOICES.last())
    }

    @Test
    fun theHistoryOffKeepsNothingButLeavesWhatIsThere() {
        val n = note(text = "раз")
        editor.saveNote(n.copy(contentText = "два"))
        assertEquals(1, editor.noteHistory(n.id).size)
        val off = editorWith(HistoryDepth.OFF)
        off.saveNote(db.note(n.id)!!.copy(contentText = "три"))
        // Nothing new was written, and what was kept so far stays readable.
        assertEquals(listOf("раз"), off.noteHistory(n.id).map { it.content })
    }

    @Test
    fun aNoteTooBigToCopyIsLeftWithoutARecord() {
        val big = "а".repeat(HistoryDepth.MAX_SNAPSHOT_CHARS + 1)
        val n = note(text = big)
        editor.saveNote(n.copy(contentText = "маленький текст"))
        assertEquals(emptyList(), editor.noteHistory(n.id))
        // Just at the limit the state is kept after all.
        val atLimit = "б".repeat(HistoryDepth.MAX_SNAPSHOT_CHARS)
        db.upsertNote(db.note(n.id)!!.copy(contentText = atLimit))
        editor.saveNote(db.note(n.id)!!.copy(contentText = "совсем маленький"))
        assertEquals(listOf(atLimit), editor.noteHistory(n.id).map { it.content })
    }

    @Test
    fun returningRestoresTheTextTheStructureAndTheTitleAndKeepsTheStateBeforeIt() {
        val n = editor.createNote(folder, "Первое имя", NoteType.LIST, "старый текст")
        editor.saveNote(n.copy(title = "Второе имя", contentText = "новый текст", extras = """{"items":[]}"""), withExtras = true)
        val state = editor.noteHistory(n.id).single()
        now += 5_000
        assertEquals(state, editor.historyEntry(state.id))
        val back = editor.returnNoteTo(n.id, state.id)
        // The title, the text and the structure come back as they stood.
        assertEquals("Первое имя", back.title)
        assertEquals("старый текст", back.contentText)
        assertEquals(null, back.extras)
        // The return is an edit of its own, so the state before it became a record too — a return can be returned from.
        assertEquals(listOf("новый текст", "старый текст"), editor.noteHistory(n.id).map { it.content })
        assertEquals("Второе имя", editor.noteHistory(n.id).first().title)
    }

    @Test
    fun aReturnWhoseTextComesBackIdenticalKeepsTheStateItReplaces() {
        val n = note(text = "same")
        editor.saveNote(n.copy(contentText = "other"))
        // The oldest record is the state "same" that the first edit replaced.
        val oldest = editor.noteHistory(n.id).last()
        editor.saveNote(db.note(n.id)!!.copy(contentText = "same"))
        assertEquals(2, editor.noteHistory(n.id).size)

        // Coming back to that state writes the text the note already shows; without a record of its own the state
        // "other" would be the last thing a reader could return from.
        editor.returnNoteTo(n.id, oldest.id)

        assertEquals(3, editor.noteHistory(n.id).size)
        assertEquals(listOf("same", "other", "same"), editor.noteHistory(n.id).map { it.content })
    }

    @Test
    fun aRecordOfAnotherNoteCannotBeReturnedTo() {
        val a = note(text = "текст А")
        editor.saveNote(a.copy(contentText = "текст А2"))
        val b = editor.createNote(folder, "Б", NoteType.TEXT, "текст Б")
        editor.saveNote(b.copy(contentText = "текст Б2"))
        val foreign = editor.noteHistory(b.id).single()
        assertEquals(EditError.NOTE_NOT_FOUND, assertFailsWith<EditException> { editor.returnNoteTo(a.id, foreign.id) }.error)
        assertEquals("текст А2", db.note(a.id)?.contentText)
        // A record that does not exist at all fails the same way.
        assertEquals(EditError.NOTE_NOT_FOUND, assertFailsWith<EditException> { editor.returnNoteTo(a.id, "нет-такого") }.error)
    }

    @Test
    fun purgingANoteTakesItsRecordsWithIt() {
        val n = note()
        editor.saveNote(n.copy(contentText = "второй текст"))
        assertEquals(1, editor.noteHistory(n.id).size)
        editor.trashNote(n.id)
        editor.purgeNote(n.id)
        assertEquals(emptyList(), db.noteHistoryOf(n.id))
    }
}
