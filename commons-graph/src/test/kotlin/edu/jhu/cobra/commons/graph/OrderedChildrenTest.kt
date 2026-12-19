package edu.jhu.cobra.commons.graph

import kotlin.test.Test
import kotlin.test.assertEquals

/*
 * Ordered child endpoint selection on synthetic directed edges with integer ordinals.
 *
 * - `edges in any adjacency order come back by ascending ordinal` -- sorting ignores input order
 * - `equal ordinals keep the edge order` -- stable sort preserves arrival order for ties
 * - `a rejected edge is dropped before sorting and resolution` -- predicate filters before resolve
 * - `a missing endpoint is skipped while remaining entries keep their edge ordinals` -- null drops without renumbering
 * - `each selected edge is resolved once` -- resolver call count equals selected edge count
 */
internal class OrderedChildrenTest {
    private data class Edge(
        val label: String,
        val ordinal: Int,
        val target: String,
    )

    private val nodes = mapOf("a" to "A", "b" to "B", "c" to "C", "d" to "D")

    @Test
    fun `edges in any adjacency order come back by ascending ordinal`() {
        val edges = listOf(Edge("x", 2, "c"), Edge("x", 0, "a"), Edge("x", 1, "b"))
        assertEquals(
            listOf("A", "B", "C"),
            orderedChildren(edges.asSequence(), ordinal = { it.ordinal }, resolve = { nodes[it.target] }),
        )
        assertEquals(
            listOf(0 to "A", 1 to "B", 2 to "C"),
            orderedIndexedChildren(edges.asSequence(), ordinal = { it.ordinal }, resolve = { nodes[it.target] }),
        )
    }

    @Test
    fun `equal ordinals keep the edge order`() {
        val edges = listOf(Edge("x", 1, "b"), Edge("x", 0, "a"), Edge("x", 1, "c"), Edge("x", 1, "d"))
        assertEquals(
            listOf("A", "B", "C", "D"),
            orderedChildren(edges.asSequence(), ordinal = { it.ordinal }, resolve = { nodes[it.target] }),
        )
        assertEquals(
            listOf(0 to "A", 1 to "B", 1 to "C", 1 to "D"),
            orderedIndexedChildren(edges.asSequence(), ordinal = { it.ordinal }, resolve = { nodes[it.target] }),
        )
    }

    @Test
    fun `a rejected edge is dropped before sorting and resolution`() {
        val resolved = ArrayList<String>()
        val edges = listOf(Edge("keep", 2, "c"), Edge("skip", 0, "a"), Edge("keep", 1, "b"))
        val children =
            orderedChildren(
                edges.asSequence(),
                ordinal = { it.ordinal },
                resolve = {
                    resolved += it.target
                    nodes[it.target]
                },
            ) { it.label == "keep" }
        assertEquals(listOf("B", "C"), children)
        assertEquals(listOf("b", "c"), resolved)
    }

    @Test
    fun `a missing endpoint is skipped while remaining entries keep their edge ordinals`() {
        val edges = listOf(Edge("x", 2, "c"), Edge("x", 1, "gone"), Edge("x", 0, "a"))
        assertEquals(
            listOf("A", "C"),
            orderedChildren(edges.asSequence(), ordinal = { it.ordinal }, resolve = { nodes[it.target] }),
        )
        assertEquals(
            listOf(0 to "A", 2 to "C"),
            orderedIndexedChildren(edges.asSequence(), ordinal = { it.ordinal }, resolve = { nodes[it.target] }),
        )
    }

    @Test
    fun `each selected edge is resolved once`() {
        val resolvedChildren = ArrayList<String>()
        val resolvedIndexed = ArrayList<String>()
        val edges = listOf(Edge("x", 2, "c"), Edge("x", 0, "gone"), Edge("x", 1, "b"))
        orderedChildren(
            edges.asSequence(),
            ordinal = { it.ordinal },
            resolve = {
                resolvedChildren += it.target
                nodes[it.target]
            },
        )
        orderedIndexedChildren(
            edges.asSequence(),
            ordinal = { it.ordinal },
            resolve = {
                resolvedIndexed += it.target
                nodes[it.target]
            },
        )
        assertEquals(listOf("gone", "b", "c"), resolvedChildren)
        assertEquals(listOf("gone", "b", "c"), resolvedIndexed)
    }
}
