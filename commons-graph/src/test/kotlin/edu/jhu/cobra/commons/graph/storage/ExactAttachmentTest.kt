package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.strVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/*
 * The attachment that reports an unsupported storage.
 *
 * - `a supported storage attaches and returns the edge row` -- the new row, the same row again, the properties
 * - `an unsupported storage returns null and calls no lambda` -- no projection, or another projection
 * - `a key attached to another target fails before mutation` -- the library's own exception, no new row
 */
internal class ExactAttachmentTest {
    private val projection = AdjacencyProjection("contains", "kind", "key")
    private val fields = mapOf("kind" to "function".strVal, "key" to "name".strVal)

    @Test
    fun `a supported storage attaches and returns the edge row`() {
        val storage = NativeStorageImpl(projection)
        val source = storage.addNode()
        val target = storage.addNode(fields)
        assertTrue(storage.supportsExactAttachment(projection))
        val edge = storage.attachExactOrNull(projection, { source }, { target }, { mapOf("note" to "n".strVal) })
        assertEquals(setOf(edge), storage.getOutgoingEdges(source))
        assertEquals("n".strVal, storage.getEdgeProperties(checkNotNull(edge)).getValue("note"))
        assertEquals(edge, storage.attachExactOrNull(projection, { source }, { target }))
    }

    @Test
    fun `an unsupported storage returns null and calls no lambda`() {
        var calls = 0
        val count = {
            calls++
            0
        }
        val properties = {
            calls++
            emptyMap<String, IValue>()
        }
        val plain = NativeStorageImpl()
        assertFalse(plain.supportsExactAttachment(projection))
        assertNull(plain.attachExactOrNull(projection, count, count, properties))
        val other = NativeStorageImpl(AdjacencyProjection("contains", "kind", "other"))
        assertFalse(other.supportsExactAttachment(projection))
        assertNull(other.attachExactOrNull(projection, count, count, properties))
        assertEquals(0, calls)
    }

    @Test
    fun `a key attached to another target fails before mutation`() {
        val storage = NativeStorageImpl(projection)
        val source = storage.addNode()
        storage.attachExactOrNull(projection, { source }, { storage.addNode(fields) })
        val before = storage.edgeIDs.toSet()
        val another = storage.addNode(fields)
        assertFailsWith<IllegalArgumentException> { storage.attachExactOrNull(projection, { source }, { another }) }
        assertEquals(before, storage.edgeIDs.toSet())
    }
}
