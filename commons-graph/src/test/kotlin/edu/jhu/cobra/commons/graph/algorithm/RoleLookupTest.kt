/*
 * Tests of RoleLookup (design-role-lookup.md).
 *
 * - `the first role whose position is the position is found with its owner` -- role order and owner
 * - `a position with no owner answers null` -- owner null, no role tried
 * - `a position that no role names answers null` -- every role tried
 * - `a null for an existing position is remembered` -- the second lookup calls no function
 * - `a null for an absent position is not remembered` -- the same position is asked again
 * - `a position emitted after a null answer answers with its role` -- absent first, present later
 * - `a lookup of thousands of positions twice calls no function the second time` -- growth check
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

internal class RoleLookupTest {
    private val owners = HashMap<String, String>()
    private val slots = HashMap<Pair<String, String>, String>()
    private val present = HashSet<String>()
    private var ownerCalls = 0
    private var positionCalls = 0
    private var existsCalls = 0

    private val lookup =
        RoleLookup<String, String>(
            roles = listOf("enter", "leave"),
            owner = {
                ownerCalls++
                owners[it]
            },
            position = { role, owner ->
                positionCalls++
                slots[role to owner]
            },
            exists = {
                existsCalls++
                it in present
            },
        )

    private fun emit(
        position: String,
        owner: String,
        role: String?,
    ) {
        present += position
        owners[position] = owner
        if (role != null) slots[role to owner] = position
    }

    private fun calls() = ownerCalls + positionCalls + existsCalls

    @Test
    fun `the first role whose position is the position is found with its owner`() {
        emit("p1", "o", "enter")
        emit("p2", "o", "leave")
        assertEquals(RoleMatch("o", "enter"), lookup.lookup("p1"))
        assertEquals(RoleMatch("o", "leave"), lookup.lookup("p2"))
        assertEquals(0, existsCalls)
    }

    @Test
    fun `a position with no owner answers null`() {
        present += "x"
        assertNull(lookup.lookup("x"))
        assertEquals(0, positionCalls)
    }

    @Test
    fun `a position that no role names answers null`() {
        emit("p1", "o", null)
        assertNull(lookup.lookup("p1"))
        assertEquals(2, positionCalls)
    }

    @Test
    fun `a null for an existing position is remembered`() {
        emit("p1", "o", null)
        assertNull(lookup.lookup("p1"))
        val before = calls()
        assertNull(lookup.lookup("p1"))
        assertEquals(before, calls())
    }

    @Test
    fun `a null for an absent position is not remembered`() {
        assertNull(lookup.lookup("p1"))
        assertNull(lookup.lookup("p1"))
        assertEquals(2, ownerCalls)
        assertEquals(2, existsCalls)
    }

    @Test
    fun `a position emitted after a null answer answers with its role`() {
        owners["p1"] = "o"
        assertNull(lookup.lookup("p1"))
        emit("p1", "o", "leave")
        assertEquals(RoleMatch("o", "leave"), lookup.lookup("p1"))
    }

    @Test
    fun `a lookup of thousands of positions twice calls no function the second time`() {
        for (k in 0 until 5_000) emit("p$k", "o$k", null)
        for (k in 0 until 5_000) assertNull(lookup.lookup("p$k"))
        val before = calls()
        for (k in 0 until 5_000) assertNull(lookup.lookup("p$k"))
        assertEquals(before, calls())
    }
}
