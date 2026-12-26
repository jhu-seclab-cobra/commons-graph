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
        if (dense != null) return firstInGroup(address)
        val first = heads[address] - 1
        if (first < 0) return first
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

    // A dense bucket stores its first two rows together to avoid a dependent read for short groups.
    fun firstInGroup(group: Int): Int = if (dense == null) group else heads[group * 2] - 1

    fun secondInGroup(group: Int): Int = heads[group * 2 + 1] - 1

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
            heads = IntArray((dense?.size ?: Integer.highestOneBit(capacity - 1)) * 2)
            if (table is DerivedTable) tails = IntArray(heads.size)
            links = IntArray(capacity)
            indexed = 0
        }
        val filter = checkNotNull(constants).indexOfFirst { it?.value is Long }
        val required = if (filter < 0) null else constants?.get(filter)?.value as Long
        val last = tails
        if (last == null) {
            buildInput(filter, required)
            indexed = table.visible
            return
        }
        while (indexed < table.visible) {
            table.budget.step()
            val row = indexed++
            if (required != null && fields[filter].getNumber(row) != required) continue
            val address = bucket(row)
            val tail = last[address]
            if (tail == 0) heads[address] = row + 1 else links[tail - 1] = row + 1
            last[address] = row + 1
        }
    }

    // Only a fixed input can prepend in reverse. Growing tables append across rounds.
    private fun buildInput(filter: Int, required: Long?) {
        val field = if (filter < 0) null else fields[filter]
        val expected = required ?: 0L
        val budget = table.budget
        val heads = this.heads
        val links = this.links
        for (row in table.visible - 1 downTo 0) {
            budget.step()
            if (field != null && field.getNumber(row) != expected) continue
            val address = if (dense == null) bucket(row) else dense.address(row) * 2
            if (dense != null) heads[address + 1] = heads[address]
            links[row] = heads[address]
            heads[address] = row + 1
        }
    }
}

// Mixed radix gives each numeric key an exact bucket only if the whole rectangle fits in one slot per row.
private class DenseKey(
    private val fields: Array<Vector>,
    private val widths: IntArray,
    val size: Int,
) {
    // Scalar and pair keys can be addressed without iterating over the columns on every row.
    private val first = fields.first()
    private val second = fields.getOrNull(1)

    fun address(row: Int): Int {
        var offset = (first.getNumber(row) - first.minimum).toInt()
        if (second == null) return offset
        offset = offset * widths[1] + (second.getNumber(row) - second.minimum).toInt()
        for (i in 2..<fields.size) {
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
