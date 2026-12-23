@file:Suppress("ExplicitGarbageCollectionCall", "ImplicitDefaultLocale")

package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.poset.Label
import edu.jhu.cobra.commons.graph.storage.IStorage
import edu.jhu.cobra.commons.graph.storage.LayeredStorageImpl
import edu.jhu.cobra.commons.graph.storage.NativeConcurStorageImpl
import edu.jhu.cobra.commons.graph.storage.NativeStorageImpl
import kotlin.test.Test

/**
 * Performance benchmarks for `IGraph` implementations (`AbcMultipleGraph`, `AbcSimpleGraph`)
 * backed by different `IStorage` implementations, including poset operations.
 *
 * Scale tiers:
 *   - Small:  10K nodes / 30K edges
 *   - Medium: 100K nodes / 300K edges
 *   - Large:  1M nodes / 3M edges
 *
 * Tests:
 * - `benchmark multiple graph population with different storages` -- AbcMultipleGraph population throughput
 * - `benchmark simple graph population with different storages` -- AbcSimpleGraph population throughput
 * - `benchmark graph-level queries with different storages` -- node/edge/adjacency query ops/sec
 * - `benchmark node creation and claim with different storages` -- addNode and claimNode throughput, claim of a frozen layered node
 * - `benchmark poset label assignment and filtered queries` -- label assign + filtered query ops/sec
 * - `benchmark cold query pattern - each node accessed once` -- cold-cache access pattern
 * - `benchmark mixed access pattern and memory usage` -- hot/cold mix + heap measurement
 *
 * Run with: ./gradlew :graph:test --tests "*.GraphPerformanceTest"
 */
internal class GraphPerformanceTest {
    private val storageNames: List<String> =
        run {
            val all = listOf("NativeStorage", "NativeConcurStorage", "LayeredStorage")
            val filter = System.getProperty("benchmark.impl", "")
            if (filter.isBlank()) all else all.filter { it.contains(filter, ignoreCase = true) }
        }

    private fun createStorage(name: String): IStorage {
        val storage =
            when (name) {
                "NativeStorage" -> NativeStorageImpl()
                "NativeConcurStorage" -> NativeConcurStorageImpl()
                "LayeredStorage" -> LayeredStorageImpl()
                else -> throw IllegalArgumentException("Unknown: $name")
            }
        return storage
    }

    private fun createMultipleGraph(storageName: String): GraphFixtures.TestMultipleGraphWithPoset {
        val s = createStorage(storageName)
        val ps = NativeStorageImpl()
        val g = GraphFixtures.createTestMultipleGraph(s, ps)
        // graph does not need closing
        return g
    }

    private fun createSimpleGraph(storageName: String): AbcSimpleGraph<GraphFixtures.TestNode, GraphFixtures.TestEdge> {
        val s = createStorage(storageName)
        val ps = NativeStorageImpl()
        val g = GraphFixtures.createTestSimpleGraph(s, ps)
        // graph does not need closing
        return g
    }

    private val nodeIdPool = Array(100_001) { "n$it" }

    private fun nodeId(i: Int): NodeID = nodeIdPool[i]

    private fun populateMultipleGraph(
        graph: IGraph<GraphFixtures.TestNode, GraphFixtures.TestEdge>,
        nodeCount: Int,
        edgesPerNode: Int,
    ) {
        for (i in 0 until nodeCount) graph.addNode(nodeId(i))
        for (i in 0 until nodeCount) {
            for (j in 1..edgesPerNode) {
                val dst = (i + j) % nodeCount
                graph.addEdge(nodeId(i), nodeId(dst), "e$j")
            }
        }
    }

    private companion object {
        const val WARMUP = 2
        const val MEASURED = 3
    }

    private inline fun benchmarkMs(
        warmup: Int = WARMUP,
        measured: Int = MEASURED,
        crossinline block: () -> Unit,
    ): Double {
        repeat(warmup) { block() }
        val samples = DoubleArray(measured)
        for (r in 0 until measured) {
            System.gc()
            val start = System.nanoTime()
            block()
            samples[r] = (System.nanoTime() - start) / 1_000_000.0
        }
        samples.sort()
        return samples[measured / 2]
    }

    private inline fun benchmarkOpsPerSec(
        ops: Int,
        warmup: Int = WARMUP,
        measured: Int = MEASURED,
        crossinline op: (Int) -> Unit,
    ): Double {
        repeat(warmup) {
            for (i in 0 until ops) op(i)
        }
        val samples = DoubleArray(measured)
        for (r in 0 until measured) {
            System.gc()
            val start = System.nanoTime()
            for (i in 0 until ops) op(i)
            val sec = (System.nanoTime() - start) / 1_000_000_000.0
            samples[r] = if (sec > 0) ops / sec else Double.MAX_VALUE
        }
        samples.sort()
        return samples[measured / 2]
    }

    private fun fmt(ops: Double): String =
        when {
            ops >= 1_000_000 -> String.format("%.2fM", ops / 1_000_000)
            ops >= 1_000 -> String.format("%.1fK", ops / 1_000)
            else -> String.format("%.0f", ops)
        }

