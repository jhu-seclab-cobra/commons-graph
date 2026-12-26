/*
 * Tests of the row ownership test (design-row-ownership.md).
 *
 * - `an interpretation decorator may count registered reads` -- two content access objects on one view
 * - `a node from a decorator shares the registered storage` -- acquire and claim in the underlying graph
 * - `a row of a delegate in the storage chain is held` -- the node uses the delegate of the graph's storage
 * - `a row of a storage outside the chain is refused` -- another storage, role test skipped
 * - `a deleted row is refused` -- the row no longer exists, role test skipped
 * - `a row with another ID is refused` -- the row carries another ID, role test skipped
 * - `a claimed node is held and the role test runs once on its row` -- claim and role order
 * - `a node claimed at another row is refused` -- the graph has the ID at a different row
 * - `an unclaimed node is held only without requireClaim` -- both claim modes
 * - `a false role test refuses a held row` -- the role result decides last
 */
package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.graph.AbcMultipleGraph.Companion.PROP_NODE_ID
import edu.jhu.cobra.commons.graph.GraphFixtures.TestMultipleGraph
import edu.jhu.cobra.commons.graph.GraphFixtures.TestNode
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.storage.ContentAccess
import edu.jhu.cobra.commons.graph.storage.ContentStorage
import edu.jhu.cobra.commons.graph.storage.InterpretationStorage
import edu.jhu.cobra.commons.graph.storage.LayeredContentStorage
import edu.jhu.cobra.commons.graph.storage.StorageDelegate
import edu.jhu.cobra.commons.graph.storage.createGraphStorage
import edu.jhu.cobra.commons.graph.storage.graphWriteMerge
import edu.jhu.cobra.commons.value.StrVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

internal class RowOwnershipTest {
    private class Wrapper(
        real: LayeredContentStorage,
    ) : LayeredContentStorage by real,
        StorageDelegate {
        override val delegate: ContentStorage = real
    }

    private val real = createGraphStorage()
    private val source = TestMultipleGraph(real, "source")
    private val receiver = TestMultipleGraph(real, "receiver")
    private val probed = ArrayList<Int>()

    private fun TestMultipleGraph.holds(
        node: AbcNode,
        requireClaim: Boolean,
        role: Boolean = true,
    ) = holdsRow(node, requireClaim) { row ->
        probed += row
        role
    }

    @Test
    fun `a node from a decorator shares the registered storage`() {
        val decorator = object : ContentStorage by real {
            override val registered = object : ContentAccess by real.registered {}
        }
        val node = TestMultipleGraph(decorator, "decorated").addNode("a")
        assertSame(real.origin, node.origin)
        assertEquals(node.storageId, receiver.readNode(node).storageId)
        assertTrue(receiver.holds(node, requireClaim = false))
        real.atomic { receiver.claimNode(node) }
        assertTrue(receiver.holds(node, requireClaim = true))
    }

    @Test
    fun `an interpretation decorator may count registered reads`() {
        val view = InterpretationStorage(real, ::graphWriteMerge)
        val decorator = object : ContentStorage by view {
            override val registered = object : ContentAccess by view.registered {}
        }
        val node = TestMultipleGraph(view, "source").addNode("a")
        val wrapped = TestMultipleGraph(decorator, "wrapped")
        assertSame(view.origin, decorator.origin)
        assertEquals(node.storageId, view.atomic { wrapped.claimNode(node) }.storageId)
        assertTrue(wrapped.holds(node, requireClaim = true))
        assertFalse(node.doUseStorage(real))
        assertFalse(node.doUseStorage(InterpretationStorage(real, ::graphWriteMerge)))
    }

    @Test
    fun `a row of a delegate in the storage chain is held`() {
        val onWrapper = TestMultipleGraph(Wrapper(real), "wrapped")
        val node = source.addNode("a")
        assertTrue(onWrapper.holds(node, requireClaim = false))
        assertEquals(listOf(node.storageId), probed)
    }

    @Test
    fun `a row of a storage outside the chain is refused`() {
        val node = TestMultipleGraph(createGraphStorage(), "other").addNode("a")
        assertFalse(source.holds(node, requireClaim = false))
        assertTrue(probed.isEmpty())
    }

    @Test
    fun `a deleted row is refused`() {
        val node = source.addNode("a")
        source.storage.atomic { source.delNode("a") }
        assertFalse(receiver.holds(node, requireClaim = false))
        assertTrue(probed.isEmpty())
    }

    @Test
    fun `a row with another ID is refused`() {
        val row = real.addNode(mapOf(PROP_NODE_ID to StrVal("x")))
        val node = TestNode().also { it.bind(real, row, "y") }
        assertFalse(receiver.holds(node, requireClaim = false))
        assertTrue(probed.isEmpty())
    }

    @Test
    fun `a claimed node is held and the role test runs once on its row`() {
        val node = receiver.addNode("a")
        assertTrue(receiver.holds(node, requireClaim = true))
        assertEquals(listOf(node.storageId), probed)
    }

    @Test
    fun `a node claimed at another row is refused`() {
        val foreign = source.addNode("a")
        receiver.addNode("a")
        assertFalse(receiver.holds(foreign, requireClaim = false))
        assertFalse(receiver.holds(foreign, requireClaim = true))
        assertTrue(probed.isEmpty())
    }

    @Test
    fun `an unclaimed node is held only without requireClaim`() {
        val foreign = source.addNode("a")
        assertTrue(receiver.holds(foreign, requireClaim = false))
        assertFalse(receiver.holds(foreign, requireClaim = true))
        assertEquals(listOf(foreign.storageId), probed)
    }

    @Test
    fun `a false role test refuses a held row`() {
        val node = receiver.addNode("a")
        assertFalse(receiver.holds(node, requireClaim = true, role = false))
        assertEquals(listOf(node.storageId), probed)
    }
}
