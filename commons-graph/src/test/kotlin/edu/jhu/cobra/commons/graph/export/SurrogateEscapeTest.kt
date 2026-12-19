/*
 * Behavioral tests for the escape of unpaired surrogate units in a JSON text.
 *
 * - `an unpaired high unit is escaped in lowercase hexadecimal` -- also at the end of the text
 * - `an unpaired low unit is escaped in lowercase hexadecimal` -- the text of a byte outside UTF-8
 * - `a surrogate pair stays raw` -- and a reversed pair is two unpaired units
 * - `a text without an unpaired unit is returned as it is` -- the same instance
 */
package edu.jhu.cobra.commons.graph.export

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

internal class SurrogateEscapeTest {
    @Test
    fun `an unpaired high unit is escaped in lowercase hexadecimal`() {
        assertEquals("{\"k\":\"a\\ud800b\"}", "{\"k\":\"a\uD800b\"}".escapeUnpairedSurrogates())
        assertEquals("x\\udbff", "x\uDBFF".escapeUnpairedSurrogates())
    }

    @Test
    fun `an unpaired low unit is escaped in lowercase hexadecimal`() {
        assertEquals("\\udc80\\udcff", "\uDC80\uDCFF".escapeUnpairedSurrogates())
    }

    @Test
    fun `a surrogate pair stays raw`() {
        val pair = "a😀b"
        assertEquals(pair, pair.escapeUnpairedSurrogates())
        assertEquals("\\ude00\\ud83d", "\uDE00\uD83D".escapeUnpairedSurrogates())
        assertEquals("😀\\udc80😀", "😀\uDC80😀".escapeUnpairedSurrogates())
    }

    @Test
    fun `a text without an unpaired unit is returned as it is`() {
        val text = "plain {\"k\": 1}"
        assertSame(text, text.escapeUnpairedSurrogates())
    }
}
