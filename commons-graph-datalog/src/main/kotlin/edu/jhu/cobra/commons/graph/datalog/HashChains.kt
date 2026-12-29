package edu.jhu.cobra.commons.graph.datalog

// Each entry consumes four address bits. At most eight levels cover an Int without global resizing.
private const val RADIX_BITS = 4
private const val RADIX = 1 shl RADIX_BITS

// Links are addressed in pages so appending a single tuple never copies the links of older rounds.
private const val LINK_PAGE_SIZE = 256

private class Directory<T : Any>(private val create: () -> T) {
    private class Entry<T>(val address: Int, val value: T) {
        var children: Array<Entry<T>?>? = null
    }

    private val root = arrayOfNulls<Entry<T>>(RADIX)

    fun getOrPut(address: Int): T = checkNotNull(lookup(address, create))

    fun lookup(address: Int, factory: (() -> T)? = null): T? {
        var entries = root
        var remaining = address
        while (true) {
            val position = remaining and (RADIX - 1)
            val entry = entries[position]
            if (entry == null) {
                val value = factory?.invoke() ?: return null
                entries[position] = Entry(address, value)
                return value
            }
            if (entry.address == address) return entry.value
            if (entry.children == null && factory != null) entry.children = arrayOfNulls(RADIX)
            entries = entry.children ?: return null
            remaining = remaining ushr RADIX_BITS
        }
    }
}

private class KeyChain(val key: Values, val first: Int, val collision: KeyChain?) {
    var last = first

    fun matches(values: Values, slots: IntArray): Boolean {
        for (i in slots.indices) {
            val slot = slots[i]
            if (key.texts[i] != values.texts[slot]) return false
            if (key.texts[i] == null && key.numbers[i] != values.numbers[slot]) return false
        }
        return true
    }
}

private class Bucket {
    var head: KeyChain? = null

    fun find(values: Values, slots: IntArray, budget: Budget): KeyChain? {
        var chain = head
        while (chain != null) {
            budget.step()
            if (chain.matches(values, slots)) return chain
            chain = chain.collision
        }
        return null
    }
}

internal class HashChains(private val fields: Array<Vector>, private val budget: Budget) {
    private val buckets = Directory(::Bucket)
    private val links = Directory { IntArray(LINK_PAGE_SIZE) }
    private val columns = IntArray(fields.size) { it }
    private var key = Values(fields.size)
    var keyCount = 0
        private set

    fun append(position: Int) {
        for (i in fields.indices) fields[i].bind(position, key, i)
        val bucket = buckets.getOrPut(hash(key, columns))
        val chain = bucket.find(key, columns, budget)
        if (chain == null) {
            bucket.head = KeyChain(key, position, bucket.head)
            key = Values(fields.size)
            keyCount++
            return
        }
        val page = links.getOrPut(chain.last / LINK_PAGE_SIZE)
        page[chain.last % LINK_PAGE_SIZE] = position + 1
        chain.last = position
    }

    fun first(values: Values, slots: IntArray): Int =
        buckets.lookup(hash(values, slots))?.find(values, slots, budget)?.first ?: -1

    fun next(position: Int): Int {
        val page = links.lookup(position / LINK_PAGE_SIZE) ?: return -1
        return page[position % LINK_PAGE_SIZE] - 1
    }

    private fun hash(values: Values, slots: IntArray): Int {
        var hash = 0
        for (slot in slots) hash = 31 * hash + (values.texts[slot]?.hashCode() ?: values.numbers[slot].hashCode())
        return hash
    }
}
