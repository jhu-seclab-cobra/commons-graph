/*
 * Tests of the thread-scoped value (design-thread-scoped-value.md).
 *
 * - `outside an action the value is the outside value` -- default, also on another thread inside an action
 * - `a nested action restores the enclosing value` -- inner then outer then outside
 * - `a null value inherits the enclosing value` -- the action runs directly
 * - `a throwing action restores the enclosing value` -- finally
 */
package edu.jhu.cobra.commons.graph

import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class ThreadScopedValueTest {
    private val scope = ThreadScopedValue("outside")

    @Test
    fun `outside an action the value is the outside value`() {
        assertEquals("outside", scope.current)
        var seenByOtherThread = ""
        scope.within("inside") {
            thread { seenByOtherThread = scope.current }.join()
        }
        assertEquals("outside", seenByOtherThread)
    }

    @Test
    fun `a nested action restores the enclosing value`() {
        val seen = mutableListOf<String>()
        val result =
            scope.within("outer") {
                scope.within("inner") { seen += scope.current }
                seen += scope.current
                42
            }
        seen += scope.current
        assertEquals(listOf("inner", "outer", "outside"), seen)
        assertEquals(42, result)
    }

    @Test
    fun `a null value inherits the enclosing value`() {
        assertEquals("outer", scope.within("outer") { scope.within(null) { scope.current } })
        assertEquals("outside", scope.within(null) { scope.current })
    }

    @Test
    fun `a throwing action restores the enclosing value`() {
        scope.within("outer") {
            assertFailsWith<IllegalStateException> { scope.within("inner") { error("fails") } }
            assertEquals("outer", scope.current)
        }
        assertEquals("outside", scope.current)
    }
}
