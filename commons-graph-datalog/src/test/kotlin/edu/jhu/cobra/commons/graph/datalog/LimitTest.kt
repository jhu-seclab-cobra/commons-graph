package edu.jhu.cobra.commons.graph.datalog

import java.util.concurrent.CountDownLatch
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.measureTime

internal class LimitTest : DatalogTest() {
    private val outputs = listOf("result")

    @Test
    fun `limits are positive including their defaults`() {
        assertEquals(DatalogLimits(maxDerivedTuples = 1_000_000, maxSeconds = 60), DatalogLimits())
        for (limit in listOf(-1, 0)) {
            assertFailsWith<IllegalArgumentException> { DatalogLimits(maxDerivedTuples = limit.toLong()) }
            assertFailsWith<IllegalArgumentException> { DatalogLimits(maxSeconds = limit) }
        }
    }

    @Test
    fun `two distinct facts pass exactly at the bound and a failed call leaves no state`() {
        val text = program("limits/facts")
        val exact = DatalogLimits(maxDerivedTuples = 2)
        val expected = listOf(listOf(1L), listOf(2L))
        assertEquals(expected, evaluateDatalog(text, outputs, empty, exact).single().tuples)
        val failure = assertFailsWith<DatalogLimitExceededException> {
            evaluateDatalog(text, outputs, empty, DatalogLimits(maxDerivedTuples = 1))
        }
        assertEquals("maxDerivedTuples", failure.limit)
        assertEquals(1L, failure.derivedTuples)
        assertEquals(expected, evaluateDatalog(text, outputs, empty, exact).single().tuples)
    }

    @Test
    fun `intermediate tuples count but supplied tuples do not`() {
        val data = Relation("data", listOf(Column("x", ColumnType.NUMBER)), listOf(listOf(1L), listOf(2L)))
        val source = RelationSource.of(listOf(data))
        val limits = DatalogLimits(maxDerivedTuples = 1)
        assertEquals(data, evaluateDatalog("", listOf("data"), source, limits).single())
        val error = assertFailsWith<DatalogLimitExceededException> {
            evaluateDatalog(program("limits/intermediate"), outputs, source, limits)
        }
        assertEquals(1L, error.derivedTuples)
    }

    @Test
    fun `unbounded arithmetic recursion yields control within two seconds`() {
        val text = program("limits/infinite")
        val limits = DatalogLimits(maxDerivedTuples = MAX_DERIVED_TUPLES, maxSeconds = 1)
        val elapsed = measureTime {
            val error = assertFailsWith<DatalogLimitExceededException> { evaluateDatalog(text, outputs, empty, limits) }
            assertEquals("maxSeconds", error.limit)
            assertEquals(1L, error.elapsedSeconds)
        }
        assertTrue(elapsed.inWholeMilliseconds < 2_000, "Elapsed $elapsed")
    }

    @Test
    fun `slow lookup prevents a second request`() {
        val calls = mutableListOf<String>()
        val source = RelationSource {
            calls.add(it)
            Thread.sleep(1_050)
            Relation(it, emptyList(), emptyList())
        }
        val failure = assertFailsWith<DatalogLimitExceededException> {
            evaluateDatalog("", listOf("first", "second"), source, DatalogLimits(maxSeconds = 1))
        }
        assertEquals("maxSeconds", failure.limit)
        assertEquals(listOf("first"), calls)
    }

    @Test
    fun `time expiring during output sorting fails before returning the supplied tuples`() {
        val data = Relation("result", listOf(Column("n", ColumnType.NUMBER)), listOf(listOf(2L), listOf(1L)))
        var now = 0L
        val budget = Budget(DatalogLimits(maxSeconds = 1)) { now }
        // Reading the schema for the reordered columns advances the clock only after comparisons.
        val schema = object : AbstractList<Column>() {
            override val size = data.columns.size
            override fun get(index: Int): Column {
                now = TimeUnit.SECONDS.toNanos(1)
                return data.columns[index]
            }
        }
        val table = Table(schema, data.tupleColumns, budget)
        val plan = Evaluation(emptyList(), listOf("result" to table), budget)
        val error = assertFailsWith<DatalogLimitExceededException> { plan.evaluate() }
        assertEquals("maxSeconds", error.limit)
        assertEquals(0L, error.derivedTuples)
    }

