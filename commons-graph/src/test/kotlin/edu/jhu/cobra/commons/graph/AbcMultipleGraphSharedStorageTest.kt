package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.graph.AbcMultipleGraph.Companion.PROP_NODE_ID
import edu.jhu.cobra.commons.graph.AbcMultipleGraph.Companion.PROP_OWNERS
import edu.jhu.cobra.commons.graph.GraphFixtures.EDGE_TAG_1
import edu.jhu.cobra.commons.graph.GraphFixtures.EDGE_TAG_2
import edu.jhu.cobra.commons.graph.GraphFixtures.NODE_ID_1
import edu.jhu.cobra.commons.graph.GraphFixtures.NODE_ID_2
import edu.jhu.cobra.commons.graph.GraphFixtures.NODE_ID_3
import edu.jhu.cobra.commons.graph.GraphFixtures.TestMultipleGraph
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.storage.IRevertibleStorage
import edu.jhu.cobra.commons.graph.storage.LayeredStorageImpl
import edu.jhu.cobra.commons.graph.storage.NativeConcurStorageImpl
import edu.jhu.cobra.commons.graph.storage.NativeStorageImpl
import edu.jhu.cobra.commons.graph.storage.RevertListener
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.SetVal
import edu.jhu.cobra.commons.value.StrVal
import edu.jhu.cobra.commons.value.strVal
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Black-box tests for shared-storage scenarios: claimNode, ownership marks, rebuild, doUseStorage,
 * and edge isolation between graphs sharing one IStorage.
 *
 * - `claimNode registers existing storage row` — verifies claim creates a typed view
 * - `claimNode already claimed returns existing node` — verifies idempotency
 * - `claimNode shares properties with original graph` — verifies shared property state
 * - `doUseStorage returns true for bound storage` — verifies positive match
 * - `doUseStorage returns false for different storage` — verifies negative match
 * - `addNode marks the adder as the only owner` — verifies the mark is written at creation
 * - `claimNode marks the claimer next to the adder` — verifies the claim extends the owner set
 * - `a later claim grows the owner set and keeps every earlier mark` — verifies the set grows and no graph loses the node
 * - `the owner set and the node ID stay out of the node property API` — verifies reserved properties stay hidden on a claimed node
 * - `two graphs claiming the same nodes from many threads both end up in every owner set` — verifies the mark on the concurrent storage
 * - `a claim into a second graph on the concurrent storage keeps the first graph's mark` — verifies the set grows
 * - `a revert undoes the claim of a frozen node and a later claim marks it again` — verifies the registry follows the dropped mark
 * - `one revert evicts a frozen node claimed by two graphs from both` — verifies every graph cache reads the one notice
 * - `a revert keeps a frozen node the graph owned before the freeze after a write promoted it` — verifies a promoted owned node stays
 * - `a revert keeps the claim another graph made before the freeze` — verifies a revert drops only the marks written after the freeze
 * - `claimNode of a node whose row was deleted raises EntityNotExistException` — verifies a claim needs an existing row
 * - `claimNode of an owned node leaves the owner set unchanged` — verifies a repeated claim adds no second mark
 * - `claimNode of a layered frozen node marks the claimer` — verifies the mark lands in the active layer
 * - `an incomplete import lists owned rows first then the other owned rows` — checks partial order and ownership
 * - `the first add rejects an existing owned id` — checks uniqueness before any lookup
 * - `concurrent first lookups share one restoration and listener` — checks construction and lookup costs
 * - `only first claims query row existence for bound and copied identities` — counts ID, owner and type accesses
 * - `foreign images and wrong registered rows fail before any row access` — counts rejected reads and writes
 * - `a missing row stops before the stored ID and a wrong ID stops before ownership` — checks first-claim order
 * - `reopening restores nodes owned by this graph` — verifies selective restoration without any flush
 * - `reopening skips a row with no owner set` — verifies an unmarked row belongs to no graph
 * - `reopening restores a claimed node in both owners` — verifies a shared row loads in every owner
 * - `a graph built over another graph's nodes loads only its own` — verifies order independence
 * - `reopening skips deleted rows` — verifies clean rebuild
 * - `getAllEdges excludes edges with foreign endpoints` — verifies edge isolation
 * - `getOutgoingEdges excludes edges to unclaimed nodes` — verifies outgoing isolation
 * - `getIncomingEdges excludes edges from unclaimed nodes` — verifies incoming isolation
 * - `getChildren excludes nodes not in this graph` — verifies child isolation
 * - `getParents excludes nodes not in this graph` — verifies parent isolation
 */
