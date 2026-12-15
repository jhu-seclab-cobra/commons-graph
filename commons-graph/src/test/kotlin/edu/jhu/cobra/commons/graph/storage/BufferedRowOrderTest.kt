/**
 * - `ordinary and supplied rows follow base property order` checks inherited node and edge rows before and after freeze.
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.value.StrVal
import kotlin.test.Test
import kotlin.test.assertEquals

internal class BufferedRowOrderTest {
    @Test
    fun `ordinary and supplied rows follow base property order`() {
        createGraphStorage().use { base ->
            val fields = listOf("a", "g", "c", "h", "b", "f", "d", "e").associateWith { StrVal(it) }
            val node = base.addNode(fields)
            val edge = base.addEdge(node, node, "link", fields)
            val view = InterpretationStorage(base, ::graphWriteMerge)
            fun checkRows() {
                val nodeKeys = base.getNodeProperties(node).keys.toList()
                val edgeKeys = base.getEdgeProperties(edge).keys.toList()
                assertEquals(nodeKeys, view.getNodeProperties(node).keys.toList())
                assertEquals(edgeKeys, view.getEdgeProperties(edge).keys.toList())
                assertEquals(nodeKeys, view.supplied.nodeContents(node).value.keys.toList())
                assertEquals(edgeKeys, view.supplied.edgeContents(edge).value.keys.toList())
            }
            checkRows()
            base.freeze()
            val buffer = view.openBuffer(ReferenceEnumerationFixture())
            checkRows()
            buffer.discard()
        }
    }
}
