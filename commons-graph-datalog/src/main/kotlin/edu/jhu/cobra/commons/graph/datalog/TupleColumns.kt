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

    // With at most Int.MAX_VALUE summands that fit in Int, every partial sum fits in Long.
    val fitsInt: Boolean get() = numbers != null && minimum >= Int.MIN_VALUE && maximum <= Int.MAX_VALUE

    fun covers(number: Long): Boolean = numbers == null || number in minimum..maximum

    // Reject a difference that overflowed or a range too wide for the remaining address space.
    fun getWidth(limit: Int): Int? {
        if (numbers == null || minimum > maximum) return null
        val difference = maximum - minimum
        return if (difference in 0L..<limit.toLong()) difference.toInt() + 1 else null
    }

    fun getNumber(position: Int): Long = checkNotNull(numbers)[position]

    fun getValue(position: Int): Any = texts?.get(position) ?: getNumber(position)

    fun grow(capacity: Int) {
        numbers = numbers?.copyOf(capacity)
        texts = texts?.copyOf(capacity)
    }

    fun store(position: Int, values: Values, slot: Int) {
        val data = numbers
        if (data == null) {
            checkNotNull(texts)[position] = checkNotNull(values.texts[slot])
            return
        }
        val number = values.numbers[slot]
        data[position] = number
        minimum = minOf(minimum, number)
        maximum = maxOf(maximum, number)
    }

    fun bind(position: Int, values: Values, slot: Int) {
        val data = numbers
        if (data != null) values.numbers[slot] = data[position] else values.texts[slot] = checkNotNull(texts)[position]
    }

    fun matches(position: Int, values: Values, slot: Int): Boolean {
        val data = numbers
        return if (data != null) data[position] == values.numbers[slot] && values.texts[slot] == null
        else checkNotNull(texts)[position] == values.texts[slot]
    }

    fun compare(first: Int, second: Int): Int {
        val data = numbers
        if (data != null) return data[first].compareTo(data[second])
        val strings = checkNotNull(texts)
        return checkNotNull(strings[first]).compareTo(checkNotNull(strings[second]))
    }

    fun hashAt(position: Int): Int = numbers?.get(position)?.hashCode() ?: checkNotNull(texts)[position].hashCode()
}

// A table owns its columns through its last round. A returned Relation keeps only the columns and tuple order.
internal class TupleColumns(schema: List<Column>, private var capacity: Int = 0) {
    val fields = Array(schema.size) { Vector(schema[it].type, capacity) }
    var size = 0
        private set

    fun append(values: Values, slots: IntArray, seen: TupleSet?, budget: Budget? = null) {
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

    fun asTuples(): List<Tuple> = object : AbstractList<Tuple>() {
        override val size: Int = this@TupleColumns.size
        override fun get(index: Int): Tuple = TupleView(fields, java.util.Objects.checkIndex(index, size))
    }
}

private class TupleView(private val fields: Array<Vector>, private val position: Int) : AbstractList<Any>() {
    override val size: Int get() = fields.size
    override fun get(index: Int): Any = fields[index].getValue(position)
}

// A power-of-two array has at most 2^30 buckets. Linear probing keeps the load at or below one half.
internal const val MAX_DERIVED_TUPLES = 1L shl 29

internal class TupleSet {
    private var buckets = IntArray(16)

    // Probe the slots before either the duplicate set or the columns reserve space for a new tuple.
    fun insert(tuples: TupleColumns, values: Values, slots: IntArray, budget: Budget?): Boolean {
        var hash = 0
        for (slot in slots) hash = 31 * hash + (values.texts[slot]?.hashCode() ?: values.numbers[slot].hashCode())
        var index = findBucket(hash, budget) { position ->
            slots.indices.all { tuples.fields[it].matches(position, values, slots[it]) }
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
        for (position in 0..<tuples.size) {
            budget?.step()
            var hash = 0
            for (field in tuples.fields) hash = 31 * hash + field.hashAt(position)
            buckets[findBucket(hash, budget) { false }] = position + 1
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
