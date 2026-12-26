package edu.jhu.cobra.commons.graph.datalog

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

// The large-heap test task can retain all 31 representable strings at the same time.
internal class TextCapacityPerformanceTest : DatalogTest() {
    @Test
    fun `catCapacity`() {
        val error = assertFailsWith<DatalogProgramException> {
            evaluateDatalog(
                program("limits/doubling"), listOf("result"), empty,
                DatalogLimits(maxDerivedTuples = 31, maxSeconds = Int.MAX_VALUE),
            )
        }
        assertEquals(2, error.line)
    }
}
