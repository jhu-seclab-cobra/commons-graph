/*
 * Tests of groupMembership (design-label-group-membership.md).
 *
 * - `labels are decided by group equality` -- matching, non-matching and null projection
 * - `each label is projected once for both true and false answers`
 */
package edu.jhu.cobra.commons.graph.poset

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

internal class GroupMembershipTest {
    private val inGroup = Label("in")
    private val outGroup = Label("out")
    private val ungrouped = Label("none")
    private val target = Label("g1")
    private val other = Label("g2")

    @Test
    fun `labels are decided by group equality`() {
        val groups = mapOf(inGroup to target, outGroup to other)
        val member = groupMembership(target) { groups[it] }

        assertTrue(member(inGroup))
        assertFalse(member(outGroup))
        assertFalse(member(ungrouped))
    }

    @Test
    fun `each label is projected once for both true and false answers`() {
        val groups = mapOf(inGroup to target, outGroup to other)
        val counts = HashMap<Label, Int>()
        val member =
            groupMembership(target) { label ->
                counts[label] = (counts[label] ?: 0) + 1
                groups[label]
            }

        assertTrue(member(inGroup))
        assertTrue(member(inGroup))
        assertFalse(member(outGroup))
        assertFalse(member(outGroup))
        assertEquals(mapOf(inGroup to 1, outGroup to 1), counts)
    }
}