internal class AbcMultipleGraphSharedStorageTest {
    private lateinit var storage: NativeStorageImpl
    private lateinit var graphA: TestMultipleGraph
    private lateinit var graphB: TestMultipleGraph

    @BeforeTest
    fun setUp() {
        storage = NativeStorageImpl()
        graphA = TestMultipleGraph(storage, "GraphA")
        graphB = TestMultipleGraph(storage, "GraphB")
    }

    // region claimNode

    @Test
    fun `claimNode registers existing storage row`() {
        val original = graphA.addNode(NODE_ID_1)

        val claimed = graphB.storage.atomic { graphB.claimNode(original) }

        assertEquals(NODE_ID_1, claimed.id)
        assertTrue(graphB.containNode(NODE_ID_1))
    }

    @Test
    fun `claimNode already claimed returns existing node`() {
        val original = graphA.addNode(NODE_ID_1)
        graphB.storage.atomic { graphB.claimNode(original) }

        val second = graphB.storage.atomic { graphB.claimNode(original) }

        assertEquals(NODE_ID_1, second.id)
        assertEquals(1, graphB.nodeIDs.size)
    }

    @Test
    fun `claimNode shares properties with original graph`() {
        val original = graphA.addNode(NODE_ID_1)
        storage.atomic {
            original["color"] =
                edu.jhu.cobra.commons.value
                    .StrVal("red")
        }

        val claimed = graphB.storage.atomic { graphB.claimNode(original) }

        assertEquals("red", (claimed["color"] as edu.jhu.cobra.commons.value.StrVal).core)
    }

    // endregion

    // region doUseStorage

    @Test
    fun `doUseStorage returns true for bound storage`() {
        val node = graphA.addNode(NODE_ID_1)

        assertTrue(node.doUseStorage(storage))
    }

    @Test
    fun `doUseStorage returns false for different storage`() {
        val node = graphA.addNode(NODE_ID_1)
        val other = NativeStorageImpl()

        assertFalse(node.doUseStorage(other))
    }

    // endregion

    // region ownership marks

    @Test
    fun `mark copies each existing member once for a new owner and none for a repeat`() {
        val owner = NodeOwners(storage, "new")
        for (size in listOf(1, 4, 16, 64)) {
            // Each insertion into an ordered set hashes the member. Wrap text in a countable value
            // so rehashing into an intermediate set is observable without instrumenting production code.
            val members = List(size) { CountedName("owner$it") }
            val names = SetVal(members.map { SetVal(it) })
            val row = storage.addNode(mapOf(AbcMultipleGraph.PROP_OWNERS to names))
            val before = members.sumOf { it.hashes }
            storage.atomic { owner.mark(row) }
            val after = members.sumOf { it.hashes }
            storage.atomic { owner.mark(row) }
            assertEquals(size, after - before)
            assertEquals(0, members.sumOf { it.hashes } - after)
        }
    }

    private class CountedName(name: String) : LinkedHashSet<IValue>() {
        var hashes = 0
            private set

        init {
            add(StrVal(name))
        }

        override fun equals(other: Any?): Boolean = super.equals(other)

        override fun hashCode(): Int {
            hashes++
            return super.hashCode()
        }
    }

    @Test
    fun `row sets are independent and reuse one immutable owner name per graph`() {
        for (size in listOf(1, 4, 16, 64)) {
            val owner = NodeOwners(storage, "owner")
            val marks = List(size) { owner.initial() }
            val names = java.util.IdentityHashMap<StrVal, Unit>()
            for (mark in marks) names[mark.single() as StrVal] = Unit
            assertEquals(1, names.size)
            marks.first().clear()
            assertEquals(size - 1, marks.count { StrVal("owner") in it })
        }
    }

