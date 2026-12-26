package edu.jhu.cobra.commons.graph.datalog

// Each program computes reachability by paths containing at least one edge of type zero.
internal enum class Query {
    REACH,
    EXCLUDE_ONE,
    EXCLUDE_TWENTY,
    GROUP,
    ;

    fun getRequest(start: Int): Request {
        val exclude = when (this) {
            EXCLUDE_ONE -> "excludedOne"
            EXCLUDE_TWENTY -> "excludedTwenty"
            else -> null
        }
        val destination = exclude?.let { ", !$it(Y)" }.orEmpty()
        val origin = exclude?.let { ", !$it($start)" }.orEmpty()
        val closure = """
            .decl reach(vertex: number)
            reach(Y) :- edge(_, $start, Y, 0, _, _)$origin$destination.
            reach(Y) :- reach(X), edge(_, X, Y, 0, _, _)$destination.
        """.trimIndent()
        if (this != GROUP) return Request(closure, "reach")
        return Request(
            """
                $closure
                .decl totals(src: number, kind: number, n: number, s: number)
                totals(X, T, N, S) :- reach(X), kind(T),
                    N = count : { edge(_, X, _, T, _, _) }, N > 0,
                    S = sum V : { edge(_, X, _, T, V, _) }.
                .decl result(src: number, kind: number, n: number, s: number)
                result(X, T, N, S) :- totals(X, T, N, S), N > 1.
            """.trimIndent(),
            "result",
        )
    }
}

internal data class Request(val text: String, val output: String) {
    fun evaluate(source: RelationSource): List<List<Any>> =
        evaluateDatalog(text, listOf(output), source).single().rows
}
