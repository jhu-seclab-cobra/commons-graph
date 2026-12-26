package edu.jhu.cobra.commons.graph.datalog

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class ProgramTest : DatalogTest() {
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
            val error = assertFailsWith<DatalogProgramException>(rule) { rows(text) }
            assertEquals(2, error.line, rule)
        }
    }

    @Test
    fun `errors in unused expressions are checked but expressions are never executed`() {
        val prefix = ".decl result(x:number) result(3). .decl extra(x:number)\n"
        assertEquals(listOf(listOf(3L)), rows("${prefix}extra(1 / 0)."))
        val error = assertFailsWith<DatalogProgramException> { rows("${prefix}extra(\"a\").") }
        assertEquals(2, error.line)
    }

    @Test
    fun `recursive joins reach a fixed point with several new occurrences`() {
        val result = rows(program("strata/closure"))
        assertEquals(listOf(listOf(1L, 1L), listOf(1L, 2L), listOf(2L, 1L), listOf(2L, 2L)), result)
    }

    @Test
    fun `sum overflow reports the rule even with a dense index`() {
        val data = Relation(
            "data", listOf(Column("key", ColumnType.NUMBER), Column("v", ColumnType.NUMBER)),
            // The last value would cancel the overflow if the index returned the rows in reverse.
            listOf(listOf(1L, Long.MAX_VALUE), listOf(1L, 1L), listOf(1L, -1L)),
        )
        val source = RelationSource.of(listOf(data))
        val error = assertFailsWith<DatalogProgramException> { rows(program("strata/overflow"), source) }
        assertEquals(2, error.line)
    }
}
