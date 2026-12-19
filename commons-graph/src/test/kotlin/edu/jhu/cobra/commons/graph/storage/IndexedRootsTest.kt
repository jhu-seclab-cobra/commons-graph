/*
 * Tests of the indexed roots (design-indexed-roots.md).
 *
 * - `roots are numbered from 0 and each add writes the counter and two entries` -- numbers, stored keys and kinds, writes
 * - `a second object over the same storage continues the numbering` -- counter read at construction
 * - `the lookups find the ID and the path of a number and the number of a path` -- three reads, replacing a number
 * - `a lookup of an unknown number or path gives null` -- absent entries
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.intVal
import edu.jhu.cobra.commons.value.strVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

internal class IndexedRootsTest {
    private class RecordingStorage(
        private val inner: NativeStorageImpl,
    ) : IStorage by inner {
        val writes = mutableListOf<String>()

        override fun setMeta(
            name: String,
            value: IValue?,
        ) {
            writes += name
            inner.setMeta(name, value)
        }
    }

    private val inner = NativeStorageImpl()
    private val storage = RecordingStorage(inner)

    private fun roots(on: IStorage = storage) = IndexedRoots(on, "count", "id:", "path:", "number:")

    @Test
    fun `roots are numbered from 0 and each add writes the counter and two entries`() {
        val roots = roots()
        assertEquals(0, roots.add("n1", "a.php"))
        assertEquals(listOf("count", "id:0", "path:0"), storage.writes)
        assertEquals(1, roots.add("n2", "b.php"))
        assertEquals(6, storage.writes.size)
        assertEquals(2L.intVal, inner.getMeta("count"))
        assertEquals("n2".strVal, inner.getMeta("id:1"))
        assertEquals("b.php".strVal, inner.getMeta("path:1"))
    }

    @Test
    fun `a second object over the same storage continues the numbering`() {
        roots().add("n1", "a.php")
        roots().add("n2", "b.php")
        assertEquals(2, roots().add("n3", "c.php"))
        inner.setMeta("count", 7.intVal)
        assertEquals(7, roots().add("n4", "d.php"))
    }

    @Test
    fun `the lookups find the ID and the path of a number and the number of a path`() {
        val roots = roots()
        val number = roots.add("n1", "a.php")
        roots.setNumber("a.php", number)
        assertEquals("n1", roots.idOf(number))
        assertEquals("a.php", roots.pathOf(number))
        assertEquals(number, roots.numberOf("a.php"))
        roots.setNumber("a.php", 3)
        assertEquals(3L.intVal, inner.getMeta("number:a.php"))
        assertEquals(3, roots.numberOf("a.php"))
    }

    @Test
    fun `a lookup of an unknown number or path gives null`() {
        val roots = roots()
        roots.add("n1", "a.php")
        assertNull(roots.idOf(5))
        assertNull(roots.pathOf(5))
        assertNull(roots.numberOf("b.php"))
    }
}
