package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.EntityNotExistException
import edu.jhu.cobra.commons.graph.GraphFixtures.TestEdge
import edu.jhu.cobra.commons.graph.GraphFixtures.TestNode
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.IEntity
import edu.jhu.cobra.commons.graph.Kind
import edu.jhu.cobra.commons.graph.MergeConflictException
import edu.jhu.cobra.commons.graph.TypeProperty
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.NullVal
import edu.jhu.cobra.commons.value.strVal
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

internal class PointReadComparisonTest {
    @Test
    fun `should match independent point selection and ordered reads after every operation`() {
        repeat(100) { seed ->
            val random = Random(seed)
            val family = if (seed % 2 == 0) EdgePropertyFamilies("link", "input:", "members") else null
            val expected = History(family)
            val actual = History(family)
            val reference = SeparateReads(expected)
            repeat(2_000) { step ->
                val operation = Operation(step, random)
                assertEquals(expected.applyOperation(operation), actual.applyOperation(operation))
                val query = operation.query(expected)
                assertEquals(
                    expected.results(reference, query),
                    actual.results(actual.view, query),
                    "seed=$seed step=$step query=$query",
                )
            }
            expected.base.close()
            actual.base.close()
        }
    }
}

private val names = listOf("kind", "p", "members", "input:a", "input:b")
private val field = TypeProperty<IEntity, Kind>("kind", Kind.SOURCE)

private data class Query(val node: Int, val edge: Int, val name: String)

private class Operation(val step: Int, private val random: Random) {
    val choice = random.nextInt(8)
    val tag = if (random.nextBoolean()) "link" else "other"
    val name = names.random(random)
    val value = when (random.nextInt(5)) {
        0 -> null
        1 -> NullVal
        else -> Kind.entries.random(random).name.strVal
    }
    val edits = mapOf(name to value)
    val row = mapOf("kind" to Kind.SINK.name.strVal, "input:a" to "a".strVal, "members" to "a".strVal)

    fun query(history: History): Query {
        val view = history.view
        val node = view.nodeIDs.random(random)
        val edge = if (random.nextBoolean()) history.edge else view.edgeIDs.randomOrNull(random) ?: history.edge
        return Query(node, edge, names.random(random))
    }
}

private class History(family: EdgePropertyFamilies?) {
    val layers = LayeredStorageImpl(StorageSchema(emptyList()))
    val base = StorageAccess(layers)
    val view = InterpretationStorage(base, ::graphWriteMerge)
    private val first = view.addNode()
    private val second = view.addNode()
    var edge = view.addEdge(first, second, "link", mapOf("input:a" to "base".strVal))
    private var node = second
    private lateinit var parent: HoldableBuffer
    private lateinit var child: WriteBuffer

    init {
        family?.let(view::bindPropertyFamilies)
    }

    // Save the initial rows and a later group of edits. Each cycle returns to those rows to bound the graph.
    fun applyOperation(op: Operation): String? {
        if (op.step == 0 || op.step == 30) {
            base.freeze()
            return null
        }
        when (op.step % 40) {
            7 -> parent = view.openBuffer(ReferenceEnumerationFixture())
            8 -> node = view.addNode(op.row)
            9 -> edge = view.addEdge(first, node, op.tag, op.row)
            12 -> child = view.openBuffer()
            16 -> finishChild(op)
            20 -> parent.hold()
            21 -> if (op.choice < 4) return publish() else view.retire(listOf(parent), emptyList())
            28, 39 -> base.atomic { base.clearActiveLayer() }
            35 -> replaceOrDelete(op)
            else -> randomOperation(op)
        }
        return null
    }

    private fun finishChild(op: Operation) {
        if (op.choice < 4) child.commit() else child.discard()
    }

    private fun replaceOrDelete(op: Operation) {
        if (view.containsEdge(edge)) view.atomic { view.deleteEdge(edge) } else addEdge(op)
    }

    private fun publish(): String? = try {
        view.publish(listOf(parent))
        null
    } catch (conflict: MergeConflictException) {
        // Duplicate triples can carry incompatible values. Compare the rejection and release the held writes.
        parent.discard()
        checkNotNull(conflict.message)
    }

    private fun randomOperation(op: Operation) {
        when (op.choice) {
            0 -> node = view.addNode(op.row)
            1 -> addEdge(op)
            2, 3 -> view.atomic { view.setNodeProperties(if (view.containsNode(node)) node else first, op.edits) }
            4, 5 -> if (view.containsEdge(edge)) view.atomic { view.setEdgeProperties(edge, op.edits) } else addEdge(op)
            6 -> view.setMeta(op.name, op.value)
            else -> view.getNodeProperty(first, op.name)
        }
    }

    private fun addEdge(op: Operation) {
        val target = if (view.containsNode(node)) node else second
        edge = view.addEdge(first, target, op.tag, op.row)
    }

