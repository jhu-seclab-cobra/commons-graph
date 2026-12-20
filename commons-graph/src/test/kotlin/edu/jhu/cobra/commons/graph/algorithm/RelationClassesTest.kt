/*
 * Tests of the classes a relation joins (design-algorithm-relation-classes.md).
 *
 * - `two related elements form one class and an unrelated element is dropped` -- singletons are not returned
 * - `a chain of related pairs joins its ends through the middle element` -- the merge of classes
 * - `a pair already in one class is not given to the relation` -- the skip and the call order
 * - `fewer than two elements have no class` -- and no relation call
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class RelationClassesTest {
    private val calls = mutableListOf<Pair<Int, Int>>()

    private fun classes(
        elements: List<Int>,
        pairs: Set<Pair<Int, Int>>,
    ): Set<Set<Int>> =
        relationClasses(elements) { first, second ->
            calls += first to second
            first to second in pairs
        }

    @Test
    fun `two related elements form one class and an unrelated element is dropped`() {
        assertEquals(setOf(setOf(1, 2)), classes(listOf(1, 2, 3), setOf(1 to 2)))
        assertEquals(emptySet(), classes(listOf(1, 2), emptySet()))
    }

    @Test
    fun `a chain of related pairs joins its ends through the middle element`() {
        assertEquals(setOf(setOf(1, 2, 3)), classes(listOf(1, 2, 3), setOf(1 to 2, 2 to 3)))
        assertEquals(setOf(setOf(1, 3), setOf(2, 4)), classes(listOf(1, 2, 3, 4), setOf(1 to 3, 2 to 4)))
    }

    @Test
    fun `a pair already in one class is not given to the relation`() {
        classes(listOf(1, 2, 3), setOf(1 to 2, 1 to 3))
        assertEquals(listOf(1 to 2, 1 to 3), calls)
    }

    @Test
    fun `fewer than two elements have no class`() {
        assertEquals(emptySet(), classes(emptyList(), emptySet()))
        assertEquals(emptySet(), classes(listOf(1), emptySet()))
        assertEquals(emptyList(), calls)
    }
}
