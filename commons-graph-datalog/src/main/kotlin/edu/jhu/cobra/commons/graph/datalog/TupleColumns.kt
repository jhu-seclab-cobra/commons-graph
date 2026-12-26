package edu.jhu.cobra.commons.graph.datalog

// Slots carry the same two domains as columns. A null text denotes a number.
internal class Values(size: Int) {
    val numbers = LongArray(size)
    val texts = arrayOfNulls<String>(size)

    fun set(slot: Int, value: Any) {
        if (value is Long) numbers[slot] = value else texts[slot] = value as String
    }

    fun getText(slot: Int): String = checkNotNull(texts[slot])

    fun compare(left: Int, right: Int): Int {
        val text = texts[left] ?: return numbers[left].compareTo(numbers[right])
        return text.compareTo(checkNotNull(texts[right]))
    }
}

internal class Vector(type: ColumnType, capacity: Int) {
    private var numbers = if (type == ColumnType.NUMBER) LongArray(capacity) else null
    private var texts = if (type == ColumnType.SYMBOL) arrayOfNulls<String>(capacity) else null
    var minimum = Long.MAX_VALUE
        private set
    private var maximum = Long.MIN_VALUE

    // At most Int.MAX_VALUE rows contribute, so even every prefix of such a sum fits a Long.
    val fitsInt: Boolean get() = numbers != null && minimum >= Int.MIN_VALUE && maximum <= Int.MAX_VALUE

    fun covers(number: Long): Boolean = numbers == null || number in minimum..maximum

    // Reject a difference that overflowed or a range too wide for the remaining address space.
    fun getWidth(limit: Int): Int? {
        if (numbers == null || minimum > maximum) return null
        val difference = maximum - minimum
        return if (difference in 0L..<limit.toLong()) difference.toInt() + 1 else null
    }

    fun getNumber(row: Int): Long = checkNotNull(numbers)[row]

    fun getValue(row: Int): Any = texts?.get(row) ?: getNumber(row)

    fun grow(capacity: Int) {
        numbers = numbers?.copyOf(capacity)
        texts = texts?.copyOf(capacity)
    }

    fun store(row: Int, values: Values, slot: Int) {
        val data = numbers
        if (data == null) {
            checkNotNull(texts)[row] = checkNotNull(values.texts[slot])
            return
        }
        val number = values.numbers[slot]
        data[row] = number
        minimum = minOf(minimum, number)
        maximum = maxOf(maximum, number)
    }

    fun bind(row: Int, values: Values, slot: Int) {
        val data = numbers
        if (data != null) values.numbers[slot] = data[row] else values.texts[slot] = checkNotNull(texts)[row]
    }

    fun matches(row: Int, values: Values, slot: Int): Boolean {
        val data = numbers
        return if (data != null) data[row] == values.numbers[slot] && values.texts[slot] == null
        else checkNotNull(texts)[row] == values.texts[slot]
    }

    fun compare(first: Int, second: Int): Int {
        val data = numbers
        if (data != null) return data[first].compareTo(data[second])
        val strings = checkNotNull(texts)
        return checkNotNull(strings[first]).compareTo(checkNotNull(strings[second]))
    }

    fun hashAt(row: Int): Int = numbers?.get(row)?.hashCode() ?: checkNotNull(texts)[row].hashCode()
}

// A table owns its columns through its last round. A returned Relation keeps only the columns and row order.
internal class TupleColumns(schema: List<Column>, private var capacity: Int = 0) {
    val fields = Array(schema.size) { Vector(schema[it].type, capacity) }
    var size = 0
        private set

    fun append(values: Values, slots: IntArray, seen: RowSet?, budget: Budget? = null) {
        if (seen == null) {
            budget?.admit()
        } else if (!seen.insert(this, values, slots, budget)) {
            return
        }
        if (size == capacity) {
            capacity = maxOf(16, Math.multiplyExact(capacity, 2))
            for (field in fields) field.grow(capacity)
        }
        for (i in fields.indices) fields[i].store(size, values, slots[i])
        size++
    }

    fun asRows(): List<Row> = object : AbstractList<Row>() {
        override val size: Int = this@TupleColumns.size
        override fun get(index: Int): Row = ColumnRow(fields, java.util.Objects.checkIndex(index, size))
    }
}

private class ColumnRow(private val fields: Array<Vector>, private val row: Int) : AbstractList<Any>() {
    override val size: Int get() = fields.size
    override fun get(index: Int): Any = fields[index].getValue(row)
}

// A power-of-two array has at most 2^30 buckets. Linear probing keeps the load at or below one half.
internal const val MAX_DERIVED_TUPLES = 1L shl 29

internal class RowSet {
    private var buckets = IntArray(16)

    // Probe the slots before either the duplicate set or the columns reserve space for a new row.
    fun insert(tuples: TupleColumns, values: Values, slots: IntArray, budget: Budget?): Boolean {
        var hash = 0
        for (slot in slots) hash = 31 * hash + (values.texts[slot]?.hashCode() ?: values.numbers[slot].hashCode())
        var index = findBucket(hash, budget) { row ->
            slots.indices.all { tuples.fields[it].matches(row, values, slots[it]) }
        }
        if (index < 0) return false
        budget?.admit()
        if (tuples.size >= buckets.size / 2) {
            grow(tuples, budget)
            index = findBucket(hash, budget) { false }
        }
        buckets[index] = tuples.size + 1
        return true
    }

    private fun grow(tuples: TupleColumns, budget: Budget?) {
        buckets = IntArray(Math.multiplyExact(buckets.size, 2))
        for (row in 0..<tuples.size) {
            budget?.step()
            var hash = 0
            for (field in tuples.fields) hash = 31 * hash + field.hashAt(row)
            buckets[findBucket(hash, budget) { false }] = row + 1
        }
    }

    private inline fun findBucket(hash: Int, budget: Budget?, matches: (Int) -> Boolean): Int {
        var index = (hash xor (hash ushr 16)) and buckets.lastIndex
        while (buckets[index] != 0) {
            budget?.step()
            if (matches(buckets[index] - 1)) return -1
            index = (index + 1) and buckets.lastIndex
        }
        return index
    }
}
