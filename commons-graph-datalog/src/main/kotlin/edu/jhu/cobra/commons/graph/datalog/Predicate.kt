package edu.jhu.cobra.commons.graph.datalog

internal class Absence(private val scan: Scan) : Step {
    override fun first(values: Values): Boolean = !scan.first(values)
}

internal class TestComparison(comparison: Comparison, binding: Binding, bound: Set<Term>) : Step {
    private val left = binding.requireSlot(comparison.left, bound)
    private val right = binding.requireSlot(comparison.right, bound)
    private val operator = comparison.operator

    override fun first(values: Values): Boolean {
        val order = values.compare(left, right)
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
