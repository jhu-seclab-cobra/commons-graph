package edu.jhu.cobra.commons.graph.datalog

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame

internal class InputTest : DatalogTest() {
    private fun input(name: String): Relation =
        Relation(name, listOf(Column("n", ColumnType.NUMBER)), listOf(listOf(3L), listOf(1L)))

    @Test
    fun `discovery reports first uses then output only names without consulting a source`() {
        val outputs = listOf("q", "result", "x", "extra")
        val names = getInputRelationNames(program("inputs/order"), outputs)
        assertEquals(listOf("x", "z", "y", "q", "extra"), names)
    }

    @Test
    fun `each input is read once in order and supplied outputs are sorted`() {
        val expected = listOf("x", "z", "y", "q", "extra")
        val calls = mutableListOf<String>()
        val source = RelationSource {
            if (it !in expected) error("Unexpected lookup $it")
            calls.add(it)
            input(it)
        }
        val outputs = listOf("q", "result", "x", "extra")
        val result = evaluateDatalog(program("inputs/order"), outputs, source)
        assertEquals(expected, calls)
        assertEquals(outputs, result.map { it.name })
        assertEquals(listOf(listOf(1L), listOf(3L)), result.first().rows)
        assertEquals(emptyList(), result[1].rows)
    }

    @Test
    fun `an unknown body input reports its first use before checking types`() {
        val error = assertFailsWith<DatalogProgramException> { rows(program("inputs/missing")) }
        assertEquals("unknown relation missing", error.message)
        assertEquals(3, error.line)
    }

    @Test
    fun `an unknown output only name has no line`() {
        val failure = assertFailsWith<DatalogProgramException> { rows("") }
        assertEquals("unknown relation result", failure.message)
        assertNull(failure.line)
    }

    @Test
    fun `later lookup failure propagates unchanged and prevents further calls`() {
        val calls = mutableListOf<String>()
        val failure = IllegalStateException("lookup failed")
        val source = RelationSource {
            calls.add(it)
            if (it == "z") throw failure
            input(it)
        }
        assertSame(failure, assertFailsWith<IllegalStateException> { rows(program("inputs/order"), source) })
        assertEquals(listOf("x", "z"), calls)
    }

    @Test
    fun `text round trips distinctly in numeric then String order`() {
        val texts = listOf("\uE000", "😀", "", "\n", "\t", "\u0000", "\\", "\"")
        val data = texts.map { listOf(2L, it) } + listOf(listOf(-1L, "b"), listOf(10L, ""), listOf(2L, ""))
        val columns = listOf(Column("id", ColumnType.NUMBER), Column("text", ColumnType.SYMBOL))
        val source = RelationSource.of(listOf(Relation("data", columns, data)))
        val ordered = listOf(listOf(-1L, "b")) + texts.sorted().map { listOf(2L, it) } + listOf(listOf(10L, ""))
        assertEquals(ordered, rows(program("inputs/roundTrip"), source))
    }
}
