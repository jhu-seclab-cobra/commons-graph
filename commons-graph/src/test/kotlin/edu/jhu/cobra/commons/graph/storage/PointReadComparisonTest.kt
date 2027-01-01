package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.EntityNotExistException
import edu.jhu.cobra.commons.graph.GraphFixtures.TestEdge
import edu.jhu.cobra.commons.graph.GraphFixtures.TestNode
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.IEntity
import edu.jhu.cobra.commons.graph.Kind
import edu.jhu.cobra.commons.graph.TypeProperty
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.ListVal
import edu.jhu.cobra.commons.value.NullVal
import edu.jhu.cobra.commons.value.StrVal
import edu.jhu.cobra.commons.value.strVal
import java.util.EnumMap
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class PointReadComparisonTest {
    @Test
    fun `should match independent point selection and ordered reads after every operation`() {
        val reached = EnumMap<ReadBranch, Int>(ReadBranch::class.java)
        repeat(SEEDS) { seed ->
            val random = Random(seed)
            val expected = History(seed)
            val actual = History(seed)
            val reference = SeparateReads(expected.view, expected.base, expected.layers, reached)
            val direct = DirectFieldReads(actual.view)
            expected.readRestored(reference, reference)
            actual.readRestored(actual.view, direct)
            repeat(STEPS) { step ->
                val operation = Operation(step, random)
                val label = "seed=$seed step=$step operation=$operation"
                assertEquals(expected.applyOperation(operation), actual.applyOperation(operation), label)
                assertEquals(expected.takeRestored(), actual.takeRestored(), label)
                val query = operation.query(expected, random)
                assertEquals(
                    expected.results(reference, reference, query),
                    actual.results(actual.view, direct, query),
                    "$label query=$query",
                )
            }
            expected.base.close()
            actual.base.close()
        }
        println(ReadBranch.entries.joinToString("\n") { "$it=${reached[it] ?: 0}" })
        assertEquals(emptyList(), ReadBranch.entries.filter { it !in reached }, "branches no seed reached")
    }

    @Test
    fun `should reject every property of an edge deleted in the buffer that added it`() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        view.bindPropertyFamilies(families)
        view.openBuffer()
        val node = view.addNode()
        val edge = view.addEdge(node, node, "link", mapOf("members" to "a".strVal, "input:a" to "a".strVal))
        view.atomic { view.deleteEdge(edge) }
        for (name in names) {
            assertFailsWith<EntityNotExistException>(name) { view.getEdgeProperty(edge, name) }
            assertFailsWith<EntityNotExistException>(name) { view.hasEdgeProperty(edge, name) }
        }
    }

    private companion object {
        const val SEEDS = 100
        const val STEPS = 34 * CYCLE
    }
}

// The steps after which every buffer is closed again.
private const val CYCLE = 60

private val names = listOf("kind", "p", "members", "input:a", "input:b")
private val field = TypeProperty<IEntity, Kind>("kind", Kind.SOURCE)
private val families = EdgePropertyFamilies("link", "input:", "members")
private val members = IndexedPropertyKey("members", "input:", String::class, InputCodec, edgeTag = "link")

private object InputCodec : IndexedPropertyCodec<String> {
    override fun capture(value: String): String = value

    override fun decode(value: IValue): String = (value as? StrVal)?.core ?: value.toString()

    override fun encode(value: String): IValue = StrVal(value)

    override fun cellName(first: String, second: String): String = "input:$second"

    override fun cellAddress(name: String): Pair<String, String> = "input" to name.removePrefix("input:")

    override fun decodeMembers(value: IValue): List<String> =
        if (value is ListVal) value.map(::decode) else listOf(decode(value))

    override fun encodeMembers(members: List<String>): IValue = ListVal(members.map(::StrVal))
}

private data class Query(val node: Int, val edge: Int, val name: String)

