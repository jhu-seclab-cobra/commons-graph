/*
 * Behavioral tests for the placement of components after the components they depend on.
 *
 * - `a ready component is chosen by the comparator` -- two components that depend on one leaf are placed by rank
 * - `a dependency cycle is placed as one component` -- b and c reach each other and are placed together after d
 * - `a graph without edges is placed by the comparator alone` -- three singletons come out in comparator order
 * - `a node without an entry is placed before its dependent` -- a to z with no entry for z yields z, a
 * - `a component waits for every component it depends on` -- a ready component with a late dependency is held back
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class ComponentScheduleTest {
    private val byName = Comparator<Set<String>> { left, right -> left.min().compareTo(right.min()) }
    private val byNameDescending = byName.reversed()

    @Test
    fun `a ready component is chosen by the comparator`() {
        val graph = mapOf("a" to setOf("z"), "b" to setOf("z"), "z" to emptySet())
        assertEquals(listOf(setOf("z"), setOf("a"), setOf("b")), scheduleComponents(graph, byName))
        assertEquals(listOf(setOf("z"), setOf("b"), setOf("a")), scheduleComponents(graph, byNameDescending))
    }

    @Test
    fun `a dependency cycle is placed as one component`() {
        val graph = mapOf("a" to setOf("b"), "b" to setOf("c", "d"), "c" to setOf("b"), "d" to emptySet())
        assertEquals(listOf(setOf("d"), setOf("b", "c"), setOf("a")), scheduleComponents(graph, byName))
    }

    @Test
    fun `a graph without edges is placed by the comparator alone`() {
        val graph = mapOf("b" to emptySet<String>(), "c" to emptySet(), "a" to emptySet())
        assertEquals(listOf(setOf("a"), setOf("b"), setOf("c")), scheduleComponents(graph, byName))
        assertEquals(listOf(setOf("c"), setOf("b"), setOf("a")), scheduleComponents(graph, byNameDescending))
    }

    @Test
    fun `a node without an entry is placed before its dependent`() {
        assertEquals(listOf(setOf("z"), setOf("a")), scheduleComponents(mapOf("a" to setOf("z")), byName))
    }

    @Test
    fun `a component waits for every component it depends on`() {
        val graph = mapOf("a" to setOf("m", "z"), "m" to setOf("z"), "z" to emptySet(), "b" to emptySet())
        assertEquals(
            listOf(setOf("b"), setOf("z"), setOf("m"), setOf("a")),
            scheduleComponents(graph, byName),
        )
    }
}