    private fun fmtMs(ms: Double): String = String.format("%.1f", ms)

    @Test
    fun `benchmark multiple graph population with different storages`() {
        data class Scale(
            val label: String,
            val nodes: Int,
            val epn: Int,
        )
        val scales =
            listOf(
                Scale("10K/30K", 10_000, 3),
                Scale("100K/300K", 100_000, 3),
            )
        println("\n=== AbcMultipleGraph Population (median ms, nodes/edges) ===")
        println(String.format("%-20s %14s %14s", "Storage", "10K/30K", "100K/300K"))
        println("-".repeat(50))

        for (name in storageNames) {
            val results =
                scales.map { (_, n, epn) ->
                    benchmarkMs(warmup = 1, measured = 3) {
                        val g = createMultipleGraph(name)
                        populateMultipleGraph(g, n, epn)
                        // graph does not need closing
                    }
                }
            println(
                String.format(
                    "%-20s %14s %14s",
                    name,
                    fmtMs(results[0]),
                    fmtMs(results[1]),
                ),
            )
        }
    }

    @Test
    fun `benchmark simple graph population with different storages`() {
        val nodeCount = 100_000
        val edgesPerNode = 3
        println("\n=== AbcSimpleGraph Population (median ms, ${nodeCount}n/${nodeCount * edgesPerNode}e) ===")
        println(String.format("%-20s %14s", "Storage", "ms"))
        println("-".repeat(36))

        for (name in storageNames) {
            val ms =
                benchmarkMs(warmup = 1, measured = 3) {
                    val g = createSimpleGraph(name)
                    populateMultipleGraph(g, nodeCount, edgesPerNode)
                    // graph does not need closing
                }
            println(String.format("%-20s %14s", name, fmtMs(ms)))
        }
    }

    @Test
    fun `benchmark graph-level queries with different storages`() {
        val nodeCount = 10_000
        val edgesPerNode = 5
        val queryCount = 100_000
        println("\n=== Graph-Level Queries (median ops/sec, $queryCount queries, ${nodeCount}n/${nodeCount * edgesPerNode}e) ===")
        println(String.format("%-20s %12s %12s %12s %12s", "Storage", "getNode", "getOutEdges", "getChildren", "getDescend"))
        println("-".repeat(70))

        for (name in storageNames) {
            val g = createMultipleGraph(name)
            populateMultipleGraph(g, nodeCount, edgesPerNode)

            val getNodeOps = benchmarkOpsPerSec(queryCount) { i -> g.getNode(nodeId(i % nodeCount)) }
            val outEdgeOps = benchmarkOpsPerSec(queryCount) { i -> g.getOutgoingEdges(nodeId(i % nodeCount)).count() }
            val childrenOps = benchmarkOpsPerSec(queryCount) { i -> g.getChildren(nodeId(i % nodeCount)).count() }
            val descendOps = benchmarkOpsPerSec(1_000) { i -> g.getDescendants(nodeId(i % nodeCount)).take(20).count() }

            println(
                String.format(
                    "%-20s %12s %12s %12s %12s",
                    name,
                    fmt(getNodeOps),
                    fmt(outEdgeOps),
                    fmt(childrenOps),
                    fmt(descendOps),
                ),
            )
            // graph does not need closing
        }
    }

    private inline fun medianMs(
        runs: Int,
        crossinline setup: () -> Unit,
        crossinline timed: () -> Unit,
    ): Double {
        val samples = DoubleArray(runs)
        for (r in 0 until runs) {
            setup()
            System.gc()
            val start = System.nanoTime()
            timed()
            samples[r] = (System.nanoTime() - start) / 1_000_000.0
        }
        samples.sort()
        return samples[runs / 2]
    }

    @Test
    fun `benchmark node creation and claim with different storages`() {
        val count = 50_000
        println("\n=== Node Creation and Claim (median ms for $count nodes, 2 warmup + 5 measured runs) ===")
        println(String.format("%-20s %12s %12s %16s", "Storage", "addNode", "claimNode", "claim frozen"))
        println("-".repeat(64))
        for (name in storageNames) {
            repeat(2) { addAll(name, count) }
            val addMs = medianMs(5, {}, { addAll(name, count) })
            val claimMs = claimMedian(name, count, freeze = false)
            val frozenMs = if (name == "LayeredStorage") fmtMs(claimMedian(name, count, freeze = true)) else "-"
            println(String.format("%-20s %12s %12s %16s", name, fmtMs(addMs), fmtMs(claimMs), frozenMs))
        }
    }

    private fun addAll(
        storageName: String,
        count: Int,
    ) {
        val g = GraphFixtures.TestMultipleGraph(createStorage(storageName), "A")
        for (i in 0 until count) g.addNode(nodeId(i))
    }

