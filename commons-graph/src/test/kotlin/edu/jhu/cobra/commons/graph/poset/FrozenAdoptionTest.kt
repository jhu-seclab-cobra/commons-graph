/*
 * Frozen row adoption.
 * - frozen label alone writes the cut parent once: both own counts qualify and the active row takes precedence.
 * - current parent needs no write: an existing latest count prevents publication.
 * - matching chains record each writer once: recording continues after a gain and ignores other counts.
 */
package edu.jhu.cobra.commons.graph.poset

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

internal class FrozenAdoptionTest {
    private val child = Label("child")
    private val parent = Label("parent")
    private val log = object : LabelCollapseLog {
        override fun count(label: Label): Int = 2

        override fun parent(label: Label): Label? = null

        override fun link(label: Label, k: Int): Int? = null
    }
    private val frozen = LabelHistory<String>(own = mapOf(child to LabelOwnEntry(0, 2)))

    @Test
    fun `frozen label alone writes the cut parent once`() {
        val writes = mutableListOf<LabelHistory<String>>()
        val active = LabelHistory<String>(cuts = setOf(parent))
        fun adopt(entries: LabelHistory<String>): Boolean = frozen.adoptFrozen(
            entries, log, child, parent, count = 2,
            write = { writes += it }, originChains = { emptyList() }, writerOf = { it }, record = { fail() },
        )

        assertTrue(adopt(active))
        assertFalse(adopt(LabelHistory(own = mapOf(child to LabelOwnEntry(2, null)))))
        assertEquals(LabelHistory(own = mapOf(parent to LabelOwnEntry(2, 2))), writes.single())
    }

    @Test
    fun `current parent needs no write`() {
        val active = LabelHistory<String>().write(log, parent)
        val changed = frozen.adoptFrozen(
            active, log, child, parent, count = 2,
            write = { fail() }, originChains = { emptyList() }, writerOf = { it }, record = { fail() },
        )
        assertFalse(changed)
    }

    @Test
    fun `matching chains record each writer once`() {
        val recorded = mutableListOf<String>()
        var reads = 0
        val matches = listOf("b" to (child to 2), "x" to (child to 1), "a" to (child to 2), "b" to (child to 2))
        val changed = frozen.adoptFrozen(
            frozen, log, child, parent, count = 2,
            write = { fail() },
            originChains = {
                reads++
                matches
            },
            writerOf = { it },
            record = { recorded.add(it) },
        )
        assertTrue(changed)
        assertEquals(1, reads)
        assertEquals(listOf("b", "a"), recorded)
    }
}
