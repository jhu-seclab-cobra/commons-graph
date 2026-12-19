/*
 * Tests of LabelChainIndex (design-label-chain-index.md).
 *
 * - `a value under the label itself is found`
 * - `a value under an ancestor of the chain is found`
 * - `the nearest label wins over a farther one`
 * - `no value on the chain gives null` -- another key, another label, and a parent under another parent key
 * - `getOrPut records once and returns the recorded value`
 * - `clear removes the values and the index reports its emptiness`
 */
package edu.jhu.cobra.commons.graph.poset

import edu.jhu.cobra.commons.graph.storage.NativeStorageImpl
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

internal class LabelChainIndexTest {
    private val top = Label("top")
    private val middle = Label("middle")
    private val bottom = Label("bottom")
    private val poset =
        PosetDftImpl(NativeStorageImpl()).apply {
            setParents(middle, mapOf("fork" to top))
            setParents(bottom, mapOf("fork" to middle))
        }
    private val index = LabelChainIndex<String, MutableSet<Int>>(poset, "fork")

    @Test
    fun `a value under the label itself is found`() {
        val values = index.getOrPut("k", bottom, ::LinkedHashSet)

        assertSame(values, index.nearest("k", bottom))
    }

    @Test
    fun `a value under an ancestor of the chain is found`() {
        val values = index.getOrPut("k", top, ::LinkedHashSet)

        assertSame(values, index.nearest("k", bottom))
    }

    @Test
    fun `the nearest label wins over a farther one`() {
        index.getOrPut("k", top, ::LinkedHashSet).add(1)
        val near = index.getOrPut("k", middle, ::LinkedHashSet).also { it.add(2) }

        assertSame(near, index.nearest("k", bottom))
    }

    @Test
    fun `no value on the chain gives null`() {
        index.getOrPut("k", bottom, ::LinkedHashSet)
        val other = Label("other")
        poset.setParents(other, mapOf("caller" to bottom))

        assertNull(index.nearest("other key", bottom))
        assertNull(index.nearest("k", middle))
        assertNull(index.nearest("k", other))
    }

    @Test
    fun `getOrPut records once and returns the recorded value`() {
        var calls = 0
        val first = index.getOrPut("k", top) { linkedSetOf<Int>().also { calls++ } }
        val second = index.getOrPut("k", top) { linkedSetOf<Int>().also { calls++ } }

        assertSame(first, second)
        assertEquals(1, calls)
    }

    @Test
    fun `clear removes the values and the index reports its emptiness`() {
        assertTrue(index.isEmpty())
        index.getOrPut("k", top, ::LinkedHashSet)
        assertEquals(false, index.isEmpty())

        index.clear()

        assertTrue(index.isEmpty())
        assertNull(index.nearest("k", top))
    }
}
