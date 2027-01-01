package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.AbcMultipleGraph.Companion.PROP_NODE_ID
import edu.jhu.cobra.commons.graph.GraphFixtures.TestMultipleGraph
import edu.jhu.cobra.commons.graph.GraphFixtures.TestNode
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.IEntity
import edu.jhu.cobra.commons.graph.NodeID
import edu.jhu.cobra.commons.graph.NodeIdentity
import edu.jhu.cobra.commons.graph.TypeProperty
import edu.jhu.cobra.commons.value.StrVal
import edu.jhu.cobra.commons.value.strVal
import java.util.EnumMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Compares the type a node object gives, which it may have kept, with the value the storage gives at that moment. */
internal class KeptTypeComparisonTest {
    @Test
    fun `a node object gives the stored type after every operation and during every revert notice`() {
        val changed = EnumMap<TypeOperation, Int>(TypeOperation::class.java)
        var endedEqual = 0
        // One thread per notice: reads that wait for the lock must not delay the reads of the next notice.
        val otherThreads = Executors.newCachedThreadPool()
        try {
            repeat(SEEDS) { seed ->
                val history = TypeHistory(seed, otherThreads)
                repeat(STEPS) { step ->
                    val before = history.startStep()
                    val operation = history.apply(step)
                    val label = "seed=$seed step=$step operation=$operation"
                    history.checkOtherThread(label)
                    for ((held, type) in before) {
                        if (held.stored("kind") != type) changed.merge(operation, 1, Int::plus)
                        else if (operation == TypeOperation.OTHER_VIEW && held.node.keptType(kind) == null) endedEqual++
                    }
                    history.checkReads(label)
                }
                history.close()
            }
        } finally {
            otherThreads.shutdownNow()
        }
        println("$changed endedEqual=$endedEqual")
        assertEquals(emptyList(), TypeOperation.entries.filter { it.canChange && it !in changed }, "no kept type changed")
        assertTrue(endedEqual > 0, "a change in one view never ended an equal type in the other")
    }

    private companion object {
        const val SEEDS = 100
        const val STEPS = 3 * CYCLE
    }
}

// The steps after which every buffer is closed again and the storage returns to its saved rows.
private const val CYCLE = 60

private enum class Tone : IEntity.Type { UNSET, FIRST, SECOND, THIRD }

private val kind = TypeProperty<TestNode, Tone>("kind", Tone.UNSET)
private val role = TypeProperty<TestNode, Tone>("role", Tone.UNSET)

/** [canChange] tells whether the operation can change the stored type of a row that has one. */
private enum class TypeOperation(val canChange: Boolean = true) {
    ADD_NODE(false), CLAIM_TYPED, TYPE_WRITE, RAW_WRITE, DELETE, OTHER_VIEW, FAILED_CLAIM(false),
    OPEN(false), COMMIT(false), DISCARD, HOLD, RETIRE, PUBLISH, CLEAR_ACTIVE, FREEZE(false),
}

// The result of [read], or the class and message of the exception it throws.
private inline fun outcome(read: () -> Any?): Any? = try {
    read()
} catch (failure: Exception) {
    failure.javaClass to failure.message
}

/** A node object that outlives its removal from a graph, as it can in a caller. */
private class HeldNode(val node: TestNode, private val storage: IStorage) {
    /** The types the storage had during the current operation. */
    val possible = HashSet<Any?>()

    /** The type stored at [name], read past the node object, or the exception of that read. */
    fun stored(name: String): Any? = outcome {
        val stored = storage.getNodeProperty(node.storageId, name) as? StrVal
        Tone.entries.find { it.name == stored?.core } ?: Tone.UNSET
    }
}

/**
 * Two views over one storage. Two graphs on [view] claim the same rows and write the same type property; a third one
 * on [second] shares only the stored rows.
 */
private class TypeHistory(seed: Int, private val otherThreads: ExecutorService) {
    private val random = Random(seed)
    private val access = StorageAccess(LayeredStorageImpl(StorageSchema(emptyList())))
    private val base: LayeredContentStorage =
        if (seed % 2 == 0) access else object : LayeredContentStorage by access {}
    private val view = InterpretationStorage(base, ::graphWriteMerge)
    private val second = InterpretationStorage(base, ::graphWriteMerge)
    private val one: TestMultipleGraph
    private val two: TestMultipleGraph
    private val third: TestMultipleGraph
    private val held = ArrayList<HeldNode>()
    private val observed = ArrayList<Future<List<Pair<HeldNode, Any?>>>>()
    private var added = 0

