/*
 * Tests of LabelPathIndex (design-label-path-index.md).
 *
 * - `adding pairs supports pathOf and enteredOf lookups and updates isEmpty`
 * - `enteredOf returns entered labels in insertion order`
 * - `absent entered label returns null and absent path returns empty set`
 * - `re-adding the same pair keeps one entry and preserves insertion order`
 * - `re-adding an entered label under another path moves it from the earlier path`
 * - `clear empties both directions and restores isEmpty`
 */
package edu.jhu.cobra.commons.graph.poset

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal class LabelPathIndexTest {
    private val pathA = Label("pathA")
    private val pathB = Label("pathB")
    private val entered1 = Label("entered1")
    private val entered2 = Label("entered2")
    private val entered3 = Label("entered3")

    @Test
    fun `adding pairs supports pathOf and enteredOf lookups and updates isEmpty`() {
        val index = LabelPathIndex()
        assertTrue(index.isEmpty())

        index.add(entered1, pathA)
        index.add(entered2, pathB)

        assertFalse(index.isEmpty())
        assertEquals(pathA, index.pathOf(entered1))
        assertEquals(pathB, index.pathOf(entered2))
        assertEquals(setOf(entered1), index.enteredOf(pathA))
        assertEquals(setOf(entered2), index.enteredOf(pathB))
    }

    @Test
    fun `enteredOf returns entered labels in insertion order`() {
        val index = LabelPathIndex()
        index.add(entered3, pathA)
        index.add(entered1, pathA)
        index.add(entered2, pathA)

        assertEquals(listOf(entered3, entered1, entered2), index.enteredOf(pathA).toList())
    }

    @Test
    fun `absent entered label returns null and absent path returns empty set`() {
        val index = LabelPathIndex()
        index.add(entered1, pathA)

        assertNull(index.pathOf(entered2))
        assertTrue(index.enteredOf(pathB).isEmpty())
    }

    @Test
    fun `re-adding the same pair keeps one entry and preserves insertion order`() {
        val index = LabelPathIndex()
        index.add(entered1, pathA)
        index.add(entered2, pathA)
        index.add(entered1, pathA)

        assertEquals(pathA, index.pathOf(entered1))
        assertEquals(listOf(entered1, entered2), index.enteredOf(pathA).toList())
    }

    @Test
    fun `re-adding an entered label under another path moves it from the earlier path`() {
        val index = LabelPathIndex()
        index.add(entered1, pathA)
        index.add(entered2, pathA)
        index.add(entered1, pathB)

        assertEquals(pathB, index.pathOf(entered1))
        assertEquals(listOf(entered2), index.enteredOf(pathA).toList())
        assertEquals(listOf(entered1), index.enteredOf(pathB).toList())
    }

    @Test
    fun `clear empties both directions and restores isEmpty`() {
        val index = LabelPathIndex()
        index.add(entered1, pathA)
        index.add(entered2, pathB)

        index.clear()

        assertTrue(index.isEmpty())
        assertNull(index.pathOf(entered1))
        assertNull(index.pathOf(entered2))
        assertTrue(index.enteredOf(pathA).isEmpty())
        assertTrue(index.enteredOf(pathB).isEmpty())
    }
}