    @Test
    fun `an interrupt terminates recursive arithmetic on its calling thread`() {
        interrupt(program("limits/infinite"), empty)
    }

    @Test
    fun `an interrupt stops a single large join that produces no tuples`() {
        val data = Relation("data", listOf(Column("x", ColumnType.NUMBER)), List(50_000) { listOf(it.toLong()) })
        interrupt(program("limits/join"), RelationSource.of(listOf(data)))
    }

    private fun interrupt(text: String, source: RelationSource) {
        val started = CountDownLatch(1)
        val task = FutureTask {
            var running = false
            var checks = 0
            val budget = Budget(DatalogLimits(maxDerivedTuples = MAX_DERIVED_TUPLES)) {
                if (running && ++checks == 2) started.countDown()
                System.nanoTime()
            }
            val parsed = parse(text, outputs)
            val plan = parsed.plan(outputs, parsed.check(outputs, source, budget), budget)
            running = true
            assertFailsWith<InterruptedException> { plan.evaluate() }
        }
        val worker = thread(isDaemon = true) { task.run() }
        try {
            assertTrue(started.await(5, TimeUnit.SECONDS))
            worker.interrupt()
            assertEquals(InterruptedException::class, task.get(2, TimeUnit.SECONDS)::class)
        } finally {
            worker.interrupt()
            worker.join(2_000)
        }
    }

    @Test
    fun `tupleCapacity`() {
        val maximum = 536_870_912L
        for (limit in listOf(maximum - 1, maximum)) assertEquals(limit, DatalogLimits(limit).maxDerivedTuples)
        assertFailsWith<IllegalArgumentException> { DatalogLimits(maximum + 1) }
    }

    @Test
    fun `duplicateAtCapacity`() {
        val limits = DatalogLimits(maxDerivedTuples = 16)
        val facts = (0..<16).joinToString(" ") { "result($it)." }
        val text = ".decl result(n:number) $facts result(0)."
        assertEquals(16, evaluateDatalog(text, outputs, empty, limits).single().tuples.size)
        val error = assertFailsWith<DatalogLimitExceededException> {
            evaluateDatalog(program("limits/infinite"), outputs, empty, limits)
        }
        assertEquals("maxDerivedTuples", error.limit)
        assertEquals(16L, error.derivedTuples)
    }

    @Test
    fun `admissionPrecedesGrowth`() {
        val budget = Budget(DatalogLimits(maxDerivedTuples = 16))
        val table = DerivedTable(listOf(Column("x", ColumnType.NUMBER)), budget)
        val values = Values(1)
        val head = intArrayOf(0)
        repeat(16) {
            values.set(0, it.toLong())
            table.derive(values, head)
        }
        table.derive(values, head)
        values.set(0, 16L)
        assertFailsWith<DatalogLimitExceededException> { table.derive(values, head) }
        assertEquals(16, table.tuples.size)
    }

    @Test
    fun `linearRecursivePlan`() {
        fun text(size: Int): String = ".decl result() result() :- ${List(size) { "result()" }.joinToString()}."
        fun allocation(size: Int): Long {
            val parsed = parse(text(size), outputs)
            val budget = Budget(DatalogLimits())
            val tables = parsed.check(outputs, empty, budget)
            return allocatedBytes { parsed.plan(outputs, tables, budget) }
        }
        allocation(16)
        val small = allocation(64)
        val large = allocation(256)
        assertTrue(large <= 6 * small, "64 atoms allocated $small bytes, 256 allocated $large")
        assertEquals(emptyList(), evaluateTuples(text(16_384)))
    }

    @Test
    fun `linearAggregatePlan`() {
        fun allocation(pairs: Int): Long {
            val name = "r".repeat(4 * pairs)
            val arguments = (1..pairs).joinToString { "X$it,X$it" }
            val text = ".decl result(n:number) result(N) :- result(_), N=count:{$name($arguments)}."
            val schema = List(2 * pairs) { Column("v$it", ColumnType.NUMBER) }
            val input = Relation(name, schema, emptyList())
            val parsed = parse(text, outputs)
            val budget = Budget(DatalogLimits())
            val tables = parsed.check(outputs, RelationSource { input }, budget)
            return allocatedBytes {
                assertEquals(emptyList(), parsed.plan(outputs, tables, budget).evaluate().single().tuples)
            }
        }
        allocation(32)
        val small = allocation(256)
        val large = allocation(1_024)
        assertTrue(large <= 6 * small, "256 pairs allocated $small bytes, 1024 allocated $large")
        allocation(65_536)
    }

