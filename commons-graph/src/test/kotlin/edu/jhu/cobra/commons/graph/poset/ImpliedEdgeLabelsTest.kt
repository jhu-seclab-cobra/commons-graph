package edu.jhu.cobra.commons.graph.poset

import edu.jhu.cobra.commons.graph.AbcEdge
import edu.jhu.cobra.commons.graph.AbcSimpleGraph
import edu.jhu.cobra.commons.graph.GraphWrite
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.NodeID
import edu.jhu.cobra.commons.graph.storage.LayeredContentStorage
import edu.jhu.cobra.commons.graph.storage.NativeStorageImpl
import edu.jhu.cobra.commons.graph.storage.StorageLayer
import edu.jhu.cobra.commons.graph.storage.createGraphStorage
import edu.jhu.cobra.commons.graph.storage.criticalSection
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.ListVal
import edu.jhu.cobra.commons.value.StrVal
import edu.jhu.cobra.commons.value.intVal
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Unit tests for [ImpliedEdgeLabels] through a graph that calls it from its edge type and its label writers.
 *
 * - `edge of an ineligible tag keeps its stored labels and writes no entries` -- ordinary path
 * - `write of an eligible tag stores an entry and the collapse implies the parent` -- stored versus visible labels
 * - `second write at a higher count rewrites the entry only` -- first write absent, later write stored
 * - `removal of an implied label cuts the child and publishes the stored set` -- removal with entries left
 * - `removal of the last own label deletes the edge and a label not visible is a no-op` -- null and invisible removal
 * - `ownsLabel is true for a stored own label and false for an implied one` -- ownership
 * - `indexedLabels adds the frozen row's labels and labelsIn reads one layer` -- layer reads
 * - `asMap leaves out the entries and lists the visible labels` -- map form
 * - `writeActive records entries of a fresh active row` -- the write that follows a freeze
 */
internal class ImpliedEdgeLabelsTest {
    private val root = Label("root")
    private val child = Label("child")
    private val other = Label("other")
    private lateinit var graph: ImpliedLabelGraph

    @BeforeTest
    fun setUp() {
        graph = ImpliedLabelGraph()
        graph.addNode("a")
        graph.addNode("b")
    }

    @Test
    fun `edge of an ineligible tag keeps its stored labels and writes no entries`() {
        val edge = graph.storage.atomic { graph.addEdge("a", "b", "plain", child) }

        assertEquals(setOf(child), edge.labels)
        val names = graph.storage.getEdgeProperties(edge.storageId).keys
        assertTrue(names.none { it.startsWith("e_") })
        assertEquals(1, graph.getLabeledEdges(child).count())
    }

    @Test
    fun `write of an eligible tag stores an entry and the collapse implies the parent`() {
        val edge = graph.storage.atomic { graph.addEdge("a", "b", "implied", child) }
        graph.log.collapse(child)

        assertEquals(setOf(child), edge.storedLabels)
        assertEquals(setOf(child, root), edge.labels)
        assertEquals(1, graph.getLabeledEdges(child).count())
        assertEquals(0, graph.getLabeledEdges(root).count())
        assertEquals(1, graph.getOutgoingEdges("a", root).count())
    }

    @Test
    fun `second write at a higher count rewrites the entry only`() {
        val edge = graph.storage.atomic { graph.addEdge("a", "b", "implied", child) }
        assertNull(edge["e_child"])
        graph.log.collapse(child)
        graph.storage.atomic { graph.addEdge("a", "b", "implied", child) }

        assertEquals(ListVal(listOf(0.intVal, 1.intVal)), edge["e_child"])
        assertEquals(setOf(child), edge.storedLabels)
    }

    @Test
    fun `removal of an implied label cuts the child and publishes the stored set`() {
        val edge = graph.storage.atomic { graph.addEdge("a", "b", "implied", child) }
        graph.log.collapse(child)
        graph.storage.atomic { graph.delEdge("a", "b", "implied", root) }

        assertEquals(ListVal(listOf(StrVal("cut"), 0.intVal, 0.intVal)), edge["e_child"])
        assertEquals(setOf(child), edge.labels)
        assertEquals(1, graph.getLabeledEdges(child).count())
    }

    @Test
    fun `removal of the last own label deletes the edge and a label not visible is a no-op`() {
        graph.storage.atomic { graph.addEdge("a", "b", "implied", child) }
        graph.storage.atomic { graph.delEdge("a", "b", "implied", other) }
        assertEquals(setOf(child), graph.getEdge("a", "b", "implied")?.labels)

        graph.storage.atomic { graph.delEdge("a", "b", "implied", child) }

        assertNull(graph.getEdge("a", "b", "implied"))
    }

    @Test
    fun `ownsLabel is true for a stored own label and false for an implied one`() {
        val edge = graph.storage.atomic { graph.addEdge("a", "b", "implied", child) }
        graph.log.collapse(child)

        assertTrue(graph.implied.ownsLabel(edge, child, StorageLayer.VISIBLE))
        assertFalse(graph.implied.ownsLabel(edge, root, StorageLayer.VISIBLE))
        assertFalse(graph.implied.ownsLabel(edge, child, StorageLayer.FROZEN))
    }

