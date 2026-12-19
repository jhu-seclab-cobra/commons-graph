package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.strVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/*
 * The exact outgoing read that reports an unsupported storage.
 *
 * - `a supported storage returns the exact rows` -- the matching row, and an empty set for an absent key
 * - `an unsupported storage returns null and encodes no kind` -- no projection, or another projection
 * - `a supplied read takes precedence and null falls through` -- called once with the encoded kinds
 */
internal class ExactOutgoingReadTest {
    private val projection = AdjacencyProjection("contains", "kind", "key")
    private val kind = "function".strVal
    private val key = "name".strVal

    private class Rows(
        val storage: IStorage,
        val source: Int,
        val edge: Int,
    )

    private fun rows(storage: IStorage): Rows {
        val source = storage.addNode()
        val fields = mapOf("kind" to kind, "key" to key, "other" to key)
        val target = storage.addNode(fields)
        return Rows(storage, source, storage.addEdge(source, target, "contains"))
    }

    @Test
    fun `a supported storage returns the exact rows`() {
        val fixture = rows(NativeStorageImpl(projection))
        val storage = fixture.storage
        assertEquals(setOf(fixture.edge), storage.readExactOutgoing(projection, fixture.source, { setOf(kind) }, key))
        val absent = storage.readExactOutgoing(projection, fixture.source, { setOf(kind) }, "other".strVal)
        assertEquals(emptySet<Int>(), absent)
    }

    @Test
    fun `an unsupported storage returns null and encodes no kind`() {
        var encoded = 0
        val kinds = { encoded++; setOf<IValue>(kind) }
        val plain = rows(NativeStorageImpl())
        assertNull(plain.storage.readExactOutgoing(projection, plain.source, kinds, key))
        val other = rows(NativeStorageImpl(AdjacencyProjection("contains", "kind", "other")))
        assertNull(other.storage.readExactOutgoing(projection, other.source, kinds, key))
        assertEquals(0, encoded)
    }

    @Test
    fun `a supplied read takes precedence and null falls through`() {
        val fixture = rows(NativeStorageImpl(projection))
        val seen = ArrayList<Set<IValue>>()
        val storage = fixture.storage
        val supplied = storage.readExactOutgoing(projection, fixture.source, { setOf(kind) }, key) {
            seen += it
            setOf(99)
        }
        assertEquals(setOf(99), supplied)
        assertEquals(listOf(setOf<IValue>(kind)), seen)
        val fallen = storage.readExactOutgoing(projection, fixture.source, { setOf(kind) }, key) {
            seen += it
            null
        }
        assertEquals(setOf(fixture.edge), fallen)
        assertEquals(2, seen.size)
    }
}
