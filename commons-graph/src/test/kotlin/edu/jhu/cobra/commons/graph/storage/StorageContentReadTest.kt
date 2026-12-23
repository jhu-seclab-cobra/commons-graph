/*
 * Fixed content reads.
 * - `retain the selected row and its fields across writes` checks snapshots, layers and scoped identity.
 * - `reject closed and unregistered reads` checks ownership at each fixed entry.
 * - `exclude other readers during a compound update` checks nested and concurrent reads.
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.EntityNotExistException
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.IntVal
import java.util.concurrent.CountDownLatch
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

internal class StorageContentReadTest {
    private object NumberCodec : PropertyCodec<Long> {
        override fun capture(value: Long): Long = value

        override fun decode(value: IValue): Long = (value as IntVal).core

        override fun encode(value: Long): IValue = IntVal(value)
    }

    private val schema = StorageSchema(listOf(PropertyKey("n", Long::class, NumberCodec)))

    @Test
    fun `retain the selected row and its fields across writes`() {
        StorageAccess(LayeredStorageImpl(schema)).use { access ->
            val node = access.addNode(mapOf("n" to IntVal(1)))
            val edge = access.addEdge(node, node, "tag", mapOf("n" to IntVal(2)))
            val nodeRow = access.getNodeContents(node)
            val edgeRow = checkNotNull(access.getEdgeContents(edge, StorageLayer.VISIBLE))
            access.reader.read {
                assertSame(it.getNodeContent(node, "n"), nodeRow["n"])
                assertSame(it.getEdgeContent(edge, "n"), edgeRow["n"])
                assertNull(access.getNodeContent(node, "absent"))
                assertFailsWith<IllegalStateException> { access.clear() }
            }
            access.freeze()
            assertNull(access.getEdgeContents(edge, StorageLayer.ACTIVE))
            access.atomic { access.setNodeProperties(node, mapOf("n" to IntVal(3))) }
            access.atomic { access.setEdgeProperties(edge, mapOf("n" to IntVal(4))) }
            assertEquals(IntVal(1), nodeRow["n"]?.snapshot())
            assertEquals(IntVal(2), edgeRow["n"]?.snapshot())
            assertEquals(IntVal(3), access.getNodeContent(node, "n")?.snapshot())
            assertEquals(IntVal(4), access.getEdgeContent(edge, "n", StorageLayer.ACTIVE)?.snapshot())
            assertEquals(IntVal(2), access.getEdgeContent(edge, "n", StorageLayer.FROZEN)?.snapshot())
            access.atomic { access.clearActiveLayer() }
            assertEquals(IntVal(2), access.getEdgeContent(edge, "n", StorageLayer.VISIBLE)?.snapshot())
            access.clear()
            assertNull(access.getEdgeContents(edge, StorageLayer.VISIBLE))
            assertFailsWith<EntityNotExistException> { access.getNodeContents(node) }
        }
    }

    @Test
    fun `reject closed and unregistered reads`() {
        val closed = StorageAccess(LayeredStorageImpl(schema))
        closed.close()
        StorageAccess(LayeredStorageImpl()).use { plain ->
            for (access in listOf(closed, plain)) {
                assertFailsWith<IllegalStateException> { access.getNodeContent(0, "n") }
                assertFailsWith<IllegalStateException> { access.getNodeContents(0) }
                assertFailsWith<IllegalStateException> { access.getEdgeContent(0, "n", StorageLayer.VISIBLE) }
                assertFailsWith<IllegalStateException> { access.getEdgeContents(0, StorageLayer.VISIBLE) }
            }
        }
    }

    @Test
    fun `exclude other readers during a compound update`() {
        StorageAccess(LayeredStorageImpl(schema)).use { access ->
            val node = access.addNode()
            val started = CountDownLatch(1)
            val reader =
                FutureTask {
                    started.countDown()
                    access.getNodeContent(node, "n")?.snapshot()
                }
            access.atomic {
                access.writer.write { write ->
                    write.setNodeProperties(node, mapOf("n" to IntVal(1)))
                    assertEquals(IntVal(1), access.getNodeContent(node, "n")?.snapshot())
                    Thread.ofPlatform().daemon().start(reader)
                    assertTrue(started.await(5, TimeUnit.SECONDS))
                    assertFalse(reader.isDone)
                    write.setNodeProperties(node, mapOf("n" to IntVal(2)))
                }
            }
            assertEquals(IntVal(2), reader.get(5, TimeUnit.SECONDS))
        }
    }
}
