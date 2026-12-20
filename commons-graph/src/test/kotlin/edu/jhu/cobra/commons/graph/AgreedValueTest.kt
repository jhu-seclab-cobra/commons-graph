package edu.jhu.cobra.commons.graph

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/*
 * Black-box tests for the agreed value of a projection (spec-agreed-value.md). The elements are texts and the
 * projection is the length.
 *
 * - `elements that give one value agree on it` -- agreement
 * - `elements that give two values agree on none` -- disagreement
 * - `an empty collection agrees on none` -- empty
 * - `the reading stops at the first disagreement` -- projection calls
 */
internal class AgreedValueTest {
    @Test
    fun `elements that give one value agree on it`() {
        assertEquals(2, listOf("ab", "cd", "ab").agreedValue { it.length })
    }

    @Test
    fun `elements that give two values agree on none`() {
        assertNull(listOf("ab", "c", "ab").agreedValue { it.length })
    }

    @Test
    fun `an empty collection agrees on none`() {
        assertNull(emptyList<String>().agreedValue { it.length })
    }

    @Test
    fun `the reading stops at the first disagreement`() {
        val read = mutableListOf<String>()
        assertNull(
            listOf("ab", "c", "ab", "ab").agreedValue {
                read += it
                it.length
            },
        )
        assertEquals(listOf("ab", "c"), read)
    }
}
