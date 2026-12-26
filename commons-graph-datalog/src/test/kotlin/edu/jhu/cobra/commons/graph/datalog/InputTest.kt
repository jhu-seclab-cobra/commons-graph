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

    @Test
    fun `returnedRowsAndRebuiltRowsAgree`() {
        val numbers = listOf(Long.MAX_VALUE, 1L, -1L)
        val data = Relation("data", listOf(Column("x", ColumnType.NUMBER)), numbers.map { listOf(it) })
        val result = evaluateDatalog("", listOf("data"), RelationSource.of(listOf(data))).single()
        val rebuilt = Relation(result.name, result.columns, result.rows)
        val text = program("strata/overflow").replace("data(1, V)", "data(V)")
        val expected = listOf(listOf(Long.MAX_VALUE))
        for (relation in listOf(result, rebuilt)) {
            assertEquals(expected, rows(text, RelationSource.of(listOf(relation))))
        }
    }

    @Test
    fun `returnedRowsKeepErrorOrder`() {
        val data = Relation("data", listOf(Column("x", ColumnType.SYMBOL)), listOf(listOf("z"), listOf("0")))
        val result = evaluateDatalog("", listOf("data"), RelationSource.of(listOf(data))).single()
        val rebuilt = Relation(result.name, result.columns, result.rows)
        fun error(relation: Relation): String? = assertFailsWith<DatalogProgramException> {
            rows(program("inputs/errorOrder"), RelationSource.of(listOf(relation)))
        }.message
        assertEquals(error(rebuilt), error(result))
    }

    @Test
    fun `indexChoiceKeepsErrorOrder`() {
        val columns = listOf(Column("k", ColumnType.NUMBER), Column("s", ColumnType.SYMBOL))
        val rows = listOf(listOf(1L, "0"), listOf(1L, "z"))
        val text = program("inputs/errorOrder").replace("data(X)", "data(1,X)")
        fun error(input: List<Row>): String? = assertFailsWith<DatalogProgramException> {
            rows(text, RelationSource.of(listOf(Relation("data", columns, input))))
        }.message
        assertEquals(error(rows), error(rows + listOf(listOf(5L, ""))))
    }

    @Test
    fun `outputSnapshot`() {
        for (replacement in listOf(listOf("other"), emptyList())) {
            val names = mutableListOf("p")
            val source = RelationSource {
                names.clear()
                names.addAll(replacement)
                input(it)
            }
            assertEquals(listOf("p"), evaluateDatalog("", names, source).map { it.name })
        }
    }
}
