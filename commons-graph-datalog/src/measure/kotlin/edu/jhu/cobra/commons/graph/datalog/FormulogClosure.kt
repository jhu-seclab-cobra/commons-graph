package edu.jhu.cobra.commons.graph.datalog

import edu.harvard.seas.pl.formulog.ast.I32
import edu.harvard.seas.pl.formulog.eval.SemiNaiveEvaluation
import edu.harvard.seas.pl.formulog.parsing.Parser as FormulogParser
import edu.harvard.seas.pl.formulog.symbols.RelationSymbol
import edu.harvard.seas.pl.formulog.types.TypeChecker

private fun interface Closure {
    fun derive(): BooleanArray
}

private fun setup(rules: String): SemiNaiveEvaluation {
    val parsed = FormulogParser().parse(rules.reader())
    val typed = TypeChecker(parsed).typeCheck()
    return SemiNaiveEvaluation.setup(typed, 1, true)
}

private fun SemiNaiveEvaluation.getRelation(name: String): RelationSymbol =
    inputProgram.symbolManager.lookupSymbol(name) as RelationSymbol

private fun loadFormulog(graph: Workload, query: Query): Closure {
    val guard = if (query.kind.excludedPercent == 0) "" else ", !blocked(X), !blocked(Y)"
    val engine = setup(
        """
        @edb rel arc(i32, i32)
        @edb rel seed(i32)
        @edb rel blocked(i32)
        rel reach(i32)
        reach(Y) :- seed(X), arc(X, Y)$guard.
        reach(Y) :- reach(X), arc(X, Y)$guard.
        """.trimIndent(),
    )
    val symbols = Array(graph.nodes) { I32.make(it) }
    val db = engine.db
    db.add(engine.getRelation("seed"), arrayOf(symbols[query.start]))
    val arc = engine.getRelation("arc")
    val blocked = engine.getRelation("blocked")
    val excluded = graph.exclusions(query)
    for (node in excluded.indices) {
        if (excluded[node]) db.add(blocked, arrayOf(symbols[node]))
    }
    for (edge in graph.sources.indices) {
        if (graph.kinds[edge].toInt() != 0) continue
        db.add(arc, arrayOf(symbols[graph.sources[edge]], symbols[graph.targets[edge]]))
    }
    return Closure { engine.derive(graph.nodes) }
}

private fun SemiNaiveEvaluation.derive(nodes: Int): BooleanArray {
    this.run()
    val reach = BooleanArray(nodes)
    for (tuple in db.getAll(getRelation("reach"))) reach[(tuple.first() as I32).`val`] = true
    return reach
}

internal data class Answer(val source: Int, val kind: Int = -1, val count: Long = 0, val sum: Long = 0)

internal fun evaluateFormulog(graph: Workload, query: Query): List<Answer> {
    val reach = loadFormulog(graph, query).derive()
    val reached = reach.count { it }
    val groups = if (query.kind == Kind.GROUP) Groups(graph, reach) else null
    return groups?.toTuples() ?: ArrayList<Answer>(reached).apply {
        for (node in reach.indices) if (reach[node]) add(Answer(node))
    }
}

// Every column position denotes a distinct edge, including equal-valued parallel edges.
private class Groups(graph: Workload, reach: BooleanArray) {
    private val counts = IntArray(graph.nodes * KINDS)
    private val sums = LongArray(counts.size)
    private val selected = BooleanArray(counts.size)
    val size: Int

    init {
        for (edge in graph.sources.indices) {
            val source = graph.sources[edge]
            if (!reach[source]) continue
            val key = source * KINDS + graph.kinds[edge]
            counts[key]++
            sums[key] += graph.numbers[edge].toLong()
        }
        size = counts.count { it != 0 }
        for (key in counts.indices) selected[key] = counts[key] > 1
    }

    fun toTuples(): List<Answer> {
        val tuples = ArrayList<Answer>(size)
        for (key in counts.indices) {
            if (!selected[key]) continue
            tuples.add(Answer(key / KINDS, key % KINDS, counts[key].toLong(), sums[key]))
        }
        return tuples
    }
}
