/**
 * Retention through committed roots uses the existing selector and typed-reference closure.
 * - `retirement selects fixed content at held base and published roots`: preserves required content and its codec cost.
 * - `retirement follows a payload reference into a committed source`:
 *   a reference can reach required content indirectly.
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.storage.ReferenceEnumerationFixture.Companion.FIXED
import edu.jhu.cobra.commons.graph.storage.ReferenceEnumerationFixture.Companion.REFERENCE
import edu.jhu.cobra.commons.graph.storage.ReferenceEnumerationFixture.Companion.refs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

internal class RetainedRootsTest {
    private val counted = CountingStorage(createGraphStorage())
    private val view = InterpretationStorage(counted, ::graphWriteMerge)
    private val references = ReferenceEnumerationFixture()

    @Test
    fun `retirement selects fixed content at held base and published roots`() {
        listOf("held", "base", "published").forEach { sourceKind ->
            RetainedRootsTest().verifyRetirementSelectsFixedContentAtHeldBaseAndPublishedRoots(sourceKind)
        }
    }

    private fun verifyRetirementSelectsFixedContentAtHeldBaseAndPublishedRoots(sourceKind: String) {
        val allocator = if (sourceKind == "base") null else view.openBuffer(references)
        val root = view.addNode(emptyMap())
        allocator?.hold()
        if (sourceKind == "published") view.publish(listOf(checkNotNull(allocator)))
        val writer = view.openBuffer(references)
        val target = view.addNode(emptyMap())
        val edge = view.addEdge(root, target, FIXED, emptyMap())
        writer.hold()
        val mutations = counted.mutations

        view.retire(listOf(writer), listOf(root))

        assertTrue(view.containsNode(target), "$sourceKind root lost its selected allocation")
        assertTrue(view.supplied.containsEdge(edge).value, "$sourceKind root lost its selected edge")
        assertEquals(listOf(0, 0, 2, 2, 0), codecCost(), "$sourceKind retirement codec work")
        assertEquals(mutations, counted.mutations, "retirement writes no underlying record")
    }

    @Test
    fun `retirement follows a payload reference into a committed source`() {
        val committed = view.addNode(emptyMap())
        val writer = view.openBuffer(references)
        val root = view.addNode(mapOf(REFERENCE to refs(committed)))
        val target = view.addNode(emptyMap())
        val edge = view.addEdge(committed, target, FIXED, emptyMap())
        writer.hold()

        view.retire(listOf(writer), listOf(root))

        assertTrue(view.containsNode(target), "the typed payload reference lost its required allocation")
        assertTrue(view.supplied.containsEdge(edge).value, "the typed payload reference lost its required edge")
        assertEquals(listOf(2, 0, 2, 2, 2), codecCost())
    }

    private fun codecCost(): List<Int> = listOf(
        references.propertyCalls, references.metaCalls, references.tagCalls, references.fixedCalls, references.emitted,
    )
}
