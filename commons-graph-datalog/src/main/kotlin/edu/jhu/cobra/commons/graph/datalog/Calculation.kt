package edu.jhu.cobra.commons.graph.datalog

import com.sun.management.HotSpotDiagnosticMXBean
import edu.jhu.cobra.commons.graph.datalog.ColumnType.NUMBER
import edu.jhu.cobra.commons.graph.datalog.ColumnType.SYMBOL
import java.lang.management.ManagementFactory

internal enum class Operator(
    val inputs: List<ColumnType>,
    val output: ColumnType = NUMBER,
    val precedence: Int = 0,
) : Instruction {
    ADD(listOf(NUMBER, NUMBER), precedence = 1),
    SUBTRACT(listOf(NUMBER, NUMBER), precedence = 1),
    MULTIPLY(listOf(NUMBER, NUMBER), precedence = 2),
    DIVIDE(listOf(NUMBER, NUMBER), precedence = 2),
    REMAINDER(listOf(NUMBER, NUMBER), precedence = 2),
    NEGATE(listOf(NUMBER)),
    CAT(listOf(SYMBOL, SYMBOL), SYMBOL),
    LENGTH(listOf(SYMBOL)),
    SLICE(listOf(SYMBOL, NUMBER, NUMBER), SYMBOL),
    TO_NUMBER(listOf(SYMBOL)),
}

internal class Calculation(
    private val operator: Operator,
    private val arguments: IntArray,
    private val target: Int,
    private val line: Int,
) : Step {
    override fun first(values: Values): Boolean {
        try {
            when (operator.output) {
                NUMBER -> values.numbers[target] = number(values)
                SYMBOL -> values.texts[target] = text(values)
            }
        } catch (cause: ArithmeticException) {
            throw DatalogProgramException("Invalid arithmetic in $operator", line).apply { initCause(cause) }
        }
        return true
    }

    private fun number(values: Values): Long {
        val left = values.numbers[arguments[0]]
        val right = if (arguments.size > 1) values.numbers[arguments[1]] else 0L
        return when (operator) {
            Operator.ADD -> Math.addExact(left, right)
            Operator.SUBTRACT -> Math.subtractExact(left, right)
            Operator.MULTIPLY -> Math.multiplyExact(left, right)
            Operator.DIVIDE -> Math.divideExact(left, right)
            Operator.REMAINDER -> left % right
            Operator.NEGATE -> Math.negateExact(left)
            Operator.LENGTH -> values.getText(arguments[0]).let { it.codePointCount(0, it.length).toLong() }
            Operator.TO_NUMBER -> decimal(values.getText(arguments[0]))
            Operator.CAT, Operator.SLICE -> error("Expected a number")
        }
    }

    private fun decimal(text: String): Long {
        if (text.all { it in '0'..'9' || it == '+' || it == '-' }) text.toLongOrNull()?.let { return it }
        throw DatalogProgramException("Expected a signed decimal integer", line)
    }

    private fun text(values: Values): String {
        val text = values.getText(arguments[0])
        if (operator == Operator.CAT) return concatenate(text, values.getText(arguments[1]))
        val start = values.numbers[arguments[1]]
        val length = values.numbers[arguments[2]]
        val size = text.codePointCount(0, text.length).toLong()
        if (start !in 0..size || length !in 0..size - start) {
            throw DatalogProgramException("Substring outside text", line)
        }
        val from = text.offsetByCodePoints(0, start.toInt())
        return text.substring(from, text.offsetByCodePoints(from, length.toInt()))
    }

    private fun concatenate(left: String, right: String): String {
        val length = left.length.toLong() + right.length
        if (length > MAX_TEXT_BYTES || length > MAX_TEXT_BYTES / 2 && !canCompact(left, right)) {
            throw DatalogProgramException("Concatenated text is too long", line)
        }
        return "$left$right"
    }

    private fun canCompact(left: String, right: String): Boolean {
        val vm = ManagementFactory.getPlatformMXBean(HotSpotDiagnosticMXBean::class.java)
        return vm.getVMOption("CompactStrings").value.toBoolean() &&
            left.all { it <= '\u00ff' } && right.all { it <= '\u00ff' }
    }
}

// The JDK's soft maximum array size reserves eight entries for VM-specific overhead.
private const val MAX_TEXT_BYTES = Int.MAX_VALUE - 8