    @Test
    fun `indexedLabels adds the frozen row's labels and labelsIn reads one layer`() {
        val edge = graph.storage.atomic { graph.addEdge("a", "b", "implied", child) }
        graph.log.collapse(child)
        graph.storage.freeze()
        graph.storage.atomic { graph.setLabels(edge, setOf(other)) }

        assertEquals(setOf(other, child), edge.indexedLabels)
        assertEquals(setOf(child, root), graph.implied.labelsIn(edge, StorageLayer.FROZEN))
        assertEquals(setOf(other), graph.implied.labelsIn(edge, StorageLayer.ACTIVE))
    }

    @Test
    fun `asMap leaves out the entries and lists the visible labels`() {
        val edge = graph.storage.atomic { graph.addEdge("a", "b", "implied", child) }
        graph.storage.atomic { edge["note"] = StrVal("n") }
        graph.log.collapse(child)
        graph.storage.atomic { graph.addEdge("a", "b", "implied", child) }

        val map = edge.asMap()

        val listed = (map["labels"] as ListVal).core.map { (it as StrVal).core }
        assertEquals(setOf("child", "root"), listed.toSet())
        assertEquals(StrVal("n"), map["note"])
        assertTrue(map.keys.none { it.startsWith("e_") })
    }

    @Test
    fun `writeActive records entries of a fresh active row`() {
        val edge = graph.storage.atomic { graph.addEdge("a", "b", "implied", child) }
        graph.log.collapse(child)
        graph.storage.atomic { graph.addEdge("a", "b", "implied", child) }
        graph.storage.freeze()
        val row = graph.storage.registered.getEdgeContents(edge.storageId, StorageLayer.ACTIVE)

        graph.storage.atomic { graph.implied.writeActive(graph, edge, row, other) }

        assertEquals(setOf(other), graph.implied.labelsIn(edge, StorageLayer.ACTIVE))
        val frozen = graph.storage.registered.getEdgeContent(edge.storageId, "e_child", StorageLayer.FROZEN)
        assertEquals(ListVal(listOf(0.intVal, 1.intVal)), frozen?.snapshot())
    }

    private class ParentLog : LabelCollapseLog {
        private val parents = mapOf(Label("child") to Label("root"))
        private val links = HashMap<Label, MutableList<Int>>()

        override fun parent(label: Label): Label? = parents[label]

        override fun count(label: Label): Int = links[label]?.size ?: 0

        override fun link(
            label: Label,
            k: Int,
        ): Int? = links[label]?.getOrNull(k)

        fun collapse(label: Label) {
            links.getOrPut(label) { ArrayList() } += count(checkNotNull(parents[label]))
        }
    }

    private class ImpliedLabelGraph(
        override val storage: LayeredContentStorage = createGraphStorage(),
        val log: ParentLog = ParentLog(),
    ) : AbcSimpleGraph<TestNode, ImpliedLabelGraph.Edge>(),
        PosetTrait<TestNode, ImpliedLabelGraph.Edge> {
        val implied = ImpliedEdgeLabels(storage, LabelEntriesCodec<String>("e_", "cut", "entries"), log) { it == "implied" }
        override val graphId: String = "ImpliedLabelGraph"
        override val poset: IPoset = PosetDftImpl(NativeStorageImpl())
        override val labelIndex: LabelEdgeIndex<Edge> = LabelEdgeIndex()

        inner class Edge : AbcEdge() {
            override val type: AbcEdge.Type =
                object : AbcEdge.Type {
                    override val name = "IE"
                }

            override val labels: Set<Label> get() = implied.labels(this)
            override val indexedLabels: Set<Label> get() = implied.indexedLabels(this)

            override fun asMap(): Map<String, IValue> = if (eTag == "implied") implied.asMap(this) { _, _, _ -> null } else super.asMap()
        }

        override fun newNodeObj() = TestNode()

        override fun newEdgeObj() = Edge()

        override fun onRestoredEdges(ids: Set<Int>) = restoreLabelIndex(ids, ::edgeByStorageId)

        context(scope: GraphWrite<*>)
        override fun addEdge(
            src: NodeID,
            dst: NodeID,
            tag: String,
            label: Label,
        ): Edge =
            if (tag != "implied") {
                super<PosetTrait>.addEdge(src, dst, tag, label)
            } else {
                storage.criticalSection {
                    val edge = getEdge(src, dst, tag) ?: addEdge(src, dst, tag)
                    implied.write(edge, label)
                    super<PosetTrait>.addEdge(src, dst, tag, label)
                }
            }

        context(scope: GraphWrite<*>)
        override fun delEdge(
            src: NodeID,
            dst: NodeID,
            tag: String,
            label: Label,
        ) {
            if (tag != "implied") {
                super<PosetTrait>.delEdge(src, dst, tag, label)
            } else {
                storage.criticalSection {
                    val edge = getEdge(src, dst, tag) ?: return@criticalSection
                    implied.remove(this, edge, label)
                }
            }
        }
    }
}
