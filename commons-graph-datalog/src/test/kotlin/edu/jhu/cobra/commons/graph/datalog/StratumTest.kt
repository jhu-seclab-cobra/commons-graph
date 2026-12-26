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

    @Test
    fun `a local text variable does not affect a subsequent numeric binding`() {
        assertEquals(listOf(listOf(2L)), rows(program("strata/local")))
    }

    @Test
    fun `a dense group outside the index range has empty count and sum`() {
        val columns = listOf(Column("k", ColumnType.NUMBER), Column("v", ColumnType.NUMBER))
        val data = Relation("data", columns, listOf(listOf(1L, 10L), listOf(1L, -3L)))
        val actual = rows(program("strata/emptyGroups"), RelationSource.of(listOf(data)))
        assertEquals(listOf(listOf(0L, 0L, 0L), listOf(1L, 2L, 7L), listOf(3L, 0L, 0L)), actual)
    }
}
