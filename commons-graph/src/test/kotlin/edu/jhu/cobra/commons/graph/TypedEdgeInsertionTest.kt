package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.storage.IStorage
import edu.jhu.cobra.commons.graph.storage.NativeStorageImpl
import edu.jhu.cobra.commons.value.StrVal
import edu.jhu.cobra.commons.value.strVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/*
 * Typed get-or-add and payload insertion on a small graph whose Nodes carry a Kind and whose Edges carry a link type.
 *
 * - `a miss adds the edge with its type and a hit returns the same edge` -- no node type check, one edge
 * - `initialize runs once on insertion and matches runs once on reuse` -- never both for one call
 * - `a failing matches writes nothing` -- the stored payload stays
 * - `a wrong end type or a rejected payload fails before any write` -- same order as addTypedEdge
 */
internal class TypedEdgeInsertionTest {
    private enum class LinkType : IEntity.Type { LINK }

    private class LinkEdge : AbcEdge() {
        override val type: AbcEdge.Type =
            object : AbcEdge.Type {
                override val name = "LinkEdge"
            }
        val linkType: LinkType by EntityType(default = LinkType.LINK)
    }

    private fun newGraph(storage: IStorage = NativeStorageImpl()) =
        object : AbcMultipleGraph<TypeNode, LinkEdge>() {
            override val storage = storage
            override val graphId = "insertion"

            override fun newNodeObj() = TypeNode()

            override fun newEdgeObj() = LinkEdge()
        }

    private val graph = newGraph()
    private val linkTypeField = TypeProperty<LinkEdge, LinkType>("linkedge_linkType", LinkType.LINK)
    private val kind = TypedEdgeKind(Kind.SOURCE, Kind.SINK, LinkType.LINK, linkTypeField, ::kindName)

    private fun kindName(node: AbcNode): String? = (node as TypeNode).kind.name

    private val from = graph.addNode("from").also {
        graph.storage.atomic { kindField.set(it, Kind.SOURCE) }
    }
    private val to = graph.addNode("to").also {
        graph.storage.atomic { kindField.set(it, Kind.SINK) }
    }

    private fun insert(
        source: AbcNode,
        target: AbcNode,
        initialize: (LinkEdge) -> Unit,
        matches: (LinkEdge) -> Unit,
        validate: () -> Unit = {},
    ) = graph.storage.atomic { graph.addTypedEdgeWithPayload(source, target, kind, validate, initialize, matches) }

    @Test
    fun `a miss adds the edge with its type and a hit returns the same edge`() {
        val first = graph.storage.atomic { graph.getOrAddTypedEdge(to, to, LinkType.LINK, linkTypeField) }
        assertEquals("LINK", first.eTag)
        assertEquals(LinkType.LINK, first.linkType)
        val second = graph.storage.atomic { graph.getOrAddTypedEdge(to, to, LinkType.LINK, linkTypeField) }
        assertEquals(first.storageId, second.storageId)
        assertEquals(1, graph.getAllEdges().count())
    }

    @Test
    fun `initialize runs once on insertion and matches runs once on reuse`() {
        var initialized = 0
        var matched = 0
        val write = { edge: LinkEdge ->
            initialized++
            graph.storage.atomic { edge["note"] = "one".strVal }
        }
        val check = { edge: LinkEdge ->
            matched++
            require((edge["note"] as? StrVal)?.core == "one") { "another note" }
        }
        val added = insert(from, to, write, check)
        assertEquals(1 to 0, initialized to matched)
        assertEquals("LINK", added.eTag)
        assertEquals(added.storageId, insert(from, to, write, check).storageId)
        assertEquals(1 to 1, initialized to matched)
        assertEquals(1, graph.getAllEdges().count())
    }

    @Test
    fun `a failing matches writes nothing`() {
        insert(from, to, { graph.storage.atomic { it["note"] = "one".strVal } }, {})
        val mismatch = { _: LinkEdge -> throw IllegalArgumentException("another note") }
        val write = { edge: LinkEdge -> graph.storage.atomic { edge["note"] = "two".strVal } }
        val failure = assertFailsWith<IllegalArgumentException> { insert(from, to, write, mismatch) }
        assertEquals("another note", failure.message)
        assertEquals("one".strVal, graph.getEdge("from", "to", "LINK")?.get("note"))
    }

    @Test
    fun `a wrong end type or a rejected payload fails before any write`() {
        val wrongEnd = assertFailsWith<IllegalArgumentException> { insert(to, to, {}, {}) }
        assertEquals("Node to must be SOURCE", wrongEnd.message)
        assertFailsWith<IllegalStateException> { insert(from, to, {}, {}, validate = { error("rejected") }) }
        assertEquals(0, graph.getAllEdges().count())
        assertNull(graph.getEdge("from", "to", "LINK"))
    }
}
