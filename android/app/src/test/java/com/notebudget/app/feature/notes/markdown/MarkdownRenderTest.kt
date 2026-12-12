package com.notebudget.app.feature.notes.markdown

import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownRenderTest {
    @Test
    fun `every kind of block is recognised with its source line`() {
        val text = listOf(
            "# Title", "text a", "text b", "", "- bullet", "1. first", "- [ ] todo", "- [x] done",
            "> quote", "---", "```", "code line", "```",
        ).joinToString("\n")
        val blocks = MarkdownRender.blocks(text)
        assertEquals(
            listOf(
                MdBlock.Heading(0, 1, "Title"),
                MdBlock.Paragraph(1, "text a\ntext b"), // each typed line stays a line
                MdBlock.Paragraph(3, ""), // and so does an empty line
                MdBlock.Bullet(4, "bullet", 0),
                MdBlock.Numbered(5, 1, "first", 0),
                MdBlock.Check(6, false, "todo", 0),
                MdBlock.Check(7, true, "done", 0),
                MdBlock.Quote(8, "quote"),
                MdBlock.Rule(9),
                MdBlock.Code(10, "code line"),
            ),
            blocks,
        )
    }

    @Test
    fun `plain text and an unfinished code fence never make a note unreadable`() {
        assertEquals(listOf(MdBlock.Paragraph(0, "just words")), MarkdownRender.blocks("just words"))
        assertEquals(listOf(MdBlock.Code(0, "a\nb")), MarkdownRender.blocks("```\na\nb"))
        assertTrue(MarkdownRender.blocks("").isEmpty())
        assertTrue(MarkdownRender.blocks("\n\n").isEmpty())
    }

    @Test
    fun `typed lines are shown as typed, empty lines kept, none at the ends`() {
        // The user, 2026-09-23: five lines typed in a text note were shown in View as one line.
        val blocks = MarkdownRender.blocks("\none\ntwo\nthree\n\n\nfour\nfive\n\n")
        assertEquals(
            listOf(
                MdBlock.Paragraph(1, "one\ntwo\nthree"),
                MdBlock.Paragraph(4, ""),
                MdBlock.Paragraph(5, ""),
                MdBlock.Paragraph(6, "four\nfive"),
            ),
            blocks,
        )
        assertEquals("one\ntwo\nthree", MarkdownRender.inline("one\ntwo\nthree").text)
    }

    @Test
    fun `a nested item keeps its depth and checklist boxes point at their source line`() {
        val blocks = MarkdownRender.blocks("- a\n  - [x] b")
        assertEquals(MdBlock.Bullet(0, "a", 0), blocks[0])
        assertEquals(MdBlock.Check(1, true, "b", 1), blocks[1])
    }

    private fun numbers(text: String) =
        MarkdownRender.blocks(text).filterIsInstance<MdBlock.Numbered>().map { it.number }

    @Test
    fun `a run of numbered items counts on whatever was typed`() {
        // D373: "1. 1. 1." shows 1, 2, 3; a run starts at its first typed number.
        assertEquals(listOf(1, 2, 3), numbers("1. a\n1. b\n1. c"))
        assertEquals(listOf(3, 4), numbers("3. a\n7. b"))
    }

    @Test
    fun `a blank line or a plain line at the same indent ends the numbering`() {
        assertEquals(listOf(1, 1), numbers("1. a\n\n1. b"))
        assertEquals(listOf(1, 1), numbers("1. a\ntext\n1. b"))
        // A deeper-indented line belongs to the item above and does not end the run.
        assertEquals(listOf(1, 2), numbers("1. a\n  note\n1. b"))
    }

    @Test
    fun `nested numbered levels count on their own`() {
        assertEquals(
            listOf(
                MdBlock.Numbered(0, 1, "a", 0),
                MdBlock.Numbered(1, 1, "x", 1),
                MdBlock.Numbered(2, 2, "y", 1),
                MdBlock.Numbered(3, 2, "b", 0),
                MdBlock.Numbered(4, 1, "z", 1),
            ),
            MarkdownRender.blocks("1. a\n  1. x\n  5. y\n2. b\n  1. z"),
        )
    }

    @Test
    fun `numbered lines inside a code fence are not a list`() {
        // The opening fence is a content line and ends the run, so "1. b" starts at its typed 1 again.
        assertEquals(
            listOf(
                MdBlock.Numbered(0, 1, "a", 0),
                MdBlock.Code(1, "1. not a list"),
                MdBlock.Numbered(4, 1, "b", 0),
            ),
            MarkdownRender.blocks("1. a\n```\n1. not a list\n```\n1. b"),
        )
    }

    @Test
    fun `inline styles become spans and the markers disappear`() {
        val bold = MarkdownRender.inline("a **b** c")
        assertEquals("a b c", bold.text)
        assertEquals(FontWeight.ExtraBold, bold.spanStyles.single().item.fontWeight)
        assertEquals(2 until 3, bold.spanStyles.single().start until bold.spanStyles.single().end)

        assertEquals(FontStyle.Italic, MarkdownRender.inline("*x*").spanStyles.single().item.fontStyle)
        assertEquals(TextDecoration.LineThrough, MarkdownRender.inline("~~x~~").spanStyles.single().item.textDecoration)
        val link = MarkdownRender.inline("see [docs](http://x)")
        assertEquals("see docs", link.text)
        assertEquals(TextDecoration.Underline, link.spanStyles.single().item.textDecoration)
        assertEquals("code", MarkdownRender.inline("`code`").text)
    }

    @Test
    fun `unmatched markers stay as typed`() {
        assertEquals("2 * 3 = 6 and **open", MarkdownRender.inline("2 * 3 = 6 and **open").text)
        assertTrue(MarkdownRender.inline("2 * 3 = 6").spanStyles.isEmpty())
    }
}
