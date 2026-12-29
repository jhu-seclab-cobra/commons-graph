package edu.jhu.cobra.commons.graph.datalog

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class StratumTest : DatalogTest() {
    @Test
    fun `unrelated stratum consumes no derived tuple budget`() {
        val result = evaluateDatalog(
            program("strata/unrelated"), listOf("result"), empty, DatalogLimits(maxDerivedTuples = 1),
        )
        assertEquals(listOf(listOf(7L)), result.single().tuples)
    }

    @Test
    fun `unrelated negative recursion still fails validation`() {
        val error = assertFailsWith<DatalogProgramException> { evaluateTuples(program("strata/negative")) }
        assertEquals(3, error.line)
    }

    @Test
    fun `recursive aggregate fails at its rule`() {
        val error = assertFailsWith<DatalogProgramException> { evaluateTuples(program("strata/recursiveAggregate")) }
        assertEquals(4, error.line)
    }

    @Test
    fun `shared aggregate inputs allow different local names and a filter`() {
        assertEquals(listOf(listOf(2L, 7L, 2L, 5L)), evaluateTuples(program("strata/shared")))
    }

    @Test
    fun `repeated local variable restricts the group independently of wildcards`() {
        assertEquals(listOf(listOf(2L, 1L, 3L)), evaluateTuples(program("strata/repeated")))
    }

    @Test
    fun `a rejected group does not report overflow of a later sum`() {
        assertEquals(emptyList(), evaluateTuples(program("strata/filtered")))
    }

    @Test
    fun `a local text variable does not affect a subsequent numeric binding`() {
        assertEquals(listOf(listOf(2L)), evaluateTuples(program("strata/local")))
    }

    @Test
    fun `a dense group outside the index range has empty count and sum`() {
        val columns = listOf(Column("k", ColumnType.NUMBER), Column("v", ColumnType.NUMBER))
        val data = Relation("data", columns, listOf(listOf(1L, 10L), listOf(1L, -3L)))
        val actual = evaluateTuples(program("strata/emptyGroups"), RelationSource.of(listOf(data)))
        assertEquals(listOf(listOf(0L, 0L, 0L), listOf(1L, 2L, 7L), listOf(3L, 0L, 0L)), actual)
    }

    @Test
    fun `out of range joins and aggregates do no work proportional to input size`() {
        val columns = listOf(Column("k", ColumnType.NUMBER), Column("v", ColumnType.NUMBER))
        fun input(size: Int): Relation = Relation("data", columns, List(size) { listOf(1L, it.toLong()) })
        val small = measure("outside", input(1))
        assertEquals(listOf(listOf(0L, 0L)), small.first)
        assertEquals(small, measure("outside", input(4_096)))
    }

    @Test
    fun `repeated requests reuse the keyed and unrestricted scans`() {
        val columns = listOf(Column("k", ColumnType.SYMBOL), Column("v", ColumnType.NUMBER))
        val data = Relation("data", columns, List(4_096) { listOf("key", it.toLong()) })
        fun requests(size: Int): Relation = Relation("requests", columns, List(size) { listOf("key", it.toLong()) })
        val once = measure("reuse", data, requests(1))
        assertEquals(listOf(listOf(4_096L, 8_386_560L, 4_095L)), once.first)
        assertEquals(once, measure("reuse", data, requests(8)))
    }

    @Test
    fun `a dense scan visits only requested groups once for count and sum`() {
        val columns = listOf(Column("k", ColumnType.NUMBER), Column("v", ColumnType.NUMBER))
        val data = Relation("data", columns, List(4_096) { listOf(1L, it.toLong()) } + listOf(listOf(257L, 9L)))
        fun requests(vararg keys: Long): Relation =
            Relation("requests", columns, keys.mapIndexed { index, key -> listOf(key, index.toLong()) })

        val small = measure("reuse", data, requests(257))
        val both = measure("reuse", data, requests(1, 257))
        assertEquals(listOf(listOf(1L, 9L, 4_095L), listOf(4_096L, 8_386_560L, 4_095L)), both.first)
        // The additional group contributes exactly four intervals of 1,024 visits, shared by both aggregates.
        assertEquals(4, both.second - small.second)
        assertEquals(both, measure("reuse", data, requests(1, 257, 1, 257)))
    }

    @Test
    fun `a cached empty group differs from a colliding key with a repeated local variable`() {
        val columns = listOf(Column("k", ColumnType.SYMBOL), Column("v", ColumnType.NUMBER))
        val requests = Relation("requests", columns, listOf(listOf("BB", 1L), listOf("Aa", 2L), listOf("BB", 3L)))
        val data = Relation(
            "data", columns + Column("w", ColumnType.NUMBER),
            listOf(listOf("Aa", 3L, 3L), listOf("BB", 4L, 5L), listOf("Aa", 5L, 5L)),
        )
        val source = RelationSource.of(listOf(requests, data))
        val actual = evaluateTuples(program("strata/collision"), source)
        assertEquals(listOf(listOf("Aa", 2L, 8L), listOf("BB", 0L, 0L)), actual)
    }

    // Each additional 1,024 candidate visits forces a clock check, independent of host speed.
    private fun measure(name: String, vararg inputs: Relation): Pair<List<Tuple>, Int> {
        var checks = 0
        val budget = Budget(DatalogLimits()) { checks++.toLong() }
        val outputs = listOf("result")
        val parsed = parse(program("strata/$name"), outputs)
        val tables = parsed.check(outputs, RelationSource.of(inputs.toList()), budget)
        val result = parsed.plan(outputs, tables, budget).evaluate().single()
        return result.tuples to checks
    }

    @Test
    fun `missingCollisionReadsNoTuples`() {
        val columns = listOf(Column("k", ColumnType.SYMBOL), Column("v", ColumnType.NUMBER))
        val data = Relation("data", columns, List(4_096) { listOf("BB", it.toLong()) })
        fun requests(size: Int): Relation = Relation("requests", columns, List(size) { listOf("Aa", it.toLong()) })
        val once = measure("missingKey", data, requests(1))
        assertEquals(listOf(listOf(0L)), once.first)
        assertEquals(once, measure("missingKey", data, requests(8)))
    }

    @Test
    fun `outsideSparseAndMixedKeys`() {
        val columns = listOf(Column("k", ColumnType.NUMBER), Column("v", ColumnType.NUMBER))
        fun probe(size: Int, mixed: Boolean): Pair<List<Tuple>, Int> {
            val schema = if (mixed) columns + Column("s", ColumnType.SYMBOL) else columns
            val tuples = List(size) { i ->
                val tuple = listOf(3L * i + 1L, i.toLong())
                if (mixed) tuple + "key" else tuple
            }
            val query = if (mixed) "outsideMixed" else "outside"
            return measure(query, Relation("data", schema, tuples))
        }
        for (mixed in listOf(false, true)) {
            val once = probe(2, mixed)
            assertEquals(listOf(listOf(0L, 0L)), once.first)
            assertEquals(once, probe(4_096, mixed))
        }
    }

    @Test
    fun `oneGroupDirectory`() {
        fun allocation(size: Int): Long {
            val columns = listOf(Column("k", ColumnType.SYMBOL), Column("v", ColumnType.NUMBER))
            val data = Relation("data", columns, List(size) { listOf(if (it == 0) "a" else "b", it.toLong()) })
            val outputs = listOf("result")
            val parsed = parse(program("strata/singleKey"), outputs)
            val budget = Budget(DatalogLimits())
            val tables = parsed.check(outputs, RelationSource { data }, budget)
            val first = parsed.plan(outputs, tables, budget)
            val result = DerivedTable(tables.getValue("result").columns, budget)
            val second = parsed.plan(outputs, tables + ("result" to result), budget)
            // The first plan builds the shared index. Only the second plan's group storage is new.
            first.evaluate()
            return allocatedBytes { assertEquals(listOf(listOf(1L)), second.evaluate().single().tuples) }
        }
        allocation(256)
        val small = allocation(256)
        val large = allocation(262_144)
        kotlin.test.assertTrue(large <= small + 1_024, "one page allocated $small then $large bytes")
    }

    @Test
    fun `deltaBeforeTrailingFilter`() {
        fun run(size: Int): Pair<List<Tuple>, Int> {
            val data = Relation("data", listOf(Column("n", ColumnType.NUMBER)), List(size) { listOf(it.toLong()) })
            return measure("trailingFilter", data)
        }
        val small = run(16)
        val large = run(8_192)
        assertEquals(listOf(listOf(0L), listOf(1L), listOf(2L)), small.first)
        assertEquals(small.first, large.first)
        // Building the index visits each tuple once. Later rounds probe only the delta's key.
        kotlin.test.assertTrue(large.second - small.second <= 8, "small $small, large $large")
    }

    @Test
    fun `emptyBeforePair`() {
        val size = 2_048
        val input = Relation("a", listOf(Column("x", ColumnType.NUMBER)), List(size) { listOf(it.toLong()) })
        val emptyTable = Relation("e", emptyList(), emptyList())
        val (result, visits) = recursiveReads("emptyBeforePair", input, emptyTable)
        assertEquals(input.tuples, result)
        // Each of two positions reads its delta and probes e. No pair of result tuples is visited.
        assertEquals(2L * size, visits)
    }

    @Test
    fun `deltaKey`() {
        val (result, visits) = recursiveReads("deltaKey")
        assertEquals((0L..4_096L).map { listOf(it) }, result)
        // Three delta reads and one visible match per round. No old tuple matches the new X.
        assertEquals(4L * result.size, visits)
    }

    private fun recursiveReads(name: String, vararg inputs: Relation): Pair<List<Tuple>, Long> {
        val outputs = listOf("result")
        val budget = Budget(DatalogLimits())
        val parsed = parse(program("strata/$name"), outputs)
        val tables = parsed.check(outputs, RelationSource.of(inputs.toList()), budget)
        val result = parsed.plan(outputs, tables, budget).evaluate().single()
        return result.tuples to tables.getValue("result").scannedTuples
    }

    @Test
    fun `localScopesGrowLinearly`() {
        fun allocation(size: Int, output: String): Long {
            val body = List(size) { "A$it = count : { data() }, !data()" }.joinToString()
            val outputs = listOf(output)
            val text = ".decl other() other(). .decl result() result() :- $body."
            val program = parse(text, outputs)
            val source = RelationSource { Relation(it, emptyList(), emptyList()) }
            val budget = Budget(DatalogLimits())
            return allocatedBytes {
                val tables = program.check(outputs, source, budget)
                program.plan(outputs, tables, budget)
            }
        }
        for (output in listOf("other", "result")) {
            allocation(16, output)
            val small = allocation(128, output)
            val large = allocation(512, output)
            kotlin.test.assertTrue(large <= 6 * small, "$output allocation grew from $small to $large bytes")
        }
    }

    @Test
    fun `indirectNegativeCycle`() {
        assertEquals(4, assertFailsWith<DatalogProgramException> { evaluateTuples(program("strata/indirect")) }.line)
    }

    @Test
    fun `negationReadsCompletedRecursion`() {
        val data = Relation("data", listOf(Column("x", ColumnType.NUMBER)), listOf(listOf(1L), listOf(2L)))
        assertEquals(listOf(listOf(2L)), evaluateTuples(program("strata/completed"), RelationSource.of(listOf(data))))
    }

    @Test
    fun `aggregatesReadCompletedRecursionAcrossRounds`() {
        assertEquals(listOf(listOf(0L), listOf(1L), listOf(2L)), evaluateTuples(program("strata/rounds")))
    }

    @Test
    fun `recursiveIndexGrows`() {
        assertEquals((0L..32L).map { listOf(it) }, evaluateTuples(program("strata/growing")))
        assertEquals(listOf(0L, 1L, 16L, 32L).map { listOf(it) }, evaluateTuples(program("strata/nextRound")))
    }

    @Test
    fun `leadingDeltaPreservesSharedVariable`() {
        val expected = listOf(listOf(0L, 1L), listOf(0L, 2L), listOf(1L, 2L), listOf(3L, 4L))
        assertEquals(expected, evaluateTuples(program("strata/pinned")))
    }

    @Test
    fun `aggregatesUseDistinctTuples`() {
        val columns = listOf(Column("k", ColumnType.NUMBER), Column("v", ColumnType.NUMBER))
        val data = Relation("data", columns, listOf(listOf(1L, 2L), listOf(1L, 2L), listOf(1L, 5L)))
        val actual = evaluateTuples(program("strata/duplicates"), RelationSource.of(listOf(data)))
        assertEquals(listOf(listOf(2L, 7L, 2L, 5L)), actual)
    }

    @Test
    fun `constantOperandsAndBoundTargets`() {
        val columns = listOf(Column("v", ColumnType.NUMBER))
        val data = Relation("data", columns, listOf(listOf(5L), listOf(6L)))
        val candidates = Relation("candidates", columns, listOf(listOf(1L), listOf(2L)))
        val actual = evaluateTuples(program("strata/constants"), RelationSource.of(listOf(data, candidates)))
        assertEquals(listOf(listOf(2L, -6L, 4L, 5L)), actual)
    }

    @Test
    fun `differentConstantsShareIndex`() {
        val columns = listOf(Column("k", ColumnType.NUMBER), Column("v", ColumnType.NUMBER))
        val data = Relation("data", columns, listOf(listOf(1L, 0L), listOf(2L, 0L), listOf(2L, 1L)))
        val actual = evaluateTuples(program("strata/differentKeys"), RelationSource.of(listOf(data)))
        assertEquals(listOf(listOf(1L, 1L), listOf(2L, 2L)), actual)
    }

    @Test
    fun `denseCompositeKeysUseEveryColumn`() {
        val columns = listOf("a", "b", "c", "v").map { Column(it, ColumnType.NUMBER) }
        val tuples = List(8) { n ->
            listOf(-2L + n / 4, 5L + (n / 2) % 2, Long.MIN_VALUE + n % 2, n.toLong())
        }
        val source = RelationSource.of(listOf(Relation("data", columns, tuples)))
        for (tuple in tuples) {
            val key = tuple.dropLast(1).joinToString()
            val text = ".decl result(x:number) result(S) :- S=sum V:{data($key,V)}."
            assertEquals(listOf(listOf(tuple.last())), evaluateTuples(text, source))
        }
    }
}
