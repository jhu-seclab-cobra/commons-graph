package edu.jhu.cobra.commons.graph.storage

// Design: docs/design-storage-access.md#tagadjacencyindex-and-edgepairindex

// The storage guards these memberships with the same lock as its physical adjacency.
internal class TagAdjacencyIndex(
    private val tagGroup: (String) -> String = { it },
    private val incomingOrder: (Int) -> Int = { it },
    private val outgoingOrder: (Int) -> Int = { it },
    onRead: (Int) -> Unit = {},
) {
    private val incoming = GroupTable(onRead)
    private val outgoing = GroupTable(onRead)

    fun add(id: Int, structure: IStorage.EdgeStructure) {
        val group = tagGroup(structure.tag)
        incoming.add(structure.dst, group, id)
        outgoing.add(structure.src, group, id)
    }

    fun addIncoming(id: Int, structure: IStorage.EdgeStructure) {
        incoming.add(structure.dst, tagGroup(structure.tag), id)
    }

    fun addOutgoing(id: Int, structure: IStorage.EdgeStructure) {
        outgoing.add(structure.src, tagGroup(structure.tag), id)
    }

    fun remove(id: Int, structure: IStorage.EdgeStructure) {
        val group = tagGroup(structure.tag)
        incoming.remove(structure.dst, group, id)
        outgoing.remove(structure.src, group, id)
    }

    fun visitGroup(id: Int, group: String, direction: EdgeDirection, visit: (Int) -> Boolean): Boolean =
        when (direction) {
            EdgeDirection.INCOMING -> incoming.visit(id, group, visit)
            EdgeDirection.OUTGOING -> outgoing.visit(id, group, visit)
        }

    fun incoming(node: Int, group: String): Set<Int> = incoming.snapshot(node, group)

    fun outgoing(node: Int, group: String): Set<Int> = outgoing.snapshot(node, group)

    fun incoming(node: Int, groups: Set<String>): Set<Int> =
        mergeEdgeIds(groups.map { incoming.snapshot(node, it) }, incomingOrder)

    fun outgoing(node: Int, groups: Set<String>): Set<Int> =
        mergeEdgeIds(groups.map { outgoing.snapshot(node, it) }, outgoingOrder)

    // The four functions below append to [target] the IDs the read of the same node and groups returns, in its
    // order, so a caller that already owns a result set receives them without a set of their own.
    fun incomingInto(target: MutableSet<Int>, node: Int, group: String): Unit = incoming.copyTo(target, node, group)

    fun outgoingInto(target: MutableSet<Int>, node: Int, group: String): Unit = outgoing.copyTo(target, node, group)

    fun incomingInto(target: MutableSet<Int>, node: Int, groups: Set<String>): Unit =
        selectInto(target, incoming, groups, incomingOrder, node)

    fun outgoingInto(target: MutableSet<Int>, node: Int, groups: Set<String>): Unit =
        selectInto(target, outgoing, groups, outgoingOrder, node)

    // One group is its own merge and needs no snapshot; several groups merge their snapshots into the target.
    private fun selectInto(
        target: MutableSet<Int>,
        table: GroupTable,
        groups: Set<String>,
        order: (Int) -> Int,
        node: Int,
    ) {
        if (groups.size == 1) {
            table.copyTo(target, node, groups.first())
        } else {
            mergeEdgeIdsInto(target, groups.map { table.snapshot(node, it) }, order)
        }
    }

    fun clear() {
        incoming.clear()
        outgoing.clear()
    }

    // One primitive ID lives inline in the table. Only a second membership allocates an array.
    private class GroupTable(private val onRead: (Int) -> Unit) {
        private var nodes = IntArray(INITIAL_CAPACITY)
        private var groups = arrayOfNulls<String>(INITIAL_CAPACITY)
        private var firstIds = IntArray(INITIAL_CAPACITY)
        private var moreIds = arrayOfNulls<IntArray>(INITIAL_CAPACITY)
        private var size = 0

        fun add(node: Int, group: String, id: Int) {
            if ((size + 1) * 2 > groups.size) resize(groups.size * 2)
            val slot = slot(node, group)
            if (groups[slot] == null) {
                nodes[slot] = node
                groups[slot] = group
                firstIds[slot] = id
                size++
                return
            }
            moreIds[slot] = append(moreIds[slot], id)
        }

        fun remove(node: Int, group: String, id: Int) {
            val slot = slot(node, group)
            if (groups[slot] == null) return
            val more = moreIds[slot]
            if (firstIds[slot] != id) {
                if (more != null) removeFrom(more, id)
            } else if (more != null && more[0] > 0) {
                firstIds[slot] = more[1]
                removeFrom(more, more[1])
            } else {
                groups[slot] = null
                size--
                closeCluster(slot)
            }
            if (more != null && more[0] == 0) moreIds[slot] = null
            if (groups.size > INITIAL_CAPACITY && size * 8 < groups.size) resize(groups.size / 2)
        }

        fun snapshot(node: Int, group: String): Set<Int> {
            val slot = slot(node, group)
            if (groups[slot] == null) return emptySet()
            return LinkedHashSet<Int>().also { copySlot(slot, it) }
        }

        fun copyTo(target: MutableSet<Int>, node: Int, group: String) {
            val slot = slot(node, group)
            if (groups[slot] != null) copySlot(slot, target)
        }

        private fun copySlot(slot: Int, target: MutableSet<Int>) {
            visitSlot(slot) { target.add(it); true }
        }

        fun visit(node: Int, group: String, visit: (Int) -> Boolean): Boolean {
            val slot = slot(node, group)
            return groups[slot] == null || visitSlot(slot, visit)
        }

        private inline fun visitSlot(slot: Int, visit: (Int) -> Boolean): Boolean {
            onRead(firstIds[slot])
            if (!visit(firstIds[slot])) return false
            val more = moreIds[slot] ?: return true
            for (index in 1..more[0]) {
                onRead(more[index])
                if (!visit(more[index])) return false
            }
            return true
        }

        private fun closeCluster(deleted: Int) {
            var next = (deleted + 1) and (groups.size - 1)
            while (groups[next] != null) {
                val group = checkNotNull(groups[next])
                groups[next] = null
                move(next, slot(nodes[next], group), group)
                next = (next + 1) and (groups.size - 1)
            }
        }

        private fun move(from: Int, to: Int, group: String) {
            nodes[to] = nodes[from]
            groups[to] = group
            firstIds[to] = firstIds[from]
            moreIds[to] = moreIds[from]
            if (from != to) moreIds[from] = null
        }

        private fun slot(node: Int, group: String): Int {
            val hash = node * NODE_MULTIPLIER + group.hashCode()
            var candidate = (hash xor (hash ushr HASH_SHIFT)) and (groups.size - 1)
            while (groups[candidate] != null && (nodes[candidate] != node || groups[candidate] != group)) {
                candidate = (candidate + 1) and (groups.size - 1)
            }
            return candidate
        }

        private fun resize(capacity: Int) {
            val oldNodes = nodes
            val oldGroups = groups
            val oldFirst = firstIds
            val oldMore = moreIds
            nodes = IntArray(capacity)
            groups = arrayOfNulls(capacity)
            firstIds = IntArray(capacity)
            moreIds = arrayOfNulls(capacity)
            for (index in oldGroups.indices) {
                val group = oldGroups[index] ?: continue
                val target = slot(oldNodes[index], group)
                nodes[target] = oldNodes[index]
                groups[target] = group
                firstIds[target] = oldFirst[index]
                moreIds[target] = oldMore[index]
            }
        }

        fun clear() {
            nodes = IntArray(INITIAL_CAPACITY)
            groups = arrayOfNulls(INITIAL_CAPACITY)
            firstIds = IntArray(INITIAL_CAPACITY)
            moreIds = arrayOfNulls(INITIAL_CAPACITY)
            size = 0
        }
    }

    internal class EdgeIds(private var firstId: Int) {
        private var more: IntArray? = null

        fun add(id: Int, order: (Int) -> Long = Int::toLong): EdgeIds = apply {
            // Reverts reinsert a frozen row at its adjacency rank; ordinary storage uses increasing IDs.
            if (order(id) < order(firstId)) {
                more = insert(more, firstId, order)
                firstId = id
            } else more = insert(more, id, order)
        }

        fun remove(id: Int): EdgeIds? {
            val rest = more
            if (firstId != id) {
                if (rest != null) removeFrom(rest, id)
            } else {
                if (rest == null || rest[0] == 0) return null
                firstId = rest[1]
                removeFrom(rest, firstId)
            }
            if (rest != null && rest[0] == 0) more = null
            return this
        }

        fun snapshot(): Set<Int> {
            val result = linkedSetOf(firstId)
            val rest = more ?: return result
            for (index in 1..rest[0]) result.add(rest[index])
            return result
        }

        fun first(): Int = firstId
    }

    private companion object {
        // Power-of-two tables stay below half occupancy; arrays store their count in cell zero.
        const val INITIAL_CAPACITY = 16
        const val NODE_MULTIPLIER = -1640531527
        const val HASH_SHIFT = 16

        fun append(previous: IntArray?, id: Int): IntArray {
            val count = previous?.get(0) ?: 0
            val ids = when {
                previous == null -> IntArray(4)
                count + 1 == previous.size -> previous.copyOf(previous.size * 2)
                else -> previous
            }
            ids[0] = count + 1
            ids[count + 1] = id
            return ids
        }

        fun insert(previous: IntArray?, id: Int, order: (Int) -> Long): IntArray {
            val ids = append(previous, id)
            var index = ids[0]
            while (index > 1 && order(ids[index - 1]) > order(id)) {
                ids[index] = ids[index - 1]
                index--
            }
            ids[index] = id
            return ids
        }

        fun removeFrom(ids: IntArray, id: Int) {
            for (index in 1..ids[0]) {
                if (ids[index] != id) continue
                ids.copyInto(ids, index, index + 1, ids[0] + 1)
                ids[0]--
                return
            }
        }
    }
}

