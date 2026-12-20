/*
 * Tests of the positioned tag endpoint codec and length framing (design-positioned-tag-codec.md).
 *
 * - `fixed inputs produce literal expected text` -- byte-for-byte text for empty, single, pair and length framing
 * - `all three forms round trip through decode` -- empty, single and pair decode back to their node IDs
 * - `text with a colon inside the framed part stays opaque` -- colons in first or second ID do not split early
 * - `decode rejects malformed forms with IllegalStateException` -- missing/bad/overflow/short lengths, empty ID, unknown
 * - `readLengthPrefixed reads valid frames and returns null on malformed frames` -- offset, minimum length and bounds
 * - `constructor rejects empty or overlapping prefixes` -- invalid prefix configuration fails fast
 */
package edu.jhu.cobra.commons.graph

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

internal class PositionedTagCodecTest {
    private val codec = PositionedTagCodec(singlePrefix = "n:", pairPrefix = "e:")

    @Test
    fun `fixed inputs produce literal expected text`() {
        assertEquals("", codec.empty)
        assertEquals("n:node1", codec.encodeSingle("node1"))
        assertEquals("e:3:srcdst", codec.encodePair("src", "dst"))
        assertEquals("3:abc", writeLengthPrefixed("abc"))
        assertEquals("0:", writeLengthPrefixed(""))
    }

    @Test
    fun `all three forms round trip through decode`() {
        assertEquals(emptyList(), codec.decode(codec.empty))
        assertEquals(listOf("node1"), codec.decode(codec.encodeSingle("node1")))
        assertEquals(listOf("src", "dst"), codec.decode(codec.encodePair("src", "dst")))
    }

    @Test
    fun `text with a colon inside the framed part stays opaque`() {
        val encoded = codec.encodePair("a:b", "c:d")
        assertEquals("e:3:a:bc:d", encoded)
        assertEquals(listOf("a:b", "c:d"), codec.decode(encoded))
        val framed = writeLengthPrefixed("a:b") + "c:d"
        assertEquals("3:a:bc:d", framed)
        assertEquals("a:b" to 5, readLengthPrefixed(framed, offset = 0, minimumLength = 1))
    }

    @Test
    fun `decode rejects malformed forms with IllegalStateException`() {
        val malformed =
            listOf(
                "x:node",
                "n",
                "n:",
                "e:0:ab",
                "e:99999999999999999999:ab",
                "e:2147483648:ab",
                "e:x:ab",
                "e:-1:ab",
                "e:+1:ab",
                "e:2:ab",
                "e:3:ab",
                "e:2ab",
                "e::ab",
            )
        for (input in malformed) {
            val failure = assertFailsWith<IllegalStateException>(input) { codec.decode(input, "Malformed key") }
            assertEquals("Malformed key: $input", failure.message)
        }
    }

    @Test
    fun `readLengthPrefixed reads valid frames and returns null on malformed frames`() {
        assertEquals("ab" to 6, readLengthPrefixed("p:2:abrest", offset = 2, minimumLength = 1))
        assertEquals("" to 2, readLengthPrefixed("0:tail", offset = 0, minimumLength = 0))
        assertEquals("ab" to 4, readLengthPrefixed("2:ab", offset = 0, minimumLength = 1))
        val bad =
            listOf(
                "0:tail" to 1,
                "99999999999999999999:ab" to 0,
                "2147483648:ab" to 0,
                "x:ab" to 0,
                "-1:ab" to 0,
                "+1:ab" to 0,
                "3:ab" to 0,
                "2ab" to 0,
                ":ab" to 0,
            )
        for ((text, minLen) in bad) {
            assertNull(readLengthPrefixed(text, offset = 0, minimumLength = minLen), text)
        }
        assertNull(readLengthPrefixed("2:ab", offset = -1, minimumLength = 0))
        assertNull(readLengthPrefixed("2:ab", offset = 4, minimumLength = 0))
    }

    @Test
    fun `constructor rejects empty or overlapping prefixes`() {
        assertFailsWith<IllegalArgumentException> { PositionedTagCodec("", "e:") }
        assertFailsWith<IllegalArgumentException> { PositionedTagCodec("n:", "") }
        assertFailsWith<IllegalArgumentException> { PositionedTagCodec("p", "p:") }
        assertFailsWith<IllegalArgumentException> { PositionedTagCodec("p:", "p") }
    }
}
