package edu.jhu.cobra.commons.graph.datalog

// Row numbers are stored one-based so the zeroes of a new array mark the ends of chains.
internal class RowIndex(private val table: Table, private val columns: IntArray) {
    private var heads = IntArray(0)
    private var links = IntArray(0)
    private var indexed = 0

    fun first(values: Array<Any?>, slots: IntArray): Int {
        if (indexed < table.visible) extend()
        var hash = 0
        for (slot in slots) hash = 31 * hash + values[slot].hashCode()
        return heads[bucket(hash)] - 1
    }

    fun next(row: Int): Int = links[row] - 1

    private fun bucket(hash: Int): Int = (hash xor (hash ushr 16)) and heads.lastIndex

    // Each input column set is indexed once. For growing tables, geometric expansion bounds total reindexing.
    private fun extend() {
        if (table.visible > links.size) {
            val capacity = maxOf(table.visible, links.size * 2, 16)
            heads = IntArray(Integer.highestOneBit(capacity - 1) shl 1)
            links = IntArray(capacity)
            indexed = 0
        }
        while (indexed < table.visible) {
            table.budget.step()
            val row = table.rows[indexed]
            var hash = 0
            for (column in columns) hash = 31 * hash + row[column].hashCode()
            val index = bucket(hash)
            links[indexed] = heads[index]
            heads[index] = ++indexed
        }
    }
}