// Each of the fixed number of selected groups contributes one head; no unselected ID is read. One selected group is
// its own merge. Each emitted ID costs one pass over the K heads and no allocation.
internal fun mergeEdgeIds(selected: List<Set<Int>>, order: (Int) -> Int): Set<Int> =
    if (selected.size == 1) selected[0] else LinkedHashSet<Int>().also { mergeEdgeIdsInto(it, selected, order) }

// The merge of [mergeEdgeIds], appended to a set the caller owns.
internal fun mergeEdgeIdsInto(target: MutableSet<Int>, selected: List<Set<Int>>, order: (Int) -> Int) {
    val iterators = selected.map { it.iterator() }
    val heads = arrayOfNulls<Int>(iterators.size)
    for (index in heads.indices) if (iterators[index].hasNext()) heads[index] = iterators[index].next()
    while (true) {
        val index = leastHead(heads) { order(it).toLong() }
        if (index < 0) break
        target.add(checkNotNull(heads[index]))
        heads[index] = if (iterators[index].hasNext()) iterators[index].next() else null
    }
}

/** The index of the least-[rank] non-null head, first among equals, or -1; a sole head is not ranked. */
internal inline fun leastHead(heads: Array<Int?>, rank: (Int) -> Long): Int {
    var best = -1
    var bestRank = 0L
    var ranked = false
    for (index in heads.indices) {
        val head = heads[index]
        if (head != null && best < 0) {
            best = index
        } else if (head != null) {
            if (!ranked) {
                bestRank = rank(checkNotNull(heads[best]))
                ranked = true
            }
            val candidate = rank(head)
            if (candidate < bestRank) {
                best = index
                bestRank = candidate
            }
        }
    }
    return best
}
