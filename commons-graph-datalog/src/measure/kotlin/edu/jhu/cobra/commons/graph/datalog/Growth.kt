package edu.jhu.cobra.commons.graph.datalog

// The empty input makes the unrelated lookup unreachable. Each rule in the next stratum derives one row.
internal fun growthTrials(workload: Workload): List<Trial> {
    val source = workload.toSource()
    val empty = numbers("empty", emptyList())
    val small = numbers("unrelated", 0..<10_000)
    val large = numbers("unrelated", 0..<1_000_000)
    fun trial(extra: Relation, rules: Int): Trial {
        val relations = RelationSource.of(listOf(empty, extra))
        val input = RelationSource { relations.lookupRelation(it) ?: source.lookupRelation(it) }
        val request = Query(Kind.REACH, start = 0).getRequest()
        val text = buildString {
            appendLine(request.text)
            appendLine(".decl other(x: number)")
            appendLine("other(X) :- empty(X), unrelated(X).")
            appendLine(".decl separate(x: number)")
            repeat(rules) { appendLine("separate($it) :- !other($it).") }
        }
        return datalogTrial("growth-${extra.rows.size}-$rules", Request(text, request.output), input)
    }
    return listOf(trial(small, 1), trial(large, 1), trial(small, 64))
}

internal fun checkGrowth(results: Map<String, Summary>): Boolean {
    val base = results.getValue("growth-10000-1")
    val checks = results.map { (name, result) ->
        val time = result.median / base.median
        // The only relation of the fixed query is reach. Every distinct derived tuple is also an output row.
        val tuples = result.rows.toDouble() / base.rows
        println("trial=$name result=$result timeRatio=$time tupleRatio=$tuples")
        result.hash == base.hash && time <= 1.2 && tuples <= 1.2
    }
    return checks.all { it }
}
