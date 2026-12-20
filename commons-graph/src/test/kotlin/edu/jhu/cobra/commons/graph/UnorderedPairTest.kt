package edu.jhu.cobra.commons.graph

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals

/*
 * Black-box tests for the unordered pair (spec-unordered-pair.md). The values are texts.
 *
 * - `a pair equals the pair of the same values in the other order` -- equality
 * - `a pair hashes the same in either order` -- order-free hash
 * - `a pair of equal values is refused` -- distinct values
 * - `the hash of a fixed pair is the sum plus the product of the two element hashes` -- hash value
 * - `a pair that holds the pair of a data class hashes as the data class formula` -- composition
 * - `a pair gives its values in the order of construction` -- accessors
 */
internal class UnorderedPairTest {
    private data class Tagged(
        val pair: UnorderedPair<String>,
        val tag: Int?,
    )

    @Test
    fun `a pair equals the pair of the same values in the other order`() {
        assertEquals(UnorderedPair("a", "b"), UnorderedPair("b", "a"))
        assertNotEquals(UnorderedPair("a", "b"), UnorderedPair("a", "c"))
    }

    @Test
    fun `a pair hashes the same in either order`() {
        assertEquals(UnorderedPair("a", "b").hashCode(), UnorderedPair("b", "a").hashCode())
    }

    @Test
    fun `a pair of equal values is refused`() {
        assertFailsWith<IllegalArgumentException> { UnorderedPair("a", "a") }
    }

    @Test
    fun `the hash of a fixed pair is the sum plus the product of the two element hashes`() {
        val first = "a".hashCode()
        val second = "b".hashCode()
        assertEquals(97 + 98 + 97 * 98, first + second + first * second)
        assertEquals(97 + 98 + 97 * 98, UnorderedPair("a", "b").hashCode())
        assertEquals(97 + 98 + 97 * 98, UnorderedPair("b", "a").hashCode())
        assertNotEquals(UnorderedPair("a", "d").hashCode(), UnorderedPair("b", "c").hashCode())
    }

    @Test
    fun `a pair that holds the pair of a data class hashes as the data class formula`() {
        val pair = UnorderedPair("a", "b")
        val sum = 97 + 98 + 97 * 98
        assertEquals(sum * 31 + 7, Tagged(pair, 7).hashCode())
        assertEquals(sum * 31, Tagged(UnorderedPair("b", "a"), null).hashCode())
    }

    @Test
    fun `a pair gives its values in the order of construction`() {
        val pair = UnorderedPair("b", "a")
        assertEquals("b", pair.first)
        assertEquals("a", pair.second)
        assertEquals(listOf("b", "a"), pair.members.toList())
    }
}
