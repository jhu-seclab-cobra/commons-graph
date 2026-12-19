package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.graph.GraphFixtures.permutations
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame

/*
 * Black-box tests for the equal-result merge: writers agree on a result under a supplied equality and the least
 * encoding under a supplied order is kept (spec-property-merge-operations.md Equal-Result Merge). The values are
 * texts; two texts are equal when they differ only in letter case, and the order is the natural text order.
 *
 * - `one writer on the base returns its after-value` -- sole writer
 * - `writers that change nothing leave the base` -- dropped writers
 * - `equal results in different encodings keep the least encoding in either order` -- order
 * - `different results fail` -- opposing writes
 * - `a write against a moved before-image fails` -- before-image against base
 * - `an after-value equal to the base keeps the base object` -- base kept
 * - `writers deleting the key give an absent key` -- deletion
 * - `the equality runs in the order of the checks` -- supplied equality calls
 */
internal class EqualResultMergeTest {
    private fun same(
        left: String?,
        right: String?,
    ): Boolean = left.equals(right, ignoreCase = true)

    private fun merge(
        base: String?,
        changes: List<WriterChange<String?>>,
        equality: (String?, String?) -> Boolean = ::same,
    ): String? = mergeEqualResults(base, changes, equality, naturalOrder())

    @Test
    fun `one writer on the base returns its after-value`() {
        assertEquals("b", merge("a", listOf(WriterChange("a", "b"))))
    }

    @Test
    fun `writers that change nothing leave the base`() {
        val base = String(charArrayOf('m'))

        assertSame(base, merge(base, listOf(WriterChange("x", "X"), WriterChange("y", "y"))))
    }

    @Test
    fun `equal results in different encodings keep the least encoding in either order`() {
        val changes = listOf(WriterChange(null, "b"), WriterChange(null, "B"))

        val results = permutations(changes).map { merge(null, it) }.toSet()

        assertEquals(setOf<String?>("B"), results)
    }

    @Test
    fun `different results fail`() {
        val changes = listOf(WriterChange(null, "a"), WriterChange(null, "b"))

        for (order in permutations(changes)) assertFailsWith<MergeConflictException> { merge(null, order) }
    }

    @Test
    fun `a write against a moved before-image fails`() {
        assertFailsWith<MergeConflictException> { merge("c", listOf(WriterChange("a", "b"))) }
        assertFailsWith<MergeConflictException> { merge("", listOf(WriterChange(null, "b"))) }
    }

    @Test
    fun `an after-value equal to the base keeps the base object`() {
        val base = String(charArrayOf('a'))

        assertSame(base, merge(base, listOf(WriterChange("z", "A"))))
    }

    @Test
    fun `writers deleting the key give an absent key`() {
        assertNull(merge("a", listOf(WriterChange("a", null), WriterChange("a", null))))
    }

    @Test
    fun `the equality runs in the order of the checks`() {
        val calls = mutableListOf<Pair<String?, String?>>()
        val changes = listOf(WriterChange("0", "1"), WriterChange("0", "1"))

        merge("0", changes) { left, right -> same(left, right).also { calls += left to right } }

        assertEquals(
            listOf<Pair<String?, String?>>(
                "0" to "1",
                "0" to "1",
                "1" to "1",
                "1" to "1",
                "1" to "0",
                "0" to "0",
                "0" to "0",
            ),
            calls,
        )
    }
}
