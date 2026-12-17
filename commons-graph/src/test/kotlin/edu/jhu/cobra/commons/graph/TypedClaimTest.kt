/*
 * - A first claim writes only the selected property and a repeat checks it.
 * - Competing types yield one successful claim and one structural error.
 * - Edge tags omit the caller's unset entry.
 * - A structural error without a Node keeps the caller's diagnostic.
 */
package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.graph.storage.NativeConcurStorageImpl
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame

internal class TypedClaimTest {
    private val storage = NativeConcurStorageImpl()
    private val source = GraphFixtures.TestMultipleGraph(storage).addNode("a")
    private val graph = object : AbcMultipleGraph<TypeNode, GraphFixtures.TestEdge>() {
        override val storage = this@TypedClaimTest.storage
        override val graphId = "target"

        override fun newNodeObj() = TypeNode()

        override fun newEdgeObj() = GraphFixtures.TestEdge()
    }

    @Test
    fun `claim once and check the selected type property on repeat`() {
        val node = graph.claimTyped(source, Kind.SINK, TypeNode::namedKind)
        assertEquals(source.storageId, node.storageId)
        assertEquals(Kind.SINK, node.namedKind)
        assertEquals(Kind.SOURCE, node.kind)
        assertSame(node, graph.claimTyped(source, Kind.SINK, TypeNode::namedKind))
        val failure = assertFailsWith<GraphStructureException> {
            graph.claimTyped(source, Kind.SOURCE, TypeNode::namedKind)
        }
        assertEquals(graph.graphId, failure.graph)
        assertEquals(source.id, failure.forNode)
        assertEquals("target node a has type SINK, expected SOURCE", failure.msg)
        assertEquals(Kind.SINK, node.namedKind)
    }

    @Test
    fun `concurrent claims for different types have one winner`() {
        val workers = Executors.newFixedThreadPool(Kind.entries.size)
        val ready = CountDownLatch(Kind.entries.size)
        try {
            val claims = Kind.entries.map { type ->
                workers.submit<Kind?> {
                    ready.countDown()
                    check(ready.await(TIMEOUT_SECONDS, TimeUnit.SECONDS))
                    try {
                        graph.claimTyped(source, type, TypeNode::kind)
                        type
                    } catch (failure: GraphStructureException) {
                        assertEquals(source.id, failure.forNode)
                        null
                    }
                }
            }
            val winner = claims.mapNotNull { it.get(TIMEOUT_SECONDS, TimeUnit.SECONDS) }.single()
            assertEquals(winner, graph.getNode(source.id)?.kind)
        } finally {
            workers.shutdownNow()
        }
    }

    @Test
    fun `omit the supplied unset edge type`() {
        assertEquals(setOf("SINK"), edgeTagsOf(Kind.entries, Kind.SOURCE))
        assertEquals(emptySet(), edgeTagsOf(listOf(Kind.SINK), Kind.SINK))
    }

    @Test
    fun `keep a structural diagnostic without a node`() {
        val error = GraphStructureException("target", msg = "missing root")
        assertNull(error.forNode)
        val expected = "Graph target shows an unexpected structure about the node null (message: missing root)"
        assertEquals(expected, error.message)
    }

    private companion object {
        const val TIMEOUT_SECONDS = 10L
    }
}
