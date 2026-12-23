package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.storage.IStorage
import edu.jhu.cobra.commons.graph.storage.NativeStorageImpl
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/*
 * Existing-edge validation against a TypedEdgeKind on a small graph with typed Nodes and Edges.
 *
 * - `all three checks pass and nothing is written` -- matching edge and endpoints pass with no mutation
 * - `wrong edge type fails before reading any end node` -- edge type mismatch stops before node lookups
 * - `wrong source type fails with source message` -- source node type mismatch throws IllegalArgumentException
 * - `wrong destination type fails with target message` -- destination node type mismatch throws IllegalArgumentException
 * - `missing source node fails as illegal argument` -- absent source fails the endpoint check, not EntityNotExistException
 * - `missing destination node fails as illegal argument` -- absent target fails the endpoint check, not EntityNotExistException
 * - `failing source and destination reports source first` -- source check runs before destination check
 * - `wrong edge type with missing node reports edge type first` -- edge type check runs before node lookups
 */
internal class TypedEdgeCheckTest {
    private enum class LinkType : IEntity.Type { LINK, OTHER }

    private class LinkEdge : AbcEdge() {
        override val type: AbcEdge.Type =
            object : AbcEdge.Type {
                override val name = "LinkEdge"
            }
        val linkType: LinkType by EntityType(default = LinkType.OTHER)
    }

    private fun newGraph(storage: IStorage = NativeStorageImpl()) =
        object : AbcMultipleGraph<TypeNode, LinkEdge>() {
            override val storage = storage
            override val graphId = "edgeCheck"

            override fun newNodeObj() = TypeNode()

            override fun newEdgeObj() = LinkEdge()
        }

    private val graph = newGraph()
    private val readNodes = mutableListOf<NodeID>()
    private val linkTypeField = TypeProperty<LinkEdge, LinkType>("linkedge_linkType", LinkType.OTHER)
    private val kind = TypedEdgeKind(Kind.SOURCE, Kind.SINK, LinkType.LINK, linkTypeField, ::kindName)

    private fun kindName(node: AbcNode): String? {
        readNodes += node.id
        return (node as TypeNode).kind.name
    }

    private fun node(
        id: String,
        nodeKind: Kind,
    ): TypeNode = graph.addNode(id).also {
        graph.storage.atomic { kindField.set(it, nodeKind) }
    }

    private fun edge(
        targetGraph: AbcMultipleGraph<TypeNode, LinkEdge>,
        src: NodeID,
        dst: NodeID,
        linkType: LinkType,
    ): LinkEdge = targetGraph.addEdge(src, dst, linkType.name).also {
        targetGraph.storage.atomic { linkTypeField.set(it, linkType) }
    }

    private val from = node("from", Kind.SOURCE)
    private val to = node("to", Kind.SINK)

    @Test
    fun `all three checks pass and nothing is written`() {
        val valid = edge(graph, from.id, to.id, LinkType.LINK)
        graph.requireTypedEdge(valid, kind)
        assertEquals(listOf("from", "to"), readNodes)
        assertEquals(2, graph.getAllNodes().count())
        assertEquals(1, graph.getAllEdges().count())
        assertEquals(LinkType.LINK, valid.linkType)
        assertEquals(Kind.SOURCE, from.kind)
        assertEquals(Kind.SINK, to.kind)
    }

    @Test
    fun `wrong edge type fails before reading any end node`() {
        val wrong = edge(graph, from.id, to.id, LinkType.OTHER)
        val failure = assertFailsWith<IllegalArgumentException> { graph.requireTypedEdge(wrong, kind) }
        assertEquals("$wrong must be LINK", failure.message)
        assertEquals(emptyList(), readNodes)
    }

    @Test
    fun `wrong source type fails with source message`() {
        val wrongFrom = node("wrongFrom", Kind.SINK)
        val bad = edge(graph, wrongFrom.id, to.id, LinkType.LINK)
        val failure = assertFailsWith<IllegalArgumentException> { graph.requireTypedEdge(bad, kind) }
        assertEquals("Source of $bad must be SOURCE", failure.message)
        assertEquals(listOf("wrongFrom"), readNodes)
    }

    @Test
    fun `wrong destination type fails with target message`() {
        val wrongTo = node("wrongTo", Kind.SOURCE)
        val bad = edge(graph, from.id, wrongTo.id, LinkType.LINK)
        val failure = assertFailsWith<IllegalArgumentException> { graph.requireTypedEdge(bad, kind) }
        assertEquals("Target of $bad must be SINK", failure.message)
        assertEquals(listOf("from", "wrongTo"), readNodes)
    }

    @Test
    fun `missing source node fails as illegal argument`() {
        val foreign = newGraph()
        foreign.addNode("ghost")
        foreign.addNode("to")
        val bad = edge(foreign, "ghost", "to", LinkType.LINK)
        val failure = assertFailsWith<IllegalArgumentException> { graph.requireTypedEdge(bad, kind) }
        assertEquals("Source of $bad must be SOURCE", failure.message)
        assertEquals(emptyList(), readNodes)
    }

    @Test
    fun `missing destination node fails as illegal argument`() {
        val foreign = newGraph()
        foreign.addNode("from")
        foreign.addNode("ghost")
        val bad = edge(foreign, "from", "ghost", LinkType.LINK)
        val failure = assertFailsWith<IllegalArgumentException> { graph.requireTypedEdge(bad, kind) }
        assertEquals("Target of $bad must be SINK", failure.message)
        assertEquals(listOf("from"), readNodes)
    }

    @Test
    fun `failing source and destination reports source first`() {
        val bad = edge(graph, to.id, from.id, LinkType.LINK)
        val failure = assertFailsWith<IllegalArgumentException> { graph.requireTypedEdge(bad, kind) }
        assertEquals("Source of $bad must be SOURCE", failure.message)
        assertEquals(listOf("to"), readNodes)
    }

    @Test
    fun `wrong edge type with missing node reports edge type first`() {
        val foreign = newGraph()
        foreign.addNode("ghost")
        foreign.addNode("to")
        val bad = edge(foreign, "ghost", "to", LinkType.OTHER)
        val failure = assertFailsWith<IllegalArgumentException> { graph.requireTypedEdge(bad, kind) }
        assertEquals("$bad must be LINK", failure.message)
        assertEquals(emptyList(), readNodes)
    }
}
