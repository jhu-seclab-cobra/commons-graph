package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.storage.IStorage
import edu.jhu.cobra.commons.graph.storage.NativeStorageImpl
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.strVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/*
 * The edge type property on an edge whose tag carries a position after an at sign.
 *
 * - `the unset value removes the property` -- an absent property stays absent
 * - `a value that names the group of the tag is stored by its name` -- the group function reads the tag once
 * - `a value that names another group fails and writes nothing` -- the message names the value and the tag
 * - `writing the stored name leaves the row untouched` -- the storage sees no second write
 */
internal class EdgeTypePropertyTest {
    private enum class LinkType : IEntity.Type { UNDEFINED, LINK, OTHER }

    private class LinkEdge : AbcEdge() {
        override val type: AbcEdge.Type =
            object : AbcEdge.Type {
                override val name = "LinkEdge"
            }
    }

    private var writes = 0
    private val base = NativeStorageImpl()
    private val counted =
        object : IStorage by base {
            context(scope: GraphWrite<*>)
            override fun setEdgeProperties(
                id: Int,
                properties: Map<String, IValue?>,
            ) {
                writes++
                base.setEdgeProperties(id, properties)
            }
        }

    private val graph =
        object : AbcMultipleGraph<TypeNode, LinkEdge>() {
            override val storage = counted
            override val graphId = "edgeType"

            override fun newNodeObj() = TypeNode()

            override fun newEdgeObj() = LinkEdge()
        }

    private val edge = graph.addEdge(graph.addNode("a").id, graph.addNode("b").id, "LINK@7")
    private val groups = ArrayList<String>()

    private fun groupOf(tag: String): String {
        groups += tag
        return tag.substringBefore('@')
    }

    private fun assign(value: LinkType) = graph.storage.atomic {
        edge.setEdgeType("type", value, LinkType.UNDEFINED, ::groupOf)
    }

    @Test
    fun `the unset value removes the property`() {
        graph.storage.atomic { edge["type"] = "LINK".strVal }
        assign(LinkType.UNDEFINED)
        assertNull(edge["type"])
        assign(LinkType.UNDEFINED)
        assertNull(edge["type"])
        assertEquals(emptyList(), groups)
    }

    @Test
    fun `a value that names the group of the tag is stored by its name`() {
        assign(LinkType.LINK)
        assertEquals("LINK".strVal, edge["type"])
        assertEquals(listOf("LINK@7"), groups)
    }

    @Test
    fun `a value that names another group fails and writes nothing`() {
        val failure = assertFailsWith<IllegalArgumentException> { assign(LinkType.OTHER) }
        assertEquals("Edge type OTHER does not match tag LINK@7", failure.message)
        assertNull(edge["type"])
    }

    @Test
    fun `writing the stored name leaves the row untouched`() {
        assign(LinkType.LINK)
        val before = writes
        assign(LinkType.LINK)
        assertEquals(before, writes)
        assertEquals("LINK".strVal, edge["type"])
    }
}
