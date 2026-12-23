/** Indexed retirement preserves the original writes, not just their visibility projections.
 * - `overwritten and null payload memberships stop retaining an allocation`: remove only changed-key membership.
 * - `hidden stored node edits retain their named allocations`: original payload roots survive holding.
 * - `selectors enumerate outside allocations in original write order`: deterministic whole-set enumeration.
 * - `indexed roots denote the explicit mathematical union`: representation preserves exact root IDs.
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

internal class RetirementIndexTest {
    @Test
    fun `overwritten and null payload memberships stop retaining an allocation`() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val codec = ReferenceEnumerationFixture()
        val target = view.openBuffer(codec)
        val first = view.addNode(emptyMap())
        val second = view.addNode(emptyMap())
        target.hold()
        val other = view.openBuffer(codec)
        val naming = view.addNode(mapOf("ref" to ReferenceEnumerationFixture.refs(first)))
        view.atomic { view.setNodeProperties(naming, mapOf("ref" to ReferenceEnumerationFixture.refs(second))) }
        view.atomic { view.setNodeProperties(naming, mapOf("ref" to null)) }
        view.setMeta("meta_ref", ReferenceEnumerationFixture.refs(first))
        view.setMeta("meta_ref", null)
        other.hold()
        assertEquals(emptySet(), view.retainedNames(listOf(target)))
        view.retire(listOf(target), view.retirementRoots(listOf(target), emptyList()))
        assertFalse(view.containsNode(first))
        assertFalse(view.containsNode(second))
        other.discard()
    }

    @Test
    fun `hidden stored node edits retain their named allocations`() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val stored = view.addNode(emptyMap())
        val codec = ReferenceEnumerationFixture()
        val target = view.openBuffer(codec)
        val wanted = view.addNode(emptyMap())
        val dead = view.addNode(emptyMap())
        target.hold()
        val other = view.openBuffer(codec)
        view.atomic { view.setNodeProperties(stored, mapOf("ref" to ReferenceEnumerationFixture.refs(wanted))) }
        other.hold()
        assertEquals(null, view.getNodeProperty(stored, "ref"))
        view.retire(listOf(target), view.retirementRoots(listOf(target), emptyList()))
        assertTrue(view.containsNode(wanted))
        assertFalse(view.containsNode(dead))
        other.discard()
        target.discard()
    }

    @Test
    fun `selectors enumerate outside allocations in original write order`() {
        repeat(8) {
            val orders = mutableListOf<List<Int>>()
            val codec = ReferenceEnumerationFixture(selector = { _, retained ->
                orders += retained.toList()
                false
            })
            val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
            val outside = view.openBuffer(codec)
            val first = view.addNode(emptyMap())
            val second = view.addNode(emptyMap())
            outside.hold()
            val target = view.openBuffer(codec)
            view.addNode(emptyMap())
            target.hold()
            view.retire(listOf(target), view.retirementRoots(listOf(target), emptyList()))
            assertEquals(listOf(listOf(first, second)), orders)
            outside.discard()
        }
    }

    @Test
    fun `indexed roots denote the explicit mathematical union`() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val first = view.addNode(emptyMap())
        val second = view.addNode(emptyMap())
        val codec = ReferenceEnumerationFixture()
        val target = view.openBuffer(codec)
        view.addNode(emptyMap())
        target.hold()
        val other = view.openBuffer(codec)
        view.addNode(mapOf("ref" to ReferenceEnumerationFixture.refs(first)))
        other.hold()
        val expected = (listOf(second) + view.retainedNames(listOf(target))).toSet()
        val roots = view.retirementRoots(listOf(target), listOf(second))
        assertEquals(expected, roots.toSet())
        view.retire(listOf(target), roots)
        other.discard()
    }
}
