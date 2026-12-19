/*
 * Tests of derivedLabel and IPoset.claimChild (design-label-claim.md).
 *
 * - `a derived label is the kind and the digest of the base and the parts` -- text checked against framedDigestHex
 * - `the same inputs give the same label and another part or base gives another label`
 * - `the framing separates part lists that join to the same text` -- ("ab") and ("a", "b")
 * - `the first claim records the parents the supplier gives` -- one supplier call
 * - `a second claim under the same base reuses the label` -- no supplier call, parents unchanged
 * - `a second claim under another base fails with the recorded and the claimed base` -- message and parents unchanged
 */
package edu.jhu.cobra.commons.graph.poset

import edu.jhu.cobra.commons.graph.framedDigestHex
import edu.jhu.cobra.commons.graph.storage.NativeStorageImpl
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals

internal class LabelClaimTest {
    private val base = Label("base")

    @Test
    fun `a derived label is the kind and the digest of the base and the parts`() {
        val digest = framedDigestHex(sequenceOf("base", "x", "y").map { it.toByteArray(Charsets.UTF_8) }, 16)

        assertEquals(Label("kind_$digest"), derivedLabel("kind", base, "x", "y"))
    }

    @Test
    fun `the same inputs give the same label and another part or base gives another label`() {
        val label = derivedLabel("kind", base, "x")

        assertEquals(label, derivedLabel("kind", base, "x"))
        assertNotEquals(label, derivedLabel("kind", base, "y"))
        assertNotEquals(label, derivedLabel("kind", Label("other"), "x"))
    }

    @Test
    fun `the framing separates part lists that join to the same text`() {
        assertNotEquals(derivedLabel("kind", base, "ab"), derivedLabel("kind", base, "a", "b"))
    }

    @Test
    fun `the first claim records the parents the supplier gives`() {
        val poset = PosetDftImpl(NativeStorageImpl())
        val label = Label("child")
        var calls = 0

        val claimed =
            poset.claimChild(label, "fork", base) {
                calls++
                mapOf("fork" to base, "caller" to Label("site"))
            }

        assertEquals(label, claimed)
        assertEquals(1, calls)
        assertEquals(mapOf("fork" to base, "caller" to Label("site")), poset.getParents(label))
    }

    @Test
    fun `a second claim under the same base reuses the label`() {
        val poset = PosetDftImpl(NativeStorageImpl())
        val label = Label("child")
        poset.claimChild(label, "fork", base) { mapOf("fork" to base) }

        val claimed = poset.claimChild(label, "fork", base) { error("the supplier is not asked for a recorded label") }

        assertEquals(label, claimed)
        assertEquals(mapOf("fork" to base), poset.getParents(label))
    }

    @Test
    fun `a second claim under another base fails with the recorded and the claimed base`() {
        val poset = PosetDftImpl(NativeStorageImpl())
        val label = Label("child")
        poset.claimChild(label, "fork", base) { mapOf("fork" to base) }

        val failure =
            assertFailsWith<IllegalStateException> {
                poset.claimChild(label, "fork", Label("other")) { mapOf("fork" to Label("other")) }
            }

        assertEquals("Label child is recorded under fork base, not under other", failure.message)
        assertEquals(mapOf("fork" to base), poset.getParents(label))
    }
}
