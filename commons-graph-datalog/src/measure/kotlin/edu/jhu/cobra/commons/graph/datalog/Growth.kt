package edu.jhu.cobra.commons.graph.datalog

// Each separate rule would add a tuple if evaluated. Only reach contributes to the requested output.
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
        return Trial("growth-${extra.tuples.size}-$rules") { phases(text, request.output, input) }
    }
    return listOf(trial(small, 1), trial(large, 1), trial(small, 8), trial(small, 64))
}

private fun phases(text: String, output: String, input: RelationSource): Sample {
    val outputs = listOf(output)
    val budget = Budget(DatalogLimits())
    val start = System.nanoTime()
    val program = parse(text, outputs)
    val parsed = System.nanoTime()
    val tables = program.check(outputs, input, budget)
    val checked = System.nanoTime()
    val plan = program.plan(outputs, tables, budget)
    val planned = System.nanoTime()
    val tuples = plan.evaluate().single().tuples
    val elapsed = System.nanoTime() - planned
    val stages = mapOf("parse" to parsed - start, "check" to checked - parsed, "plan" to planned - checked)
    check(budget.derived == tuples.size.toLong())
    return Sample(elapsed, tuples.size, getResultHash(tuples), stages)
}

internal fun checkGrowth(results: Map<String, Summary>): Boolean {
    val base = results.getValue("growth-10000-1")
    val checks = results.filterKeys { it.startsWith("growth-") }.map { (name, result) ->
        val time = result.median / base.median
        // The query returns every tuple it derives for reach.
        val tuples = result.tupleCount.toDouble() / base.tupleCount
        println("trial=$name result=$result timeRatio=$time tupleRatio=$tuples")
        val rules = name.substringAfterLast('-').toInt()
        val linear = listOf("parse", "check", "plan").map { phase ->
            val perRule = results.getValue("$phase-$name").median / rules
            println("trial=$name phase=$phase microsPerRule=${perRule / 1_000.0}")
            perRule <= results.getValue("$phase-growth-10000-1").median || rules == 1
        }
        result.hash == base.hash && time <= 1.2 && tuples <= 1.2 && linear.all { it }
    }
    return checks.all { it }
}
