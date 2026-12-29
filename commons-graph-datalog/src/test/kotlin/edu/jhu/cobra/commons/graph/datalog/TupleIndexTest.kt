package edu.jhu.cobra.commons.graph.datalog

import kotlin.test.Test
import kotlin.test.assertEquals

internal class TupleIndexTest : DatalogTest() {
    private val outputs = listOf("result")

    @Test
    fun `absentPairsKeepOnlyTableKeys`() {
        val columns = listOf("x", "y").map { Column(it, ColumnType.SYMBOL) }
        val pairs = Relation("r", columns, ('a'..'p').map { listOf("a", it.toString()) })
        val parsed = parse(program("strata/absentPairs"), outputs)
        for (size in listOf(32, 8_192)) {
            val input = Relation("a", columns.take(1), List(size) { listOf(it.toString()) })
            val budget = Budget(DatalogLimits(maxSeconds = Int.MAX_VALUE))
            val tables = parsed.check(outputs, RelationSource.of(listOf(input, pairs)), budget)
            val plan = parsed.plan(outputs, tables, budget)
            val atom = parsed.rules.single().dependencies.last()
            val index = tables.getValue("r").getIndex(listOf(0, 1), atom)
            assertEquals(emptyList(), plan.evaluate().single().tuples)
            assertEquals(pairs.tuples.size, index.keyCount, "distinct pairs requested = ${size * size}")
            assertEquals(pairs.tuples.size, index.tupleVisits)
        }
    }

    @Test
    fun `extensionVisitsOnlyNewTuples`() {
        for (size in listOf(32, 512)) {
            val text = """
                .decl result(x:number)
                result(X) :- a(X).
                result(X+1) :- result(X), result(X), X < $size.
            """.trimIndent()
            val input = Relation("a", listOf(Column("x", ColumnType.NUMBER)), List(size) {
                listOf(if (it == 0) 0L else (size + it).toLong())
            })
            val parsed = parse(text, outputs)
            val tables = parsed.check(outputs, RelationSource { input }, Budget(DatalogLimits()))
            val output = tables.getValue("result") as DerivedTable
            val members = mapOf("result" to output)
            val seed = RulePlan(parsed.rules.first(), tables, output, members)
            val rule = parsed.rules.last()
            val recursive = RulePlan(rule, tables, output, members)
            val index = output.getIndex(listOf(0), rule.dependencies.last())
            seed.apply()
            for (round in 0..size) {
                output.advance()
                val before = index.tupleVisits
                recursive.applyDeltas()
                assertEquals(output.visible - output.previous, index.tupleVisits - before, "size $size, round $round")
            }
            assertEquals((0L..<2L * size).map { listOf(it) }, output.toRelation("result").tuples)
        }
    }
}
