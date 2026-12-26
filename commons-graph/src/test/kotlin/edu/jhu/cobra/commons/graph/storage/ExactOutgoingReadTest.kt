package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphFixtures.TestMultipleGraph
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.strVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/*
 * The exact outgoing read that reports an unsupported storage.
 *
 * - `only registered destinations resolve and each row is read once` -- the edge snapshot needs no resolution
 * - `a supported storage returns the exact rows` -- the matching row, and an empty set for an absent key
 * - `an unsupported storage returns null and encodes no kind` -- no projection, or another projection
 * - `a supplied read takes precedence and null falls through` -- called once with the encoded kinds
 */
internal class ExactOutgoingReadTest {
    private val projection = AdjacencyProjection("contains", "kind", "key")
    private val kind = "function".strVal
    private val key = "name".strVal

    private class Rows(
        storage: IStorage,
        val source: Int,
        val edge: Int,
    ) {
        val graph = TestMultipleGraph(storage)
    }

    private fun rows(storage: IStorage): Rows {
        val source = storage.addNode()
        val fields = mapOf("kind" to kind, "key" to key, "other" to key)
        val target = storage.addNode(fields)
        return Rows(storage, source, storage.addEdge(source, target, "contains"))
    }

    @Test
    fun `only registered destinations resolve and each row is read once`() {
        val base = NativeStorageImpl(projection)
        var lookups = 0
        var structures = 0
        val storage = object : ExactAdjacencyReads by base {
            override fun getEdgeStructure(id: Int): IStorage.EdgeStructure {
                structures++
                return base.getEdgeStructure(id)
            }

            override fun getExactOutgoingEdges(source: Int, kinds: Set<IValue>, key: IValue): Set<Int> {
                lookups++
                return base.getExactOutgoingEdges(source, kinds, key)
            }
        }
        val graph = TestMultipleGraph(storage)
        val source = graph.addNode("source").storageId
        val target = graph.addNode("target")
        val fields = mapOf("kind" to kind, "key" to key)
        storage.atomic { storage.setNodeProperties(target.storageId, fields) }
        val visible = storage.addEdge(source, target.storageId, "contains")
        val foreign = storage.addEdge(source, storage.addNode(fields), "contains")

        val result = assertNotNull(graph.readExactOutgoing(projection, source, { setOf(kind) }, key))
        assertEquals(setOf(visible, foreign), result.edgeIds)
        assertEquals(0, structures)
        assertEquals(listOf(target.id), result.toList())
        assertEquals(1, lookups)
        assertEquals(2, structures)
    }

    @Test
    fun `a supported storage returns the exact rows`() {
        val fixture = rows(NativeStorageImpl(projection))
        val result = fixture.graph.readExactOutgoing(projection, fixture.source, { setOf(kind) }, key)
        assertEquals(setOf(fixture.edge), result?.edgeIds)
        val absent = fixture.graph.readExactOutgoing(projection, fixture.source, { setOf(kind) }, "other".strVal)
        assertEquals(emptySet<Int>(), absent?.edgeIds)
    }

    @Test
    fun `an unsupported storage returns null and encodes no kind`() {
        var encoded = 0
        val kinds = { encoded++; setOf<IValue>(kind) }
        val plain = rows(NativeStorageImpl())
        assertNull(plain.graph.readExactOutgoing(projection, plain.source, kinds, key))
        val other = rows(NativeStorageImpl(AdjacencyProjection("contains", "kind", "other")))
        assertNull(other.graph.readExactOutgoing(projection, other.source, kinds, key))
        assertEquals(0, encoded)
    }

    @Test
    fun `a supplied read takes precedence and null falls through`() {
        val fixture = rows(NativeStorageImpl(projection))
        val seen = ArrayList<Set<IValue>>()
        val supplied = fixture.graph.readExactOutgoing(projection, fixture.source, { setOf(kind) }, key) {
            seen += it
            setOf(99)
        }
        assertEquals(setOf(99), supplied?.edgeIds)
        assertEquals(listOf(setOf<IValue>(kind)), seen)
        val fallen = fixture.graph.readExactOutgoing(projection, fixture.source, { setOf(kind) }, key) {
            seen += it
            null
        }
        assertEquals(setOf(fixture.edge), fallen?.edgeIds)
        assertEquals(2, seen.size)
    }
}
