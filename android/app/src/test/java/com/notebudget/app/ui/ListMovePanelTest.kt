package com.notebudget.app.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.performClick
import com.notebudget.app.domain.model.ListDocument
import com.notebudget.app.domain.model.ListEntry
import com.notebudget.app.domain.model.ScheduleDocument
import com.notebudget.app.domain.model.ScheduleEntry
import com.notebudget.app.feature.notes.list.ListController
import com.notebudget.app.feature.notes.list.ListEditor
import com.notebudget.app.feature.notes.list.ListView
import com.notebudget.app.feature.notes.schedule.ScheduleNote
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The move panel of list and schedule rows (D374) with real taps: an arrow throws its row to the edge of the
 * list in one commit; the arrow of the edge the row already sits on, and the whole panel of a sorted list,
 * stay greyed and still.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ListMovePanelTest {

    @get:Rule
    val rule = createComposeRule()

    private fun listController(doc: ListDocument): Pair<ListController, () -> List<String>> {
        val state = mutableStateOf(doc)
        val controller = ListController(state, emptyList(), { it }, { state.value = it })
        return controller to { state.value.entries.map { it.text } }
    }

    @Test
    fun aListItemThrownToTheBottomLandsLast() {
        val (controller, texts) = listController(
            ListDocument(entries = listOf(
                ListEntry(id = "a", text = "Alpha"),
                ListEntry(id = "b", text = "Beta"),
                ListEntry(id = "c", text = "Gamma"),
            )),
        )
        rule.setContent { MaterialTheme { ListView(controller, Modifier.fillMaxSize()) } }
        rule.waitForIdle()
        val bottoms = rule.onAllNodesWithContentDescription("Move to the bottom")
        bottoms.assertCountEquals(3)
        bottoms[1].performClick()
        rule.waitForIdle()
        assertEquals(listOf("Alpha", "Gamma", "Beta"), texts())
    }

    @Test
    fun aListItemThrownToTheTopLandsFirst() {
        val (controller, texts) = listController(
            ListDocument(entries = listOf(
                ListEntry(id = "a", text = "Alpha"),
                ListEntry(id = "b", text = "Beta"),
                ListEntry(id = "c", text = "Gamma"),
            )),
        )
        rule.setContent { MaterialTheme { ListView(controller, Modifier.fillMaxSize()) } }
        rule.waitForIdle()
        rule.onAllNodesWithContentDescription("Move to the top")[2].performClick()
        rule.waitForIdle()
        assertEquals(listOf("Gamma", "Alpha", "Beta"), texts())
    }

    @Test
    fun theArrowsOfTheEdgesTheItemAlreadySitsOnAreGreyed() {
        val (controller, _) = listController(
            ListDocument(entries = listOf(
                ListEntry(id = "a", text = "Alpha"),
                ListEntry(id = "b", text = "Beta"),
                ListEntry(id = "c", text = "Gamma"),
            )),
        )
        rule.setContent { MaterialTheme { ListView(controller, Modifier.fillMaxSize()) } }
        rule.waitForIdle()
        val tops = rule.onAllNodesWithContentDescription("Move to the top")
        val bottoms = rule.onAllNodesWithContentDescription("Move to the bottom")
        tops.assertCountEquals(3)
        bottoms.assertCountEquals(3)
        // Alpha is first: its top arrow is greyed, its bottom one is not; Gamma the other way round.
        tops[0].assertIsDisabled()
        bottoms[0].assertIsEnabled()
        tops[1].assertIsEnabled()
        bottoms[1].assertIsEnabled()
        tops[2].assertIsEnabled()
        bottoms[2].assertIsDisabled()
    }

    @Test
    fun aSortedListKeepsThePanelGreyedAndStill() {
        // The manual order is not the name order, so a throw that wrongly fired would reorder the rows.
        val (controller, texts) = listController(
            ListDocument(
                entries = listOf(
                    ListEntry(id = "c", text = "Charlie"),
                    ListEntry(id = "a", text = "Alpha"),
                    ListEntry(id = "b", text = "Beta"),
                ),
                sort = "NAME",
            ),
        )
        rule.setContent { MaterialTheme { ListView(controller, Modifier.fillMaxSize()) } }
        rule.waitForIdle()
        // No grip is announced while the order is not manual, and the arrows stay still.
        rule.onAllNodesWithContentDescription("Drag to move").assertCountEquals(0)
        val tops = rule.onAllNodesWithContentDescription("Move to the top")
        tops.assertCountEquals(3)
        tops[1].assertIsDisabled()
        tops[1].performClick()
        rule.waitForIdle()
        assertEquals(listOf("Charlie", "Alpha", "Beta"), texts())
    }

    @Test
    fun theSameThrowsWorkInTheListEditor() {
        val (controller, texts) = listController(
            ListDocument(entries = listOf(
                ListEntry(id = "a", text = "Alpha"),
                ListEntry(id = "b", text = "Beta"),
                ListEntry(id = "c", text = "Gamma"),
            )),
        )
        rule.setContent { MaterialTheme { ListEditor(controller, Modifier.fillMaxSize()) } }
        rule.waitForIdle()
        rule.onAllNodesWithContentDescription("Move to the bottom")[0].performClick()
        rule.waitForIdle()
        assertEquals(listOf("Beta", "Gamma", "Alpha"), texts())
    }

    @Test
    fun aScheduleItemThrownToTheTopLandsFirst() {
        val doc = ScheduleDocument(entries = listOf(
            ScheduleEntry(id = "a", text = "Wake up", minutes = 7 * 60),
            ScheduleEntry(id = "b", text = "Work", minutes = 9 * 60),
            ScheduleEntry(id = "c", text = "Home", minutes = 18 * 60),
        ))
        var content by mutableStateOf("")
        var extras by mutableStateOf<String?>(doc.encode())
        rule.setContent {
            MaterialTheme {
                ScheduleNote(content, extras, { c, e -> content = c; extras = e }, Modifier.fillMaxSize())
            }
        }
        rule.waitForIdle()
        val tops = rule.onAllNodesWithContentDescription("Move to the top")
        tops.assertCountEquals(3)
        tops[2].performClick()
        rule.waitForIdle()
        assertEquals(listOf("c", "a", "b"), ScheduleDocument.parse(extras).entries.map { it.id })
    }

    @Test
    fun aScheduleItemThrownToTheBottomLandsLast() {
        val doc = ScheduleDocument(entries = listOf(
            ScheduleEntry(id = "a", text = "Wake up", minutes = 7 * 60),
            ScheduleEntry(id = "b", text = "Work", minutes = 9 * 60),
            ScheduleEntry(id = "c", text = "Home", minutes = 18 * 60),
        ))
        var content by mutableStateOf("")
        var extras by mutableStateOf<String?>(doc.encode())
        rule.setContent {
            MaterialTheme {
                ScheduleNote(content, extras, { c, e -> content = c; extras = e }, Modifier.fillMaxSize())
            }
        }
        rule.waitForIdle()
        rule.onAllNodesWithContentDescription("Move to the bottom")[0].performClick()
        rule.waitForIdle()
        assertEquals(listOf("b", "c", "a"), ScheduleDocument.parse(extras).entries.map { it.id })
    }
}

/** The node, or the button around it, carries [SemanticsProperties.Disabled]: the arrow of an edge is greyed (D374). */
private fun SemanticsNodeInteraction.assertIsDisabled() {
    var node = fetchSemanticsNode()
    while (true) {
        if (node.config.contains(SemanticsProperties.Disabled)) return
        node = node.parent ?: throw AssertionError("no disabled ancestor of $node")
    }
}

private fun SemanticsNodeInteraction.assertIsEnabled() {
    var node = fetchSemanticsNode()
    while (true) {
        if (node.config.contains(SemanticsProperties.Disabled)) throw AssertionError("$node is disabled")
        node = node.parent ?: return
    }
}
