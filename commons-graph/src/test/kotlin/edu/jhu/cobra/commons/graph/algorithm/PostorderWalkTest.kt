/*
 * Tests of the iterative postorder walk.
 *
 * - `a child is yielded before the item that entered it` -- finish order of a small tree, root last
 * - `a key met twice is entered and yielded once` -- a diamond and a cycle through the root
 * - `one children query runs per entered item` -- the queries of a diamond and of a repeated key
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class PostorderWalkTest {
    private fun postorder(
        graph: Map<Int, List<Int>>,
        queries: MutableList<Int> = mutableListOf(),
    ): List<Int> =
        postorderSequence(
            root = 0,
            children = {
                queries += it
                graph[it].orEmpty().asSequence()
            },
            keyOf = { it },
        ).toList()

    @Test
    fun `a child is yielded before the item that entered it`() {
        assertEquals(listOf(3, 1, 2, 0), postorder(mapOf(0 to listOf(1, 2), 1 to listOf(3))))
    }

    @Test
    fun `a key met twice is entered and yielded once`() {
        assertEquals(listOf(3, 1, 2, 0), postorder(mapOf(0 to listOf(1, 2), 1 to listOf(3), 2 to listOf(3))))
        assertEquals(listOf(1, 0), postorder(mapOf(0 to listOf(1), 1 to listOf(0))))
    }

    @Test
    fun `one children query runs per entered item`() {
        val queries = mutableListOf<Int>()
        postorder(mapOf(0 to listOf(1, 2), 1 to listOf(3), 2 to listOf(3, 1)), queries)
        assertEquals(listOf(0, 1, 3, 2), queries)
    }
}
