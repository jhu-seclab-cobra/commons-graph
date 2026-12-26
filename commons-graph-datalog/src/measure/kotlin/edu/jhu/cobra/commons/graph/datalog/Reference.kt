package edu.jhu.cobra.commons.graph.datalog

// Independent Breadth-first search followed by one scan of the edge rows per grouping query.
internal class Reference(private val input: Workload) {
    private val outgoing = Array(input.vertices) { ArrayList<Int>() }

    init {
        for (edge in input.edges) {
            if (edge.kind == 0) outgoing[edge.source].add(edge.destination)
        }
    }

    fun getRows(query: Query, start: Int): List<List<Any>> {
        val reached = BooleanArray(input.vertices)
        val pending = ArrayDeque<Int>()
        val excluded = input.getExcluded(query)
        if (start !in excluded) pending.addLast(start)
        while (pending.isNotEmpty()) {
            val source = pending.removeFirst()
            for (target in outgoing[source]) {
                if (reached[target] || target in excluded) continue
                reached[target] = true
                pending.addLast(target)
            }
        }
        if (query == Query.GROUP) return getGroups(reached)
        return reached.indices.filter { reached[it] }.map { listOf(it.toLong()) }
    }

    private fun getGroups(reached: BooleanArray): List<List<Any>> {
        val counts = LongArray(input.vertices * KINDS)
        val sums = LongArray(counts.size)
        for (edge in input.edges) {
            if (!reached[edge.source]) continue
            val index = edge.source * KINDS + edge.kind
            counts[index]++
            sums[index] = Math.addExact(sums[index], edge.value)
        }
        return buildList {
            for (i in counts.indices) {
                if (counts[i] <= 1) continue
                add(listOf((i / KINDS).toLong(), (i % KINDS).toLong(), counts[i], sums[i]))
            }
        }
    }
}
