package edu.jhu.cobra.commons.graph.datalog

// Link arrays store one-based tuple positions so zero marks the end of a chain.
internal class TupleIndex(private val table: Table, private val columns: IntArray) {
    private val fields = Array(columns.size) { table.tuples.fields[columns[it]] }
    private val dense = if (table is DerivedTable) null else DenseKey.from(fields, table.visible)
    private val chains = if (dense == null) HashChains(fields, table.budget) else null
    private var constants: List<Constant?>? = null
    private var heads = IntArray(0)
    private var links = IntArray(0)
    var tupleVisits = 0
        private set

    val keyCount: Int get() = chains?.keyCount ?: 0
    val isDense: Boolean get() = dense != null
    val groupCapacity: Int get() = dense?.size ?: table.visible

    // Plans register before evaluation. A shared index may omit only tuples excluded by every probe.
    fun register(atom: Atom) {
        val previous = constants
        constants = columns.mapIndexed { i, column ->
            val value = atom.terms[column] as? Constant
            if (previous == null || previous[i] == value) value else null
        }
    }

    fun first(values: Values, slots: IntArray): Int {
        val group = findGroup(values, slots)
        return if (group < 0) -1 else firstInGroup(group)
    }

    // Completed tables have stable group numbers. Range misses need no index construction.
    fun findGroup(values: Values, slots: IntArray): Int {
        if (dense != null) {
            val group = dense.lookup(values, slots)
            if (group >= 0 && heads.isEmpty()) buildDense(dense)
            return group
        }
        if (fields.indices.any { !fields[it].covers(values.numbers[slots[it]]) }) return -1
        val index = checkNotNull(chains)
        if (tupleVisits < table.visible) extend(index)
        return index.first(values, slots)
    }

    // Store the first two tuple positions of each dense group together to avoid a dependent read for short groups.
    fun firstInGroup(group: Int): Int = if (dense == null) group else heads[group * 2] - 1

    fun secondInGroup(group: Int): Int = heads[group * 2 + 1] - 1

    fun next(position: Int): Int = chains?.next(position) ?: (links[position] - 1)

    private fun extend(index: HashChains) {
        while (tupleVisits < table.visible) {
            table.budget.step()
            index.append(tupleVisits++)
        }
    }

    // A fixed input can prepend in reverse and skip tuples excluded by a shared numeric constant.
    private fun buildDense(key: DenseKey) {
        val filter = checkNotNull(constants).indexOfFirst { it?.value is Long }
        val field = if (filter < 0) null else fields[filter]
        val expected = if (filter < 0) 0L else checkNotNull(constants?.get(filter)).value as Long
        val budget = table.budget
        val heads = IntArray(key.size * 2)
        val links = IntArray(table.visible)
        for (position in table.visible - 1 downTo 0) {
            budget.step()
            if (field != null && field.getNumber(position) != expected) continue
            val address = key.address(position) * 2
            heads[address + 1] = heads[address]
            links[position] = heads[address]
            heads[address] = position + 1
        }
        this.heads = heads
        this.links = links
        tupleVisits = table.visible
    }
}

// Mixed radix gives each numeric key an exact bucket only if the key space has at most one slot per tuple.
private class DenseKey(
    private val fields: Array<Vector>,
    private val widths: IntArray,
    val size: Int,
) {
    // Scalar and pair keys can be addressed without a loop over columns.
    private val first = fields.first()
    private val second = fields.getOrNull(1)

    fun address(position: Int): Int {
        var offset = (first.getNumber(position) - first.minimum).toInt()
        if (second == null) return offset
        offset = offset * widths[1] + (second.getNumber(position) - second.minimum).toInt()
        for (i in 2..<fields.size) {
            val field = fields[i]
            offset = offset * widths[i] + (field.getNumber(position) - field.minimum).toInt()
        }
        return offset
    }

    fun lookup(values: Values, slots: IntArray): Int {
        var offset = 0
        for (i in fields.indices) {
            val part = values.numbers[slots[i]] - fields[i].minimum
            if (values.texts[slots[i]] != null || part < 0 || part >= widths[i]) return -1
            offset = offset * widths[i] + part.toInt()
        }
        return offset
    }

    companion object {
        fun from(fields: Array<Vector>, tupleCount: Int): DenseKey? {
            val widths = IntArray(fields.size)
            var size = 1
            for (i in fields.indices) {
                widths[i] = fields[i].getWidth(tupleCount / size) ?: return null
                size *= widths[i]
            }
            return DenseKey(fields, widths, size)
        }
    }
}