    @Test
    fun `a claim leaves the stored value previously read from the row unchanged`() {
        val row = graphA.addNode(NODE_ID_1)
        val before = storage.getNodeProperty(row.storageId, AbcMultipleGraph.PROP_OWNERS) as SetVal
        storage.atomic { graphB.claimNode(row) }
        assertEquals(listOf(StrVal(graphA.graphId)), before.toList())
        assertEquals(listOf(graphA.graphId, graphB.graphId), ownersOf(row.storageId).toList())
    }

    private fun ownersOf(storageId: Int): Set<String> =
        (storage.getNodeProperty(storageId, AbcMultipleGraph.PROP_OWNERS) as SetVal)
            .core
            .map { (it as StrVal).core }
            .toSet()

    private fun layeredOwnersOf(
        layered: LayeredStorageImpl,
        storageId: Int,
    ): Set<String> =
        (layered.getNodeProperty(storageId, AbcMultipleGraph.PROP_OWNERS) as SetVal)
            .core
            .map { (it as StrVal).core }
            .toSet()

    @Test
    fun `addNode marks the adder as the only owner`() {
        val node = graphA.addNode(NODE_ID_1)

        assertEquals(setOf("GraphA"), ownersOf(node.storageId))
    }

    @Test
    fun `claimNode marks the claimer next to the adder`() {
        val original = graphA.addNode(NODE_ID_1)

        val claimed = graphB.storage.atomic { graphB.claimNode(original) }

        assertEquals(setOf("GraphA", "GraphB"), ownersOf(claimed.storageId))
    }

    @Test
    fun `claimNode of an owned node leaves the owner set unchanged`() {
        val original = graphA.addNode(NODE_ID_1)
        graphB.storage.atomic { graphB.claimNode(original) }

        graphB.storage.atomic { graphB.claimNode(original) }
        graphA.storage.atomic { graphA.claimNode(original) }

        assertEquals(setOf("GraphA", "GraphB"), ownersOf(original.storageId))
    }

    @Test
    fun `claimNode of a node whose row was deleted raises EntityNotExistException`() {
        val original = graphA.addNode(NODE_ID_1)
        graphA.storage.atomic { graphA.delNode(NODE_ID_1) }

        assertFailsWith<EntityNotExistException> { graphB.storage.atomic { graphB.claimNode(original) } }
        assertFalse(graphB.containNode(NODE_ID_1))
    }

    @Test
    fun `claimNode of a layered frozen node marks the claimer`() {
        val layered = LayeredStorageImpl()
        val adder = TestMultipleGraph(layered, "GraphA")
        val original = adder.addNode(NODE_ID_1)
        layered.freeze()

        val claimed = layered.atomic { TestMultipleGraph(layered, "GraphB").claimNode(original) }

        val owners = layered.getNodeProperty(claimed.storageId, AbcMultipleGraph.PROP_OWNERS) as SetVal
        assertEquals(setOf("GraphA", "GraphB"), owners.core.map { (it as StrVal).core }.toSet())
    }

    @Test
    fun `a later claim grows the owner set and keeps every earlier mark`() {
        val original = graphA.addNode(NODE_ID_1)
        graphB.storage.atomic { graphB.claimNode(original) }
        val graphC = TestMultipleGraph(storage, "GraphC")

        graphC.storage.atomic { graphC.claimNode(original) }

        assertEquals(setOf("GraphA", "GraphB", "GraphC"), ownersOf(original.storageId))
        for (id in listOf("GraphA", "GraphB", "GraphC")) {
            val fresh = TestMultipleGraph(storage, id)
            assertEquals(setOf(NODE_ID_1), fresh.nodeIDs, id)
        }
    }

