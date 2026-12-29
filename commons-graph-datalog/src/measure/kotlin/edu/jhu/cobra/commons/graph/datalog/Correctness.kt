package edu.jhu.cobra.commons.graph.datalog

internal fun verify() {
    for (size in listOf(1_000, 100_000)) {
        for (shape in Shape.entries) compare(generateGraph(size, shape))
    }
}

private fun compare(graph: Workload) {
    val source = graph.toSource()
    for (query in graph.queries()) {
        val expected = reference(graph, query).map { it.toColumns(query.kind) }
        val actual = query.getRequest().evaluate(source)
        val case = Case(graph.size, graph.shape, query.kind, query.start)
        check(actual == expected) {
            val index = (0..<maxOf(expected.size, actual.size)).first {
                expected.getOrNull(it) != actual.getOrNull(it)
            }
            "case=$case tupleIndex=$index expected=${expected.getOrNull(index)} actual=${actual.getOrNull(index)}"
        }
        println("verified case=$case tupleCount=${actual.size}")
    }
}

private fun Answer.toColumns(query: Kind): List<Long> =
    if (query == Kind.GROUP) listOf(source.toLong(), kind.toLong(), count, sum) else listOf(source.toLong())
