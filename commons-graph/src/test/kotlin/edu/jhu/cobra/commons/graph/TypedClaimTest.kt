/*
 * - A first claim writes only the selected property and a repeat checks it.
 * - Competing types yield one successful claim and one structural error.
 * - Edge tags omit the caller's unset entry.
 * - A structural error without a Node keeps the caller's diagnostic.
 */
package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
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
    fun `a matching type does not authorize a different row`() {
        val other = GraphFixtures.TestMultipleGraph(storage, "other").addNode(source.id)
        storage.atomic { graph.claimTyped(source, Kind.SINK, namedKind) }
        assertFailsWith<IllegalArgumentException> {
            storage.atomic { graph.claimTyped(other, Kind.SINK, namedKind) }
        }
    }

    @Test
    fun `claim once and check the selected type property on repeat`() {
        val node = storage.atomic { graph.claimTyped(source, Kind.SINK, namedKind) }
        assertEquals(source.storageId, node.storageId)
        assertEquals(Kind.SINK, node.namedKind)
        assertEquals(Kind.SOURCE, node.kind)
        assertSame(node, storage.atomic { graph.claimTyped(source, Kind.SINK, namedKind) })
        val failure = assertFailsWith<GraphStructureException> {
            storage.atomic { graph.claimTyped(source, Kind.SOURCE, namedKind) }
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
                        storage.atomic { graph.claimTyped(source, type, kindField) }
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
