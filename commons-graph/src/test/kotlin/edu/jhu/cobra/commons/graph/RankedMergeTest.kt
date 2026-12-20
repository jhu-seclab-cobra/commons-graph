/*
 * Property merge by rank.
 * - `higher write raises the base` checks a strict increase.
 * - `lower write keeps the base` checks a strict decrease.
 * - `absent write keeps a present base` checks deletion.
 * - `all absent stays absent` checks the empty result.
 * - `ties keep the first object` checks base and writer precedence.
 * - `two writers give the same maximum in either order` checks order independence.
 * - `a moved base accepts a repeated write` checks a stale before-image.
 * - `invalid before fails even without a write` checks validation of a discarded image.
 * - `invalid after fails with the decoder error` checks validation of a candidate.
 * - `each image is decoded once` checks the order and number of reads including absence.
 */
package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.StrVal
import edu.jhu.cobra.commons.value.intVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame

internal class RankedMergeTest {
    private val low = StrVal("a")
    private val high = StrVal("b")
    private val law = rankedMergeLaw(::rank, naturalOrder())

    private fun rank(value: IValue?): String =
        if (value == null) "z" else checkNotNull((value as? StrVal)?.core)

    @Test
    fun `higher write raises the base`() {
        assertSame(high, law.merge(low, listOf(PropertyChange(low, high))))
    }

    @Test
    fun `lower write keeps the base`() {
        assertSame(high, law.merge(high, listOf(PropertyChange(high, low))))
    }

    @Test
    fun `absent write keeps a present base`() {
        assertSame(low, law.merge(low, listOf(PropertyChange(low, null))))
    }

    @Test
    fun `all absent stays absent`() {
        assertNull(law.merge(base = null, changes = listOf(PropertyChange(null, null))))
    }

    @Test
    fun `ties keep the first object`() {
        val changes = listOf(PropertyChange(null, low), PropertyChange(null, StrVal("a")))
        val base = StrVal("a")
        assertSame(base, law.merge(base, changes))
        assertSame(low, law.merge(base = null, changes = changes))
    }

    @Test
    fun `two writers give the same maximum in either order`() {
        val changes = listOf(PropertyChange(null, high), PropertyChange(null, low))
        assertSame(high, law.merge(base = null, changes = changes))
        assertSame(high, law.merge(base = null, changes = changes.reversed()))
    }

    @Test
    fun `a moved base accepts a repeated write`() {
        val change = PropertyChange(high, high)
        assertSame(high, law.merge(low, listOf(change, change)))
    }

    @Test
    fun `invalid before fails even without a write`() {
        assertFailsWith<IllegalStateException> { law.merge(high, listOf(PropertyChange(1.intVal, null))) }
    }

    @Test
    fun `invalid after fails with the decoder error`() {
        assertFailsWith<IllegalStateException> { law.merge(low, listOf(PropertyChange(low, 1.intVal))) }
    }

    @Test
    fun `each image is decoded once`() {
        val reads = mutableListOf<IValue?>()
        val counting = rankedMergeLaw({ value -> rank(value.also { reads.add(it) }) }, naturalOrder())
        counting.merge(low, listOf(PropertyChange(null, high), PropertyChange(high, null)))
        assertEquals(listOf<IValue?>(low, null, high, high, null), reads)
    }
}
