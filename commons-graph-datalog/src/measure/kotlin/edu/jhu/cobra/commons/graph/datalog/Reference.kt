package edu.jhu.cobra.commons.graph.datalog

// A queue over lists of destinations is independent of the candidate indexes and delta rounds.
internal fun reference(graph: Workload, query: Query): List<Answer> {
    val banned = graph.exclusionOrder.take(graph.nodes * query.kind.excludedPercent / 100).toSet()
    if (query.start in banned) return emptyList()
    val outgoing = Array(graph.nodes) { mutableListOf<Int>() }
    for (row in graph.sources.indices) {
        if (graph.kinds[row].toInt() == 0) outgoing[graph.sources[row]].add(graph.targets[row])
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
    for (row in graph.sources.indices) bySource[graph.sources[row]].add(row)
    return buildList {
        for (source in reached) {
            for (kind in 0..<KINDS) {
                val rows = bySource[source].filter { graph.kinds[it].toInt() == kind }
                if (rows.size > 1) add(Answer(source, kind, rows.size.toLong(), rows.sumOf { graph.numbers[it].toLong() }))
            }
        }
    }
}
