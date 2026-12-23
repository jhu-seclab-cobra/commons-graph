/**
 * - `metadata read ignores unrelated projections`: a fixed base value requires no unrelated segment probe.
 * - `node ownership ignores unrelated projections`: deleting an owned node selects only that node's records.
 * - `active edge row ignores unrelated projections`: ACTIVE acquisition selects only that edge's records.
 * - `held node before image ignores unrelated projections`: a fixed allocation selects its own held projection.
 * - `same key history preserves the latest writer`: selected history grows independently of unrelated state.
 */
package edu.jhu.cobra.commons.graph.storage

import com.sun.management.ThreadMXBean
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.value.StrVal
import java.lang.management.ManagementFactory
import kotlin.test.Test
import kotlin.test.assertEquals

internal class MetadataPointGrowthTest {
    @Test
    fun `metadata read ignores unrelated projections`() {
        listOf(4, 16, 64, 256).forEach { verifyMetadataReadIgnoresUnrelatedProjections(it) }
    }

    private fun verifyMetadataReadIgnoresUnrelatedProjections(size: Int) = withPrefix(size) { view, _ ->
        val counts = measureRead({ view.segmentReadForTest = it }, { "selected" in it.meta }) {
            assertEquals(StrVal("base"), view.getMeta("selected"))
        }
        println("metadata size=$size $counts")
        assertEquals(0, counts.unrelated)
    }

    @Test
    fun `node ownership ignores unrelated projections`() {
        listOf(4, 16, 64, 256).forEach { verifyNodeOwnershipIgnoresUnrelatedProjections(it) }
    }

    private fun verifyNodeOwnershipIgnoresUnrelatedProjections(size: Int) = withPrefix(size) { view, _ ->
        val target = view.addNode()
        val counts = measureRead({ view.segmentReadForTest = it }, { target in it.nodes.added }) {
            view.atomic { view.deleteNode(target) }
        }
        println("nodeOwnership size=$size $counts")
        assertEquals(false, view.containsNode(target))
        assertEquals(0, counts.unrelated)
    }

    @Test
    fun `active edge row ignores unrelated projections`() {
        listOf(4, 16, 64, 256).forEach { verifyActiveEdgeRowIgnoresUnrelatedProjections(it) }
    }

    private fun verifyActiveEdgeRowIgnoresUnrelatedProjections(size: Int) = withPrefix(size) { view, _ ->
        val source = view.addNode()
        val target = view.addNode()
        val edge = view.addEdge(source, target, "link", mapOf("p" to StrVal("value")))
        val counts = measureRead({ view.segmentReadForTest = it }, { edge in it.edges.added }) {
            assertEquals(StrVal("value"), view.getEdgeProperties(edge, StorageLayer.ACTIVE)?.get("p"))
        }
        println("activeRow size=$size $counts")
        assertEquals(0, counts.unrelated)
    }

    @Test
    fun `held node before image ignores unrelated projections`() {
        listOf(4, 16, 64, 256).forEach { verifyHeldNodeBeforeImageIgnoresUnrelatedProjections(it) }
    }

    private fun verifyHeldNodeBeforeImageIgnoresUnrelatedProjections(size: Int) = withPrefix(size) { view, root ->
        val target = view.addNode(mapOf("p" to StrVal("value")))
        root.hold()
        val stored = root.stack.visibleValues
        val counts = measureRead({ stored.nodeProjectionReadForTest = it }, { target in it.nodes.added }) {
            assertEquals(StrVal("value"), stored.node(target)("p")?.snapshot())
        }
        println("beforeImage size=$size $counts")
        assertEquals(0, counts.unrelated)
    }

    @Test
    fun `same key history preserves the latest writer`() {
        listOf(4, 16, 64, 256).forEach { verifySameKeyHistoryPreservesTheLatestWriter(it) }
    }

    private fun verifySameKeyHistoryPreservesTheLatestWriter(size: Int) = withPrefix(4) { view, root ->
        repeat(size) { index ->
            val child = view.openBuffer()
            view.setMeta("selected", StrVal("writer$index"))
            child.commit()
        }
        val metadata = root.stack.points.metadata
        assertEquals(size, metadata.membershipCount)
        assertEquals(1, metadata.keyCount)
        assertEquals(size.toLong(), metadata.maintenanceRecords)
        val counts = measureRead({ view.segmentReadForTest = it }, { "selected" in it.meta }) {
            assertEquals(StrVal("writer${size - 1}"), view.getMeta("selected"))
        }
        println("sameKey writers=$size $counts")
        assertEquals(1, counts.selected)
        assertEquals(0, counts.unrelated)
        root.hold()
        assertEquals(0, metadata.membershipCount)
        assertEquals(0, metadata.keyCount)
        assertEquals(2L * size, metadata.maintenanceRecords)
        assertEquals(StrVal("base"), view.getMeta("selected"))
        view.publish(listOf(root))
        assertEquals(StrVal("writer${size - 1}"), view.getMeta("selected"))
    }

    private fun withPrefix(size: Int, verify: (InterpretationStorage, HoldableBuffer) -> Unit) {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        view.setMeta("selected", StrVal("base"))
        val held = List(size) {
            view.openBuffer(ReferenceEnumerationFixture()).also { view.addNode(); it.hold() }
        }
        val root = view.openBuffer(ReferenceEnumerationFixture())
        try {
            verify(view, root)
        } finally {
            view.segmentReadForTest = null
            if (root.state == WriteBuffer.State.OPEN || root.state == WriteBuffer.State.HELD) root.discard()
            held.asReversed().forEach { it.discard() }
            view.clear()
        }
    }
}

private data class ReadCounts(
    val selected: Int,
    val unrelated: Int,
    val allocatedBytes: Long,
    val sampledUsedHeap: Long,
)

private fun measureRead(
    observe: (((Segment) -> Unit)?) -> Unit,
    selected: (Segment) -> Boolean,
    read: () -> Unit,
): ReadCounts {
    var matches = 0
    var unrelated = 0
    observe { if (selected(it)) matches++ else unrelated++ }
    val memory = ManagementFactory.getThreadMXBean() as ThreadMXBean
    val thread = Thread.currentThread().threadId()
    val before = memory.getThreadAllocatedBytes(thread)
    try {
        read()
    } finally {
        observe(null)
    }
    val allocated = memory.getThreadAllocatedBytes(thread) - before
    val runtime = Runtime.getRuntime()
    return ReadCounts(matches, unrelated, allocated, runtime.totalMemory() - runtime.freeMemory())
}
