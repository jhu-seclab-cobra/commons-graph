package edu.jhu.cobra.commons.graph.datalog

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class StratumTest : DatalogTest() {
    @Test
    fun `unrelated stratum consumes no derived tuple budget`() {
        val result = evaluateDatalog(
            program("strata/unrelated"), listOf("result"), empty, DatalogLimits(maxDerivedTuples = 1),
        )
        assertEquals(listOf(listOf(7L)), result.single().rows)
    }

    @Test
    fun `unrelated negative recursion still fails validation`() {
        val error = assertFailsWith<DatalogProgramException> { rows(program("strata/negative")) }
        assertEquals(3, error.line)
    }

    @Test
    fun `recursive aggregate fails at its rule`() {
        val error = assertFailsWith<DatalogProgramException> { rows(program("strata/recursiveAggregate")) }
        assertEquals(4, error.line)
    }

    @Test
    fun `shared aggregate inputs allow different local names and a filter`() {
        assertEquals(listOf(listOf(2L, 7L, 2L, 5L)), rows(program("strata/shared")))
    }

    @Test
    fun `repeated local variable restricts the group independently of wildcards`() {
        assertEquals(listOf(listOf(2L, 1L, 3L)), rows(program("strata/repeated")))
    }

    @Test
    fun `a rejected group does not report overflow of a later sum`() {
        assertEquals(emptyList(), rows(program("strata/filtered")))
    }
}
