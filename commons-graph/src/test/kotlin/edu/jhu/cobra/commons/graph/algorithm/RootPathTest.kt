/**
 * Behavioral tests for the enumeration of the finite root paths of a start value.
 *
 * - `a start that is a root gives the steps the root brings` -- no predecessor is asked
 * - `a root path carries the root steps and then the step of each predecessor` -- nearest the root first
 * - `a root without steps takes only the steps of the path` -- the empty step list of the root
 * - `the last predecessor is walked first` -- the order of the result follows the stack
 * - `a value reached by two paths is walked once for each path` -- no merging of paths
 * - `a repeated key on the current path ends the path` -- the cycle yields no result of its own
 * - `a value that is not eligible ends the path` -- no result and no predecessor call
 * - `a path with no root gives no result` -- a start that has no predecessor
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class RootPathTest {
    private fun paths(
        start: String,
        graph: Map<String, List<Pair<String, String>>>,
        roots: Map<String, List<String>>,
        eligible: (String) -> Boolean = { true },
        asked: MutableList<String> = mutableListOf(),
    ): List<RootPath<String, String>> =
        rootPaths(
            start = start,
            keyOf = { it },
            eligible = eligible,
            root = { value -> roots[value]?.let { RootPath(value, it) } },
            predecessors = { value ->
                asked += value
                graph[value].orEmpty().asSequence()
            },
        ).toList()

    @Test
    fun `a start that is a root gives the steps the root brings`() {
        val asked = mutableListOf<String>()
        val result = paths("r", mapOf("r" to listOf("p" to "x")), mapOf("r" to listOf("own")), asked = asked)
        assertEquals(listOf(RootPath("r", listOf("own"))), result)
        assertEquals(emptyList(), asked)
    }

    @Test
    fun `a root path carries the root steps and then the step of each predecessor`() {
        val graph = mapOf("a" to listOf("b" to "ab"), "b" to listOf("r" to "br"))
        assertEquals(
            listOf(RootPath("r", listOf("own", "br", "ab"))),
            paths("a", graph, mapOf("r" to listOf("own"))),
        )
    }

    @Test
    fun `a root without steps takes only the steps of the path`() {
        val graph = mapOf("a" to listOf("r" to "ar"))
        assertEquals(listOf(RootPath("r", listOf("ar"))), paths("a", graph, mapOf("r" to emptyList())))
    }

    @Test
    fun `the last predecessor is walked first`() {
        val graph = mapOf("a" to listOf("r1" to "1", "r2" to "2"))
        val roots = mapOf("r1" to emptyList<String>(), "r2" to emptyList())
        assertEquals(listOf("r2", "r1"), paths("a", graph, roots).map { it.root })
    }

    @Test
    fun `a value reached by two paths is walked once for each path`() {
        val graph =
            mapOf(
                "a" to listOf("b" to "ab", "c" to "ac"),
                "b" to listOf("r" to "br"),
                "c" to listOf("r" to "cr"),
            )
        assertEquals(
            listOf(RootPath("r", listOf("cr", "ac")), RootPath("r", listOf("br", "ab"))),
            paths("a", graph, mapOf("r" to emptyList())),
        )
    }

    @Test
    fun `a repeated key on the current path ends the path`() {
        val graph = mapOf("a" to listOf("b" to "ab"), "b" to listOf("a" to "ba", "r" to "br"))
        assertEquals(
            listOf(RootPath("r", listOf("br", "ab"))),
            paths("a", graph, mapOf("r" to emptyList())),
        )
    }

    @Test
    fun `a value that is not eligible ends the path`() {
        val asked = mutableListOf<String>()
        val graph = mapOf("a" to listOf("b" to "ab", "c" to "ac"), "b" to listOf("r" to "br"))
        val result = paths("a", graph, mapOf("r" to emptyList()), eligible = { it != "b" }, asked = asked)
        assertEquals(emptyList(), result)
        assertEquals(listOf("a", "c"), asked)
    }

    @Test
    fun `a path with no root gives no result`() {
        assertEquals(emptyList(), paths("a", emptyMap(), mapOf("r" to emptyList())))
    }
}
