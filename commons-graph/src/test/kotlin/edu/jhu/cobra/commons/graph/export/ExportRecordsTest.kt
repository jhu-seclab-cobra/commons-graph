/*
 * Behavioral tests for the export records of a stored graph.
 *
 * - `edge records order by source, destination, type, labels and tag` -- each key breaks the tie of the keys before it
 * - `edge records list the sorted labels and the properties in key order` -- the keys of one record
 * - `a second wrapper of one storage edge fails` -- the message names the storage edge
 * - `a graph edge without a wrapper fails` -- the message names the storage edge
 * - `parent links between label rows give no edge record` -- label rows need no wrapper
 * - `label order records order by label, parent and name` -- one record per named parent link
 * - `sorted properties drop the promoted keys and project each value` -- key order, JSON trees
 */
package edu.jhu.cobra.commons.graph.export

import edu.jhu.cobra.commons.graph.AbcEdge
import edu.jhu.cobra.commons.graph.AbcMultipleGraph
import edu.jhu.cobra.commons.graph.GraphFixtures.TestNode
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.poset.Label
import edu.jhu.cobra.commons.graph.poset.PosetDftImpl
import edu.jhu.cobra.commons.graph.storage.IStorage
import edu.jhu.cobra.commons.graph.storage.NativeStorageImpl
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.IntVal
import edu.jhu.cobra.commons.value.StrVal
import edu.jhu.cobra.commons.value.listVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class ExportRecordsTest {
    // An edge whose type name is the text of its `kind` property.
    private class KindEdge : AbcEdge() {
        override val type: AbcEdge.Type
            get() =
                object : AbcEdge.Type {
                    override val name = (this@KindEdge["kind"] as StrVal).core
                }
    }

    private class KindGraph(
        graphStorage: IStorage,
    ) : AbcMultipleGraph<TestNode, KindEdge>() {
        override val storage: IStorage = graphStorage
        override val graphId: String = "kind"

        override fun newNodeObj() = TestNode()

        override fun newEdgeObj() = KindEdge()
    }

    private class Spec(
        val src: String,
        val dst: String,
        val tag: String,
        val kind: String = "k",
        val labels: List<String> = emptyList(),
    )

    // Adds the edges in the given order; each carries its tag as the property `mark`.
    private fun KindGraph.addAll(specs: List<Spec>) {
        listOf("a", "b", "c").forEach { addNode(it) }
        for (spec in specs) {
            val edge = addEdge(spec.src, spec.dst, spec.tag)
            storage.atomic {
                edge["kind"] = StrVal(spec.kind)
                edge["mark"] = StrVal(spec.tag)
                edge.recordStoredLabels(spec.labels.map { Label(it) }.toSet())
            }
        }
    }

    private fun marks(specs: List<Spec>): List<Any?> {
        val storage = NativeStorageImpl()
        val graph = KindGraph(storage).apply { addAll(specs) }
        return edgeRecords(storage, graph.getAllEdges()).map { (it["props"] as Map<*, *>)["mark"] }
    }

    @Test
    fun `edge records order by source, destination, type, labels and tag`() {
        // In each case the edge that sorts first is added last and has the greater tag, so that only the key under
        // test puts it first.
        assertEquals(listOf("s2", "s1"), marks(listOf(Spec("b", "a", "s1"), Spec("a", "c", "s2"))))
        assertEquals(listOf("d2", "d1"), marks(listOf(Spec("a", "c", "d1"), Spec("a", "b", "d2"))))
        assertEquals(listOf("t2", "t1"), marks(listOf(Spec("a", "b", "t1", "y"), Spec("a", "b", "t2", "x"))))
        // The label list joins by a comma: "a,c" precedes "b", which a comparison by first label or size would not give.
        val labelOrder = marks(listOf(Spec("a", "b", "l1", labels = listOf("b")), Spec("a", "b", "l2", labels = listOf("c", "a"))))
        assertEquals(listOf("l2", "l1"), labelOrder)
        assertEquals(listOf("g1", "g2"), marks(listOf(Spec("a", "b", "g2"), Spec("a", "b", "g1"))))
    }

    @Test
    fun `edge records list the sorted labels and the properties in key order`() {
        val storage = NativeStorageImpl()
        val graph = KindGraph(storage).apply { addAll(listOf(Spec("a", "b", "t", "kind", listOf("z", "y")))) }
        storage.atomic { graph.getEdge("a", "b", "t")!!["count"] = IntVal(7) }
        val record = edgeRecords(storage, graph.getAllEdges()).single()
        assertEquals(listOf("from", "to", "type", "label", "props"), record.keys.toList())
        assertEquals("a", record["from"])
        assertEquals("b", record["to"])
        assertEquals("kind", record["type"])
        assertEquals(listOf("y", "z"), record["label"])
        val props = record["props"] as Map<*, *>
        assertEquals(props.keys.sortedBy { it as String }, props.keys.toList())
        assertEquals(7L, props["count"])
    }

    @Test
    fun `a second wrapper of one storage edge fails`() {
        val storage = NativeStorageImpl()
        val graph = KindGraph(storage).apply { addAll(listOf(Spec("a", "b", "t"))) }
        val wrappers = graph.getAllEdges().toList()
        val failure = assertFailsWith<IllegalStateException> { edgeRecords(storage, (wrappers + wrappers).asSequence()) }
        assertEquals("Storage edge ${wrappers.single().storageId} has multiple graph wrappers", failure.message)
    }

    @Test
    fun `a graph edge without a wrapper fails`() {
        val storage = NativeStorageImpl()
        val graph = KindGraph(storage).apply { addAll(listOf(Spec("a", "b", "t1"), Spec("a", "b", "t2"))) }
        val wrappers = graph.getAllEdges().toList()
        val failure = assertFailsWith<IllegalStateException> { edgeRecords(storage, wrappers.drop(1).asSequence()) }
        assertEquals("Storage edge ${wrappers.first().storageId} has no typed graph wrapper", failure.message)
    }

    @Test
    fun `parent links between label rows give no edge record`() {
        val storage = NativeStorageImpl()
        val graph = KindGraph(storage).apply { addAll(listOf(Spec("a", "b", "t"))) }
        val wrappers = graph.getAllEdges().toList()
        PosetDftImpl(storage).setParents(Label("child"), mapOf("link" to Label("root")))
        assertEquals(listOf("t"), edgeRecords(storage, wrappers.asSequence()).map { (it["props"] as Map<*, *>)["mark"] })
    }

    @Test
    fun `label order records order by label, parent and name`() {
        val poset = PosetDftImpl(NativeStorageImpl())
        poset.setParents(Label("b"), mapOf("two" to Label("p"), "one" to Label("p"), "x" to Label("a")))
        poset.setParents(Label("a"), mapOf("k" to Label("q")))
        val records = labelOrderRecords(poset)
        assertEquals(listOf("label", "parent", "name"), records.first().keys.toList())
        assertEquals(
            listOf(
                mapOf("label" to "a", "parent" to "q", "name" to "k"),
                mapOf("label" to "b", "parent" to "a", "name" to "x"),
                mapOf("label" to "b", "parent" to "p", "name" to "one"),
                mapOf("label" to "b", "parent" to "p", "name" to "two"),
            ),
            records,
        )
    }

    @Test
    fun `sorted properties drop the promoted keys and project each value`() {
        val props: Map<String, IValue> =
            mapOf("z" to IntVal(1), "id" to StrVal("n"), "a" to listOf(StrVal("x")).listVal, "type" to StrVal("t"))
        val sorted = props.toSortedJsonProperties(setOf("id", "type"))
        assertEquals(listOf("a", "z"), sorted.keys.toList())
        assertEquals(mapOf("a" to listOf("x"), "z" to 1L), sorted)
        assertEquals(listOf("a", "id", "type", "z"), props.toSortedJsonProperties(emptySet()).keys.toList())
    }
}
