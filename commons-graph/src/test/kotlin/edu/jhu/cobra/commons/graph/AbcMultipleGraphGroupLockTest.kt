package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.graph.GraphFixtures.TestEdge
import edu.jhu.cobra.commons.graph.GraphFixtures.TestMultipleGraph
import edu.jhu.cobra.commons.graph.storage.IStorage
import edu.jhu.cobra.commons.graph.storage.LayeredStorageImpl
import edu.jhu.cobra.commons.graph.storage.NativeConcurStorageImpl
import edu.jhu.cobra.commons.graph.storage.criticalSection
import java.util.concurrent.FutureTask
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue

internal class AbcMultipleGraphGroupLockTest {
    private val group: (String) -> String = { it }

    @Test
    fun `incoming predicate can enter the frozen storage critical section`() {
        checkSelection { graph, predicate -> graph.getIncomingEdges("t", "x", limit = 1, matches = predicate) }
    }

    @Test
    fun `outgoing predicate can enter the frozen storage critical section`() {
        checkSelection { graph, predicate -> graph.getOutgoingEdges("s", "x", limit = 1, matches = predicate) }
    }

    private fun checkSelection(select: (TestMultipleGraph, (TestEdge) -> Boolean) -> Sequence<TestEdge>) {
        for (inner in listOf(NativeConcurStorageImpl(group), LayeredStorageImpl(projection = null, tagGroup = group))) {
            val outer = LayeredStorageImpl(projection = null, tagGroup = group) { inner }
            val graph = TestMultipleGraph(outer)
            graph.addNode("s")
            graph.addNode("t")
            val edge = graph.addEdge("s", "t", "x")
            outer.freeze()

            val failure = IllegalStateException("predicate")
            assertSame(failure, assertFailsWith<IllegalStateException> { select(graph) { throw failure }.toList() })
            // Another thread cannot reenter a write hold left behind by the throwing predicate.
            val free = FutureTask { canEnter(outer) && canEnter(inner) }
            thread { free.run() }
            assertTrue(free.get())
            assertEquals(listOf(edge), select(graph) { canEnter(inner) }.toList())
        }
    }

    private fun canEnter(storage: IStorage): Boolean {
        val lock = checkNotNull(storage.criticalSectionLock)
        if (!lock.tryLock()) return false
        try {
            return storage.criticalSection { true }
        } finally {
            lock.unlock()
        }
    }
}
