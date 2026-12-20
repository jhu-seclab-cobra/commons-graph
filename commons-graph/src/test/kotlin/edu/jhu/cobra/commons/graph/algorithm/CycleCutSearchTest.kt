/*
 * Tests of the recursive search with cycle cuts.
 *
 * - `a child on the stack answers the cut and a result under it is not stored` -- two keys in a cycle
 * - `the cut records the depth of the child on the stack` -- a cycle that closes below the first key
 * - `a result whose lowlink equals its depth is stored` -- a key that cuts only itself
 * - `a stored result is read without a cut` -- a key under a stored key is expanded once
 * - `a key is popped when its expansion throws` -- the next search expands it again
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class CycleCutSearchTest {
    private val expansions = mutableListOf<String>()

    // The result of a key is the key and the results of its children; a cut child shows as `*`.
    private fun expansionOf(graph: Map<String, List<String>>): (String, (String) -> String) -> String =
        { key, child ->
            expansions += key
            key + graph[key].orEmpty().joinToString(",", "(", ")") { child(it) }
        }

    private fun searchOf() = CycleCutSearch<String, String>(cut = "*")

    @Test
    fun `a child on the stack answers the cut and a result under it is not stored`() {
        val search = searchOf()
        val expand = expansionOf(mapOf("a" to listOf("b"), "b" to listOf("a")))
        assertEquals("a(b(*))", search.visit("a", expand))
        assertEquals("b(a(b(*)))", search.visit("b", expand))
        assertEquals(listOf("a", "b", "b"), expansions)
    }

    @Test
    fun `the cut records the depth of the child on the stack`() {
        val search = searchOf()
        val expand = expansionOf(mapOf("r" to listOf("a"), "a" to listOf("b"), "b" to listOf("a")))
        assertEquals("r(a(b(*)))", search.visit("r", expand))
        // The lowlink of b is the depth of a, below the depth of b, so b was not stored; a was, and b reads it.
        assertEquals("b(a(b(*)))", search.visit("b", expand))
        assertEquals(listOf("r", "a", "b", "b"), expansions)
    }

    @Test
    fun `a result whose lowlink equals its depth is stored`() {
        val search = searchOf()
        val expand = expansionOf(mapOf("a" to listOf("a"), "b" to listOf("a")))
        assertEquals("a(*)", search.visit("a", expand))
        assertEquals("b(a(*))", search.visit("b", expand))
        assertEquals(listOf("a", "b"), expansions)
    }

    @Test
    fun `a stored result is read without a cut`() {
        val search = searchOf()
        val expand = expansionOf(mapOf("r" to listOf("s", "t"), "t" to listOf("s")))
        assertEquals("r(s(),t(s()))", search.visit("r", expand))
        assertEquals(listOf("r", "s", "t"), expansions)
    }

    @Test
    fun `a key is popped when its expansion throws`() {
        val search = searchOf()
        var fail = true
        val expand = { key: String, child: (String) -> String ->
            expansions += key
            if (key == "x" && fail) error("stop")
            if (key == "a") "a(" + child("x") + ")" else key
        }
        assertFailsWith<IllegalStateException> { search.visit("x", expand) }
        fail = false
        assertEquals("a(x)", search.visit("a", expand))
        assertEquals(listOf("x", "a", "x"), expansions)
    }
}
