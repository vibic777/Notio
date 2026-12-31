package com.notio.desktop

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import com.notio.shared.domain.ListDocument
import com.notio.shared.domain.ListEntry
import com.notio.shared.domain.ScheduleDocument
import com.notio.shared.domain.ScheduleEntry
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The move panel of list and schedule rows (D374, Android's `ListMovePanelTest`) with real clicks: an
 * arrow throws its row to the edge of the list in one commit; the arrow of the edge the row already sits
 * on, and the whole panel of a sorted list, stay greyed and still. The texts are the English ones.
 */
@OptIn(ExperimentalTestApi::class)
class ListMovePanelTest {

    private fun listController(doc: ListDocument): Pair<ListController, () -> List<String>> {
        val state = mutableStateOf(doc)
        val controller = ListController(state, emptyList(), { it }, { state.value = it })
        return controller to { state.value.entries.map { it.text } }
    }

    @Test
    fun aListItemThrownToTheBottomLandsLast() = runComposeUiTest {
        val (controller, texts) = listController(
            ListDocument(entries = listOf(
                ListEntry(id = "a", text = "Alpha"),
                ListEntry(id = "b", text = "Beta"),
                ListEntry(id = "c", text = "Gamma"),
            )),
        )
        setContent {
            CompositionLocalProvider(LocalRes provides AndroidRes.forLanguage("en")) {
                MaterialTheme { ListView(controller, Modifier.fillMaxSize()) }
            }
        }
        waitForIdle()
        val bottoms = onAllNodesWithContentDescription("Move to the bottom")
        bottoms.assertCountEquals(3)
        bottoms[1].performClick()
        waitForIdle()
        assertEquals(listOf("Alpha", "Gamma", "Beta"), texts())
    }

    @Test
    fun aListItemThrownToTheTopLandsFirst() = runComposeUiTest {
        val (controller, texts) = listController(
            ListDocument(entries = listOf(
                ListEntry(id = "a", text = "Alpha"),
                ListEntry(id = "b", text = "Beta"),
                ListEntry(id = "c", text = "Gamma"),
            )),
        )
        setContent {
            CompositionLocalProvider(LocalRes provides AndroidRes.forLanguage("en")) {
                MaterialTheme { ListView(controller, Modifier.fillMaxSize()) }
            }
        }
        waitForIdle()
        onAllNodesWithContentDescription("Move to the top")[2].performClick()
        waitForIdle()
        assertEquals(listOf("Gamma", "Alpha", "Beta"), texts())
    }

    @Test
    fun theArrowsOfTheEdgesTheItemAlreadySitsOnAreGreyed() = runComposeUiTest {
        val (controller, _) = listController(
            ListDocument(entries = listOf(
                ListEntry(id = "a", text = "Alpha"),
                ListEntry(id = "b", text = "Beta"),
                ListEntry(id = "c", text = "Gamma"),
            )),
        )
        setContent {
            CompositionLocalProvider(LocalRes provides AndroidRes.forLanguage("en")) {
                MaterialTheme { ListView(controller, Modifier.fillMaxSize()) }
            }
        }
        waitForIdle()
        val tops = onAllNodesWithContentDescription("Move to the top")
        val bottoms = onAllNodesWithContentDescription("Move to the bottom")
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
    fun aSortedListKeepsThePanelGreyedAndStill() = runComposeUiTest {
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
        setContent {
            CompositionLocalProvider(LocalRes provides AndroidRes.forLanguage("en")) {
                MaterialTheme { ListView(controller, Modifier.fillMaxSize()) }
            }
        }
        waitForIdle()
        // No grip is announced while the order is not manual, and the arrows stay still.
        onAllNodesWithContentDescription("Drag to move").assertCountEquals(0)
        val tops = onAllNodesWithContentDescription("Move to the top")
        tops.assertCountEquals(3)
        tops[1].assertIsDisabled()
        tops[1].performClick()
        waitForIdle()
        assertEquals(listOf("Charlie", "Alpha", "Beta"), texts())
    }

    @Test
    fun theSameThrowsWorkInTheListEditor() = runComposeUiTest {
        val (controller, texts) = listController(
            ListDocument(entries = listOf(
                ListEntry(id = "a", text = "Alpha"),
                ListEntry(id = "b", text = "Beta"),
                ListEntry(id = "c", text = "Gamma"),
            )),
        )
        setContent {
            CompositionLocalProvider(LocalRes provides AndroidRes.forLanguage("en")) {
                MaterialTheme { ListEditor(controller, Modifier.fillMaxSize()) }
            }
        }
        waitForIdle()
        onAllNodesWithContentDescription("Move to the bottom")[0].performClick()
        waitForIdle()
        assertEquals(listOf("Beta", "Gamma", "Alpha"), texts())
    }

    @Test
    fun aScheduleItemThrownToTheTopLandsFirst() = runComposeUiTest {
        val doc = ScheduleDocument(entries = listOf(
            ScheduleEntry(id = "a", text = "Wake up", minutes = 7 * 60),
            ScheduleEntry(id = "b", text = "Work", minutes = 9 * 60),
            ScheduleEntry(id = "c", text = "Home", minutes = 18 * 60),
        ))
        var content by mutableStateOf("")
        var extras by mutableStateOf<String?>(doc.encode())
        setContent {
            CompositionLocalProvider(LocalRes provides AndroidRes.forLanguage("en")) {
                MaterialTheme {
                    ScheduleNote(content, extras, { c, e -> content = c; extras = e }, editing = false, modifier = Modifier.fillMaxSize())
                }
            }
        }
        waitForIdle()
        val tops = onAllNodesWithContentDescription("Move to the top")
        tops.assertCountEquals(3)
        tops[2].performClick()
        waitForIdle()
        assertEquals(listOf("c", "a", "b"), ScheduleDocument.parse(extras).entries.map { it.id })
    }

    @Test
    fun aScheduleItemThrownToTheBottomLandsLast() = runComposeUiTest {
        val doc = ScheduleDocument(entries = listOf(
            ScheduleEntry(id = "a", text = "Wake up", minutes = 7 * 60),
            ScheduleEntry(id = "b", text = "Work", minutes = 9 * 60),
            ScheduleEntry(id = "c", text = "Home", minutes = 18 * 60),
        ))
        var content by mutableStateOf("")
        var extras by mutableStateOf<String?>(doc.encode())
        setContent {
            CompositionLocalProvider(LocalRes provides AndroidRes.forLanguage("en")) {
                MaterialTheme {
                    ScheduleNote(content, extras, { c, e -> content = c; extras = e }, editing = false, modifier = Modifier.fillMaxSize())
                }
            }
        }
        waitForIdle()
        onAllNodesWithContentDescription("Move to the bottom")[0].performClick()
        waitForIdle()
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
