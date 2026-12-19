package edu.jhu.cobra.commons.graph.poset

import edu.jhu.cobra.commons.value.ListVal
import edu.jhu.cobra.commons.value.StrVal
import edu.jhu.cobra.commons.value.intVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/**
 * Unit tests for [CollapseLogCodec].
 *
 * - `keys join the prefix with the label and the numbers` -- header, link and arrival keys
 * - `header with a parent round trips through its list form` -- three-part header
 * - `header without a parent holds two parts` -- two-part header
 * - `malformed header fails with the diagnostic key` -- header check
 * - `link and arrival decode their values` -- link count and arrival pair
 * - `labelsOf names the labels a header link or arrival retains` -- retained labels per kind
 */
internal class CollapseLogCodecTest {
    private val codec = CollapseLogCodec("h_", "l_", "a_", "log")
    private val x = Label("x")
    private val p = Label("p")

    @Test
    fun `keys join the prefix with the label and the numbers`() {
        assertEquals("h_x", codec.headerKey(x))
        assertEquals("l_2_x", codec.linkKey(x, 2))
        assertEquals("a_3_1_x", codec.arrivalKey(x, 3, 1))
    }

    @Test
    fun `header with a parent round trips through its list form`() {
        val header = codec.decodeHeader(CollapseLogCodec.Header(2, 1, p).value())

        assertEquals(Triple(2, 1, p), Triple(header.count, header.arrivals, header.parent))
    }

    @Test
    fun `header without a parent holds two parts`() {
        val value = CollapseLogCodec.Header(1, 0, null).value()

        assertEquals(ListVal(listOf(1.intVal, 0.intVal)), value)
        assertNull(codec.decodeHeader(value).parent)
    }

    @Test
    fun `malformed header fails with the diagnostic key`() {
        val error = assertFailsWith<IllegalStateException> { codec.decodeHeader(ListVal(listOf(1.intVal))) }

        assertEquals("Malformed log: collapse header holds 1 parts", error.message)
    }

    @Test
    fun `link and arrival decode their values`() {
        assertEquals(4, codec.decodeLink(4.intVal))
        assertEquals(Label("c") to 2, codec.decodeArrival(ListVal(listOf(StrVal("c"), 2.intVal))))
    }

    @Test
    fun `labelsOf names the labels a header link or arrival retains`() {
        val header = CollapseLogCodec.Header(1, 0, p).value()

        assertEquals(listOf(x, p), codec.labelsOf("h_x", header))
        assertEquals(listOf(x), codec.labelsOf("l_2_x", 0.intVal))
        assertEquals(listOf(x, Label("c")), codec.labelsOf("a_3_1_x", ListVal(listOf(StrVal("c"), 0.intVal))))
        assertEquals(emptyList(), codec.labelsOf("other", 0.intVal))
    }
}
