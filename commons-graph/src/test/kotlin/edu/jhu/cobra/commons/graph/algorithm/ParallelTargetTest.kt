/*
 * Behavioral tests for parallel target grouping, resolution, and ordering.
 *
 * - `parallel edges to one target appear once with unioned labels` -- duplicate targets merge labels
 * - `resolve runs once per distinct target` -- resolution happens once per grouped target
 * - `targets order by position then tie identifier with empty positions first` -- declaration order and tie-breaking
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class ParallelTargetTest {
    private data class Edge(
        val target: String,
        val labels: Set<Int>,
    )

    private data class Vertex(
        val id: String,
        val position: SourcePosition,
    )

    @Test
    fun `parallel edges to one target appear once with unioned labels`() {
        val edges = sequenceOf(Edge("t1", setOf(1, 2)), Edge("t2", setOf(3)), Edge("t1", setOf(2, 4)))
        val vertices = mapOf("t1" to Vertex("t1", SourcePosition("a.php", 20)), "t2" to Vertex("t2", SourcePosition("a.php", 10)))

        val result =
            edges.parallelTargets(
                targetOf = Edge::target,
                labelsOf = Edge::labels,
                resolve = vertices::getValue,
                position = Vertex::position,
                tie = Vertex::id,
            )

        assertEquals(
            listOf(
                ParallelTarget(vertices.getValue("t2"), setOf(3)),
                ParallelTarget(vertices.getValue("t1"), setOf(1, 2, 4)),
            ),
            result,
        )
    }

    @Test
    fun `resolve runs once per distinct target`() {
        val edges = sequenceOf(Edge("t1", setOf(1)), Edge("t1", setOf(2)), Edge("t2", setOf(3)))
        val resolved = mutableListOf<String>()
        var positionCalls = 0

        edges.parallelTargets(
            targetOf = Edge::target,
            labelsOf = Edge::labels,
            resolve = {
                resolved += it
                Vertex(it, SourcePosition("a.php", 0))
            },
            position = {
                positionCalls++
                it.position
            },
            tie = Vertex::id,
        )

        assertEquals(listOf("t1", "t2"), resolved)
        assertEquals(2, positionCalls)
    }

    @Test
    fun `targets order by position then tie identifier with empty positions first`() {
        val edges =
            sequenceOf(
                Edge("located", setOf(1)),
                Edge("builtinB", setOf(2)),
                Edge("builtinA", setOf(3)),
            )
        val vertices =
            mapOf(
                "located" to Vertex("located", SourcePosition("a.php", 5)),
                "builtinB" to Vertex("builtinB", SourcePosition("", 0)),
                "builtinA" to Vertex("builtinA", SourcePosition("", 0)),
            )

        val result =
            edges.parallelTargets(
                targetOf = Edge::target,
                labelsOf = Edge::labels,
                resolve = vertices::getValue,
                position = Vertex::position,
                tie = Vertex::id,
            )

        assertEquals(listOf("builtinA", "builtinB", "located"), result.map { it.vertex.id })
    }
}
