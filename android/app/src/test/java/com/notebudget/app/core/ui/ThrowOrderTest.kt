package com.notebudget.app.core.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** Where a throw to the edge of a list lands (D374). */
class ThrowOrderTest {
    private val all: (String, String) -> Boolean = { _, _ -> true }

    @Test
    fun `a middle item goes to either edge in one throw`() {
        assertEquals(listOf("c", "a", "b", "d"), throwOrder(listOf("a", "b", "c", "d"), "c", toStart = true, all))
        assertEquals(listOf("a", "c", "d", "b"), throwOrder(listOf("a", "b", "c", "d"), "b", toStart = false, all))
        assertEquals(listOf("d", "a", "b", "c"), throwOrder(listOf("a", "b", "c", "d"), "d", toStart = true, all))
    }

    @Test
    fun `an item already on the edge stays, and the same list comes back`() {
        val ids = listOf("a", "b", "c")
        assertSame(ids, throwOrder(ids, "a", toStart = true, all))
        assertSame(ids, throwOrder(ids, "c", toStart = false, all))
        // Both arrows of a middle item still move it.
        assertEquals(listOf("b", "a", "c"), throwOrder(ids, "b", toStart = true, all))
        assertEquals(listOf("a", "c", "b"), throwOrder(ids, "b", toStart = false, all))
    }

    @Test
    fun `a neighbour that may not be passed stops the throw where it stands`() {
        // "d" may not pass "b": it swaps past "c" and stops right under "b".
        val noPassB: (String, String) -> Boolean = { dragged, over -> !(dragged == "d" && over == "b") }
        assertEquals(listOf("a", "b", "d", "c"), throwOrder(listOf("a", "b", "c", "d"), "d", toStart = true, noPassB))
        // The pin binds the dragged item, not the edge: "b" still reaches the very top.
        assertEquals(listOf("b", "a", "c", "d"), throwOrder(listOf("a", "b", "c", "d"), "b", toStart = true, all))
        // "a" cannot go lower than "b" either: its only neighbour may not be passed, so it stays.
        val ids2 = listOf("a", "b", "c", "d")
        val noPassBUp: (String, String) -> Boolean = { dragged, over -> !(dragged == "a" && over == "b") }
        assertSame(ids2, throwOrder(ids2, "a", toStart = false, noPassBUp))
    }

    @Test
    fun `empty and single lists and unknown keys change nothing`() {
        assertSame(emptyList<String>(), throwOrder(emptyList(), "x", toStart = true, all))
        val single = listOf("a")
        assertSame(single, throwOrder(single, "a", toStart = false, all))
        val ids = listOf("a", "b")
        assertSame(ids, throwOrder(ids, "zzz", toStart = true, all))
    }
}
