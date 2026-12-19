package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * Behavioral tests for [SlotPath.remaining]: prepending owed steps, advancing to successors, and validating pending steps.
 *
 * - `no first slot with two owed steps prepends them with positions` -- case 1 builds slots in index order
 * - `no first slot and no owed step returns one empty path` -- empty owed list with null first is case 1
 * - `no owed step with a first slot advances to each successor` -- case 2 copies the path per successor including null
 * - `one owed step equal to the first step returns the path unchanged` -- case 3 retains the path on match
 * - `one owed step differing from the first step fails` -- case 3 raises IllegalStateException on mismatch
 * - `two owed steps with a first slot fails` -- case 3 rejects more than one owed step
 */
internal class SlotPathContinuationTest {
    private data class PositionedStep(
        val position: Int,
        val step: String,
    )

    private fun remainingOf(
        path: SlotPath<PositionedStep>,
        owed: List<String>,
    ): List<SlotPath<PositionedStep>> = path.remaining(owed, ::PositionedStep, PositionedStep::step)

    @Test
    fun `no first slot with two owed steps prepends them with positions`() {
        val path = SlotPath<PositionedStep>()
        val result = remainingOf(path, listOf("a", "b"))
        assertEquals(listOf(prependSlots(listOf(PositionedStep(0, "a"), PositionedStep(1, "b")), path)), result)
    }

    @Test
    fun `no first slot and no owed step returns one empty path`() {
        val path = SlotPath<PositionedStep>()
        assertEquals(listOf(SlotPath()), remainingOf(path, emptyList()))
    }

    @Test
    fun `no owed step with a first slot advances to each successor`() {
        val first = PositionedStep(0, "a")
        val second = PositionedStep(1, "b")
        val path = SlotPath(first, mapOf(first to linkedSetOf(second, null), second to setOf(null)))
        assertEquals(listOf(path.copy(first = second), path.copy(first = null)), remainingOf(path, emptyList()))
    }

    @Test
    fun `one owed step equal to the first step returns the path unchanged`() {
        val first = PositionedStep(0, "a")
        val path = SlotPath(first, mapOf(first to setOf(null)))
        assertEquals(listOf(path), remainingOf(path, listOf("a")))
    }

    @Test
    fun `one owed step differing from the first step fails`() {
        val first = PositionedStep(0, "a")
        val path = SlotPath(first, mapOf(first to setOf(null)))
        assertFailsWith<IllegalStateException> { remainingOf(path, listOf("b")) }
    }

    @Test
    fun `two owed steps with a first slot fails`() {
        val first = PositionedStep(0, "a")
        val path = SlotPath(first, mapOf(first to setOf(null)))
        assertFailsWith<IllegalArgumentException> { remainingOf(path, listOf("a", "b")) }
    }
}
