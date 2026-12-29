package edu.jhu.cobra.commons.graph.datalog

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class ProgramTest : DatalogTest() {
    @Test
    fun `an unbound head variable is reported by its name in the rule`() {
        val input = Relation("entry_points", listOf(Column("id", ColumnType.NUMBER)), emptyList())
        val error = assertFailsWith<DatalogProgramException> {
            evaluateDatalog(program("inputs/unbound"), listOf("r"), RelationSource.of(listOf(input)))
        }
        assertEquals("Unbound variable x", error.message)
        assertEquals(2, error.line)
    }

    @Test
    fun `output validation precedes parsing in both entries`() {
        for (outputs in listOf(emptyList(), listOf("p", "p"))) {
            val discovery = assertFailsWith<IllegalArgumentException> { getInputRelationNames("?", outputs) }
            val query = assertFailsWith<IllegalArgumentException> { evaluateDatalog("?", outputs, empty) }
            assertEquals(IllegalArgumentException::class, discovery::class)
            assertEquals(discovery::class, query::class)
        }
    }

    @Test
    fun `invalid text fails at its own line before reading input`() {
        val invalid = listOf(
            ".input q", ".output p", ".limitsize p(n=1)", ".comp C {}", ".type r = [x:number]",
            ".decl p(x:number)", ".decl q(a:number, a:symbol)", ".decl q(a:string)", "p(_).",
            "p(1)", "p(9223372036854775808).", "p(-9223372036854775809).", "p(bad(1)).",
            "p(\"open).", "p(\"\\b\").", "q(1).", "p(1) :- .", "p(1) :- X == 2.",
        )
        val source = RelationSource { error("Read $it before parsing") }
        for (suffix in invalid) {
            val text = ".decl p(x:number) p(X) :- input(X).\n$suffix"
            val failure = assertFailsWith<DatalogProgramException>(suffix) { evaluateDatalog(text, listOf("p"), source) }
            assertEquals(2, failure.line, suffix)
            assertFailsWith<DatalogProgramException>(suffix) { getInputRelationNames(text, listOf("p")) }
        }
    }

    @Test
    fun `schemas reject ill typed and unsafe rules even with empty inputs`() {
        val invalid = listOf(
            "result(1, 2).", "result(\"x\").", "result(X) :- t(X).", "result(1) :- t(1).",
            "result(1) :- t(X), n(X).", "result(1) :- !t(1).", "result(1) :- t(_, _).",
            "result(1) :- t(X), X < 0.", "result(N) :- N = sum X : { t(X) }.",
            "result(1) :- t(X), X = count : { n(_) }.", "result(1) :- n(X), !t(Y).",
            "result(Z) :- n(X).", "result(1) :- n(X), Y < X.", "result(strlen(1)).",
            "result(1 + \"x\").", "result(to_number(3)).", "result(cat(1, 2)).",
            "result(1) :- N = count : { n(X) }, X > 0.", "result(1) :- N = sum Y : { n(X) }.",
        )
        for (rule in invalid) {
            val text = ".decl n(x:number) .decl t(x:symbol) .decl result(x:number)\n$rule"
            val error = assertFailsWith<DatalogProgramException>(rule) { evaluateTuples(text) }
            assertEquals(2, error.line, rule)
        }
    }

    @Test
    fun `errors in unused expressions are checked but expressions are never executed`() {
        val prefix = ".decl result(x:number) result(3). .decl extra(x:number)\n"
        assertEquals(listOf(listOf(3L)), evaluateTuples("${prefix}extra(1 / 0)."))
        val error = assertFailsWith<DatalogProgramException> { evaluateTuples("${prefix}extra(\"a\").") }
        assertEquals(2, error.line)
    }

    @Test
    fun `recursive joins reach a fixed point with several new occurrences`() {
        val result = evaluateTuples(program("strata/closure"))
        assertEquals(listOf(listOf(1L, 1L), listOf(1L, 2L), listOf(2L, 1L), listOf(2L, 2L)), result)
    }

    @Test
    fun `sumIgnoresTupleOrder`() {
        val extremes = listOf(Long.MAX_VALUE, Long.MIN_VALUE)
        for (limit in extremes) {
            val values = listOf(limit, 1L, -1L)
            for (first in values) {
                val rest = values - first
                for (order in listOf(rest, rest.reversed())) checkSum(limit, listOf(first) + order)
            }
        }
    }

    private fun checkSum(expected: Long, order: List<Long>) {
        val text = program("strata/overflow")
        val columns = listOf(Column("k", ColumnType.NUMBER), Column("v", ColumnType.NUMBER))
        val data = order.map { listOf(1L, it) }
        for (input in listOf(data, data + listOf(listOf(5L, 0L)))) {
            val source = RelationSource.of(listOf(Relation("data", columns, input)))
            assertEquals(listOf(listOf(expected)), evaluateTuples(text, source), input.toString())
            val facts = input.joinToString(" ") { "data(${it[0]},${it[1]})." }
            assertEquals(listOf(listOf(expected)), evaluateTuples("$text\n.decl data(k:number,v:number) $facts"))
        }
        val symbols = listOf(Column("k", ColumnType.SYMBOL), columns.last())
        val source = RelationSource.of(listOf(Relation("data", symbols, order.map { listOf("k", it) })))
        assertEquals(listOf(listOf(expected)), evaluateTuples(text.replace("data(1,", "data(\"k\","), source))
    }

    @Test
    fun `finalSumOverflowReportsRule`() {
        val columns = listOf(Column("k", ColumnType.NUMBER), Column("v", ColumnType.NUMBER))
        for (values in listOf(listOf(Long.MAX_VALUE, 1L), listOf(Long.MIN_VALUE, -1L))) {
            val data = Relation("data", columns, values.map { listOf(1L, it) })
            val error = assertFailsWith<DatalogProgramException> {
                evaluateTuples(program("strata/overflow"), RelationSource.of(listOf(data)))
            }
            assertEquals(2, error.line)
        }
    }

    @Test
    fun `lineEndings`() {
        for (end in listOf("\r", "\n", "\r\n")) {
            val text = ".decl result() //c${end}result()."
            assertEquals(listOf(emptyList()), evaluateTuples(text))
            val headless = ".decl result(x:number) //c${end}:- r(1)."
            assertEquals(2, assertFailsWith<DatalogProgramException> { evaluateTuples(headless) }.line)
            val error = assertFailsWith<DatalogProgramException> { evaluateTuples("$text${end}:- result().") }
            assertEquals(3, error.line)
            val value = "//${end}one${end}two"
            val literal = ".decl result(s:symbol) result(\"$value\\n\\r\")."
            assertEquals(listOf(listOf("$value\n\r")), evaluateTuples(literal))
            assertEquals(4, assertFailsWith<DatalogProgramException> { evaluateTuples("$literal${end}?") }.line)
        }
    }

    @Test
    fun `operatorNamesAreIdentifiers`() {
        val outputs = listOf("result")
        for (name in listOf("strlen", "cat", "substr", "to_number", "count", "sum", "min", "max")) {
            val atom = ".decl result(x:number) result(X) :- $name(X)."
            val source = RelationSource { Relation(it, listOf(Column("x", ColumnType.NUMBER)), listOf(listOf(1L))) }
            assertEquals(listOf(name), getInputRelationNames(atom, outputs))
            assertEquals(listOf(listOf(1L)), evaluateTuples(atom, source))
            val assignment = ".decl result(x:number) result(X) :- $name = 1, X = $name."
            assertEquals(emptyList(), getInputRelationNames(assignment, outputs))
            assertEquals(listOf(listOf(1L)), evaluateTuples(assignment))
        }
    }

    @Test
    fun `duplicateColumnLine`() {
        val text = ".decl result(x:number,\nx:number)"
        assertEquals(2, assertFailsWith<DatalogProgramException> { evaluateTuples(text) }.line)
    }

    @Test
    fun `sourceSchemaChecksEveryUse`() {
        val data = Relation("r", listOf(Column("x", ColumnType.NUMBER)), emptyList())
        for (body in listOf("r(\"text\")", "r(X), r(X,Y)")) {
            val text = ".decl result()\nresult() :- $body."
            val error = assertFailsWith<DatalogProgramException> {
                evaluateTuples(text, RelationSource.of(listOf(data)))
            }
            assertEquals(2, error.line)
        }
    }

    @Test
    fun `mutualRecursion`() {
        assertEquals(listOf(listOf(0L), listOf(1L)), evaluateTuples(program("strata/mutual")))
    }

    @Test
    fun `secondDeltaPosition`() {
        assertEquals(listOf(listOf(0L), listOf(1L), listOf(2L)), evaluateTuples(program("strata/second")))
    }

    @Test
    fun `positiveEqualityAndNegativeConstant`() {
        val columns = listOf("x", "y", "z").map { Column(it, ColumnType.NUMBER) }
        fun run(vararg input: List<Long>): List<Tuple> {
            val relation = Relation("r", columns, input.toList())
            return evaluateTuples(program("inputs/equality"), RelationSource.of(listOf(relation)))
        }
        val unequal = listOf(1L, 2L, -1L)
        assertEquals(emptyList(), run(unequal))
        assertEquals(emptyList(), run(listOf(2L, 2L, 1L)))
        assertEquals(listOf(listOf(7L)), run(unequal, listOf(2L, 2L, -1L)))
    }

    @Test
    fun `comparisonsAndRightAssignment`() {
        val values = listOf("a", "aa", "b", "c")
        val data = Relation("r", listOf(Column("s", ColumnType.SYMBOL)), values.map { listOf(it) })
        val source = RelationSource.of(listOf(data))
        val expected = mapOf("!=" to listOf("a", "aa", "c"), "<=" to listOf("a", "aa", "b"), ">=" to listOf("b", "c"))
        for ((operator, accepted) in expected) {
            val text = ".decl result(s:symbol) result(Y) :- r(X), X $operator \"b\", X = Y."
            assertEquals(accepted.map { listOf(it) }, evaluateTuples(text, source), operator)
        }
    }

    @Test
    fun `sumWithExtremaUsesFinalRange`() {
        val text = ".decl result(t:number)\nresult(S) :- L=min X:{data(X)}, S=sum Y:{data(Y)}."
        val columns = listOf(Column("n", ColumnType.NUMBER))
        fun sum(vararg values: Long): List<Tuple> {
            val input = Relation("data", columns, values.map { listOf(it) })
            return evaluateTuples(text, RelationSource.of(listOf(input)))
        }
        assertEquals(listOf(listOf(Long.MAX_VALUE)), sum(Long.MAX_VALUE, 1, -1))
        assertEquals(listOf(listOf(Long.MIN_VALUE)), sum(Long.MIN_VALUE, -1, 1))
        assertEquals(2, assertFailsWith<DatalogProgramException> { sum(Long.MAX_VALUE, 1) }.line)
        assertEquals(2, assertFailsWith<DatalogProgramException> { sum(Long.MIN_VALUE, -1) }.line)
    }
}
