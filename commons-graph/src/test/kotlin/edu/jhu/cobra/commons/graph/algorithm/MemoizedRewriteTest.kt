/*
 * Ordered replacements and reuse in memoizedRewrite.
 * - `leaves bypass the cache` maps repeated leaves even with an active or completed key.
 * - `completed keys reuse the first expansion` counts reads within and across calls.
 * - `a back edge retains the current vertex` cuts by key and keeps the ordered union.
 * - `forced expansion follows the leaf visits` flattens an unchanged child set.
 * - `an unchanged union retains the vertex` compares membership independently of order.
 * - `a long chain returns its replacement` exercises bounded thread stack depth.
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class MemoizedRewriteTest {
    @Test
    fun `leaves bypass the cache`() {
        val leaves = mutableListOf<String>()
        val result = memoizedRewrite(
            root = "root",
            keyOf = { it.first() },
            isLeaf = { it.endsWith("leaf") },
            mapLeaf = { vertex ->
                leaves += vertex
                setOf("mapped")
            },
            children = { if (it == "root") listOf("child", "cleaf") else listOf("rleaf", "cleaf") },
            forceExpansion = { false },
        )
        assertEquals(listOf("rleaf", "cleaf", "cleaf"), leaves)
        assertEquals(setOf("mapped"), result)
    }

    @Test
    fun `completed keys reuse the first expansion`() {
        val reads = mutableListOf<String>()
        fun rewrite(): Set<String> = memoizedRewrite(
            root = "root",
            keyOf = { it.first() },
            isLeaf = { it == "leaf" },
            mapLeaf = { vertex ->
                reads += vertex
                setOf("replacement")
            },
            children = { vertex ->
                reads += vertex
                if (vertex == "root") listOf("one", "other") else listOf("leaf")
            },
            forceExpansion = { false },
        )

        repeat(2) {
            reads.clear()
            assertEquals(setOf("replacement"), rewrite())
            assertEquals(listOf("root", "one", "leaf"), reads)
        }
    }

    @Test
    fun `a back edge retains the current vertex`() {
        val result = memoizedRewrite(
            root = "root",
            keyOf = { it.first() },
            isLeaf = { it == "leaf" },
            mapLeaf = { linkedSetOf("b", "a") },
            children = { listOf("leaf", "repeat", "leaf") },
            forceExpansion = { false },
        )
        assertEquals(listOf("b", "a", "repeat"), result.toList())
    }

    @Test
    fun `forced expansion follows the leaf visits`() {
        val visits = mutableListOf<Int>()
        val result = memoizedRewrite(
            root = 0,
            keyOf = { it },
            isLeaf = { it != 0 },
            mapLeaf = { vertex ->
                visits += vertex
                setOf(vertex)
            },
            children = { listOf(2, 1, 2) },
            forceExpansion = { vertex ->
                visits += vertex
                true
            },
        )
        assertEquals(listOf(2, 1, 0), visits)
        assertEquals(listOf(2, 1), result.toList())
    }

    @Test
    fun `an unchanged union retains the vertex`() {
        val result = memoizedRewrite(
            root = 0,
            keyOf = { it },
            isLeaf = { it != 0 },
            mapLeaf = { setOf(3 - it) },
            children = { listOf(1, 2) },
            forceExpansion = { false },
        )
        assertEquals(setOf(0), result)
    }

    @Test
    fun `a long chain returns its replacement`() {
        val result = memoizedRewrite(
            root = 5_000,
            keyOf = { it },
            isLeaf = { it == 0 },
            mapLeaf = { setOf(-1) },
            children = { listOf(it - 1) },
            forceExpansion = { false },
        )
        assertEquals(setOf(-1), result)
    }
}