    fun results(reads: IStorage, query: Query): List<Any?> {
        val (id, selected, name) = query
        val node = TestNode().apply { bind(reads, id, "n") }
        val edge = TestEdge().apply { bind(reads, selected, "a", "b", "link") }
        return listOf(
            field.get(node), node[name], name in node,
            outcome { field.get(edge) }, outcome { edge[name] }, outcome { name in edge },
            reads.containsNode(id), reads.containsEdge(selected), outcome { reads.getEdgeStructure(selected) },
            reads.nodeIDs.toList(), reads.edgeIDs.toList(), reads.getNodeProperties(id).toList(),
            outcome { reads.getEdgeProperties(selected).toList() },
            reads.hasActiveEdgeProperty(selected, name),
            StorageLayer.entries.map { reads.edgeProperty(selected, name, it) },
            StorageLayer.entries.map { reads.edgeRow(selected, it)?.toList() },
            reads.metaNames.toList(), reads.getMeta(name),
            reads.getIncomingEdges(id).toList(), reads.getOutgoingEdges(first).toList(),
            reads.getIncomingEdges(id, "link").toList(), reads.getOutgoingEdges(first, "link").toList(),
            reads.getIncomingEdges(id, setOf("link", "other")).toList(),
            reads.getOutgoingEdges(first, setOf("other", "link")).toList(),
            reads.getEdges(first, id).toList(), reads.getEdges(first, id, "link").toList(),
            reads.findEdge(first, id), reads.findEdge(first, id, "link"),
            view.supplied.incomingEdges(id).value.toList(), view.supplied.outgoingEdges(first).value.toList(),
            view.supplied.edgesBetween(first, id).value.toList(),
        )
    }

    private inline fun outcome(read: () -> Any?): Any? = try {
        read()
    } catch (missing: EntityNotExistException) {
        missing::class
    }
}

// Keep the separate lookups and use the independent IValue layer selectors for these unregistered fields.
private class SeparateReads(history: History) : IStorage by history.view, LayerReads by history.view {
    private val view = history.view
    private val base = history.base
    private val layers = history.layers
    private val points = StorageProbe(view, base, emptyList()).stack.points
    private val nodes = overlay("nodes")
    private val edges = overlay("edges")

    private fun overlay(name: String): OverlayEntities {
        val field = InterpretationStorage::class.java.getDeclaredField(name)
        field.isAccessible = true
        return field.get(view) as OverlayEntities
    }

    override fun getEdgeStructure(id: Int): IStorage.EdgeStructure =
        edges.structureIn(id, nodes.ids, base, points.rows(true, id)) {}

    override fun getNodeProperty(id: Int, name: String): IValue? = point(nodes, id, name)

    override fun hasNodeProperty(id: Int, name: String): Boolean = getNodeProperty(id, name) != null

    override fun getEdgeProperty(id: Int, name: String): IValue? {
        val family = base.propertyFamilies ?: return point(edges, id, name)
        val tag = points.segment(true, id, null)?.structures?.get(id)?.tag
            ?: edges.ids.baseOf(id)?.takeIf(base::containsEdge)?.let { base.getEdgeStructure(it).tag }
        val anchor = tag?.let { family.anchor(it, name) }
        if (anchor != null && hasActiveEdgeProperty(id, anchor)) return active(id, name)
        return point(edges, id, name)
    }

    override fun hasEdgeProperty(id: Int, name: String): Boolean = getEdgeProperty(id, name) != null

    private fun point(overlay: OverlayEntities, id: Int, name: String): IValue? {
        val entity = points.entity(overlay === edges, id)
        val presence = entity?.newestPresence()
        val selected = entity?.newest(name)
        if (presence != null && (selected == null || presence.pointOrder >= selected.pointOrder)) {
            val writes = overlay.writesOf(presence)
            if (id in writes.deleted) throw EntityNotExistException(id)
            return writes.added[id]?.get(name)?.snapshot()
        }
        if (selected != null) return overlay.writesOf(selected).changed[id]?.get(name)?.snapshot()
        val stored = overlay.ids.baseOrThrow(id)
        if (overlay === nodes) return layers.getNodeProperty(stored, name)
        if (!base.containsEdge(stored)) throw EntityNotExistException(stored)
        return layers.getEdgeProperty(stored, name, StorageLayer.VISIBLE)
    }

    override fun getEdgeProperty(id: Int, name: String, layer: StorageLayer): IValue? =
        when (layer) {
            StorageLayer.VISIBLE -> if (containsEdge(id)) getEdgeProperty(id, name) else null
            StorageLayer.FROZEN -> edges.ids.baseOf(id)?.let { layers.getEdgeProperty(it, name, layer) }
            StorageLayer.ACTIVE -> active(id, name)
        }

    private fun active(id: Int, name: String): IValue? {
        val entity = points.entity(true, id)
        val presence = entity?.newestPresence()
        val selected = entity?.newest(name)
        return when {
            presence != null && (selected == null || presence.pointOrder >= selected.pointOrder) ->
                presence.edges.added[id]?.get(name)?.snapshot()
            selected != null -> selected.edges.changed[id]?.get(name)?.snapshot()
            else -> edges.ids.baseOf(id)?.let { layers.getEdgeProperty(it, name, StorageLayer.ACTIVE) }
        }
    }
}
