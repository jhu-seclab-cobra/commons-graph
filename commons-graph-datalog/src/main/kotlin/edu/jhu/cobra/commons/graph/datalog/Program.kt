package edu.jhu.cobra.commons.graph.datalog

internal sealed interface Instruction
internal sealed interface Term : Instruction
internal class Expression(val code: List<Instruction>) : Term
internal data class Variable(val name: String) : Term {
    override fun toString(): String = name
}
internal data class Constant(val value: Any) : Term
internal data object Wildcard : Term

internal sealed interface Literal
internal data class Atom(val name: String, val terms: List<Term>, val line: Int) : Literal
internal data class Negation(val atom: Atom) : Literal
internal data class Comparison(val left: Term, val operator: String, val right: Term) : Literal
internal enum class Operation { COUNT, SUM, MIN, MAX }
internal data class Aggregate(
    val target: Variable,
    val operation: Operation,
    val operand: Term?,
    val atom: Atom,
) : Literal

internal data class Rule(val head: Atom, val body: List<Literal>) {
    val dependencies = body.mapNotNull { literal ->
        when (literal) {
            is Atom -> literal
            is Negation -> literal.atom
            is Aggregate -> literal.atom
            is Comparison -> null
        }
    }
}

internal class Program(val declarations: Map<String, List<Column>>, val rules: List<Rule>) {
    fun getInputs(outputs: List<String>): Map<String, Int?> {
        val names = linkedMapOf<String, Int?>()
        for (rule in rules) {
            for (atom in rule.dependencies) {
                if (atom.name !in declarations) names.putIfAbsent(atom.name, atom.line)
            }
        }
        for (name in outputs) if (name !in declarations) names.putIfAbsent(name, null)
        return names
    }
}
