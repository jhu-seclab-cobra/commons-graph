package edu.jhu.cobra.commons.graph.datalog

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class ExpressionTest : DatalogTest() {
    private fun expression(value: String, type: String = "number"): String =
        ".decl result(value: $type)\nresult($value)."

    private fun failure(value: String, type: String = "number") {
        val error = assertFailsWith<DatalogProgramException>(value) { evaluateTuples(expression(value, type)) }
        assertEquals(2, error.line, value)
    }

    @Test
    fun `multiplication binds before addition and subtraction is left associative`() {
        assertEquals(listOf(listOf(1L)), evaluateTuples(expression("13 - 2 * 4 - (6 / 3 + 2)")))
    }

    @Test
    fun `division truncates toward zero and remainder keeps the dividend sign`() {
        assertEquals(listOf(listOf(-3L)), evaluateTuples(expression("-7 / 3 + -7 % 3")))
    }

    @Test
    fun `signed boundaries and unary negation fit exactly`() {
        for (number in listOf(Long.MIN_VALUE, Long.MAX_VALUE)) {
            assertEquals(listOf(listOf(number)), evaluateTuples(expression(number.toString())))
        }
        assertEquals(listOf(listOf(-4L)), evaluateTuples(expression("-(3 + 1)")))
    }

    @Test
    fun `each overflowing operation identifies its rule`() {
        val min = Long.MIN_VALUE
        val max = Long.MAX_VALUE
        for (value in listOf("$max + 1", "$min - 1", "$max * 2", "-($min)", "$min / -1")) failure(value)
    }

    @Test
    fun `zero divisor identifies its rule`() {
        for (operator in listOf("/", "%")) failure("1 $operator 0")
    }

    @Test
    fun `decimal conversion accepts signs and both endpoints`() {
        for (text in listOf("+001", "-0", Long.MIN_VALUE.toString(), Long.MAX_VALUE.toString())) {
            assertEquals(listOf(listOf(text.toLong())), evaluateTuples(expression("to_number(\"$text\")")))
        }
    }

    @Test
    fun `invalid or excessive decimal conversion identifies its rule`() {
        for (text in listOf("", "+", "-", " 1", "2.0", "0x1", "9223372036854775808", "-9223372036854775809")) {
            failure("to_number(\"$text\")")
        }
    }

    @Test
    fun `length counts code points including a combining mark`() {
        assertEquals(listOf(listOf(3L)), evaluateTuples(expression("strlen(cat(\"😀\", \"e\u0301\"))")))
    }

    @Test
    fun `substring starts at zero and separates combining marks without splitting a surrogate pair`() {
        val cases = mapOf("0, 1" to "😀", "1, 2" to "e\u0301", "2, 1" to "\u0301", "3, 0" to "", "0, 0" to "")
        for ((slice, expected) in cases) {
            assertEquals(listOf(listOf(expected)), evaluateTuples(expression("substr(\"😀e\u0301\", $slice)", "symbol")))
        }
    }

    @Test
    fun `out of range substring identifies its rule before narrowing to Int`() {
        for (slice in listOf("-1, 0", "0, -1", "2, 0", "0, 2", "1, 1", "4294967296, 0", "0, ${Long.MAX_VALUE}")) {
            failure("substr(\"😀\", $slice)", "symbol")
        }
    }

    @Test
    fun `a bound expression can feed a comparison and a head`() {
        assertEquals(listOf(listOf("ab")), evaluateTuples(program("expressions/binding")))
    }

    @Test
    fun `empty sum and count are zero`() {
        for (aggregate in listOf("count", "sum X")) {
            val text = ".decl data(x: number) .decl result(n: number) result(N) :- N = $aggregate : { data(X) }."
            assertEquals(listOf(listOf(0L)), evaluateTuples(text))
        }
    }

    @Test
    fun `empty extrema derive no tuple`() {
        for (aggregate in listOf("min", "max")) {
            val text = ".decl data(x: number) .decl result(n: number) result(N) :- N = $aggregate X : { data(X) }."
            assertEquals(emptyList(), evaluateTuples(text))
        }
    }
}
