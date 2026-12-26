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
                val variants = rule.body.indices.filter { (rule.body[it] as? Atom)?.name in derived }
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
        for (name in members) {
            for (rule in byHead[name].orEmpty()) rule.checkStratification(members)
        }
        if (members.first() in needed) Stratum(members, byHead, tables) else null
    }
}

private fun Rule.checkStratification(members: Set<String>) {
    for (literal in body) {
        val input = when (literal) {
            is Negation -> literal.atom
            is Aggregate -> literal.atom
            else -> continue
        }
        if (input.name in members) throw DatalogProgramException("Recursion through negation or aggregation", head.line)
    }
}
