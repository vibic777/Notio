package com.notio.desktop

import com.notio.shared.data.AppPaths
import com.notio.shared.domain.HistoryEntry
import com.notio.shared.domain.Note
import com.notio.shared.domain.NoteType
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/**
 * The way back to a state of a note as the desktop's own parts use it (D167, Android D376): the states the window is offered,
 * what a return hands to the editor whose buffer still shows the replaced state, and the preview of a line there.
 */
class NoteHistoryReturnTest {
    @Test
    fun aReturnHandsTheEditorTheStateItCameBackTo() = runBlocking {
        val home = Files.createTempDirectory("notio-history-return").toFile()
        val controller = NotioController(AppPaths(home))
        try {
            val id = openATextNote(controller)
            val note = controller.state.value.detail!!.note
            val first = note.contentText.orEmpty()
            controller.saveNoteText(id, note.title, "the second text")
            withTimeout(5_000) { while (controller.state.value.detail?.note?.contentText != "the second text") delay(10) }
            val kept = controller.noteHistory(id)
            assertEquals(listOf(first), kept.map { it.content.orEmpty() })
            assertEquals(note.title, kept.first().title)
            assertEquals(id, kept.first().noteId)
            var shown: Note? = null
            controller.returnNoteTo(id, kept.first().id) { shown = it }
            withTimeout(5_000) { while (shown == null) delay(10) }
            assertEquals(first, shown!!.contentText)
            withTimeout(5_000) { while (controller.state.value.detail?.note?.contentText != first) delay(10) }
            // The state the return replaced is kept as a record too, so a return can be returned from.
            assertEquals(listOf("the second text", first), controller.noteHistory(id).map { it.content.orEmpty() })
        } finally {
            controller.close()
            home.deleteRecursively()
        }
    }

    @Test
    fun aStateIsShownAsTwoOfItsLines() {
        assertEquals("- milk\n- bread", preview("- milk\n\n- bread\n- jam"))
        assertEquals("", preview(null))
        assertEquals(160, preview("x".repeat(400)).length)
    }

    private fun preview(content: String?) = historyPreview(HistoryEntry("e", "n", 0, "t", content, null))

    private suspend fun openATextNote(controller: NotioController): String {
        var loaded = false
        controller.loadDemo { it.getOrThrow(); loaded = true }
        withTimeout(20_000) { while (!loaded) delay(20) }
        controller.selectFolder("demo-work")
        withTimeout(10_000) { while (controller.state.value.notes.none { it.type == NoteType.TEXT }) delay(20) }
        val id = controller.state.value.notes.first { it.type == NoteType.TEXT }.id
        controller.openNote(id)
        withTimeout(5_000) { while (controller.state.value.detail?.note?.id != id) delay(10) }
        return id
    }
}
