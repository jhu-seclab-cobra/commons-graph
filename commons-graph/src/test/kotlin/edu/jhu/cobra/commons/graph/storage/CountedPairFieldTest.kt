/*
 * Tests of the counted pair field (design-counted-pair-field.md).
 *
 * - `an entry holds two texts and a count only when the count is not 0` -- entry shapes, oldest-first decode, one decode each
 * - `a repeated pair is rejected` -- uniqueness
 * - `an entry with a wrong part count is rejected` -- part count
 * - `an entry with a non-text part is rejected` -- part type
 * - `a count that is not an integer is rejected` -- count type
 * - `a decoding failure at the field boundary is an invalid argument with the failure as cause` -- boundary
 * - `references enumerate the second text then the first text from any oldest-first pairs` -- one enumeration
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.ListVal
import edu.jhu.cobra.commons.value.StrVal
import edu.jhu.cobra.commons.value.intVal
import edu.jhu.cobra.commons.value.strVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

internal class CountedPairFieldTest {
    private data class Pair2(
        val left: String,
        val right: String,
    )

    private var built = 0
    private val field =
        CountedPairField<Pair2>(
            key = "pairs",
            entry = "pair",
            firstPart = "left",
            secondPart = "right",
            first = Pair2::left,
            second = Pair2::right,
            pairOf = { left, right ->
                built++
                Pair2(left, right)
            },
        )

    // One list of weight 1 holding a single entry of the given parts.
    private fun stored(vararg parts: Any): ListVal {
        val entry: IValue = ListVal(parts.map<Any, IValue> { if (it is Int) it.intVal else it.toString().strVal })
        val tree: IValue = ListVal(entry)
        return ListVal(1.intVal, tree, ListVal())
    }

    @Test
    fun `an entry holds two texts and a count only when the count is not 0`() {
        val one = field.prepend(null, Pair2("a", "b"))
        val two = field.prepend(one, Pair2("c", "d"), 3)

        assertEquals(ListVal(StrVal("a"), StrVal("b")), (one.core[1] as ListVal).core[0])
        assertEquals(two, field.encode(linkedMapOf(Pair2("a", "b") to 0, Pair2("c", "d") to 3)))
        val decoded = field.decode(two)
        assertEquals(listOf(Pair2("a", "b") to 0, Pair2("c", "d") to 3), decoded.toList())
        assertEquals(2, built)
    }

    @Test
    fun `a repeated pair is rejected`() {
        val twice = field.prepend(field.prepend(null, Pair2("a", "b")), Pair2("a", "b"), 1)

        val failure = assertFailsWith<IllegalStateException> { field.decode(twice) }

        assertTrue("repeated pair" in failure.message.orEmpty())
    }

    @Test
    fun `an entry with a wrong part count is rejected`() {
        val failure = assertFailsWith<IllegalStateException> { field.decode(stored("a")) }

        assertTrue("pair holds 1 parts" in failure.message.orEmpty())
    }

    @Test
    fun `an entry with a non-text part is rejected`() {
        val failure = assertFailsWith<IllegalStateException> { field.decode(stored("a", 5)) }

        assertTrue("right is not a string" in failure.message.orEmpty())
    }

    @Test
    fun `a count that is not an integer is rejected`() {
        val failure = assertFailsWith<IllegalStateException> { field.decode(stored("a", "b", "three")) }

        assertTrue("count is not an integer" in failure.message.orEmpty())
    }

    @Test
    fun `a decoding failure at the field boundary is an invalid argument with the failure as cause`() {
        val failure = assertFailsWith<IllegalArgumentException> { field.decodeAtBoundary(stored("a"), "Malformed pairs") }

        assertEquals("Malformed pairs", failure.message)
        assertIs<IllegalStateException>(failure.cause)
    }

    @Test
    fun `references enumerate the second text then the first text from any oldest-first pairs`() {
        val pairs = listOf(Pair2("x", "n1"), Pair2("", "n2"))
        val storedPairs = field.encode(pairs.associateWithTo(LinkedHashMap()) { 0 })
        val ids = mapOf("n1" to 1, "n2" to 2, "x" to 7)
        val node = { text: String -> ids.getValue(text) }
        val label = { text: String -> ids[text] }

        val fromList = field.references(field.decode(storedPairs).keys.asSequence(), node, label)

        assertEquals(listOf(1, 7, 2), fromList)
        assertEquals(fromList, field.references(pairs.asSequence(), node, label))
    }
}
