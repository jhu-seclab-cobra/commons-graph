package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.poset.Label
import edu.jhu.cobra.commons.graph.storage.IStorage
import edu.jhu.cobra.commons.graph.storage.NativeStorageImpl
import edu.jhu.cobra.commons.value.strVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

/*
 * Typed edge steps on a small graph whose Nodes carry a Kind and whose Edges carry a link type and a level.
 *
 * - `a wrong source type fails before any write` -- message names the Node and the expected type
 * - `a wrong destination type fails before any write` -- the source is checked first
 * - `a rejected payload leaves the graph unchanged` -- validation runs after the types and before the write
 * - `a repeated insertion keeps one edge and records the payload again` -- get or add, then record
 * - `a higher level replaces a lower one and a lower one does not replace a higher one` -- order decides
 * - `children are listed over one edge type` -- another edge type between the same Nodes is skipped
 * - `a selected target that has no Node fails as dangling` -- the destination of a foreign Edge
 * - `selected targets keep the order of the selection` -- no repeats
 * - `the supremum label returns the source of every incoming edge of the type` -- no selection call
 * - `another label returns only the sources whose selection holds the edge` -- compared by storage ID
 */
internal class TypedEdgesTest {
    private enum class LinkType : IEntity.Type { LINK, OTHER }

    private enum class Level : IEntity.Type { LOW, HIGH }

    private class LinkEdge : AbcEdge() {
        override val type: AbcEdge.Type =
            object : AbcEdge.Type {
                override val name = "LinkEdge"
            }
        val linkType: LinkType by EntityType(default = LinkType.OTHER)
        val level: Level by EntityType("level", default = Level.LOW)
    }

    private fun newGraph(storage: IStorage = NativeStorageImpl()) =
        object : AbcMultipleGraph<TypeNode, LinkEdge>() {
            override val storage = storage
            override val graphId = "typed"

            override fun newNodeObj() = TypeNode()

            override fun newEdgeObj() = LinkEdge()
        }

    private val graph = newGraph()
    private val linkTypeField = TypeProperty<LinkEdge, LinkType>("linkedge_linkType", LinkType.OTHER)
    private val levelField = TypeProperty<LinkEdge, Level>("level", Level.LOW)
    private val kind = TypedEdgeKind(Kind.SOURCE, Kind.SINK, LinkType.LINK, linkTypeField, ::kindName)
    private val order = compareBy<Level> { it.ordinal }

    private fun kindName(node: AbcNode): String? = (node as TypeNode).kind.name

    private fun node(id: String, kind: Kind) = graph.addNode(id).also {
        graph.storage.atomic { kindField.set(it, kind) }
    }

    private val from = node("from", Kind.SOURCE)
    private val to = node("to", Kind.SINK)

    @Test
    fun `a wrong source type fails before any write`() {
        val failure = assertFailsWith<IllegalArgumentException> {
            graph.storage.atomic { graph.addTypedEdge(to, to, kind) }
        }
        assertEquals("Node to must be SOURCE", failure.message)
        assertEquals(0, graph.getAllEdges().count())
    }

    @Test
    fun `a wrong destination type fails before any write`() {
        val failure = assertFailsWith<IllegalArgumentException> {
            graph.storage.atomic { graph.addTypedEdge(from, from, kind) }
        }
        assertEquals("Node from must be SINK", failure.message)
        assertEquals(0, graph.getAllEdges().count())
    }

    @Test
    fun `a rejected payload leaves the graph unchanged`() {
        var recorded = false
        assertFailsWith<IllegalStateException> {
            graph.storage.atomic {
                graph.addTypedEdge(from, to, kind, validate = { error("rejected") }, record = { recorded = true })
            }
        }
        assertFalse(recorded)
        assertEquals(0, graph.getAllEdges().count())
    }

    @Test
    fun `a repeated insertion keeps one edge and records the payload again`() {
        val seen = ArrayList<String>()
        val record = { payload: String ->
            { edge: LinkEdge ->
                graph.storage.atomic { edge["note"] = payload.strVal }
                seen += payload
            }
        }
        val first = graph.storage.atomic { graph.addTypedEdge(from, to, kind, record = record("one")) }
        val second = graph.storage.atomic { graph.addTypedEdge(from, to, kind, record = record("two")) }
        assertEquals(first.storageId, second.storageId)
        assertEquals(1, graph.getAllEdges().count())
        assertEquals(LinkType.LINK, first.linkType)
        assertEquals("two".strVal, second["note"])
        assertEquals(listOf("one", "two"), seen)
    }