    @Test
    fun `the owner set and the node ID stay out of the node property API`() {
        val original = graphA.addNode(NODE_ID_1)
        storage.atomic { original["name"] = "kept".strVal }
        val claimed = graphB.storage.atomic { graphB.claimNode(original) }

        assertEquals(setOf("name"), claimed.asMap().keys)
        assertFalse(claimed.contains(AbcMultipleGraph.PROP_OWNERS))
        assertFalse(claimed.contains(AbcMultipleGraph.PROP_NODE_ID))
        assertEquals(null, claimed[AbcMultipleGraph.PROP_OWNERS])
    }

    @Test
    fun `a revert undoes the claim of a frozen node and a later claim marks it again`() {
        val layered = LayeredStorageImpl()
        val adder = TestMultipleGraph(layered, "GraphA")
        val claimer = TestMultipleGraph(layered, "GraphB")
        val original = adder.addNode(NODE_ID_1)
        layered.freeze()
        claimer.storage.atomic { claimer.claimNode(original) }

        layered.atomic { layered.clearActiveLayer() }

        assertFalse(claimer.containNode(NODE_ID_1))
        assertEquals(setOf("GraphA"), layeredOwnersOf(layered, original.storageId))
        claimer.storage.atomic { claimer.claimNode(original) }
        assertTrue(claimer.containNode(NODE_ID_1))
        assertEquals(setOf("GraphA", "GraphB"), layeredOwnersOf(layered, original.storageId))
        assertEquals(setOf(NODE_ID_1), TestMultipleGraph(layered, "GraphB").nodeIDs)
    }

    @Test
    fun `one revert evicts a frozen node claimed by two graphs from both`() {
        val layered = LayeredStorageImpl()
        val original = TestMultipleGraph(layered, "GraphA").addNode(NODE_ID_1)
        layered.freeze()
        val claimerB = TestMultipleGraph(layered, "GraphB")
        val claimerC = TestMultipleGraph(layered, "GraphC")
        claimerB.storage.atomic { claimerB.claimNode(original) }
        claimerC.storage.atomic { claimerC.claimNode(original) }
        assertEquals(setOf("GraphA", "GraphB", "GraphC"), layeredOwnersOf(layered, original.storageId))

        layered.atomic { layered.clearActiveLayer() }

        assertFalse(claimerB.containNode(NODE_ID_1))
        assertFalse(claimerC.containNode(NODE_ID_1))
        assertEquals(setOf("GraphA"), layeredOwnersOf(layered, original.storageId))
    }

    @Test
    fun `a revert keeps a frozen node the graph owned before the freeze after a write promoted it`() {
        val layered = LayeredStorageImpl()
        val owner = TestMultipleGraph(layered, "GraphA")
        val node = owner.addNode(NODE_ID_1)
        layered.freeze()
        layered.atomic { node["color"] = "red".strVal }

        layered.atomic { layered.clearActiveLayer() }

        assertTrue(owner.containNode(NODE_ID_1))
        assertEquals(setOf("GraphA"), layeredOwnersOf(layered, node.storageId))
        assertEquals(setOf(NODE_ID_1), TestMultipleGraph(layered, "GraphA").nodeIDs)
    }

    @Test
    fun `a revert keeps the claim another graph made before the freeze`() {
        val layered = LayeredStorageImpl()
        val original = TestMultipleGraph(layered, "GraphA").addNode(NODE_ID_1)
        val claimer = TestMultipleGraph(layered, "GraphB")
        claimer.storage.atomic { claimer.claimNode(original) }
        layered.freeze()
        layered.atomic { original["color"] = "red".strVal }
        layered.atomic { TestMultipleGraph(layered, "GraphC").claimNode(original) }

        layered.atomic { layered.clearActiveLayer() }

        assertTrue(claimer.containNode(NODE_ID_1))
        assertEquals(setOf("GraphA", "GraphB"), layeredOwnersOf(layered, original.storageId))
    }

    // endregion

    // region concurrent storage

    private fun concurrentOwnersOf(
        concurStorage: NativeConcurStorageImpl,
        storageId: Int,
    ): Set<String> =
        (concurStorage.getNodeProperty(storageId, AbcMultipleGraph.PROP_OWNERS) as SetVal)
            .core
            .map { (it as StrVal).core }
            .toSet()

