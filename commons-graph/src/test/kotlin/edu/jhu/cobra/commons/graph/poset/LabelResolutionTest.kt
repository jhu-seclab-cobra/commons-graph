/*
 * - `stored label` returns the stored ID after one lookup.
 * - `unstored bounds` leave both structural bounds without rows.
 * - `missing ordinary label` reports the label text.
 */
package edu.jhu.cobra.commons.graph.poset

import edu.jhu.cobra.commons.graph.storage.NativeStorageImpl
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

internal class LabelResolutionTest {
    private val poset = PosetDftImpl(NativeStorageImpl())

    @Test
    fun `stored label`() {
        val child = Label("child")
        poset.setParents(child, mapOf("up" to Label("root")))
        val expected = assertNotNull(poset.resolveLabelId(child))
        var calls = 0
        val counted =
            object : IPoset by poset {
                override fun resolveLabelId(label: Label): Int? {
                    calls++
                    return poset.resolveLabelId(label)
                }
            }

        assertEquals(expected, counted.resolveLabelIdOrBound(child))
        assertEquals(1, calls)
    }

    @Test
    fun `unstored bounds`() {
        for (bound in listOf(Label.INFIMUM, Label.SUPREMUM)) {
            assertNull(poset.resolveLabelIdOrBound(bound))
            assertNull(poset.resolveLabelId(bound))
        }
    }

    @Test
    fun `missing ordinary label`() {
        val failure = assertFailsWith<IllegalStateException> { poset.resolveLabelIdOrBound(Label("absent")) }
        assertEquals("Missing poset label absent", failure.message)
    }
}