    @Test
    fun `planningChecksDeadline`() {
        val body = List(1_025) { "data()" }.joinToString()
        val wildcards = List(16_384) { "_" }.joinToString()
        val columns = List(16_384) { Column("v$it", ColumnType.NUMBER) }
        for ((atoms, schema) in listOf(body to emptyList(), "data($wildcards)" to columns)) {
            val parsed = parse(".decl result() result() :- $atoms.", outputs)
            var expired = false
            val budget = Budget(DatalogLimits(maxSeconds = 1)) { if (expired) 1_000_000_000L else 0L }
            val tables = parsed.check(outputs, RelationSource { Relation(it, schema, emptyList()) }, budget)
            expired = true
            val error = assertFailsWith<DatalogLimitExceededException> { parsed.plan(outputs, tables, budget) }
            assertEquals("maxSeconds", error.limit)
        }
    }

    @Test
    fun `emptyProbesCheckDeadline`() {
        val body = List(1_025) { "!data(0)" }.joinToString()
        val parsed = parse(".decl result(x:number) result(1) :- $body.", outputs)
        var checks = 0
        var running = false
        val budget = Budget(DatalogLimits(maxSeconds = 1)) {
            if (running && ++checks > 1) 1_000_000_000L else 0L
        }
        val data = Relation("data", listOf(Column("x", ColumnType.NUMBER)), listOf(listOf(1L)))
        val tables = parsed.check(outputs, RelationSource { data }, budget)
        val plan = parsed.plan(outputs, tables, budget)
        running = true
        val error = assertFailsWith<DatalogLimitExceededException> { plan.evaluate() }
        assertEquals(0L, error.derivedTuples)
    }

    @Test
    fun `parseTimeCountsTowardDeadline`() {
        var now = 0L
        val facts = program("limits/facts")
        val firstFact = facts.indexOf("result(2)")
        val text = object : CharSequence by facts {
            override fun get(index: Int): Char {
                if (index == firstFact) now = TimeUnit.SECONDS.toNanos(1)
                return facts[index]
            }
        }
        val error = assertFailsWith<DatalogLimitExceededException> {
            evaluateDatalog(text, outputs, empty, DatalogLimits(maxSeconds = 1)) { now }
        }
        assertEquals("maxSeconds", error.limit)
        assertEquals(0L, error.derivedTuples)
    }

    @Test
    fun `deadlineDuringSort`() {
        val columns = listOf(Column("x", ColumnType.NUMBER))
        val data = Relation("result", columns, List(4_096) { listOf(-it.toLong()) })
        var now = 0L
        val budget = Budget(DatalogLimits(maxSeconds = 1)) { now }
        val table = Table(columns, data.tupleColumns, budget)
        now = TimeUnit.SECONDS.toNanos(1)
        val error = assertFailsWith<DatalogLimitExceededException> { table.toRelation("result") }
        assertEquals("maxSeconds", error.limit)
        assertEquals(0L, error.derivedTuples)
    }

    @Test
    fun `emptyProbesCheckInterrupt`() {
        val body = List(1_025) { "!data(0)" }.joinToString()
        val parsed = parse(".decl result(x:number) result(1) :- $body.", outputs)
        var running = false
        var checks = 0
        val budget = Budget(DatalogLimits()) {
            if (running && ++checks == 2) Thread.currentThread().interrupt()
            0L
        }
        val data = Relation("data", listOf(Column("x", ColumnType.NUMBER)), listOf(listOf(1L)))
        val tables = parsed.check(outputs, RelationSource { data }, budget)
        val plan = parsed.plan(outputs, tables, budget)
        running = true
        assertFailsWith<InterruptedException> { plan.evaluate() }
        assertEquals(0L, budget.derived)
    }

    @Test
    fun `planningChecksInterruptInHead`() {
        val expression = List(1_025) { "1" }.joinToString("+")
        val parsed = parse(".decl result(x:number) result($expression).", outputs)
        val budget = Budget(DatalogLimits())
        val tables = parsed.check(outputs, empty, budget)
        Thread.currentThread().interrupt()
        try {
            assertFailsWith<InterruptedException> { parsed.plan(outputs, tables, budget) }
        } finally {
            Thread.interrupted()
        }
    }
}
