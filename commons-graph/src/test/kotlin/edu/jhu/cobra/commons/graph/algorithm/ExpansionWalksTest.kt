/*
 * Expansion walk tests
 * - `absent children yield the acquired root`
 * - `empty children yield no leaves`
 * - `both parents expand a shared child but each leaf appears once`
 * - `only the root is acquired and expanded before iteration`
 * - `the first pop of each key projects then expands once`
 * - `a null projection still allows expansion`
 * - `absent successors discard earlier projections and stop the walk`
 * - `a graph without edges projects the start`
 * - `an allowed tree tests each occurrence`
 * - `rejection skips the children and all pending tests`
 * - `a rejected root has no child read`
 * - `a deep chain uses no recursive calls`
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal class ExpansionWalksTest {
    @Test
    fun `absent children yield the acquired root`() {
        assertEquals(listOf(2), expandedLeaves(1, Int::inc) { null }.toList())
    }

    @Test
    fun `empty children yield no leaves`() {
        assertTrue(expandedLeaves(1, { it }) { emptyList() }.none())
    }

    @Test
    fun `both parents expand a shared child but each leaf appears once`() {
        val edges = mapOf(1 to listOf(2, 3), 2 to listOf(4, 5), 3 to listOf(4, 6), 4 to listOf(7))
        val visits = mutableListOf<Int>()
        val leaves = expandedLeaves(1, { it.also(visits::add) }, edges::get)

        assertEquals(listOf(7, 5, 6), leaves.toList())
        assertEquals(listOf(1, 2, 4, 7, 5, 3, 4, 7, 6), visits)
    }

    @Test
    fun `only the root is acquired and expanded before iteration`() {
        val calls = mutableListOf<Int>()
        val edges = mapOf(2 to listOf(3, 9), 4 to listOf(5))
        val leaves =
            expandedLeaves(
                root = 1,
                acquire = { calls.add(it); it + 1 },
                children = { calls.add(it); edges[it] },
            )
        assertEquals(listOf(1, 2), calls)
        assertEquals(6, leaves.first())
        assertEquals(listOf(1, 2, 3, 4, 5, 6), calls)
    }

    @Test
    fun `the first pop of each key projects then expands once`() {
        val edges = mapOf(1 to listOf(2, 3), 3 to listOf(-2), -2 to listOf(1))
        val calls = mutableListOf<String>()
        val result =
            projectionsOfReached(
                start = 1,
                keyOf = { calls.add("k$it"); kotlin.math.abs(it) },
                project = { calls.add("p$it"); it },
                successorsOrNull = { calls.add("s$it"); edges[it].orEmpty() },
            )
        assertEquals(listOf(1, 3, -2), result?.toList())
        assertEquals(listOf("k1", "p1", "s1", "k3", "p3", "s3", "k-2", "p-2", "s-2", "k1", "k2"), calls)
    }

    @Test
    fun `a null projection still allows expansion`() {
        val edges = mapOf(1 to listOf(2, 3))
        val result = projectionsOfReached(1, { it }, { if (it == 1) null else "same" }) { edges[it].orEmpty() }
        assertEquals(setOf("same"), result)
    }

    @Test
    fun `absent successors discard earlier projections and stop the walk`() {
        val visits = mutableListOf<Int>()
        val edges = mapOf(1 to listOf(2, 3))
        assertNull(projectionsOfReached(1, { it }, { it.also(visits::add) }, edges::get))
        assertEquals(listOf(1, 3), visits)
    }

    @Test
    fun `a graph without edges projects the start`() {
        assertEquals(setOf(1), projectionsOfReached(1, { it }, { it }) { emptyList() })
    }

    @Test
    fun `an allowed tree tests each occurrence`() {
        val visits = mutableListOf<Int>()
        val edges = mapOf(1 to listOf(2, 3, 2))
        assertTrue(isEveryNodeAllowed(1, { edges[it].orEmpty().asSequence() }, visits::add))
        assertEquals(listOf(1, 2, 3, 2), visits)
    }

    @Test
    fun `rejection skips the children and all pending tests`() {
        val visits = mutableListOf<Int>()
        val accepted =
            isEveryNodeAllowed(
                root = 1,
                children = { if (it == 1) sequenceOf(2, 3) else error("expanded rejected child") },
                allowed = { visits.add(it); it != 3 },
            )
        assertFalse(accepted)
        assertEquals(listOf(1, 3), visits)
    }

    @Test
    fun `a rejected root has no child read`() {
        assertFalse(isEveryNodeAllowed(1, { error("expanded rejected root") }) { false })
    }

    @Test
    fun `a deep chain uses no recursive calls`() {
        val depth = 100_000
        val children = { node: Int -> if (node == depth) emptySequence() else sequenceOf(node + 1) }
        assertFalse(isEveryNodeAllowed(0, children) { it < depth })
    }
}
