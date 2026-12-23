/*
 * Tests of the indexed prepend (design-indexed-prepend.md).
 *
 * - `a recorded entry is skipped with no write` -- no preparation, no write, no read, no record
 * - `an entry is recorded against the value the storage holds after the write` -- one write, one ACTIVE read
 * - `a missing value after the write is a failure` -- no record
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphWrite
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.ListVal
import edu.jhu.cobra.commons.value.StrVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

internal class IndexedPrependTest {
    private class Items(
        val values: List<String>,
    )

    private object ItemsCodec : PropertyCodec<Items> {
        override fun capture(value: Items): Items = value

        override fun decode(value: IValue): Items = error("not read")

        override fun encode(value: Items): IValue = ListVal(value.values.map(::StrVal))
    }

    private val key = PropertyKey("items", Items::class, ItemsCodec)

    // One edge row: the writes in order, the reads with their layers, and the value the layer holds after a write.
    private class Row(
        private val held: (Items) -> Items?,
        private val key: PropertyKey<Items>,
    ) : ContentAccess {
        val writes = ArrayList<ContentUpdates>()
        val reads = ArrayList<Pair<String, StorageLayer>>()
        private var stored: PropertyValue? = null

        override fun getEdgeContent(
            id: Int,
            name: String,
            layer: StorageLayer,
        ): PropertyValue? {
            reads += name to layer
            return stored
        }

        context(scope: GraphWrite<*>)
        override fun setEdgeContents(
            id: Int,
            properties: ContentUpdates,
        ) {
            writes += properties
            val written = properties.getValue(key.name)?.get(key)
            val value = written?.let(held)
            stored = value?.let { PropertyValue.capture(key, it) }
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
    fun `a recorded entry is skipped with no write`() {
        val row = Row({ it }, key)
        val result =
            NativeStorageImpl().atomic {
                row.prependIndexed(
                    1,
                    key,
                    alreadyRecorded = true,
                    prepended = { error("prepared") },
                    record = { error("recorded") },
                )
            }
        assertFalse(result)
        assertTrue(row.writes.isEmpty() && row.reads.isEmpty())
    }

    @Test
    fun `an entry is recorded against the value the storage holds after the write`() {
        val held = Items(listOf("held"))
        val row = Row({ held }, key)
        val written = Items(listOf("written"))
        val recorded = ArrayList<Items>()
        val result = NativeStorageImpl().atomic {
            row.prependIndexed(1, key, alreadyRecorded = false, prepended = { written }, record = recorded::add)
        }
        assertTrue(result)
        assertEquals(1, row.writes.size)
        val write = row.writes.single()
        assertSame(written, write.getValue("items")?.get(key))
        assertEquals(listOf("items" to StorageLayer.ACTIVE), row.reads)
        assertSame(held, recorded.single())
    }

    @Test
    fun `a missing value after the write is a failure`() {
        val row = Row({ null }, key)
        val recorded = ArrayList<Items>()
        assertFailsWith<IllegalStateException> {
            NativeStorageImpl().atomic {
                row.prependIndexed(1, key, alreadyRecorded = false, prepended = { Items(emptyList()) }, record = recorded::add)
            }
        }
        assertEquals(1, row.writes.size)
        assertTrue(recorded.isEmpty())
    }
}
