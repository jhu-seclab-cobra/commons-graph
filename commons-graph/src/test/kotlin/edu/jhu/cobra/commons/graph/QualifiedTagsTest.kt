/*
 * Tests of the qualified tags (design-qualified-keys.md).
 *
 * - `qualify joins base separator and qualifier as literal text` -- byte-for-byte text of a qualified key
 * - `a tag with a qualifier splits into base and qualifier` -- baseOf and qualifierOf of an accepted tag
 * - `a tag the test rejects is its own base and has no qualifier` -- one accept test per call
 * - `renamed renames the base and keeps the qualifier` -- rename never sees the qualifier; qualify joins it back
 * - `qualify rejects a qualifier of another width` -- IllegalArgumentException
 * - `an accepted tag without the separator at its offset fails` -- IllegalStateException in every split
 */
package edu.jhu.cobra.commons.graph

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

internal class QualifiedTagsTest {
    private var accepted = 0
    private val tags =
        QualifiedTags(separator = '#', width = 4) {
            accepted++
            it.startsWith("G")
        }

    @Test
    fun `qualify joins base separator and qualifier as literal text`() {
        assertEquals("Gx@e:1:ab#0123", tags.qualify("Gx@e:1:ab", "0123"))
        assertEquals("@#abcd", tags.qualify("@", "abcd"))
    }

    @Test
    fun `a tag with a qualifier splits into base and qualifier`() {
        assertEquals("Gx@e:1:ab", tags.baseOf("Gx@e:1:ab#0123"))
        assertEquals("0123", tags.qualifierOf("Gx@e:1:ab#0123"))
        assertEquals("Gx#y", tags.baseOf("Gx#y#0123"))
    }

    @Test
    fun `a tag the test rejects is its own base and has no qualifier`() {
        assertEquals("Rx@n:a#0123", tags.baseOf("Rx@n:a#0123"))
        assertEquals(1, accepted)
        assertNull(tags.qualifierOf("Rx@n:a#0123"))
        assertEquals(2, accepted)
    }

    @Test
    fun `renamed renames the base and keeps the qualifier`() {
        val seen = mutableListOf<String>()
        val renamed =
            tags.renamed(
                "Gx@e:1:ab#0123",
                keyOf = { it },
                rename = {
                    seen += it
                    it.replace("ab", "cd")
                },
                qualify = { key, qualifier -> tags.qualify(key, qualifier) },
            )
        assertEquals("Gx@e:1:cd#0123", renamed)
        assertEquals(listOf("Gx@e:1:ab"), seen)
        val plain = tags.renamed("Rx@n:a", { it }, { "Rx@n:b" }, { _, _ -> error("a rejected tag has no qualifier") })
        assertEquals("Rx@n:b", plain)
    }

    @Test
    fun `qualify rejects a qualifier of another width`() {
        assertFailsWith<IllegalArgumentException> { tags.qualify("Gx", "012") }
        assertFailsWith<IllegalArgumentException> { tags.qualify("Gx", "01234") }
    }

    @Test
    fun `an accepted tag without the separator at its offset fails`() {
        for (tag in listOf("Gx_0123", "G0123", "G")) {
            assertFailsWith<IllegalStateException> { tags.baseOf(tag) }
            assertFailsWith<IllegalStateException> { tags.qualifierOf(tag) }
        }
    }
}
