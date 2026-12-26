package edu.jhu.cobra.commons.graph.datalog

// Variables local to a group constrain matches only if repeated. Use their first position for alpha equivalence.
internal data class GroupKey(val name: String, val terms: List<Term>) {
    companion object {
        fun from(atom: Atom, bound: Set<Term>): GroupKey {
            val first = HashMap<Variable, Int>()
            val terms = atom.terms.toMutableList()
            for ((i, term) in atom.terms.withIndex()) {
                if (term !is Variable || term in bound) continue
                val previous = first.putIfAbsent(term, i)
                if (previous == null) {
                    terms[i] = Wildcard
                } else {
                    // These names cannot occur in program text. Each local slot has a single column type.
                    val local = Variable("#${atom.name}_$previous")
                    terms[previous] = local
                    terms[i] = local
                }
            }
            return GroupKey(atom.name, terms)
        }
    }
}

internal class AggregateGroup(atom: Atom, private val table: Table, binding: Binding, bound: Set<Term>) {
    private val scan = Scan(table, atom, binding, bound.toMutableSet(), Range.VISIBLE)
    private val buckets = scan.register(this)
    private val counts = IntArray(maxOf(1, buckets))
    private val reductions = ArrayList<Reduction>()
    private var address = 0

    fun add(item: Aggregate, binding: Binding, bound: MutableSet<Term>, line: Int): Step {
        val column = item.atom.terms.indexOf(item.operand)
        val reduction = Reduction(item, table.tuples.fields.getOrNull(column), counts.size, line)
        val first = reductions.isEmpty()
        reductions.add(reduction)
        val target = binding.slot(item.target)
        val isNew = bound.add(item.target)
        return object : Step {
            override fun first(values: Values): Boolean {
                if (first) collect(values)
                val count = if (address < 0) 0 else counts[address]
                if (count == 0 && reduction.requiresRow) return false
                val result = reduction.getResult(address, count)
                if (!isNew) return values.numbers[target] == result
                values.numbers[target] = result
                return true
            }
        }
    }

    // An exact input index accumulates each bucket while building it. Other scans reuse one set of counters.
    private fun collect(values: Values) {
        if (buckets > 0) {
            address = scan.address(values)
            return
        }
        counts[0] = 0
        if (scan.first(values)) {
            do {
                accept(0, scan.row)
            } while (scan.next(values))
        }
    }

    fun accept(bucket: Int, row: Int) {
        val first = counts[bucket]++ == 0
        for (i in reductions.indices) reductions[i].accept(bucket, row, first)
    }
}

private class Reduction(
    item: Aggregate,
    private val column: Vector?,
    size: Int,
    private val line: Int,
) {
    private val operation = item.operation
    private val constant = (item.operand as? Constant)?.value as? Long
    private val results = if (operation == Operation.COUNT) LongArray(0) else LongArray(size)
    private val overflow = if (operation == Operation.SUM) BooleanArray(size) else null
    val requiresRow = operation == Operation.MIN || operation == Operation.MAX

    fun accept(bucket: Int, row: Int, first: Boolean) {
        if (operation == Operation.COUNT) return
        val value = constant ?: checkNotNull(column).getNumber(row)
        if (first) {
            results[bucket] = value
            overflow?.set(bucket, false)
            return
        }
        val current = results[bucket]
        results[bucket] = when (operation) {
            Operation.MIN -> minOf(current, value)
            Operation.MAX -> maxOf(current, value)
            Operation.SUM -> sum(bucket, current, value)
            Operation.COUNT -> error("Count has no operand")
        }
    }

    // A later filter can discard this group before the sum is used. Delay its error until then.
    private fun sum(bucket: Int, current: Long, next: Long): Long {
        val result = current + next
        if (((current xor result) and (next xor result)) < 0) checkNotNull(overflow)[bucket] = true
        return result
    }

    fun getResult(bucket: Int, count: Int): Long {
        if (count == 0 || operation == Operation.COUNT) return count.toLong()
        if (overflow?.get(bucket) == true) throw DatalogProgramException("Aggregate overflow", line)
        return results[bucket]
    }
}
