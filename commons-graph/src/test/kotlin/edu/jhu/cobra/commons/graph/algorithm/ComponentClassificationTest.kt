/*
 * Behavioral tests for component classification over a predecessor closure (design-algorithm-component-classification.md).
 *
 * - `a cycle containing a marked key marks every key of it` -- every member of the cycle is stored as true
 * - `a cycle without a marked key gives false` -- every member of an unmarked cycle is stored as false
 * - `a key outside a cycle gives false` -- an unmarked key after a marked cycle is false
 * - `a classified key is not expanded again and its edges are dropped` -- reuse across queries drops classified edges
 * - `a second call with the root in the map reads nothing` -- cached root triggers neither predecessors nor isMarked
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class ComponentClassificationTest {
    @Test
    fun `a cycle containing a marked key marks every key of it`() {
        val edges = mapOf("a" to listOf("b"), "b" to listOf("c"), "c" to listOf("a"))
        val classified = HashMap<String, Boolean>()

        val result = classifyComponents("a", classified, { edges[it].orEmpty() }) { it == "b" }

        assertEquals(true, result)
        assertEquals(mapOf("a" to true, "b" to true, "c" to true), classified)
    }

    @Test
    fun `a cycle without a marked key gives false`() {
        val edges = mapOf("a" to listOf("b"), "b" to listOf("a"))
        val classified = HashMap<String, Boolean>()

        val result = classifyComponents("a", classified, { edges[it].orEmpty() }) { false }

        assertEquals(false, result)
        assertEquals(mapOf("a" to false, "b" to false), classified)
    }

    @Test
    fun `a key outside a cycle gives false`() {
        val edges = mapOf("header" to listOf("body"), "body" to listOf("header"), "after" to listOf("body"))
        val classified = HashMap<String, Boolean>()

        val result = classifyComponents("after", classified, { edges[it].orEmpty() }) { it == "header" }

        assertEquals(false, result)
        assertEquals(mapOf("header" to true, "body" to true, "after" to false), classified)
    }

    @Test
    fun `a classified key is not expanded again and its edges are dropped`() {
        val edges = mapOf("a" to emptyList(), "b" to listOf("a"), "c" to listOf("b"))
        val classified = HashMap<String, Boolean>()
        val reads = HashMap<String, Int>()
        val checks = HashMap<String, Int>()

        fun query(root: String): Boolean =
            classifyComponents(
                root,
                classified,
                predecessors = { key ->
                    reads.merge(key, 1, Int::plus)
                    edges[key].orEmpty()
                },
                isMarked = { key ->
                    checks.merge(key, 1, Int::plus)
                    false
                },
            )

        assertEquals(false, query("b"))
        // An edge into a classified key is dropped so even a pre-populated reverse edge cannot merge components.
        val cyclicIfNotDropped = mapOf("c" to listOf("b"), "b" to listOf("c"))
        val result =
            classifyComponents(
                "c",
                classified,
                predecessors = { key ->
                    reads.merge(key, 1, Int::plus)
                    cyclicIfNotDropped[key].orEmpty()
                },
                isMarked = { key ->
                    checks.merge(key, 1, Int::plus)
                    key == "b"
                },
            )

        assertEquals(false, result)
        assertEquals(mapOf("a" to 1, "b" to 1, "c" to 1), reads)
        assertEquals(mapOf("a" to 1, "b" to 1, "c" to 1), checks)
    }

    @Test
    fun `a second call with the root in the map reads nothing`() {
        val edges = mapOf("a" to listOf("b"), "b" to listOf("a"))
        val classified = HashMap<String, Boolean>()
        assertEquals(true, classifyComponents("a", classified, { edges[it].orEmpty() }) { it == "b" })

        var reads = 0
        var checks = 0
        val second =
            classifyComponents(
                "a",
                classified,
                predecessors = {
                    reads++
                    edges[it].orEmpty()
                },
                isMarked = {
                    checks++
                    false
                },
            )

        assertEquals(true, second)
        assertEquals(0, reads)
        assertEquals(0, checks)
    }
}
