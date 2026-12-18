/**
 * Behavioral tests for the reverse incidence index of dependents on the dependencies they read.
 *
 * - `a record lists the dependent under each dependency it read` -- two dependents, one shared dependency
 * - `a new record replaces the earlier one in both directions` -- a dropped dependency lists no dependent
 * - `an empty record holds nothing and cannot be marked` -- markDependent ignores a dependent with no record
 * - `marks keep the order of the calls and a repeated mark keeps its place` -- a visit counts each dependent
 * - `take returns only the selected marks and the others stay marked` -- a later take returns the rest
 * - `a replaced or dropped dependent loses its mark` -- no stale mark is taken
 * - `the counters count visits, insertions and removals` -- one value each on a fixed sequence
 */
package edu.jhu.cobra.commons.graph.index

import kotlin.test.Test
import kotlin.test.assertEquals

internal class ReverseIncidenceIndexTest {

    @Test
    fun `a record lists the dependent under each dependency it read`() {
        val index = ReverseIncidenceIndex<String, Int>()
        index.record("a", setOf(1, 2))
        index.record("b", setOf(2))
        assertEquals(setOf("a"), index.dependentsOf(1))
        assertEquals(setOf("a", "b"), index.dependentsOf(2))
        assertEquals(emptySet(), index.dependentsOf(3))
    }

    @Test
    fun `a new record replaces the earlier one in both directions`() {
        val index = ReverseIncidenceIndex<String, Int>()
        index.record("a", setOf(1, 2))
        index.record("a", setOf(2, 3))
        assertEquals(emptySet(), index.dependentsOf(1))
        assertEquals(setOf("a"), index.dependentsOf(2))
        assertEquals(setOf("a"), index.dependentsOf(3))
        index.drop("a")
        assertEquals(emptySet(), index.dependentsOf(2))
        assertEquals(emptySet(), index.dependentsOf(3))
    }

    @Test
    fun `an empty record holds nothing and cannot be marked`() {
        val index = ReverseIncidenceIndex<String, Int>()
        index.record("a", emptySet())
        index.markDependent("a")
        index.markDependent("unknown")
        assertEquals(emptyList(), index.take { true })
    }

    @Test
    fun `marks keep the order of the calls and a repeated mark keeps its place`() {
        val index = ReverseIncidenceIndex<String, Int>()
        index.record("a", setOf(1))
        index.record("b", setOf(2))
        index.record("c", setOf(1, 2))
        index.markDependent("b")
        index.mark(1)
        index.mark(2)
        val taken = index.take { true }
        assertEquals("b", taken.first())
        assertEquals(setOf("a", "b", "c"), taken.toSet())
        assertEquals(3, taken.size)
    }

    @Test
    fun `take returns only the selected marks and the others stay marked`() {
        val index = ReverseIncidenceIndex<String, Int>()
        index.record("a", setOf(1))
        index.record("b", setOf(1))
        index.mark(1)
        assertEquals(listOf("a"), index.take { it == "a" })
        assertEquals(emptyList(), index.take { it == "a" })
        assertEquals(listOf("b"), index.take { true })
    }

    @Test
    fun `a replaced or dropped dependent loses its mark`() {
        val index = ReverseIncidenceIndex<String, Int>()
        index.record("a", setOf(1))
        index.record("b", setOf(1))
        index.mark(1)
        index.record("a", setOf(2))
        index.drop("b")
        assertEquals(emptyList(), index.take { true })
    }

    @Test
    fun `the counters count visits, insertions and removals`() {
        val index = ReverseIncidenceIndex<String, Int>()
        index.record("a", setOf(1, 2))
        index.record("b", setOf(1))
        index.mark(1)
        index.mark(1)
        index.record("a", setOf(3))
        assertEquals(4, index.visits)
        assertEquals(4, index.insertions)
        assertEquals(2, index.removals)
    }
}
