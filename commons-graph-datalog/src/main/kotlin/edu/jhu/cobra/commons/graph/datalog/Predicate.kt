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

internal fun comparisonStep(item: Comparison, binding: Binding, bound: MutableSet<Term>): Step {
    val target = item.assignment(bound) ?: return TestComparison(item, binding, bound)
    val operand = if (target == item.left) item.right else item.left
    val source = binding.requireSlot(operand, bound)
    val slot = binding.slot(target)
    bound.add(target)
    return object : Step {
        override fun first(values: Values): Boolean {
            values.numbers[slot] = values.numbers[source]
            values.texts[slot] = values.texts[source]
            return true
        }
    }
}

internal fun Comparison.assignment(bound: Set<Term>): Variable? = when {
    operator != "=" -> null
    left is Variable && left !in bound -> left
    right is Variable && right !in bound -> right
    else -> null
}
