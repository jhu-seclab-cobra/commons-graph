/*
 * Tests of the open regions (design-layer-precedence.md).
 *
 * - `a region of an inherited label covers a key inside it` -- a key with one member outside, or none, is not covered
 * - `a region of the read label is visible without reading the ancestors` -- the ancestor function is not called
 * - `no open region gives no test and reads no ancestors` -- null result, no ancestor call
 * - `the ancestors are read once for several regions` -- one call, regions of other labels do not count
 * - `a closed region no longer covers a key` -- close, and a region of a label not inherited
 */
package edu.jhu.cobra.commons.graph.poset

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal class OpenRegionsTest {
    private val read = Label("read")
    private val parent = Label("parent")
    private val other = Label("other")

    private var ancestorReads = 0
    private val ancestors = { label: Label ->
        ancestorReads++
        if (label == read) sequenceOf(parent) else emptySequence()
    }
    private val members = { key: List<String> -> key }

    @Test
    fun `a region of an inherited label covers a key inside it`() {
        val regions = OpenRegions<String, String>()
        regions.open("h", parent, setOf("a", "b"))
        val covers = assertNotNull(regions.coverageFor(read, ancestors, members))
        assertTrue(covers(listOf("a", "b")))
        assertFalse(covers(listOf("a", "c")))
        assertFalse(covers(emptyList()))
    }

    @Test
    fun `a region of the read label is visible without reading the ancestors`() {
        val regions = OpenRegions<String, String>()
        regions.open("h", read, setOf("a"))
        assertTrue(assertNotNull(regions.coverageFor(read, ancestors, members))(listOf("a")))
        assertEquals(0, ancestorReads)
    }

    @Test
    fun `no open region gives no test and reads no ancestors`() {
        val regions = OpenRegions<String, String>()
        assertNull(regions.coverageFor(read, ancestors, members))
        assertEquals(0, ancestorReads)
    }

    @Test
    fun `the ancestors are read once for several regions`() {
        val regions = OpenRegions<String, String>()
        regions.open("h1", parent, setOf("a"))
        regions.open("h2", parent, setOf("b"))
        regions.open("h3", other, setOf("c"))
        val covers = assertNotNull(regions.coverageFor(read, ancestors, members))
        assertEquals(1, ancestorReads)
        assertTrue(covers(listOf("b")))
        assertFalse(covers(listOf("c")))
    }

    @Test
    fun `a closed region no longer covers a key`() {
        val regions = OpenRegions<String, String>()
        regions.open("h", parent, setOf("a"))
        regions.open("g", other, setOf("a"))
        regions.close("h", parent)
        assertNull(regions.coverageFor(read, ancestors, members))
    }
}