    @Test
    fun `two graphs claiming the same nodes from many threads both end up in every owner set`() {
        val concur = NativeConcurStorageImpl()
        val adder = TestMultipleGraph(concur, "GraphO")
        val claimerA = TestMultipleGraph(concur, "GraphA")
        val claimerB = TestMultipleGraph(concur, "GraphB")
        val originals = (0 until CONCURRENT_NODES).map { adder.addNode("n$it") }

        claimConcurrently(originals, claimerA, claimerB)

        for (node in originals) {
            assertEquals(setOf("GraphO", "GraphA", "GraphB"), concurrentOwnersOf(concur, node.storageId), node.id)
        }
        val expected = originals.map { it.id }.toSet()
        for (id in listOf("GraphO", "GraphA", "GraphB")) {
            assertEquals(expected, TestMultipleGraph(concur, id).nodeIDs, id)
        }
    }

    // Alternates the claim order per worker so both graphs hit each row together.
    private fun claimConcurrently(
        originals: List<AbcNode>,
        first: TestMultipleGraph,
        second: TestMultipleGraph,
    ) {
        val workers = Executors.newFixedThreadPool(CONCURRENT_THREADS)
        val start = CountDownLatch(1)
        try {
            val jobs =
                (0 until CONCURRENT_THREADS).map { worker ->
                    val (head, tail) = if (worker % 2 == 0) first to second else second to first
                    workers.submit {
                        start.await()
                        for (node in originals) {
                            head.storage.atomic { head.claimNode(node) }
                            tail.storage.atomic { tail.claimNode(node) }
                        }
                    }
                }
            start.countDown()
            jobs.forEach { it.get(CONCURRENT_TIMEOUT_SECONDS, TimeUnit.SECONDS) }
        } finally {
            workers.shutdownNow()
        }
    }

    @Test
    fun `a claim into a second graph on the concurrent storage keeps the first graph's mark`() {
        val concur = NativeConcurStorageImpl()
        val original = TestMultipleGraph(concur, "GraphA").addNode(NODE_ID_1)

        concur.atomic { TestMultipleGraph(concur, "GraphB").claimNode(original) }

        assertEquals(setOf("GraphA", "GraphB"), concurrentOwnersOf(concur, original.storageId))
        assertEquals(setOf(NODE_ID_1), TestMultipleGraph(concur, "GraphA").nodeIDs)
    }

    // endregion

    // region Reopening

    @Test
    fun `an incomplete import lists owned rows first then the other owned rows`() {
        LayeredStorageImpl().use { layers ->
            val builder = GraphFixtures.TestSimpleGraph(layers)
            val first = builder.addNode("a")
            val second = builder.addNode("b")
            val third = builder.addNode("c")
            val foreign = TestMultipleGraph(layers).addNode("other")
            val counted = RestorationCounts(layers)
            val order = listOf(third.storageId, foreign.storageId, first.storageId)
            val graph = GraphFixtures.TestSimpleGraph(counted, importedNodeOrder = order)
            val owned = listOf(PROP_OWNERS, PROP_NODE_ID)
            val restored = mapOf(
                first.storageId to owned,
                second.storageId to owned,
                third.storageId to owned,
                foreign.storageId to listOf(PROP_OWNERS, PROP_OWNERS),
            )
            assertEquals(restored, counted.readsByRow())
            assertEquals(listOf(third.id, first.id, second.id), graph.nodeIDs.toList())
            assertEquals(restored, counted.readsByRow())
            assertEquals(0, counted.queries)
            assertEquals(emptyList(), counted.writes)
            assertEquals(1, counted.scans)
            assertEquals(1, counted.listeners)
        }
    }

    @Test
    fun `the first add rejects an existing owned id`() {
        val original = graphA.addNode(NODE_ID_1)
        val fresh = TestMultipleGraph(storage, "GraphA")
        assertFailsWith<EntityAlreadyExistException> { fresh.addNode(NODE_ID_1) }
        assertEquals(setOf(original.storageId), storage.nodeIDs)
    }

