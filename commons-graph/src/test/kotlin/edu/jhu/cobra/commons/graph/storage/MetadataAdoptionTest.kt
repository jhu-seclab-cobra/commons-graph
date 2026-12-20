/*
 * Metadata checks in memory.
 * - `missing key adopts the supplied setting` checks the first write without decoding.
 * - `matching key keeps its representation` checks that a match keep the original text.
 * - `matching key can be rewritten` checks the caller's canonical encoding.
 * - `different setting is refused without a write` checks the decoded diagnostic.
 * - `undecodable setting reports the stored value` checks the raw diagnostic.
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.value.StrVal
import edu.jhu.cobra.commons.value.intVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class MetadataAdoptionTest {
    private val storage = NativeStorageImpl()
    private var decodes = 0

    private fun adopt(writeOnMatch: Boolean = false) {
        storage.adoptMeta(
            key = "size",
            expected = 2,
            encode = { StrVal(it.toString()) },
            decode = { stored ->
                decodes++
                (stored as? StrVal)?.core?.toIntOrNull()
            },
            writeOnMatch = writeOnMatch,
        ) { found -> "Unexpected size $found" }
    }

    @Test
    fun `missing key adopts the supplied setting`() {
        adopt()
        assertEquals(StrVal("2"), storage.getMeta("size"))
        assertEquals(0, decodes)
    }

    @Test
    fun `matching key keeps its representation`() {
        storage.setMeta("size", StrVal("02"))
        adopt()
        assertEquals(StrVal("02"), storage.getMeta("size"))
        assertEquals(1, decodes)
    }

    @Test
    fun `matching key can be rewritten`() {
        storage.setMeta("size", StrVal("02"))
        adopt(writeOnMatch = true)
        assertEquals(StrVal("2"), storage.getMeta("size"))
        assertEquals(1, decodes)
    }

    @Test
    fun `different setting is refused without a write`() {
        storage.setMeta("size", StrVal("03"))
        val failure = assertFailsWith<IllegalStateException> { adopt(writeOnMatch = true) }
        assertEquals("Unexpected size 3", failure.message)
        assertEquals(StrVal("03"), storage.getMeta("size"))
        assertEquals(1, decodes)
    }

    @Test
    fun `undecodable setting reports the stored value`() {
        val stored = 2.intVal
        storage.setMeta("size", stored)
        val failure = assertFailsWith<IllegalStateException> { adopt() }
        assertEquals("Unexpected size $stored", failure.message)
        assertEquals(stored, storage.getMeta("size"))
        assertEquals(1, decodes)
    }
}
