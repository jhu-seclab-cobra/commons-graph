package edu.jhu.cobra.commons.graph.datalog

import java.lang.management.ManagementFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

// The two configurations differ by one doubling before reaching the byte limit.
internal class TextCapacityPerformanceTest : DatalogTest() {
    @Test
    fun `catCapacity`() {
        val budget = Budget(DatalogLimits(maxDerivedTuples = 31, maxSeconds = Int.MAX_VALUE))
        val outputs = listOf("result")
        val parsed = parse(program("limits/doubling"), outputs)
        val tables = parsed.check(outputs, empty, budget)
        val error = assertFailsWith<DatalogProgramException> {
            parsed.plan(outputs, tables, budget).evaluate()
        }
        assertEquals(2, error.line)
        val utf16 = "-XX:-CompactStrings" in ManagementFactory.getRuntimeMXBean().inputArguments
        assertEquals(if (utf16) 30L else 31L, budget.derived)
    }
}
