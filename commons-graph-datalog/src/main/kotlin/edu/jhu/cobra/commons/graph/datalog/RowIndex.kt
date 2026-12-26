package edu.jhu.cobra.commons.graph.datalog

// Row numbers are one-based so the zeroes of a new array mark the ends of chains.
internal class RowIndex(private val table: Table, private val columns: IntArray) {
    private val fields = Array(columns.size) { table.tuples.fields[columns[it]] }
    private val dense = if (table is DerivedTable) null else DenseKey.from(fields, table.visible)
    private var constants: List<Constant?>? = null
    private var heads = IntArray(0)
    private var links = IntArray(0)
    private var counts: IntArray? = null
    private var indexed = 0

    val isExact: Boolean get() = dense != null

    // Plans register before evaluation. A shared index may omit only rows excluded by every probe.
    fun register(atom: Atom) {
        val previous = constants
        constants = columns.mapIndexed { i, column ->
            val value = atom.terms[column] as? Constant
            if (previous == null || previous[i] == value) value else null
        }
    }

    fun prepareCount() {
        if (dense != null) counts = IntArray(0)
    }

    fun count(values: Values, slots: IntArray): Int? {
        if (counts == null || dense == null) return null
        if (indexed < table.visible) extend()
        val address = dense.lookup(values, slots)
        return if (address < 0) 0 else checkNotNull(counts)[address]
    }

    fun first(values: Values, slots: IntArray): Int {
        if (indexed < table.visible) extend()
        val address = dense?.lookup(values, slots) ?: bucket(values, slots)
        return if (address < 0) -1 else heads[address] - 1
    }

    fun next(row: Int): Int = links[row] - 1

    private fun bucket(values: Values, slots: IntArray): Int {
        var hash = 0
        for (slot in slots) {
            val part = values.texts[slot]?.hashCode() ?: values.numbers[slot].hashCode()
            hash = 31 * hash + part
        }
        return (hash xor (hash ushr 16)) and heads.lastIndex
    }

    private fun bucket(row: Int): Int {
        var hash = 0
        for (field in fields) hash = 31 * hash + field.hashAt(row)
        return (hash xor (hash ushr 16)) and heads.lastIndex
    }

    // Each input key is indexed once. Geometric expansion bounds reindexing for a growing table.
    private fun extend() {
        if (table.visible > links.size) {
            val capacity = maxOf(table.visible, links.size * 2, 16)
            heads = IntArray(dense?.size ?: (Integer.highestOneBit(capacity - 1) shl 1))
            links = IntArray(capacity)
            if (counts != null) counts = IntArray(heads.size)
            indexed = 0
        }
        val filter = checkNotNull(constants).indexOfFirst { it?.value is Long }
        val required = if (filter < 0) null else constants?.get(filter)?.value as Long
        while (indexed < table.visible) {
            table.budget.step()
            val row = indexed++
            if (required != null && fields[filter].getNumber(row) != required) continue
            val address = dense?.address(row) ?: bucket(row)
            links[row] = heads[address]
            heads[address] = row + 1
            val sizes = counts
            if (sizes != null) sizes[address]++
        }
    }
}

// Mixed radix gives each numeric key an exact bucket only if the whole rectangle fits in one slot per row.
private class DenseKey(
    private val fields: Array<Vector>,
    private val widths: IntArray,
    val size: Int,
) {
    fun address(row: Int): Int {
        var offset = 0
        for (i in fields.indices) {
            val field = fields[i]
            offset = offset * widths[i] + (field.getNumber(row) - field.minimum).toInt()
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
        fun from(fields: Array<Vector>, rows: Int): DenseKey? {
            val widths = IntArray(fields.size)
            var size = 1
            for (i in fields.indices) {
                widths[i] = fields[i].getWidth(rows / size) ?: return null
                size *= widths[i]
            }
            return DenseKey(fields, widths, size)
        }
    }
}