    @Test
    fun `concurrent first lookups share one restoration and listener`() {
        LayeredStorageImpl().use { layers ->
            val original = TestMultipleGraph(layers).addNode(NODE_ID_1)
            val counted = RestorationCounts(layers)
            val reopened = TestMultipleGraph(counted)
            assertEquals(1, counted.scans)
            assertEquals(1, counted.listeners)
            assertEquals(2, counted.reads.size)
            val start = CountDownLatch(1)
            val pool = Executors.newFixedThreadPool(2)
            try {
                val reads = List(2) {
                    pool.submit<Int?> {
                        start.await()
                        reopened.getNode(NODE_ID_1)?.storageId
                    }
                }
                start.countDown()
                val rows = reads.map { it.get(CONCURRENT_TIMEOUT_SECONDS, TimeUnit.SECONDS) }
                assertEquals(List(2) { original.storageId }, rows)
            } finally {
                pool.shutdownNow()
            }
            assertEquals(1, counted.scans)
            assertEquals(1, counted.listeners)
            assertEquals(2, counted.reads.size)
        }
    }

    @Test
    fun `only first claims query row existence for bound and copied identities`() {
        LayeredStorageImpl().use { layers ->
            val counted = RestorationCounts(layers)
            val node = TestMultipleGraph(counted).addNode(NODE_ID_1)
            val copy = object : NodeIdentity {
                override val id = node.id
                override val storageId = node.storageId
                override val origin = node.origin
            }
            val field = TypeProperty<GraphFixtures.TestNode, Kind>("kind", Kind.SOURCE)
            for ((kind, identity) in mapOf("bound" to node, "copy" to copy)) {
                val plain = TestMultipleGraph(counted, "plain-$kind")
                val typed = TestMultipleGraph(counted, "typed-$kind")
                val first = if (identity is AbcNode) listOf(PROP_OWNERS) else listOf(PROP_NODE_ID, PROP_OWNERS)
                counted.checkAccess(queries = 1, reads = listOf(PROP_NODE_ID)) { plain.readNode(identity) }
                counted.checkAccess(queries = 1, reads = first, writes = listOf(PROP_OWNERS)) {
                    counted.atomic { plain.claimNode(identity) }
                }
                counted.checkAccess {
                    plain.readNode(identity)
                    counted.atomic { plain.claimNode(identity) }
                }
                val writes = if (identity is AbcNode) listOf(PROP_OWNERS, "kind") else listOf(PROP_OWNERS)
                counted.checkAccess(queries = 1, reads = first + "kind", writes = writes) {
                    counted.atomic { typed.claimTyped(identity, Kind.SINK, field) }
                }
                counted.checkAccess(reads = listOf("kind")) {
                    counted.atomic { typed.claimTyped(identity, Kind.SINK, field) }
                }
                counted.checkAccess(reads = listOf("kind")) {
                    assertFailsWith<GraphStructureException> {
                        counted.atomic { typed.claimTyped(identity, Kind.SOURCE, field) }
                    }
                }
            }
        }
    }

    @Test
    fun `foreign images and wrong registered rows fail before any row access`() {
        LayeredStorageImpl().use { layers ->
            val counted = RestorationCounts(layers)
            val local = TestMultipleGraph(counted).addNode(NODE_ID_1)
            val foreign = TestMultipleGraph(NativeStorageImpl()).addNode(local.id)
            assertEquals(local.storageId, foreign.storageId)
            val graph = TestMultipleGraph(counted, "target")
            val image = object : NodeIdentity by foreign {}
            val field = TypeProperty<GraphFixtures.TestNode, Kind>("kind", Kind.SOURCE)
            fun reject(identity: NodeIdentity) = counted.checkAccess {
                assertFailsWith<IllegalArgumentException> { graph.readNode(identity) }
                counted.atomic {
                    assertFailsWith<IllegalArgumentException> { graph.claimNode(identity) }
                    assertFailsWith<IllegalArgumentException> { graph.claimTyped(identity, Kind.SINK, field) }
                }
            }
            reject(image)
            counted.atomic { graph.claimTyped(local, Kind.SOURCE, field) }
            reject(image)
            reject(TestMultipleGraph(counted, "other").addNode(local.id))
        }
    }