private class Operation(val step: Int, random: Random) {
    val choice = random.nextInt(10)
    private val pick = random.nextInt(1 shl 16)
    val tag = if (random.nextBoolean()) "link" else "other"
    val name = names.random(random)
    val value = when (random.nextInt(5)) {
        0 -> null
        1 -> NullVal
        else -> Kind.entries.random(random).name.strVal
    }
    val edits = mapOf(name to value)
    val row = mapOf("kind" to Kind.SINK.name.strVal, "input:a" to "a".strVal, "members" to "a".strVal)

    /** The ID of [ids] this operation works on, or [last] when there is none. */
    fun target(ids: Set<Int>, last: Int): Int = if (ids.isEmpty()) last else ids.elementAt(pick % ids.size)

    fun query(history: History, random: Random): Query {
        val view = history.view
        val node = if (random.nextBoolean()) history.node else view.nodeIDs.random(random)
        val edge = if (random.nextBoolean()) history.edge else view.edgeIDs.randomOrNull(random) ?: history.edge
        return Query(node, edge, names.random(random))
    }

    override fun toString(): String = "choice=$choice pick=$pick tag=$tag $name=$value"
}

// The result of [read], or the class and message of the exception it throws.
private inline fun outcome(read: () -> Any?): Any? = try {
    read()
} catch (failure: Exception) {
    failure.javaClass to failure.message
}

private class History(seed: Int) {
    private val schema = StorageSchema(if (seed / 2 % 2 == 0) listOf(members) else emptyList())
    val layers = LayeredStorageImpl(schema)
    private val access = StorageAccess(layers)
    val base: LayeredContentStorage =
        if (seed / 4 % 2 == 0) access else object : LayeredContentStorage by access {}
    val view = InterpretationStorage(base, ::graphWriteMerge)
    private val first = view.addNode()
    private val second = view.addNode()

    /** The node and the edge the last operation on a node or an edge added, edited or deleted. */
    var node = second
        private set
    var edge = view.addEdge(first, second, "link", mapOf("input:a" to "base".strVal))
        private set

    private lateinit var parent: HoldableBuffer
    private lateinit var child: WriteBuffer
    private lateinit var other: HoldableBuffer
    private var parentEdge = edge
    private var childCommitted = false
    private val restored = ArrayList<Any?>()

    init {
        if (seed % 2 == 0) view.bindPropertyFamilies(families)
    }

    /** Reads every edge a revert of the view restores from inside its notice. */
    fun readRestored(reads: IStorage, fields: FieldReads) {
        view.addRevertListener { notice ->
            val ids = notice.restored.edges
            view.withRestoredEdges(ids) { ids.forEach { restored.add(edgeResults(reads, fields, it)) } }
        }
    }

    fun takeRestored(): List<Any?> = restored.toList().also { restored.clear() }

    /**
     * Saves the initial rows and a later group of edits. Each cycle opens two outermost buffers, holds both, ends
     * both and returns to the saved rows, which bounds the graph.
     */
    fun applyOperation(op: Operation): Any? = outcome {
        if (op.step == 6 || op.step == 45) base.freeze()
        else when (val step = op.step % CYCLE) {
            7, 8, 9 -> startParent(step, op)
            12, 13, 16 -> changeChild(step, op)
            20 -> parent.hold()
            24 -> other = view.openBuffer(ReferenceEnumerationFixture())
            28 -> other.hold()
            31 -> if (childCommitted) view.retire(listOf(child), emptyList())
            32 -> finishHeld(op)
            39, 59 -> base.atomic { base.clearActiveLayer() }
            else -> randomOperation(op)
        }
        null
    }

    private fun startParent(step: Int, op: Operation) {
        when (step) {
            7 -> parent = view.openBuffer(ReferenceEnumerationFixture())
            8 -> node = view.addNode(op.row)
            else -> parentEdge = view.addEdge(first, node, op.tag, op.row).also { edge = it }
        }
    }

    private fun changeChild(step: Int, op: Operation) {
        when (step) {
            12 -> child = view.openBuffer()
            13 -> deleteEdge(if (op.choice < 7) parentEdge else op.target(view.edgeIDs, edge))
            else -> {
                childCommitted = op.choice < 6
                if (childCommitted) child.commit() else child.discard()
            }
        }
    }

