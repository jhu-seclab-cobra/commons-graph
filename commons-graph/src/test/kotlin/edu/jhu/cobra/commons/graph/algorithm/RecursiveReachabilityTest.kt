/*
 * Tests of the recursive reachability with a cache per node and key (design-algorithm-reachability.md).
 *
 * - `a successful search marks every node on its path as reached` -- the second question expands nothing
 * - `a failed search without an assumption caches every visited node` -- the second question expands nothing
 * - `a request for a running key answers false and is not cached` -- the next question searches again
 * - `a recursive request inside a successful search does not stop the answer` -- the success is cached
 * - `the key is part of the question` -- one node, two keys, two answers
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

internal class RecursiveReachabilityTest {
    // Node 0 is the start. Each call of the predecessor function is recorded with its node.
    private val calls = mutableListOf<Int>()

    // [predecessors] receives the object itself, so it can ask again.
    private fun reachability(
        predecessors: (RecursiveReachability<Int, String>, Int, String) -> List<Int>,
    ): RecursiveReachability<Int, String> {
        lateinit var self: RecursiveReachability<Int, String>
        self =
            RecursiveReachability(
                isStart = { it == 0 },
                predecessors = { node, key ->
                    calls += node
                    predecessors(self, node, key)
                },
            )
        return self
    }

    private fun fixed(edges: Map<Int, List<Int>>) = reachability { _, node, _ -> edges[node].orEmpty() }

    @Test
    fun `a successful search marks every node on its path as reached`() {
        val reachability = fixed(mapOf(3 to listOf(2), 2 to listOf(1), 1 to listOf(0)))
        assertTrue(reachability.reached(3, "k"))
        assertEquals(listOf(3, 2, 1), calls)
        assertTrue(reachability.reached(2, "k"))
        assertTrue(reachability.reached(1, "k"))
        assertEquals(3, calls.size)
    }

    @Test
    fun `a failed search without an assumption caches every visited node`() {
        val reachability = fixed(mapOf(3 to listOf(2), 2 to listOf(1)))
        assertFalse(reachability.reached(3, "k"))
        assertEquals(listOf(3, 2, 1), calls)
        assertFalse(reachability.reached(2, "k"))
        assertFalse(reachability.reached(3, "k"))
        assertEquals(3, calls.size)
    }

    @Test
    fun `a request for a running key answers false and is not cached`() {
        var recursive: Boolean? = null
        val reachability =
            reachability { self, node, key ->
                recursive = self.reached(node, key)
                emptyList()
            }
        assertFalse(reachability.reached(5, "k"))
        assertEquals(false, recursive)
        assertEquals(listOf(5), calls)
        assertFalse(reachability.reached(5, "k"))
        assertEquals(listOf(5, 5), calls)
    }

    @Test
    fun `a recursive request inside a successful search does not stop the answer`() {
        val reachability =
            reachability { self, node, key ->
                assertFalse(self.reached(node, key))
                listOf(0)
            }
        assertTrue(reachability.reached(1, "k"))
        assertTrue(reachability.reached(1, "k"))
        assertEquals(listOf(1), calls)
    }

    @Test
    fun `the key is part of the question`() {
        val reachability = reachability { _, _, key -> if (key == "open") listOf(0) else emptyList() }
        assertTrue(reachability.reached(1, "open"))
        assertFalse(reachability.reached(1, "closed"))
        assertEquals(listOf(1, 1), calls)
    }
}
