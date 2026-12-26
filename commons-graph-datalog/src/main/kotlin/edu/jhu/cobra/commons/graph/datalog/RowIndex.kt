package edu.jhu.cobra.commons.graph.datalog

// Row numbers are one-based so the zeroes of a new array mark the ends of chains.
internal class RowIndex(private val table: Table, private val columns: IntArray) {
    private val fields = Array(columns.size) { table.tuples.fields[columns[it]] }
    private val dense = if (table is DerivedTable) null else DenseKey.from(fields, table.visible)
    private var constants: List<Constant?>? = null
    private var heads = IntArray(0)
    private var tails: IntArray? = null
    private var links = IntArray(0)
    private var indexed = 0
    private val matches = HashMap<List<Any>, Int>()

    val isExact: Boolean get() = dense != null
    val groupCapacity: Int get() = dense?.size ?: table.visible

    // Plans register before evaluation. A shared index may omit only rows excluded by every probe.
    fun register(atom: Atom) {
        val previous = constants
        constants = columns.mapIndexed { i, column ->
            val value = atom.terms[column] as? Constant
            if (previous == null || previous[i] == value) value else null
        }
    }

    private fun address(values: Values, slots: IntArray): Int {
        if (dense == null && fields.indices.any { !fields[it].covers(values.numbers[slots[it]]) }) return -1
        val exact = dense?.lookup(values, slots) ?: 0
        if (exact < 0) return -1
        if (indexed < table.visible) extend()
        return if (dense == null) bucket(values, slots) else exact
    }

    fun first(values: Values, slots: IntArray): Int {
        val address = address(values, slots)
        if (address < 0) return -1
        val first = heads[address] - 1
        if (dense != null || first < 0) return first
        val key = List(slots.size) { values.texts[slots[it]] ?: values.numbers[slots[it]] }
        return matches.getOrPut(key) { findMatch(first, values, slots) }
    }

    // A completed table has a stable first row per key. A hash bucket alone can name several keys.
    fun findGroup(values: Values, slots: IntArray): Int =
        if (dense != null) address(values, slots) else first(values, slots)

    private fun findMatch(first: Int, values: Values, slots: IntArray): Int {
        var row = first
        while (row >= 0) {
            table.budget.step()
            if (fields.indices.all { fields[it].matches(row, values, slots[it]) }) return row
            row = next(row)
        }
        return -1
    }

    fun firstInGroup(group: Int): Int = if (dense == null) group else heads[group] - 1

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
        // A new row can turn a cached miss into a hit.
        matches.clear()
        if (table.visible > links.size) {
            val capacity = maxOf(table.visible, minOf(links.size * 2, MAX_DERIVED_TUPLES.toInt()), 16)
            heads = IntArray(dense?.size ?: Integer.highestOneBit(capacity - 1) * 2)
            if (table is DerivedTable) tails = IntArray(heads.size)
            links = IntArray(capacity)
            indexed = 0
        }
        val filter = checkNotNull(constants).indexOfFirst { it?.value is Long }
        val required = if (filter < 0) null else constants?.get(filter)?.value as Long
        while (indexed < table.visible) {
            table.budget.step()
            // A fixed input can prepend in reverse. Growing inputs append across rounds.
            val row = if (tails == null) table.visible - 1 - indexed else indexed
            indexed++
            if (required != null && fields[filter].getNumber(row) != required) continue
            val address = dense?.address(row) ?: bucket(row)
            link(address, row)
        }
    }

    private fun link(address: Int, row: Int) {
        val last = tails
        if (last == null) {
            links[row] = heads[address]
            heads[address] = row + 1
            return
        }
        val tail = last[address]
        if (tail == 0) heads[address] = row + 1 else links[tail - 1] = row + 1
        last[address] = row + 1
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
