package edu.jhu.cobra.commons.graph.datalog

// Earlier recursive atoms read the previous round so a match belongs to its first new occurrence.
// Moving a delta ahead of a non-atom could change the bindings visible to a filter or aggregate.
internal class RulePlan(
    rule: Rule,
    tables: Map<String, Table>,
    private val output: DerivedTable,
    delta: Int?,
) {
    private val groups = HashMap<GroupKey, AggregateGroup>()
    private val steps: Array<Step>
    private val values: Values
    private val head: IntArray

    init {
        val binding = Binding(rule.head.line)
        val bound = HashSet<Term>()
        val first = delta?.takeIf { rule.body.all { it is Atom } }
        val order = rule.body.indices.sortedBy { if (it == first) -1 else it }
        for (i in order) {
            val item = rule.body[i]
            val range = when {
                delta == null -> Range.VISIBLE
                i == delta -> Range.DELTA
                i < delta -> Range.PREVIOUS
                else -> Range.VISIBLE
            }
            val step = compile(item, tables, binding, bound, range, rule.head.line)
            binding.steps.add(step)
        }
        head = IntArray(rule.head.terms.size) { binding.requireSlot(rule.head.terms[it], bound) }
        steps = binding.steps.toTypedArray()
        values = binding.initialValues()
    }

    private fun compile(
        item: Literal,
        tables: Map<String, Table>,
        binding: Binding,
        bound: MutableSet<Term>,
        range: Range,
        line: Int,
    ): Step = when (item) {
        is Atom -> Scan(tables.getValue(item.name), item, binding, bound, range)
        is Negation -> Absence(
            Scan(tables.getValue(item.atom.name), item.atom, binding, bound.toMutableSet(), Range.VISIBLE),
        )
        is Comparison -> comparisonStep(item, binding, bound)
        is Aggregate -> {
            val key = GroupKey.from(item.atom, bound)
            val group = groups.getOrPut(key) {
                AggregateGroup(item.atom.copy(terms = key.terms), tables.getValue(item.atom.name), binding, bound)
            }
            group.add(item, binding, bound, line)
        }
    }

    fun apply() {
        output.budget.checkTime()
        var depth = 0
        while (depth >= 0) {
            if (depth == steps.size) {
                output.derive(values, head)
            } else if (steps[depth].first(values)) {
                depth++
                continue
            }
            depth--
            while (depth >= 0 && !steps[depth].next(values)) depth--
            if (depth >= 0) depth++
        }
    }
}
