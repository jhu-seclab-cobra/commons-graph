/*
 * - `no bound skips the child read` checks the single bound lookup.
 * - `the minimum is sufficient` checks equality and a single sequence traversal.
 * - `too few children throw the supplied failure` checks all four arguments and identity.
 * - `an empty sequence counts as zero` checks the empty input.
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

internal class MinimumChildrenTest {
    @Test
    fun `no bound skips the child read`() {
        var reads = 0
        requireMinimumChildren<String, String>(
            node = "root",
            bound = { reads++; null },
            children = { _, _ -> error("Unexpected child read") },
            failure = { _, _, _, _ -> error("Unexpected failure") },
        )
        assertEquals(1, reads)
    }

    @Test
    fun `the minimum is sufficient`() {
        val children = sequenceOf(1, 2).constrainOnce()
        requireMinimumChildren(
            node = "root",
            bound = { "item" to 2 },
            children = { node, label ->
                assertEquals("root" to "item", node to label)
                children
            },
            failure = { _, _, _, _ -> error("Unexpected failure") },
        )
    }

    @Test
    fun `too few children throw the supplied failure`() {
        val failure = IllegalArgumentException()
        val thrown = assertFailsWith<IllegalArgumentException> {
            requireMinimumChildren(
                node = "root",
                bound = { "item" to 3 },
                children = { _, _ -> sequenceOf(1, 2) },
                failure = { node, label, minimum, found ->
                    assertEquals("root" to "item", node to label)
                    assertEquals(3 to 2, minimum to found)
                    failure
                },
            )
        }
        assertSame(failure, thrown)
    }

    @Test
    fun `an empty sequence counts as zero`() {
        val thrown = assertFailsWith<IllegalArgumentException> {
            requireMinimumChildren(
                node = "root",
                bound = { "item" to 1 },
                children = { _, _ -> emptySequence<Int>() },
                failure = { _, _, _, found -> IllegalArgumentException("Found $found") },
            )
        }
        assertEquals("Found 0", thrown.message)
    }
}