    @Test
    fun `a missing row stops before the stored ID and a wrong ID stops before ownership`() {
        LayeredStorageImpl().use { layers ->
            val counted = RestorationCounts(layers)
            val source = TestMultipleGraph(counted)
            val node = source.addNode(NODE_ID_1)
            val graph = TestMultipleGraph(counted, "target")
            val image = object : NodeIdentity by node {
                override val id = NODE_ID_2
            }
            counted.checkAccess(queries = 1, reads = listOf(PROP_NODE_ID)) {
                assertFailsWith<IllegalArgumentException> { counted.atomic { graph.claimNode(image) } }
            }
            counted.atomic { source.delNode(node.id) }
            counted.checkAccess(queries = 1) {
                assertFailsWith<EntityNotExistException> { counted.atomic { graph.claimNode(image) } }
            }
        }
    }

    private class RestorationCounts(private val layers: LayeredStorageImpl) : IRevertibleStorage by layers {
        var scans = 0
        var listeners = 0
        private val rowReads = mutableListOf<Pair<Int, String>>()
        val reads get() = rowReads.map { it.second }
        val writes = mutableListOf<String>()
        var queries = 0

        fun readsByRow() = rowReads.groupBy({ it.first }, { it.second })

        override fun containsNode(id: Int): Boolean {
            queries++
            return layers.containsNode(id)
        }

        fun checkAccess(
            queries: Int = 0,
            reads: List<String> = emptyList(),
            writes: List<String> = emptyList(),
            action: () -> Unit,
        ) {
            this.queries = 0
            rowReads.clear()
            this.writes.clear()
            action()
            assertEquals(queries, this.queries)
            assertEquals(reads, this.reads)
            assertEquals(writes, this.writes)
        }

        context(scope: GraphWrite<*>)
        override fun setNodeProperties(id: Int, properties: Map<String, IValue?>) {
            writes.addAll(properties.keys)
            layers.setNodeProperties(id, properties)
        }

        override val nodeIDs: Set<Int>
            get() {
                check((criticalSectionLock as ReentrantReadWriteLock.WriteLock).isHeldByCurrentThread)
                scans++
                return layers.nodeIDs
            }

        override fun getNodeProperty(id: Int, name: String): IValue? {
            rowReads += id to name
            return layers.getNodeProperty(id, name)
        }

        override fun addRevertListener(listener: RevertListener) {
            check((criticalSectionLock as ReentrantReadWriteLock.WriteLock).isHeldByCurrentThread)
            listeners++
            layers.addRevertListener(listener)
        }
    }

    @Test
    fun `reopening restores nodes owned by this graph`() {
        graphA.addNode(NODE_ID_1)
        graphA.addNode(NODE_ID_2)
        graphB.addNode(NODE_ID_3)

        val freshA = TestMultipleGraph(storage, "GraphA")

        assertEquals(setOf(NODE_ID_1, NODE_ID_2), freshA.nodeIDs)
    }

    @Test
    fun `reopening skips a row with no owner set`() {
        graphA.addNode(NODE_ID_1)
        storage.addNode(mapOf(AbcMultipleGraph.PROP_NODE_ID to NODE_ID_2.strVal))

        val fresh = TestMultipleGraph(storage, "GraphA")

        assertEquals(setOf(NODE_ID_1), fresh.nodeIDs)
    }

    @Test
    fun `reopening restores a claimed node in both owners`() {
        val original = graphA.addNode(NODE_ID_1)
        graphB.storage.atomic { graphB.claimNode(original) }

        val freshA = TestMultipleGraph(storage, "GraphA")
        val freshB = TestMultipleGraph(storage, "GraphB")

        assertEquals(setOf(NODE_ID_1), freshA.nodeIDs)
        assertEquals(setOf(NODE_ID_1), freshB.nodeIDs)
    }

