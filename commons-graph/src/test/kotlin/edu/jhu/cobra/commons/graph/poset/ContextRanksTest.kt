/*
 * Tests of the context ranks (design-layer-precedence.md).
 *
 * - `the nearest context of a declaration stays` -- a later context of the same declaration is dropped, a context
 *   without a declaration stays
 * - `the boundary is the first label of the owner's declaration` -- else the largest rank, the owner is asked once
 * - `no declaration function or no owner gives the largest rank` -- the owner is not asked without a declaration
 *   function
 */
package edu.jhu.cobra.commons.graph.poset

import kotlin.test.Test
import kotlin.test.assertEquals

internal class ContextRanksTest {
    private val a = Label("a")
    private val b = Label("b")
    private val c = Label("c")
    private val d = Label("d")

    @Test
    fun `the nearest context of a declaration stays`() {
        val ranks = linkedMapOf(a to 0, b to 1, c to 2, d to 3)
        val contexts = mapOf(a to a, b to b, c to a, d to d)
        val declarations = mapOf(a to "f", b to "f")
        val kept = nearestContextRanks(ranks, { declarations[it] }, { contexts.getValue(it) })
        assertEquals(listOf(a, c, d), kept.keys.toList())
        assertEquals(mapOf(a to 0, c to 2, d to 3), kept)
    }

    @Test
    fun `the boundary is the first label of the owner's declaration`() {
        val declarations = mapOf(b to "f", c to "f", d to "g")
        var asked = 0
        val owner = {
            asked++
            "f"
        }
        assertEquals(1, boundaryRank(listOf(a, b, c), { declarations[it] }, owner))
        assertEquals(1, asked)
        assertEquals(Int.MAX_VALUE, boundaryRank(listOf(a, d), { declarations[it] }, owner))
    }

    @Test
    fun `no declaration function or no owner gives the largest rank`() {
        var asked = 0
        assertEquals(
            Int.MAX_VALUE,
            boundaryRank<String>(listOf(a), null) {
                asked++
                "f"
            },
        )
        assertEquals(0, asked)
        assertEquals(Int.MAX_VALUE, boundaryRank(listOf(a), { "f" }) { null })
    }
}
