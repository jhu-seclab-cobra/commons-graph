/*
 * Tests of the cell selection (design-cell-selection.md).
 *
 * - `select reads one cell with one point read` -- absent cell, present cell, read count
 * - `select rejects a payload that records another key` -- key mismatch
 * - `an active row keeps the properties whose own active read returns content` -- probe per property
 * - `a row of another layer is returned as read` -- no probe outside ACTIVE
 * - `collect skips other properties and rejects a wrong name` -- family prefix and canonical name
 * - `complete compares the keys with the membership read after the cells` -- membership
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.ListVal
import edu.jhu.cobra.commons.value.StrVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

internal class CellSelectionTest {
    private data class Cell(
        val key: String,
        val text: String,
    )

    private object CellCodec : IndexedPropertyCodec<Cell> {
        override fun capture(value: Cell): Cell = value

        override fun decode(value: IValue): Cell = error("not read")

        override fun encode(value: Cell): IValue = ListVal(StrVal(value.key), StrVal(value.text))

        override fun cellName(
            first: String,
            second: String,
        ): String = "cell:$first$second"

        override fun cellAddress(name: String): Pair<String, String>? = null

        override fun decodeMembers(value: IValue): List<String> = emptyList()

        override fun encodeMembers(members: List<String>): IValue = ListVal(members.map(::StrVal))
    }

    private val family = IndexedPropertyKey("members", "cell:", Cell::class, CellCodec)
    private val failures = CellSelection.Failures("key mismatch", "name mismatch", "membership mismatch")
    private val selection = CellSelection(family, { cell: Cell -> cell.key }, { key -> "cell:$key" }, failures)

    // A row of one edge with a count of the point reads and of the row reads.
    private class Reads(
        val rows: Map<StorageLayer, ContentMap>,
    ) : ContentReads {
        var points = 0
        var rowReads = 0

        override fun getNodeContents(id: Int): ContentMap = error("not read")

        override fun getNodeContent(
            id: Int,
            name: String,
        ): PropertyValue? = error("not read")

        override fun getEdgeContents(id: Int): ContentMap = error("not read")

        override fun getEdgeContents(
            id: Int,
            layer: StorageLayer,
        ): ContentMap? {
            rowReads++
            return rows[layer]
        }

        override fun getEdgeContent(
            id: Int,
            name: String,
            layer: StorageLayer,
        ): PropertyValue? {
            points++
            return rows[layer]?.get(name).takeIf { name != "inherited" }
        }
    }

    private fun content(cell: Cell) = PropertyValue.capture(family, cell)

    @Test
    fun `select reads one cell with one point read`() {
        val reads = Reads(mapOf(StorageLayer.ACTIVE to mapOf("cell:a" to content(Cell("a", "x")))))
        assertEquals(Cell("a", "x"), selection.select(reads, 1, "a", StorageLayer.ACTIVE))
        assertNull(selection.select(reads, 1, "b", StorageLayer.ACTIVE))
        assertEquals(2, reads.points)
        assertEquals(0, reads.rowReads)
    }

    @Test
    fun `select rejects a payload that records another key`() {
        val reads = Reads(mapOf(StorageLayer.ACTIVE to mapOf("cell:a" to content(Cell("b", "x")))))
        val failure = assertFailsWith<IllegalStateException> { selection.select(reads, 1, "a", StorageLayer.ACTIVE) }
        assertEquals("key mismatch", failure.message)
    }

    @Test
    fun `an active row keeps the properties whose own active read returns content`() {
        val row = mapOf("cell:a" to content(Cell("a", "x")), "inherited" to content(Cell("z", "y")))
        val reads = Reads(mapOf(StorageLayer.ACTIVE to row))
        assertEquals(setOf("cell:a"), selection.row(reads, 1, StorageLayer.ACTIVE).keys)
        assertEquals(2, reads.points)
        assertEquals(1, reads.rowReads)
    }

    @Test
    fun `a row of another layer is returned as read`() {
        val row = mapOf("cell:a" to content(Cell("a", "x")))
        val reads = Reads(mapOf(StorageLayer.VISIBLE to row))
        assertEquals(row, selection.row(reads, 1, StorageLayer.VISIBLE))
        assertEquals(emptyMap(), selection.row(reads, 1, StorageLayer.ACTIVE))
        assertEquals(0, reads.points)
    }

    @Test
    fun `collect skips other properties and rejects a wrong name`() {
        val other = PropertyValue.legacy(StrVal("v"))
        val good = mapOf("other" to other, "cell:a" to content(Cell("a", "x")), "cell:b" to content(Cell("b", "y")))
        assertEquals(mapOf("a" to "x", "b" to "y"), selection.collect(good) { it.text })
        val renamed = mapOf("cell:c" to content(Cell("a", "x")))
        assertEquals("name mismatch", assertFailsWith<IllegalStateException> { selection.collect(renamed) { it } }.message)
    }

    @Test
    fun `complete compares the keys with the membership read after the cells`() {
        val row = mapOf("cell:a" to content(Cell("a", "x")))
        val reads = Reads(mapOf(StorageLayer.VISIBLE to row))
        var rowReadsAtMembers = -1
        val cells =
            selection.complete(reads, 1, StorageLayer.VISIBLE, { it.text }, {
                rowReadsAtMembers = reads.rowReads
                setOf("a")
            })
        assertEquals(mapOf("a" to "x"), cells)
        assertEquals(1, rowReadsAtMembers)
        val failure =
            assertFailsWith<IllegalStateException> {
                selection.complete(reads, 1, StorageLayer.VISIBLE, { it.text }, { setOf("a", "b") })
            }
        assertEquals("membership mismatch", failure.message)
    }
}
