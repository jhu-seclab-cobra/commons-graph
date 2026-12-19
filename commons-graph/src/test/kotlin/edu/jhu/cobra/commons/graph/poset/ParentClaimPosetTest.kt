/*
 * Tests of ParentClaimPoset (design-parent-claim.md).
 *
 * - `a label with no parents takes the first parents` -- one write to the base
 * - `a repeat of the recorded parents writes nothing`
 * - `other parents for a recorded label fail and leave the recorded parents`
 * - `reads forward to the base` -- parents, ancestors, comparison, labels and identity
 */
package edu.jhu.cobra.commons.graph.poset

import edu.jhu.cobra.commons.graph.storage.NativeStorageImpl
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull

internal class ParentClaimPosetTest {
    private val root = Label("root")
    private val child = Label("child")

    /** Counts the writes that reach the base. */
    private class CountingPoset(
        private val inner: IPoset,
    ) : IPoset by inner {
        var writes = 0

        override fun setParents(
            label: Label,
            parents: Map<String, Label>,
        ) {
            writes++
            inner.setParents(label, parents)
        }
    }

    private val base = CountingPoset(PosetDftImpl(NativeStorageImpl()))
    private val view = ParentClaimPoset(base)

    @Test
    fun `a label with no parents takes the first parents`() {
        view.setParents(child, mapOf("fork" to root))

        assertEquals(mapOf("fork" to root), base.getParents(child))
        assertEquals(1, base.writes)
    }

    @Test
    fun `a repeat of the recorded parents writes nothing`() {
        view.setParents(child, mapOf("fork" to root))
        view.setParents(child, mapOf("fork" to root))

        assertEquals(1, base.writes)
    }

    @Test
    fun `other parents for a recorded label fail and leave the recorded parents`() {
        view.setParents(child, mapOf("fork" to root))

        assertFailsWith<IllegalStateException> { view.setParents(child, mapOf("fork" to Label("other"))) }
        assertEquals(mapOf("fork" to root), base.getParents(child))
        assertEquals(1, base.writes)
    }

    @Test
    fun `reads forward to the base`() {
        base.setParents(child, mapOf("fork" to root))

        assertEquals(mapOf("fork" to root), view.getParents(child))
        assertEquals(base.getAncestors(child).toList(), view.getAncestors(child).toList())
        assertEquals(base.compare(root, child), view.compare(root, child))
        assertEquals(base.allLabels, view.allLabels)
        assertNotNull(view.resolveLabelId(child))
        assertEquals(base.resolveLabelId(child), view.resolveLabelId(child))
    }
}