    private fun claimMedian(
        storageName: String,
        count: Int,
        freeze: Boolean,
    ): Double {
        lateinit var claimer: GraphFixtures.TestMultipleGraph
        lateinit var sources: List<GraphFixtures.TestNode>
        val setup = {
            val storage = createStorage(storageName)
            val adder = GraphFixtures.TestMultipleGraph(storage, "A")
            sources = List(count) { adder.addNode(nodeId(it)) }
            if (freeze) (storage as LayeredStorageImpl).freeze()
            claimer = GraphFixtures.TestMultipleGraph(storage, "B")
        }
        repeat(2) {
            setup()
            for (n in sources) claimer.storage.atomic { claimer.claimNode(n) }
        }
        return medianMs(5, setup) { for (n in sources) claimer.storage.atomic { claimer.claimNode(n) } }
    }

    @Test
    fun `benchmark poset label assignment and filtered queries`() {
        val nodeCount = 5_000
        val edgesPerNode = 3
        val labelCount = 5
        val queryCount = 50_000
        println("\n=== Poset Operations (${nodeCount}n/${nodeCount * edgesPerNode}e, $labelCount labels) ===")
        println(String.format("%-20s %14s %14s", "Storage", "assignLabels", "filteredQuery"))
        println("-".repeat(50))

        for (name in storageNames) {
            val g = createMultipleGraph(name)
            populateMultipleGraph(g, nodeCount, edgesPerNode)

            val labels = (0 until labelCount).map { Label("L$it") }
            for (i in 1 until labelCount) {
                g.poset.setParents(labels[i], mapOf("parent" to labels[i - 1]))
            }

            val assignMs =
                benchmarkMs(warmup = 1, measured = 3) {
                    var idx = 0
                    for (edge in g.getAllEdges().take(nodeCount * edgesPerNode)) {
                        g.storage.atomic { edge.recordStoredLabels(setOf(labels[idx % labelCount])) }
                        idx++
                    }
                }

            val midLabel = labels[labelCount / 2]
            val filteredOps =
                benchmarkOpsPerSec(queryCount) { i ->
                    g.getOutgoingEdges(nodeId(i % nodeCount), midLabel).count()
                }

            println(
                String.format(
                    "%-20s %14s %14s",
                    name,
                    fmtMs(assignMs),
                    fmt(filteredOps),
                ),
            )
            // graph does not need closing
        }
    }

    @Test
    fun `benchmark cold query pattern - each node accessed once`() {
        val nodeCount = 50_000
        val edgesPerNode = 3
        println("\n=== Cold Query (each of $nodeCount nodes accessed 1-2 times, ${edgesPerNode}e/n) ===")
        println(String.format("%-20s %12s %12s %12s", "Storage", "getNode", "getOutEdges", "getChildren"))
        println("-".repeat(58))

        for (name in storageNames) {
            val g = createMultipleGraph(name)
            populateMultipleGraph(g, nodeCount, edgesPerNode)

            val getNodeOps =
                benchmarkOpsPerSec(nodeCount, warmup = 1) { i ->
                    g.getNode(nodeId(i))
                }

            val outEdgeOps =
                benchmarkOpsPerSec(nodeCount, warmup = 1) { i ->
                    g.getOutgoingEdges(nodeId(i)).count()
                }

            val childrenOps =
                benchmarkOpsPerSec(nodeCount, warmup = 1) { i ->
                    g.getChildren(nodeId(i)).count()
                }

            println(
                String.format(
                    "%-20s %12s %12s %12s",
                    name,
                    fmt(getNodeOps),
                    fmt(outEdgeOps),
                    fmt(childrenOps),
                ),
            )
            // graph does not need closing
        }
    }

    @Test
    fun `benchmark mixed access pattern and memory usage`() {
        val nodeCount = 50_000
        val edgesPerNode = 3
        val totalOps = 200_000
        val hotNodeCount = 100
        println("\n=== Mixed Access ($hotNodeCount hot nodes + ${nodeCount - hotNodeCount} cold, $totalOps ops, ${edgesPerNode}e/n) ===")
        println(String.format("%-20s %12s %12s %14s", "Storage", "mixedOps/s", "getChild/s", "heapUsed(MB)"))
        println("-".repeat(60))

        val rng = java.util.Random(42)
        val accessPattern =
            IntArray(totalOps) { _ ->
                if (rng.nextDouble() < 0.8) rng.nextInt(hotNodeCount) else rng.nextInt(nodeCount)
            }

        for (name in storageNames) {
            val g = createMultipleGraph(name)
            populateMultipleGraph(g, nodeCount, edgesPerNode)

            val mixedGetNodeOps =
                benchmarkOpsPerSec(totalOps, warmup = 1) { i ->
                    g.getNode(nodeId(accessPattern[i]))
                }

            val mixedChildrenOps =
                benchmarkOpsPerSec(totalOps, warmup = 1) { i ->
                    g.getChildren(nodeId(accessPattern[i])).count()
                }

            System.gc()
            Thread.sleep(100)
            System.gc()
            val runtime = Runtime.getRuntime()
            val usedMB = (runtime.totalMemory() - runtime.freeMemory()) / (1024.0 * 1024.0)

            println(
                String.format(
                    "%-20s %12s %12s %14s",
                    name,
                    fmt(mixedGetNodeOps),
                    fmt(mixedChildrenOps),
                    String.format("%.1f", usedMB),
                ),
            )
            // graph does not need closing
        }
    }
}
