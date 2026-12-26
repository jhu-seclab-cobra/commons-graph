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
    private val recursive = ArrayList<RulePlan>()

    init {
        for ((name, output) in derived) {
            for (rule in rules[name].orEmpty()) {
                val plan = RulePlan(rule, tables, output, derived)
                if (plan.isRecursive) {
                    recursive.add(plan)
                } else {
                    if (rules.getValue(name).size == 1) output.planProjection(rule)
                    seeds.add(plan)
                }
            }
        }
    }

    fun evaluate() {
        for (plan in seeds) plan.apply()
        // Only the tables of this component advance in a round. Completed components stay visible.
        do {
            for (table in outputs) table.advance()
            for (i in recursive.indices) recursive[i].applyDeltas()
        } while (outputs.any { it.visible < it.tuples.size })
        for (table in outputs) table.advance()
    }
}

internal fun Program.getStrata(tables: Map<String, Table>, outputs: List<String>, budget: Budget): List<Stratum> {
    val byHead = rules.groupBy { rule ->
        budget.step()
        rule.head.name
    }
    val dependencies = dependencies(byHead, budget)
    val pending = ArrayDeque(outputs)
    val needed = HashSet<String>()
    while (pending.isNotEmpty()) {
        budget.step()
        val name = pending.removeLast()
        if (needed.add(name)) pending.addAll(dependencies[name].orEmpty())
    }
    return tarjanScc(dependencies).mapNotNull { members ->
        for (name in members) {
            for (rule in byHead[name].orEmpty()) rule.checkStratification(members, budget)
        }
        if (members.first() in needed) Stratum(members, byHead, tables) else null
    }
}

private fun Program.dependencies(byHead: Map<String, List<Rule>>, budget: Budget): Map<String, List<String>> =
    declarations.keys.associateWith { name ->
        budget.step()
        buildList {
            for (rule in byHead[name].orEmpty()) {
                for (atom in rule.dependencies) {
                    budget.step()
                    if (atom.name in declarations) add(atom.name)
                }
            }
        }
    }

private fun Rule.checkStratification(members: Set<String>, budget: Budget) {
    for (literal in body) {
        budget.step()
        val input = when (literal) {
            is Negation -> literal.atom
            is Aggregate -> literal.atom
            else -> continue
        }
        if (input.name in members) throw DatalogProgramException("Recursion through negation or aggregation", head.line)
    }
}