    private fun finishHeld(op: Operation) {
        if (op.choice >= 5) {
            view.retire(listOf(parent, other), emptyList())
            return
        }
        try {
            view.publish(listOf(parent, other))
        } catch (failure: Exception) {
            // The writes cannot merge with the stored values. Release them and compare the rejection.
            other.discard()
            parent.discard()
            throw failure
        }
    }

    private fun randomOperation(op: Operation) {
        when (op.choice) {
            0 -> node = view.addNode(op.row)
            1 -> edge = view.addEdge(first, if (view.containsNode(node)) node else second, op.tag, op.row)
            2, 3 -> {
                node = op.target(view.nodeIDs, node)
                view.atomic { view.setNodeProperties(node, op.edits) }
            }
            4, 5 -> {
                edge = op.target(view.edgeIDs, edge)
                view.atomic { view.setEdgeProperties(edge, op.edits) }
            }
            6 -> view.atomic { view.setEdgeProperties(edge, op.edits) }
            7 -> deleteEdge(op.target(view.edgeIDs, edge))
            8 -> if (node != first && node != second) view.atomic { view.deleteNode(node) }
            else -> view.setMeta(op.name, op.value)
        }
    }

    private fun deleteEdge(id: Int) {
        edge = id
        view.atomic { view.deleteEdge(id) }
    }

    fun results(reads: IStorage, fields: FieldReads, query: Query): List<Any?> {
        val (id, selected, name) = query
        val node = TestNode().apply { bind(reads, id, "n") }
        val edge = TestEdge().apply { bind(reads, selected, "a", "b", "link") }
        return listOf(
            outcome { field.get(node) }, outcome { node[name] }, outcome { name in node },
            outcome { reads.getNodeProperties(id).toList() }, outcome { reads.hasNodeProperty(id, name) },
            outcome { fields.nodeContent(id, name) },
            outcome { field.get(edge) }, outcome { edge[name] }, outcome { name in edge },
            reads.containsNode(id), reads.nodeIDs.toList(), reads.edgeIDs.toList(),
            edgeResults(reads, fields, selected),
            reads.metaNames.toList(), reads.getMeta(name),
            outcome { reads.getIncomingEdges(id).toList() }, reads.getOutgoingEdges(first).toList(),
            outcome { reads.getIncomingEdges(id, "link").toList() }, reads.getOutgoingEdges(first, "link").toList(),
            outcome { reads.getIncomingEdges(id, setOf("link", "other")).toList() },
            reads.getOutgoingEdges(first, setOf("other", "link")).toList(),
            outcome { reads.getEdges(first, id).toList() }, outcome { reads.getEdges(first, id, "link").toList() },
            outcome { reads.findEdge(first, id) }, outcome { reads.findEdge(first, id, "link") },
            outcome { view.supplied.incomingEdges(id).value.toList() },
            view.supplied.outgoingEdges(first).value.toList(),
            outcome { view.supplied.edgesBetween(first, id).value.toList() },
        )
    }

    private fun edgeResults(reads: IStorage, fields: FieldReads, id: Int): List<Any?> {
        val run = fields.edgeRun(id)
        return listOf(
            id, reads.containsEdge(id), outcome { reads.getEdgeStructure(id) },
            outcome { reads.getEdgeProperties(id).toList() },
            StorageLayer.entries.map { layer -> outcome { reads.edgeRow(id, layer)?.toList() } },
            names.map { name ->
                listOf(
                    outcome { reads.getEdgeProperty(id, name) }, outcome { reads.hasEdgeProperty(id, name) },
                    outcome { run(name) }, outcome { reads.hasActiveEdgeProperty(id, name) },
                    StorageLayer.entries.map { layer -> outcome { reads.edgeProperty(id, name, layer) } },
                    StorageLayer.entries.map { layer -> outcome { fields.edgeContent(id, name, layer) } },
                )
            },
        )
    }
}
