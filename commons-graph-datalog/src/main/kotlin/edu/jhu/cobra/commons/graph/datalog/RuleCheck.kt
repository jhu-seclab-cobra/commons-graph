package edu.jhu.cobra.commons.graph.datalog

// Validate every rule against the supplied schemas before creating any executable plan.
internal class RuleCheck(private val tables: Map<String, Table>, private val line: Int) {
    private val types = HashMap<Term, ColumnType>()

    fun check(rule: Rule) {
        for (literal in rule.body) {
            when (literal) {
                is Atom -> bind(literal, types)
                is Negation -> checkArguments(literal.atom)
                is Comparison -> compare(literal)
                is Aggregate -> aggregate(literal)
            }
        }
        if (rule.head.terms.contains(Wildcard)) fail("Anonymous head variable")
        checkArguments(rule.head)
    }

    private fun compare(item: Comparison) {
        val variable = item.assignment(types.keys)
        if (variable == null) {
            expect(type(item.left), type(item.right))
        } else {
            types[variable] = type(if (item.left == variable) item.right else item.left)
        }
    }

    private fun aggregate(item: Aggregate) {
        val local = HashMap(types)
        bind(item.atom, local)
        val operand = item.operand
        if (operand != null) {
            if (operand is Variable && operand !in item.atom.terms) fail("Missing aggregate operand")
            expect(scalar(operand, local), ColumnType.NUMBER)
        }
        bind(item.target, ColumnType.NUMBER, types)
    }

    private fun columns(atom: Atom): List<Column> {
        val columns = tables.getValue(atom.name).columns
        if (columns.size != atom.terms.size) fail("Wrong arity for ${atom.name}")
        return columns
    }

    private fun checkArguments(atom: Atom) {
        val columns = columns(atom)
        for ((i, term) in atom.terms.withIndex()) {
            if (term != Wildcard) expect(type(term), columns[i].type)
        }
    }

    private fun bind(atom: Atom, variables: MutableMap<Term, ColumnType>) {
        val columns = columns(atom)
        for ((i, term) in atom.terms.withIndex()) {
            if (term != Wildcard) bind(term, columns[i].type, variables)
        }
    }

    private fun bind(term: Term, type: ColumnType, variables: MutableMap<Term, ColumnType>) {
        if (term is Variable) variables.putIfAbsent(term, type)
        expect(scalar(term, variables), type)
    }

    private fun type(term: Term): ColumnType {
        if (term !is Expression) return scalar(term, types)
        val stack = ArrayDeque<ColumnType>()
        for (item in term.code) {
            when (item) {
                is Term -> stack.addLast(scalar(item, types))
                is Operator -> {
                    for (i in item.inputs.indices.reversed()) expect(stack.removeLast(), item.inputs[i])
                    stack.addLast(item.output)
                }
            }
        }
        return stack.single()
    }

    private fun scalar(term: Term, variables: Map<Term, ColumnType>): ColumnType =
        if (term is Constant) {
            if (term.value is Long) ColumnType.NUMBER else ColumnType.SYMBOL
        } else {
            variables[term] ?: fail("Unbound variable $term")
        }

    private fun expect(actual: ColumnType, expected: ColumnType) {
        if (actual != expected) fail("Expected $expected, got $actual")
    }

    private fun fail(message: String): Nothing = throw DatalogProgramException(message, line)
}
