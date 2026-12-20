package edu.jhu.cobra.commons.graph

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/*
 * The held annotation of the next Edge from a source, and the write of one Edge with it.
 *
 * - `take returns and drops the annotation only for a source with the same key` -- a match and a miss
 * - `start replaces the held annotation and clear drops it`
 * - `restore puts back a saved annotation, or none`
 * - `an insertion stamps the annotation when there is one`
 * - `an existing edge is combined with the annotation and left alone without one`
 */
internal class PendingAnnotationTest {
    private data class Source(
        val id: Int,
    )

    private fun holder() = PendingAnnotation<Source, String> { it.id }

    @Test
    fun `take returns and drops the annotation only for a source with the same key`() {
        val pending = holder()
        pending.start(Source(1), "T")

        assertNull(pending.take(Source(2)))
        assertEquals("T", pending.take(Source(1)))
        assertNull(pending.take(Source(1)))
    }

    @Test
    fun `start replaces the held annotation and clear drops it`() {
        val pending = holder()
        pending.start(Source(1), "T")
        pending.start(Source(2), "F")

        assertNull(pending.take(Source(1)))
        assertEquals("F", pending.take(Source(2)))

        pending.start(Source(3), "T")
        pending.clear()
        assertNull(pending.take(Source(3)))
    }

    @Test
    fun `restore puts back a saved annotation, or none`() {
        val pending = holder()
        pending.start(Source(1), "T")
        val saved = pending.save()
        pending.clear()
        pending.restore(saved)

        assertEquals("T", pending.take(Source(1)))

        pending.restore(null)
        assertNull(pending.take(Source(1)))
    }

    @Test
    fun `an insertion stamps the annotation when there is one`() {
        val log = ArrayList<String>()
        val insert = { "edge".also { log += "insert" } }
        val stamp = { edge: String, annotation: String -> log += "stamp $edge $annotation" }
        val combine = { _: String, _: String -> log += "combine" }

        writeAnnotatedEdge(null, "T", insert, stamp, combine)
        writeAnnotatedEdge(null, null, insert, stamp, combine)

        assertEquals(listOf("insert", "stamp edge T", "insert"), log)
    }

    @Test
    fun `an existing edge is combined with the annotation and left alone without one`() {
        val log = ArrayList<String>()
        val insert = { "new".also { log += "insert" } }
        val stamp = { _: String, _: String -> log += "stamp" }
        val combine = { edge: String, annotation: String -> log += "combine $edge $annotation" }

        writeAnnotatedEdge("old", "T", insert, stamp, combine)
        writeAnnotatedEdge("old", null, insert, stamp, combine)

        assertEquals(listOf("combine old T"), log)
    }
}