    private lateinit var parent: HoldableBuffer
    private lateinit var child: WriteBuffer
    private lateinit var later: HoldableBuffer
    private var isChildCommitted = false

    init {
        // One listener hears each notice before the graphs do, the other one after them.
        view.addRevertListener { readInOtherThread() }
        val saved = TestMultipleGraph(base, "one")
        repeat(3) { index -> base.atomic { kind.set(saved.addNode("saved$index"), Tone.FIRST) } }
        base.freeze()
        one = TestMultipleGraph(view, "one")
        two = TestMultipleGraph(view, "two")
        third = TestMultipleGraph(second, "one")
        view.addRevertListener { readInOtherThread() }
        hold(saved, base)
    }

    fun close(): Unit = base.close()

    /** Notes what a reader may see during the next operation; returns the objects that keep a type, with that type. */
    fun startStep(): List<Pair<HeldNode, Any?>> {
        hold(one, view)
        hold(two, view)
        hold(third, second)
        held.forEach { it.possible.clear() }
        noteStored()
        return held.filter { it.node.keptType(kind) != null }.map { it to it.stored("kind") }
    }

    private fun hold(graph: TestMultipleGraph, storage: IStorage) {
        for (node in graph.getAllNodes()) if (held.none { it.node === node }) held += HeldNode(node, storage)
        while (held.size > MOST_HELD) held.removeAt(random.nextInt(held.size))
    }

    private fun noteStored(): Unit = held.forEach { it.possible += it.stored("kind") }

    // The thread reads the kept types first, while this notice still runs; the other reads wait for the lock.
    private fun readInOtherThread() {
        val (kept, rest) = held.partition { it.node.keptType(kind) != null }
        val keptRead = CountDownLatch(1)
        observed += otherThreads.submit<List<Pair<HeldNode, Any?>>> {
            val early = kept.map { it to outcome { kind.get(it.node) } }
            keptRead.countDown()
            early + rest.map { it to outcome { kind.get(it.node) } }
        }
        assertTrue(keptRead.await(WAIT_SECONDS, TimeUnit.SECONDS), "a kept type waited for the lock")
    }

    fun checkOtherThread(label: String) {
        noteStored()
        for (reads in observed) {
            for ((held, type) in reads.get(WAIT_SECONDS, TimeUnit.SECONDS)) {
                assertTrue(type in held.possible, "$label ${held.node.id}: read $type, stored ${held.possible}")
            }
        }
        observed.clear()
    }

    /** Reads each type twice, so that the second answer comes from the object when it keeps one. */
    fun checkReads(label: String) {
        val properties = listOf("kind" to kind, "role" to role).shuffled(random)
        for (held in held) {
            for ((name, property) in properties) {
                val stored = held.stored(name)
                repeat(2) { assertEquals(stored, outcome { property.get(held.node) }, "$label $name ${held.node.id}") }
            }
        }
    }

    fun apply(step: Int): TypeOperation {
        val cycleStep = step % CYCLE
        val operation = when (cycleStep) {
            12, 18, 30 -> TypeOperation.OPEN
            24 -> if (random.nextInt(10) < 6) TypeOperation.COMMIT else TypeOperation.DISCARD
            27, 36 -> TypeOperation.HOLD
            39 -> TypeOperation.RETIRE
            42 -> if (random.nextInt(10) < 6) TypeOperation.PUBLISH else TypeOperation.RETIRE
            48 -> if (random.nextInt(10) < 2) TypeOperation.FREEZE else TypeOperation.CLEAR_ACTIVE
            59 -> TypeOperation.CLEAR_ACTIVE
            else -> RANDOM_OPERATIONS.random(random)
        }
        outcome {
            if (operation in RANDOM_OPERATIONS) applyRandom(cycleStep, operation) else applyBuffer(cycleStep, operation)
        }
        return operation
    }

    private fun applyBuffer(cycleStep: Int, operation: TypeOperation) {
        when (operation) {
            TypeOperation.OPEN -> open(cycleStep)
            TypeOperation.COMMIT, TypeOperation.DISCARD -> {
                isChildCommitted = operation == TypeOperation.COMMIT
                if (isChildCommitted) child.commit() else child.discard()
            }
            TypeOperation.HOLD -> if (cycleStep == 27) parent.hold() else later.hold()
            TypeOperation.RETIRE -> retire(cycleStep)
            TypeOperation.PUBLISH -> publish()
            TypeOperation.FREEZE -> base.freeze()
            else -> base.atomic { base.clearActiveLayer() }
        }
    }

