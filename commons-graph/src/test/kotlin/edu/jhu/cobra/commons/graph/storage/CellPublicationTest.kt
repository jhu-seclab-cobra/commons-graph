/*
 * Tests of the cell publication (design-cell-publication.md).
 *
 * - `an unchanged root is not written` -- stored instance returned: one preparation, no write, no record
 * - `a changed root is written once and recorded` -- one write of the cell alone, record after the write
 * - `a new cell is written with its anchor, then followed up, then recorded` -- one write, order of the calls
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphWrite
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.ListVal
import edu.jhu.cobra.commons.value.StrVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

internal class CellPublicationTest {
    private class Root(
        val text: String,
    )

    private object RootCodec : IndexedPropertyCodec<Root> {
        override fun capture(value: Root): Root = value

        override fun decode(value: IValue): Root = error("not read")

        override fun encode(value: Root): IValue = StrVal(value.text)

        override fun cellName(
            first: String,
            second: String,
        ): String = "cell:$first$second"

        override fun cellAddress(name: String): Pair<String, String>? = null

        override fun decodeMembers(value: IValue): List<String> = emptyList()

        override fun encodeMembers(members: List<String>): IValue = ListVal(members.map(::StrVal))
    }

    private val family = IndexedPropertyKey("members", "cell:", Root::class, RootCodec)

    // One edge row of properties by name; every write goes to `writes` and then to the row.
    private class Row : ContentAccess {
        val properties = HashMap<String, PropertyValue>()
        val writes = ArrayList<ContentUpdates>()
        val events = ArrayList<String>()

        override fun getEdgeContent(
            id: Int,
            name: String,
            layer: StorageLayer,
        ): PropertyValue? {
            assertEquals(StorageLayer.ACTIVE, layer)
            return properties[name]
        }

        context(scope: GraphWrite<*>)
        override fun setEdgeContents(
            id: Int,
            properties: ContentUpdates,
        ) {
            events += "write"
            writes += properties
            for ((name, value) in properties) if (value != null) this.properties[name] = value
        }

        override fun getNodeContents(id: Int): ContentMap = error("not read")

        override fun getNodeContent(
            id: Int,
            name: String,
        ): PropertyValue? = error("not read")

        override fun getEdgeContents(id: Int): ContentMap = error("not read")

        override fun getEdgeContents(
            id: Int,
            layer: StorageLayer,
        ): ContentMap? = error("not read")

        override fun captureNode(properties: Map<String, IValue?>): ContentUpdates = error("not used")

        override fun captureEdge(
            tag: String,
            properties: Map<String, IValue?>,
        ): ContentUpdates = error("not used")

        override fun validateNode(properties: ContentUpdates) = error("not used")

        override fun validateEdge(
            tag: String,
            properties: ContentUpdates,
        ) = error("not used")

        context(scope: GraphWrite<*>)
        override fun setNodeContents(
            id: Int,
            properties: ContentUpdates,
        ) = error("not used")
    }

    @Test
    fun `an unchanged root is not written`() {
        val row = Row()
        val stored = Root("a")
        row.properties["cell:a"] = PropertyValue.capture(family, stored)
        var prepared = 0
        NativeStorageImpl().atomic {
            row.publishCell(
                1,
                family,
                "cell:a",
                membership = { it },
                prepare = { before, _ ->
                    prepared++
                    checkNotNull(before)
                },
                record = { _, _ -> error("recorded") },
                anchor = { error("anchored") },
                onNewCell = { error("followed up") },
            )
        }
        assertEquals(1, prepared)
        assertTrue(row.writes.isEmpty())
    }

    @Test
    fun `a changed root is written once and recorded`() {
        val row = Row()
        row.properties["cell:a"] = PropertyValue.capture(family, Root("a"))
        val updated = Root("b")
        NativeStorageImpl().atomic {
            row.publishCell(
                1,
                family,
                "cell:a",
                membership = { "entry" },
                prepare = { _, _ -> updated },
                record = { entry, root -> row.events += "record $entry ${root.text}" },
                anchor = { error("anchored") },
                onNewCell = { error("followed up") },
            )
        }
        val write = row.writes.single()
        assertEquals(listOf("cell:a"), write.keys.toList())
        assertSame(updated, write.getValue("cell:a")?.get(family))
        assertEquals(listOf("write", "record entry b"), row.events)
    }

    @Test
    fun `a new cell is written with its anchor, then followed up, then recorded`() {
        val row = Row()
        row.properties["members"] = PropertyValue.membership(family, listOf("x"))
        val updated = Root("b")
        NativeStorageImpl().atomic {
            row.publishCell(
                1,
                family,
                "cell:b",
                membership = { it },
                prepare = { _, _ -> updated },
                record = { _, _ -> row.events += "record" },
                anchor = { it + "b" },
                onNewCell = { row.events += "follow-up" },
            )
        }
        val write = row.writes.single()
        assertEquals(listOf("cell:b", "members"), write.keys.toList())
        assertEquals(listOf("x", "b"), write.getValue("members")?.members(family))
        assertEquals(listOf("write", "follow-up", "record"), row.events)
    }
}
