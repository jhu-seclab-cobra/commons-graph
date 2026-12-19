/*
 * Behavioral tests for the identity-following step log FollowedSteps.
 *
 * - `first follow of an absent value succeeds with no undo` -- initial null value
 * - `follow of the value last recorded succeeds with no undo` -- reference hit on current value
 * - `follow of an earlier replaced value undoes later steps newest first and forgets them` -- rollback and forgetting
 * - `follow of an unknown value returns false and changes nothing` -- foreign value and equal-but-distinct reference
 * - `repeated label is added once and removed only with the step that added it` -- label order and initial labels
 * - `record after an undo starts a new branch from the restored value` -- new steps after rollback
 */
package edu.jhu.cobra.commons.graph.index

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

internal class FollowedStepsTest {
    private data class Snapshot(
        val id: Int,
    )

    @Test
    fun `first follow of an absent value succeeds with no undo`() {
        val undoneKeys = mutableListOf<String>()
        val log = FollowedSteps<Snapshot, String, String>(initial = null, onUndo = undoneKeys::add)

        assertTrue(log.follow(null))
        assertEquals(0L, log.undone)
        assertEquals(emptyList(), undoneKeys)
        assertEquals(emptyList(), log.labels.toList())
    }

    @Test
    fun `follow of the value last recorded succeeds with no undo`() {
        val undoneKeys = mutableListOf<String>()
        val log = FollowedSteps<Snapshot, String, String>(initial = null, onUndo = undoneKeys::add)
        val v1 = Snapshot(1)
        val v2 = Snapshot(2)
        log.record("a", "k1", v1)
        log.record("b", "k2", v2)

        assertTrue(log.follow(v2))
        assertEquals(0L, log.undone)
        assertEquals(emptyList(), undoneKeys)
        assertEquals(listOf("a", "b"), log.labels.toList())
    }

    @Test
    fun `follow of an earlier replaced value undoes later steps newest first and forgets them`() {
        val undoneKeys = mutableListOf<String>()
        val log = FollowedSteps<Snapshot, String, String>(initial = null, onUndo = undoneKeys::add)
        val v1 = Snapshot(1)
        val v2 = Snapshot(2)
        val v3 = Snapshot(3)
        log.record("a", "k1", v1)
        log.record("b", "k2", v2)
        log.record("c", "k3", v3)

        assertTrue(log.follow(v1))
        assertEquals(listOf("k3", "k2"), undoneKeys)
        assertEquals(2L, log.undone)
        assertEquals(listOf("a"), log.labels.toList())

        assertFalse(log.follow(v2))
        assertFalse(log.follow(v3))
        assertEquals(2L, log.undone)
        assertEquals(listOf("k3", "k2"), undoneKeys)
        assertTrue(log.follow(null))
        assertEquals(listOf("k3", "k2", "k1"), undoneKeys)
        assertEquals(3L, log.undone)
        assertEquals(emptyList(), log.labels.toList())
    }

    @Test
    fun `follow of an unknown value returns false and changes nothing`() {
        val undoneKeys = mutableListOf<String>()
        val log = FollowedSteps<Snapshot, String, String>(initial = null, onUndo = undoneKeys::add)
        val v1 = Snapshot(1)
        val v2 = Snapshot(2)
        log.record("a", "k1", v1)
        log.record("b", "k2", v2)

        val equalButDistinctCurrent = Snapshot(2)
        val equalButDistinctReplaced = Snapshot(1)
        assertFalse(log.follow(equalButDistinctCurrent))
        assertFalse(log.follow(equalButDistinctReplaced))
        assertFalse(log.follow(Snapshot(99)))

        assertEquals(0L, log.undone)
        assertEquals(emptyList(), undoneKeys)
        assertEquals(listOf("a", "b"), log.labels.toList())
        assertTrue(log.follow(v2))
    }

    @Test
    fun `repeated label is added once and removed only with the step that added it`() {
        val undoneKeys = mutableListOf<String>()
        val v0 = Snapshot(0)
        val log =
            FollowedSteps<Snapshot, String, String>(
                initial = v0,
                initialLabels = listOf("init", "init", "second"),
                onUndo = undoneKeys::add,
            )
        assertEquals(listOf("init", "second"), log.labels.toList())

        val v1 = Snapshot(1)
        val v2 = Snapshot(2)
        val v3 = Snapshot(3)
        val v4 = Snapshot(4)
        log.record("init", "k1", v1)
        log.record("added", "k2", v2)
        log.record("added", "k3", v3)
        log.record("last", "k4", v4)
        assertEquals(listOf("init", "second", "added", "last"), log.labels.toList())

        assertTrue(log.follow(v3))
        assertEquals(listOf("init", "second", "added"), log.labels.toList())

        assertTrue(log.follow(v2))
        assertEquals(listOf("init", "second", "added"), log.labels.toList())

        assertTrue(log.follow(v1))
        assertEquals(listOf("init", "second"), log.labels.toList())

        assertTrue(log.follow(v0))
        assertEquals(listOf("init", "second"), log.labels.toList())
        assertEquals(listOf("k4", "k3", "k2", "k1"), undoneKeys)
        assertEquals(4L, log.undone)
    }

    @Test
    fun `record after an undo starts a new branch from the restored value`() {
        val undoneKeys = mutableListOf<String>()
        val log = FollowedSteps<Snapshot, String, String>(initial = null, onUndo = undoneKeys::add)
        val v1 = Snapshot(1)
        val v2 = Snapshot(2)
        val v3 = Snapshot(3)
        log.record("a", "k1", v1)
        log.record("b", "k2", v2)

        assertTrue(log.follow(v1))
        log.record("c", "k3", v3)

        assertEquals(listOf("a", "c"), log.labels.toList())
        assertFalse(log.follow(v2))
        assertTrue(log.follow(v3))
        assertEquals(1L, log.undone)

        assertTrue(log.follow(v1))
        assertEquals(listOf("k2", "k3"), undoneKeys)
        assertEquals(2L, log.undone)
        assertEquals(listOf("a"), log.labels.toList())
    }
}