    @Test
    fun `a higher level replaces a lower one and a lower one does not replace a higher one`() {
        fun insert(level: Level) = graph.storage.atomic {
            graph.addTypedEdge(from, to, kind) { raiseProperty(it, levelField, level, order) }
        }
        assertEquals(Level.LOW, insert(Level.LOW).level)
        assertEquals(Level.HIGH, insert(Level.HIGH).level)
        assertEquals(Level.HIGH, insert(Level.LOW).level)
        assertFalse(graph.storage.atomic { raiseProperty(insert(Level.HIGH), levelField, Level.HIGH, order) })
    }

    @Test
    fun `children are listed over one edge type`() {
        val other = node("other", Kind.SINK)
        graph.storage.atomic { graph.addTypedEdge(from, to, kind) }
        val otherEdge = graph.addEdge(from.id, other.id, LinkType.OTHER.name)
        graph.storage.atomic { linkTypeField.set(otherEdge, LinkType.OTHER) }
        val children = graph.getTypedChildren(from, Kind.SOURCE, ::kindName, LinkType.LINK, linkTypeField)
        assertEquals(listOf("to"), children.map { it.id }.toList())
        val failure = assertFailsWith<IllegalArgumentException> {
            graph.getTypedChildren(to, Kind.SOURCE, ::kindName, LinkType.LINK, linkTypeField)
        }
        assertEquals("Node to must be SOURCE", failure.message)
    }

    @Test
    fun `a selected target that has no Node fails as dangling`() {
        val foreign = newGraph()
        foreign.addNode("from")
        foreign.addNode("ghost")
        val edge = foreign.addEdge("from", "ghost", LinkType.LINK.name)
        val failure = assertFailsWith<IllegalStateException> {
            graph.getSelectedTargets(from, Kind.SOURCE, ::kindName, Label.SUPREMUM) { _, _ -> listOf(edge) }
        }
        assertEquals("Dangling edge to ghost", failure.message)
    }

    @Test
    fun `selected targets keep the order of the selection`() {
        val second = node("second", Kind.SINK)
        val edgeToSecond = graph.storage.atomic { graph.addTypedEdge(from, second, kind) }
        val edgeToFirst = graph.storage.atomic { graph.addTypedEdge(from, to, kind) }
        val targets = graph.getSelectedTargets(from, Kind.SOURCE, ::kindName, Label.INFIMUM) { id, label ->
            assertEquals("from" to Label.INFIMUM, id to label)
            listOf(edgeToSecond, edgeToFirst, edgeToSecond)
        }
        assertEquals(listOf("second", "to"), targets.map { it.id })
    }

    @Test
    fun `the supremum label returns the source of every incoming edge of the type`() {
        val second = node("second", Kind.SOURCE)
        graph.storage.atomic { graph.addTypedEdge(from, to, kind) }
        graph.storage.atomic { graph.addTypedEdge(second, to, kind) }
        graph.addEdge(to.id, from.id, LinkType.OTHER.name)
        val sources = graph.getSelectedSources(
            to, Kind.SINK, ::kindName, LinkType.LINK, linkTypeField, Label.SUPREMUM,
        ) { _, _ -> error("not called under the supremum label") }
        assertEquals(setOf("from", "second"), sources.map { it.id }.toSet())
    }

    @Test
    fun `another label returns only the sources whose selection holds the edge`() {
        val second = node("second", Kind.SOURCE)
        val own = graph.storage.atomic { graph.addTypedEdge(from, to, kind) }
        graph.storage.atomic { graph.addTypedEdge(second, to, kind) }
        val label = Label("1")
        val sources = graph.getSelectedSources(
            to, Kind.SINK, ::kindName, LinkType.LINK, linkTypeField, label,
        ) { id, selected ->
            assertEquals(label, selected)
            if (id == "from") listOf(own) else emptyList()
        }
        assertEquals(listOf("from"), sources.map { it.id }.toList())
    }
}
