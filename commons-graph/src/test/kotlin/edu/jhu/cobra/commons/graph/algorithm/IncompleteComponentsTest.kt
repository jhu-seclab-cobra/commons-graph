/*
 * Reverse dependencies of incompleteComponents.
 * - `a local failure reaches a chain of dependents` checks a seed seen before its dependents and projection counts.
 * - `a null dependency marks its owner` checks a missing target alongside a present one.
 * - `a cycle propagates a missing dependency once` checks termination with repeated edges.
 * - `complete dependencies leave the result empty` checks a cycle without a seed.
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class IncompleteComponentsTest {
    @Test
    fun `a local failure reaches a chain of dependents`() {
        val components = mapOf("a" to "a", "b" to "b", "c" to "c")
        val edges = mapOf("b" to "a", "c" to "b")
        val reads = mutableListOf<String>()

        val result = incompleteComponents(
            components,
            incomplete = { key ->
                reads += "test $key"
                key == "a"
            },
            dependencies = { key ->
                reads += "read $key"
                sequenceOf(edges[key]).filterNotNull()
            },
        )

        assertEquals(setOf("a", "b", "c"), result)
        assertEquals(listOf("test a", "read a", "test b", "read b", "test c", "read c"), reads)
    }

    @Test
    fun `a null dependency marks its owner`() {
        val components = mapOf("a" to listOf(null, "b"), "b" to emptyList())

        assertEquals(setOf("a"), incompleteComponents(components, { false }) { it.asSequence() })
    }

    @Test
    fun `a cycle propagates a missing dependency once`() {
        val components = mapOf("a" to listOf("b", "b"), "b" to listOf("a", null))

        assertEquals(setOf("a", "b"), incompleteComponents(components, { false }) { it.asSequence() })
    }

    @Test
    fun `complete dependencies leave the result empty`() {
        val components = mapOf("a" to listOf("b"), "b" to listOf("a"))

        assertEquals(emptySet(), incompleteComponents(components, { false }) { it.asSequence() })
    }
}
