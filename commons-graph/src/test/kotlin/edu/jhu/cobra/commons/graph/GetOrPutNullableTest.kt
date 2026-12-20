package edu.jhu.cobra.commons.graph

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/*
 * Black-box tests for the null-keeping map read (spec-nullable-get-or-put.md).
 *
 * - `a null result is computed once per key` -- null kept
 * - `a value is computed once per key` -- value kept
 */
internal class GetOrPutNullableTest {
    private var calls = 0

    private fun computed(result: Int?): Int? {
        calls++
        return result
    }

    @Test
    fun `a null result is computed once per key`() {
        val cache = HashMap<String, Int?>()
        assertNull(cache.getOrPutNullable("a") { computed(null) })
        assertNull(cache.getOrPutNullable("a") { computed(null) })
        assertEquals(1, calls)
        assertEquals(mapOf<String, Int?>("a" to null), cache)
    }

    @Test
    fun `a value is computed once per key`() {
        val cache = HashMap<String, Int?>()
        assertEquals(7, cache.getOrPutNullable("a") { computed(7) })
        assertEquals(7, cache.getOrPutNullable("a") { computed(8) })
        assertEquals(8, cache.getOrPutNullable("b") { computed(8) })
        assertEquals(2, calls)
    }
}
