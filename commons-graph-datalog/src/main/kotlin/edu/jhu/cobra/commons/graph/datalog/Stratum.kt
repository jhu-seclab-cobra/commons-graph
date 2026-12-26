package edu.jhu.cobra.commons.graph.datalog

import edu.jhu.cobra.commons.graph.algorithm.tarjanScc

internal class Stratum(
    members: Set<String>,
    rules: Map<String, List<Rule>>,
    tables: Map<String, Table>,
) {
    private val derived = members.associateWith { tables.getValue(it) as DerivedTable }
    private val outputs = derived.values.toTypedArray()
    private val seeds = ArrayList<RulePlan>()
    private val recursive = ArrayList<Pair<DerivedTable, RulePlan>>()

    init {
        for ((name, output) in derived) {
            for (rule in rules[name].orEmpty()) {
                val variants = rule.body.indices.filter { isRecursive(rule, it) }
                if (variants.isEmpty()) {
                    if (rules.getValue(name).size == 1) output.planProjection(rule)
                    seeds.add(RulePlan(rule, tables, output, delta = null))
                }
                for (index in variants) {
                    val input = derived.getValue((rule.body[index] as Atom).name)
                    recursive.add(input to RulePlan(rule, tables, output, index))
                }
            }
        }
    }

    private fun isRecursive(rule: Rule, index: Int): Boolean {
        val literal = rule.body[index]
        val strictDependency = when (literal) {
            is Atom -> return literal.name in derived
            is Negation -> literal.atom.name
            is Aggregate -> literal.atom.name
            is Comparison -> return false
        }
        if (strictDependency in derived) {
            throw DatalogProgramException("Recursion through negation or aggregation", rule.head.line)
        }
        return false
    }

    fun evaluate() {
        for (plan in seeds) plan.apply()
        // Only the tables of this component advance in a round. Completed components stay visible.
        do {
            for (table in outputs) table.advance()
            for (i in recursive.indices) {
                val (input, plan) = recursive[i]
                if (input.previous < input.visible) plan.apply()
            }
        } while (outputs.any { it.visible < it.tuples.size })
        for (table in outputs) table.advance()
    }
}

internal fun Program.getStrata(tables: Map<String, Table>, outputs: List<String>): List<Stratum> {
    val byHead = rules.groupBy { it.head.name }
    val dependencies = declarations.keys.associateWith { name ->
        byHead[name].orEmpty().flatMap { it.dependencies }.map { it.name }.filter { it in declarations }
    }
    val pending = ArrayDeque(outputs)
    val needed = HashSet<String>()
    while (pending.isNotEmpty()) {
        val name = pending.removeLast()
        if (needed.add(name)) pending.addAll(dependencies[name].orEmpty())
    }
    return tarjanScc(dependencies).mapNotNull { members ->
        val stratum = Stratum(members, byHead, tables)
        stratum.takeIf { members.first() in needed }
    }
}