    private fun open(cycleStep: Int) {
        when (cycleStep) {
            12 -> parent = view.openBuffer(ReferenceEnumerationFixture())
            18 -> child = view.openBuffer()
            else -> later = view.openBuffer(ReferenceEnumerationFixture())
        }
    }

    private fun retire(cycleStep: Int) {
        if (cycleStep == 42) view.retire(listOf(parent, later), emptyList())
        else if (isChildCommitted) view.retire(listOf(child), emptyList())
    }

    private fun publish() {
        try {
            view.publish(listOf(parent, later))
        } catch (failure: Exception) {
            // The writes cannot merge with the stored values. Release them.
            later.discard()
            noteStored()
            parent.discard()
            throw failure
        }
    }

    private fun applyRandom(cycleStep: Int, operation: TypeOperation) {
        val graph = if (random.nextBoolean()) one else two
        when (operation) {
            TypeOperation.ADD_NODE -> addTyped(graph, view)
            TypeOperation.CLAIM_TYPED -> claimTyped()
            TypeOperation.TYPE_WRITE -> randomNode(graph)?.let { node -> view.atomic { kind.set(node, randomTone()) } }
            TypeOperation.RAW_WRITE -> randomNode(graph)?.let { rawWrite(view, it) }
            TypeOperation.DELETE -> randomNode(graph, "added")?.let { node -> view.atomic { graph.delNode(node.id) } }
            TypeOperation.FAILED_CLAIM -> failClaim()
            else -> if (cycleStep !in BUFFERED) changeOtherView()
        }
    }

    private fun addTyped(graph: TestMultipleGraph, storage: IStorage): TestNode {
        val node = graph.addNode("added${added++}")
        storage.atomic { kind.set(node, randomTone()) }
        return node
    }

    private fun claimTyped() {
        val (graph, source) = if (random.nextBoolean()) one to two else two to one
        val node = randomNode(source) ?: return
        // A first claim replaces the type that the other graph stored under the same name.
        view.atomic { graph.claimTyped(node, randomTone(), if (random.nextInt(3) == 0) role else kind) }
        hold(graph, view)
    }

    private fun rawWrite(storage: IStorage, node: TestNode) {
        val value = when (random.nextInt(5)) {
            0 -> null
            1 -> "unknown".strVal
            else -> randomTone().name.strVal
        }
        storage.atomic { storage.setNodeProperties(node.storageId, mapOf("kind" to value)) }
    }

    // The claim stores a type, node objects keep it, and the buffer then drops it.
    private fun failClaim() {
        val buffer = view.openBuffer()
        try {
            claimTyped()
            randomNode(one)?.let { rawWrite(view, it) }
            held.forEach { outcome { kind.get(it.node) } }
        } finally {
            noteStored()
            buffer.discard()
        }
    }

    // A row of the other view: added there, claimed here, typed or deleted there.
    private fun changeOtherView() {
        val node = randomNode(third, "added")
        when (random.nextInt(4)) {
            0 -> claimHere(addTyped(third, second).id)
            1 -> node?.let { second.atomic { third.delNode(it.id) } }
            2 -> node?.let { rawWrite(second, it) }
            else -> node?.let { second.atomic { kind.set(it, randomTone()) } }
        }
    }

    private fun claimHere(id: NodeID) {
        val row = view.nodeIDs.first { view.getNodeProperty(it, PROP_NODE_ID) == id.strVal }
        val identity = object : NodeIdentity {
            override val id = id
            override val storageId = row
            override val origin = view.origin
        }
        view.atomic { one.claimNode(identity) }
    }

    private fun randomNode(graph: TestMultipleGraph, prefix: String = ""): TestNode? =
        graph.getAllNodes { it.id.startsWith(prefix) }.toList().randomOrNull(random)

    private fun randomTone(): Tone = Tone.entries.random(random)

    private companion object {
        const val WAIT_SECONDS = 20L
        const val MOST_HELD = 40

        // From the first open buffer to the end of the held ones the other view stays unchanged.
        val BUFFERED = 12..42
        val RANDOM_OPERATIONS = listOf(
            TypeOperation.ADD_NODE, TypeOperation.CLAIM_TYPED, TypeOperation.TYPE_WRITE, TypeOperation.RAW_WRITE,
            TypeOperation.DELETE, TypeOperation.OTHER_VIEW, TypeOperation.FAILED_CLAIM,
        )
    }
}
