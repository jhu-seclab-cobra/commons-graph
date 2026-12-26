package edu.jhu.cobra.commons.graph.datalog

internal typealias Values = Array<Any?>

// A slot has one writer per rule plan. Backtracking overwrites it before a later literal can read it.
internal class Binding(private val line: Int) {
    private val slots = linkedMapOf<Term, Int>()

    fun slot(term: Term): Int = slots.getOrPut(term) { slots.size }

    fun requireSlot(term: Term, bound: Set<Term>): Int {
        if (term !is Constant && term !in bound) throw DatalogProgramException("Unbound term $term", line)
        return slot(term)
    }

    fun initialValues(): Values = slots.keys.map { (it as? Constant)?.value }.toTypedArray()
}

internal enum class Range { PREVIOUS, DELTA, VISIBLE }

internal interface Step {
    fun first(values: Values): Boolean

    fun next(values: Values): Boolean = false
}

internal class Scan(
    private val table: Table,
    atom: Atom,
    binding: Binding,
    bound: MutableSet<Term>,
    private val range: Range,
) : Step {
    private val checkColumns: IntArray
    private val checkSlots: IntArray
    private val writeColumns: IntArray
    private val writeSlots: IntArray
    private val index: RowIndex?
    private val keys: IntArray
    private var position = -1
    private var end = 0

    init {
        if (atom.terms.size != table.columns.size) {
            throw DatalogProgramException("Wrong arity for ${atom.name}", atom.line)
        }
        val known = atom.terms.indices.filter { atom.terms[it] is Constant || atom.terms[it] in bound }
        index = if (known.isEmpty() || range == Range.DELTA) null else table.getIndex(known)
        keys = IntArray(known.size) { binding.slot(atom.terms[known[it]]) }
        val writes = ArrayList<Int>()
        val checks = ArrayList<Int>()
        for ((column, term) in atom.terms.withIndex()) {
            if (term == Wildcard) continue
            if (term is Variable && bound.add(term)) writes.add(column) else checks.add(column)
        }
        checkColumns = checks.toIntArray()
        checkSlots = IntArray(checks.size) { binding.slot(atom.terms[checks[it]]) }
        writeColumns = writes.toIntArray()
        writeSlots = IntArray(writes.size) { binding.slot(atom.terms[writes[it]]) }
    }

    override fun first(values: Values): Boolean {
        end = if (range == Range.PREVIOUS) table.previous else table.visible
        if (end == 0) return false
        position = when {
            range == Range.DELTA -> table.previous
            index != null -> index.first(values, keys)
            else -> 0
        }
        return next(values)
    }

    override fun next(values: Values): Boolean {
        while (position >= 0) {
            val current = position
            table.budget.step()
            position = index?.next(current) ?: if (current + 1 < end) current + 1 else -1
            if (current >= end) continue
            if (match(table.rows[current], values)) return true
        }
        return false
    }

    private fun match(row: Row, values: Values): Boolean {
        for (i in writeColumns.indices) values[writeSlots[i]] = row[writeColumns[i]]
        for (i in checkColumns.indices) if (values[checkSlots[i]] != row[checkColumns[i]]) return false
        return true
    }
}
