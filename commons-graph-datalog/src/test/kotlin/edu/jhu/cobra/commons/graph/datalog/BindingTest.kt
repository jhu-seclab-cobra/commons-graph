package edu.jhu.cobra.commons.graph.datalog

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class BindingTest {
    @Test
    fun `a missing slot reports the variable name as written`() {
        val binding = Binding(line = 1, budget = Budget(DatalogLimits()))
        val error = assertFailsWith<DatalogProgramException> {
            binding.requireSlot(Variable("itemId"), emptySet())
        }
        assertEquals("Unbound term itemId", error.message)
    }
}
