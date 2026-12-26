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

    fun matches(first: Int, second: Int): Boolean {
        val data = numbers
        if (data != null) return data[first] == data[second]
        val strings = checkNotNull(texts)
        return strings[first] == strings[second]
    }

    fun hashAt(row: Int): Int = numbers?.get(row)?.hashCode() ?: checkNotNull(texts)[row].hashCode()
}

// A table owns its columns through its last round. A returned Relation keeps only the columns and row order.
internal class TupleColumns(schema: List<Column>, private var capacity: Int = 0) {
    val fields = Array(schema.size) { Vector(schema[it].type, capacity) }
    var size = 0
        private set

    fun append(values: Values, slots: IntArray, seen: RowSet?): Boolean {
        if (size == capacity) {
            capacity = maxOf(16, Math.multiplyExact(capacity, 2))
            for (field in fields) field.grow(capacity)
        }
        for (i in fields.indices) fields[i].store(size, values, slots[i])
        if (seen != null && !seen.insert(this)) return false
        size++
        return true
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

// The pending row is at size. Only accepted row numbers enter the set, stored one-based for an empty zero.
internal class RowSet(private val budget: Budget? = null) {
    private var buckets = IntArray(16)

    fun insert(tuples: TupleColumns): Boolean {
        if (tuples.size >= buckets.size / 2) {
            buckets = IntArray(Math.multiplyExact(buckets.size, 2))
            for (row in 0..<tuples.size) {
                budget?.step()
                insert(tuples.fields, row)
            }
        }
        return insert(tuples.fields, tuples.size)
    }

    private fun insert(fields: Array<Vector>, row: Int): Boolean {
        var hash = 0
        for (field in fields) hash = 31 * hash + field.hashAt(row)
        var index = (hash xor (hash ushr 16)) and buckets.lastIndex
        while (buckets[index] != 0) {
            budget?.step()
            val existing = buckets[index] - 1
            if (fields.all { it.matches(existing, row) }) return false
            index = (index + 1) and buckets.lastIndex
        }
        buckets[index] = row + 1
        return true
    }
}
