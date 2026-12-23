/*
 * Tests of cell grouping (design-storage-cell-grouping.md).
 *
 * - `skips properties outside the family` -- unrelated property and family anchor ignored
 * - `does not read payload of rejected cell` -- rejected cell skips value.get and keysOf
 * - `groups cells with same first coordinate and different second coordinates` -- shared key aggregation
 * - `lists second coordinate once when key is derived twice from one cell` -- duplicate key deduplication
 * - `preserves encounter order of group keys and members` -- key and member order across cells
 * - `propagates codec error for malformed in-family name` -- codec exception uncaught
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.ListVal
import edu.jhu.cobra.commons.value.StrVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class CellGroupingTest {
    private data class Cell(
        val owner: String,
        val keys: List<String>,
    )

    private object CellCodec : IndexedPropertyCodec<Cell> {
        private val coords = CellCoordinates("cell:")

        override fun capture(value: Cell): Cell = Cell(value.owner, value.keys.toList())

        override fun decode(value: IValue): Cell = error("not read")

        override fun encode(value: Cell): IValue = ListVal(listOf(StrVal(value.owner)) + value.keys.map(::StrVal))

        override fun cellName(
            first: String,
            second: String,
        ): String = coords.encode(first) + second

        override fun cellAddress(name: String): Pair<String, String>? {
            if (!name.startsWith("cell:")) return null
            return coords.decodeWithIdentifier(name, "Malformed cell address")
        }

        override fun decodeMembers(value: IValue): List<String> = emptyList()

        override fun encodeMembers(members: List<String>): IValue = ListVal(members.map(::StrVal))
    }

    private val family = IndexedPropertyKey("members", "cell:", Cell::class, CellCodec)

    private fun content(cell: Cell): PropertyValue = PropertyValue.capture(family, cell)

    @Test
    fun `skips properties outside the family`() {
        StorageAccess(LayeredStorageImpl(StorageSchema(listOf(family)))).use { access ->
            val edge =
                access.atomic {
                    access.writer.write { write ->
                        val node = write.addNode()
                        write.addEdge(node, node, "tag", mapOf("other" to StrVal("ignored"))).also {
                            write.setEdgeCell(it, family, "a", "r1", Cell("a", listOf("k1")))
                        }
                    }
                }
            val row = checkNotNull(access.getEdgeContents(edge, StorageLayer.ACTIVE))
            val grouped = row.groupCells(family, { _, _ -> true }) { first, cell -> cell.keys.map { first to it } }
            assertEquals(mapOf(("a" to "k1") to setOf("r1")), grouped)
        }
    }

    @Test
    fun `does not read payload of rejected cell`() {
        val row =
            linkedMapOf(
                CellCodec.cellName("skip", "r1") to PropertyValue.legacy(StrVal("unregistered")),
                CellCodec.cellName("keep", "r2") to content(Cell("keep", listOf("k1"))),
            )
        val keysCalls = ArrayList<String>()
        val grouped =
            row.groupCells(family, { first, _ -> first == "keep" }) { first, cell ->
                keysCalls += first
                cell.keys.map { first to it }
            }
        assertEquals(listOf("keep"), keysCalls)
        assertEquals(mapOf(("keep" to "k1") to setOf("r2")), grouped)
    }

    @Test
    fun `groups cells with same first coordinate and different second coordinates`() {
        val row =
            linkedMapOf(
                CellCodec.cellName("a", "r1") to content(Cell("a", listOf("k1"))),
                CellCodec.cellName("a", "r2") to content(Cell("a", listOf("k1"))),
            )
        val grouped = row.groupCells(family, { _, _ -> true }) { first, cell -> cell.keys.map { first to it } }
        assertEquals(mapOf(("a" to "k1") to setOf("r1", "r2")), grouped)
    }

    @Test
    fun `lists second coordinate once when key is derived twice from one cell`() {
        val row = linkedMapOf(CellCodec.cellName("a", "r1") to content(Cell("a", listOf("k1", "k1"))))
        val grouped = row.groupCells(family, { _, _ -> true }) { first, cell -> cell.keys.map { first to it } }
        assertEquals(listOf("r1"), grouped.getValue("a" to "k1").toList())
    }

    @Test
    fun `preserves encounter order of group keys and members`() {
        val row =
            linkedMapOf(
                CellCodec.cellName("b", "r3") to content(Cell("b", listOf("k2", "k1"))),
                CellCodec.cellName("a", "r1") to content(Cell("a", listOf("k1"))),
                CellCodec.cellName("b", "r2") to content(Cell("b", listOf("k2"))),
            )
        val grouped = row.groupCells(family, { _, _ -> true }) { first, cell -> cell.keys.map { first to it } }
        assertEquals(listOf("b" to "k2", "b" to "k1", "a" to "k1"), grouped.keys.toList())
        assertEquals(listOf("r3", "r2"), grouped.getValue("b" to "k2").toList())
    }

    @Test
    fun `propagates codec error for malformed in-family name`() {
        val row = linkedMapOf("cell:bad" to content(Cell("a", listOf("k1"))))
        val failure =
            assertFailsWith<IllegalStateException> {
                row.groupCells(family, { _, _ -> true }) { first, cell -> cell.keys.map { first to it } }
            }
        assertEquals("Malformed cell address", failure.message)
    }
}
