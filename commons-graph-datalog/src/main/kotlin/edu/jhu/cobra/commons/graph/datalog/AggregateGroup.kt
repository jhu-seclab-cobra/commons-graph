package edu.jhu.cobra.commons.graph.datalog

// The table distinguishes column types across scans. Both fields have fixed storage even for long names.
private data class LocalVariable(val table: String, val column: Int) : Term

// Variables local to a group constrain matches only if repeated. Use their first position for alpha equivalence.
internal data class GroupKey(val name: String, val terms: List<Term>) {
    companion object {
        fun from(atom: Atom, bound: Set<Term>, budget: Budget): GroupKey {
            val first = HashMap<Variable, Int>()
            val terms = atom.terms.toMutableList()
            for ((i, term) in atom.terms.withIndex()) {
                budget.step()
                if (term !is Variable || term in bound) continue
                val previous = first.putIfAbsent(term, i)
                if (previous == null) {
                    terms[i] = Wildcard
                } else {
                    if (terms[previous] == Wildcard) terms[previous] = LocalVariable(atom.name, previous)
                    terms[i] = terms[previous]
                }
            }
            return GroupKey(atom.name, terms)
        }
    }
}

// A page covers 256 adjacent group keys so a sparse request allocates at most 256 results per aggregate.
private const val PAGE_SIZE = 256

internal class AggregateGroup(atom: Atom, private val table: Table, binding: Binding, bound: Set<Term>) {
    private val scan = Scan(table, atom, binding, atom.localBindings(bound, table.budget), Range.VISIBLE)
    private val operands = ArrayList<(Int) -> Reduction>()
    private var aggregateCount = 0
    private val pages = HashMap<Int, GroupPage>()
    private var page: GroupPage? = null
    private var offset = 0

    fun add(item: Aggregate, binding: Binding, bound: MutableSet<Term>, line: Int): Step {
        val first = aggregateCount++ == 0
        val ordinal = operands.size
        if (item.operation != Operation.COUNT) {
            val column = table.tuples.fields.getOrNull(item.atom.terms.indexOf(item.operand))
            operands.add { size -> Reduction(item, column, size, line) }
        }
        val requiresTuple = item.operation == Operation.MIN || item.operation == Operation.MAX
        val target = binding.slot(item.target)
        val isNew = bound.add(item.target)
        return object : Step {
            override fun first(values: Values): Boolean {
                if (first) page = collect(values)
                val current = page
                val count = current?.counts?.get(offset) ?: 0
                if (count == 0 && requiresTuple) return false
                val result = if (count == 0 || item.operation == Operation.COUNT) count.toLong()
                else checkNotNull(current).reductions[ordinal].getResult(offset)
                if (!isNew) return values.numbers[target] == result
                values.numbers[target] = result
                return true
            }
        }
    }

    private fun collect(values: Values): GroupPage? {
        val group = scan.selectGroup(values)
        if (group < 0) return null
        val number = group / PAGE_SIZE
        offset = group % PAGE_SIZE
        val current = page?.takeIf { it.number == number } ?: pages.getOrPut(number) {
            GroupPage(number, minOf(scan.groupCapacity, PAGE_SIZE), operands)
        }
        if (current.counts[offset] >= 0) return current
        current.collect(offset, scan, values)
        return current
    }
}

private class GroupPage(val number: Int, size: Int, factories: List<(Int) -> Reduction>) {
    // A repeated local variable can reject every candidate. Zero is a cached answer.
    val counts = IntArray(size) { -1 }
    val reductions = Array(factories.size) { factories[it](size) }

    fun collect(offset: Int, scan: Scan, values: Values) {
        val reduction = reductions.singleOrNull()
        val column = reduction?.narrowSummand
        if (column != null) {
            var total = 0L
            var count = 0
            scan.forEachInGroup(values) { position ->
                total += column.getNumber(position)
                count++
            }
            counts[offset] = count
            reduction.storeSum(offset, total)
            return
        }
        var count = 0
        scan.forEachInGroup(values) { position ->
            for (reduction in reductions) reduction.accept(offset, position, first = count == 0)
            count++
        }
        counts[offset] = count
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
    val narrowSummand = column?.takeIf { operation == Operation.SUM && constant == null && it.fitsInt }
    private val results = LongArray(size)
    // Exact sum = signed low word + carry * 2^64. At most Int.MAX_VALUE tuples can contribute.
    private val carries = if (operation == Operation.SUM) IntArray(size) else null

    fun storeSum(bucket: Int, total: Long) {
        results[bucket] = total
    }

    fun accept(bucket: Int, position: Int, first: Boolean) {
        val value = constant ?: checkNotNull(column).getNumber(position)
        if (first) {
            results[bucket] = value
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
        if (((current xor result) and (next xor result)) < 0) {
            checkNotNull(carries)[bucket] += if (current < 0) -1 else 1
        }
        return result
    }

    fun getResult(bucket: Int): Long {
        if (carries != null && carries[bucket] != 0) throw DatalogProgramException("Aggregate overflow", line)
        return results[bucket]
    }
}
