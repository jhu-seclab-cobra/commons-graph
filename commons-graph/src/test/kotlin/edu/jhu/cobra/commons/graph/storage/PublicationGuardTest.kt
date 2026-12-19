package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.MergeConflictException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/*
 * Behavior tests for PublicationGuard (design-buffer-ownership.md; spec-buffer-ownership.md).
 *
 * - `a publication that succeeds leaves discarding disallowed` -- false after the run, true again only by the caller
 * - `a conflict before the application allows discarding` -- the unapplied report decides
 * - `a conflict after the application leaves discarding disallowed` -- the unapplied report is false
 * - `a failure other than a conflict leaves discarding disallowed` -- the report is not asked
 */
internal class PublicationGuardTest {
    private val guard = PublicationGuard()

    @Test
    fun `a publication that succeeds leaves discarding disallowed`() {
        var duringPublication = true

        guard.publish({ error("no conflict") }) { duringPublication = guard.canDiscard }

        assertFalse(duringPublication)
        assertFalse(guard.canDiscard)
        guard.canDiscard = true
        assertTrue(guard.canDiscard)
    }

    @Test
    fun `a conflict before the application allows discarding`() {
        var asked = 0
        val isUnapplied = {
            asked++
            true
        }

        assertFailsWith<MergeConflictException> {
            guard.publish(isUnapplied) { throw MergeConflictException("refused") }
        }

        assertEquals(1, asked)
        assertTrue(guard.canDiscard)
    }

    @Test
    fun `a conflict after the application leaves discarding disallowed`() {
        assertFailsWith<MergeConflictException> {
            guard.publish({ false }) { throw MergeConflictException("late") }
        }

        assertFalse(guard.canDiscard)
    }

    @Test
    fun `a failure other than a conflict leaves discarding disallowed`() {
        assertFailsWith<IllegalStateException> {
            guard.publish({ error("not asked") }) { error("listener failed") }
        }

        assertFalse(guard.canDiscard)
    }
}
