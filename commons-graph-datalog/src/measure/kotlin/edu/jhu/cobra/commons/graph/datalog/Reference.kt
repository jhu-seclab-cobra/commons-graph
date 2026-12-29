package edu.jhu.cobra.commons.graph.datalog

// A queue over lists of destinations is independent of the candidate indexes and delta rounds.
internal fun reference(graph: Workload, query: Query): List<Answer> {
    val banned = graph.exclusionOrder.take(graph.nodes * query.kind.excludedPercent / 100).toSet()
    if (query.start in banned) return emptyList()
    val outgoing = Array(graph.nodes) { mutableListOf<Int>() }
    for (edge in graph.sources.indices) {
        if (graph.kinds[edge].toInt() == 0) outgoing[graph.sources[edge]].add(graph.targets[edge])
    }
    val pending = ArrayDeque<Int>()
    val reached = sortedSetOf<Int>()
    pending.add(query.start)
    while (pending.isNotEmpty()) {
        for (target in outgoing[pending.removeFirst()]) {
            if (target !in banned && reached.add(target)) pending.add(target)
        }
    }
    if (query.kind != Kind.GROUP) return reached.map { Answer(it) }
    val bySource = Array(graph.nodes) { mutableListOf<Int>() }
    for (edge in graph.sources.indices) bySource[graph.sources[edge]].add(edge)
    return buildList {
        for (source in reached) {
            for (kind in 0..<KINDS) {
                val edges = bySource[source].filter { graph.kinds[it].toInt() == kind }
                if (edges.size <= 1) continue
                add(Answer(source, kind, edges.size.toLong(), edges.sumOf { graph.numbers[it].toLong() }))
            }
        }
    }
}
