/*
 * Tests of the anchored ID list codec (design-anchored-id-list.md).
 *
 * - `encode keeps order, anchor last and duplicates` -- single pass encodes IDs in order followed by anchor
 * - `decode returns the ids and anchor that encode took` -- round trip for single and repeated IDs
 * - `decode returns null when value is not a list` -- non-ListVal rejected as null
 * - `decode returns null when list holds fewer than two members` -- empty and single-element lists rejected as null
 * - `decode returns null when a member is not text` -- non-StrVal in leading or anchor slot rejected as null
 * - `encode rejects an empty id list` -- empty list raises IllegalArgumentException
 */
package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.value.IntVal
import edu.jhu.cobra.commons.value.ListVal
import edu.jhu.cobra.commons.value.StrVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

internal class AnchoredIdListCodecTest {
    @Test
    fun `encode keeps order, anchor last and duplicates`() {
        val encoded = AnchoredIdListCodec.encode(listOf("b", "a", "b"), "point")
        assertEquals(ListVal(StrVal("b"), StrVal("a"), StrVal("b"), StrVal("point")), encoded)
    }

    @Test
    fun `decode returns the ids and anchor that encode took`() {
        for (ids in listOf(listOf("a"), listOf("b", "a", "b"))) {
            val encoded = AnchoredIdListCodec.encode(ids, "point")
            assertEquals(ids to "point", AnchoredIdListCodec.decode(encoded))
        }
    }

    @Test
    fun `decode returns null when value is not a list`() {
        assertNull(AnchoredIdListCodec.decode(StrVal("x")))
    }

    @Test
    fun `decode returns null when list holds fewer than two members`() {
        assertNull(AnchoredIdListCodec.decode(ListVal()))
        assertNull(AnchoredIdListCodec.decode(ListVal(StrVal("x"))))
    }

    @Test
    fun `decode returns null when a member is not text`() {
        assertNull(AnchoredIdListCodec.decode(ListVal(IntVal(1), StrVal("at"))))
        assertNull(AnchoredIdListCodec.decode(ListVal(StrVal("a"), IntVal(1))))
    }

    @Test
    fun `encode rejects an empty id list`() {
        assertFailsWith<IllegalArgumentException> { AnchoredIdListCodec.encode(emptyList(), "point") }
    }
}
