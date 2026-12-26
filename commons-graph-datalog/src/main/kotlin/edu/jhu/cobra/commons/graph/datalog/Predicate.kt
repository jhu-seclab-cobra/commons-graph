package edu.jhu.cobra.commons.graph.datalog

internal class Absence(private val scan: Scan) : Step {
    override fun first(values: Values): Boolean = !scan.first(values)
}

internal class TestComparison(comparison: Comparison, binding: Binding, bound: Set<Term>) : Step {
    private val left = binding.requireSlot(comparison.left, bound)
    private val right = binding.requireSlot(comparison.right, bound)
    private val operator = comparison.operator

    override fun first(values: Values): Boolean {
        val order = compareValuesAtColumn(checkNotNull(values[left]), checkNotNull(values[right]))
        return when (operator) {
            "=" -> order == 0
            "!=" -> order != 0
            "<" -> order < 0
            "<=" -> order <= 0
            ">" -> order > 0
            ">=" -> order >= 0
            else -> error("Unknown comparison $operator")
        }
    }
}

internal class Reduction(
    aggregate: Aggregate,
    table: Table,
    binding: Binding,
    bound: MutableSet<Term>,
    private val line: Int,
) : Step {
    private val local = bound.toMutableSet()
    private val scan = Scan(table, aggregate.atom, binding, local, Range.VISIBLE)
    private val operation = aggregate.operation
    private val operand = aggregate.operand?.let { binding.requireSlot(it, local) }
    private val target = binding.slot(aggregate.target)
    private val isNew = bound.add(aggregate.target)

    override fun first(values: Values): Boolean {
        var result = 0L
        if (scan.first(values)) {
            result = value(values)
            while (scan.next(values)) result = combine(result, value(values))
        } else if (operation == Operation.MIN || operation == Operation.MAX) {
            return false
        }
        if (!isNew) return values[target] == result
        values[target] = result
        return true
    }

    private fun value(values: Values): Long = if (operand == null) 1L else values[operand] as Long

    private fun combine(current: Long, next: Long): Long = when (operation) {
        Operation.MIN -> minOf(current, next)
        Operation.MAX -> maxOf(current, next)
        Operation.COUNT, Operation.SUM -> try {
            Math.addExact(current, next)
        } catch (cause: ArithmeticException) {
            throw DatalogProgramException("Aggregate overflow", line).apply { initCause(cause) }
        }
    }
}