    @Test
    fun `a graph built over another graph's nodes loads only its own`() {
        graphA.addNode(NODE_ID_1)
        graphA.addNode(NODE_ID_2)

        val other = TestMultipleGraph(storage, "GraphC")
        other.addNode(NODE_ID_3)

        assertEquals(setOf(NODE_ID_3), other.nodeIDs)
        assertEquals(setOf(NODE_ID_3), TestMultipleGraph(storage, "GraphC").nodeIDs)
    }

    @Test
    fun `reopening skips deleted rows`() {
        graphA.addNode(NODE_ID_1)
        graphA.addNode(NODE_ID_2)
        graphA.storage.atomic { graphA.delNode(NODE_ID_2) }

        val fresh = TestMultipleGraph(storage, "GraphA")

        assertTrue(fresh.containNode(NODE_ID_1))
        assertFalse(fresh.containNode(NODE_ID_2))
    }

    // endregion

    // region Edge isolation

    @Test
    fun `getAllEdges excludes edges with foreign endpoints`() {
        val n1 = graphA.addNode(NODE_ID_1)
        val n2 = graphA.addNode(NODE_ID_2)
        graphA.addEdge(NODE_ID_1, NODE_ID_2, EDGE_TAG_1)

        graphB.storage.atomic { graphB.claimNode(n1) }

        assertEquals(0, graphB.getAllEdges().count())
    }

    @Test
    fun `getOutgoingEdges excludes edges to unclaimed nodes`() {
        val n1 = graphA.addNode(NODE_ID_1)
        graphA.addNode(NODE_ID_2)
        graphA.addEdge(NODE_ID_1, NODE_ID_2, EDGE_TAG_1)

        graphB.storage.atomic { graphB.claimNode(n1) }

        assertEquals(0, graphB.getOutgoingEdges(NODE_ID_1).count())
    }

    @Test
    fun `getIncomingEdges excludes edges from unclaimed nodes`() {
        graphA.addNode(NODE_ID_1)
        val n2 = graphA.addNode(NODE_ID_2)
        graphA.addEdge(NODE_ID_1, NODE_ID_2, EDGE_TAG_1)

        graphB.storage.atomic { graphB.claimNode(n2) }

        assertEquals(0, graphB.getIncomingEdges(NODE_ID_2).count())
    }

    @Test
    fun `getChildren excludes nodes not in this graph`() {
        val n1 = graphA.addNode(NODE_ID_1)
        graphA.addNode(NODE_ID_2)
        graphA.addNode(NODE_ID_3)
        graphA.addEdge(NODE_ID_1, NODE_ID_2, EDGE_TAG_1)
        graphA.addEdge(NODE_ID_1, NODE_ID_3, EDGE_TAG_2)

        graphB.storage.atomic { graphB.claimNode(n1) }
        graphB.storage.atomic { graphB.claimNode(graphA.getNode(NODE_ID_2)!!) }

        val children = graphB.getChildren(NODE_ID_1).map { it.id }.toSet()
        assertEquals(setOf(NODE_ID_2), children)
    }

    @Test
    fun `getParents excludes nodes not in this graph`() {
        graphA.addNode(NODE_ID_1)
        graphA.addNode(NODE_ID_2)
        val n3 = graphA.addNode(NODE_ID_3)
        graphA.addEdge(NODE_ID_1, NODE_ID_3, EDGE_TAG_1)
        graphA.addEdge(NODE_ID_2, NODE_ID_3, EDGE_TAG_2)

        graphB.storage.atomic { graphB.claimNode(n3) }
        graphB.storage.atomic { graphB.claimNode(graphA.getNode(NODE_ID_1)!!) }

        val parents = graphB.getParents(NODE_ID_3).map { it.id }.toSet()
        assertEquals(setOf(NODE_ID_1), parents)
    }

    // endregion

    private companion object {
        const val CONCURRENT_NODES = 200
        const val CONCURRENT_THREADS = 8
        const val CONCURRENT_TIMEOUT_SECONDS = 60L
    }
}
