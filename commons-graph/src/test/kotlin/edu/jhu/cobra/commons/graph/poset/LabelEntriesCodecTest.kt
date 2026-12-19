package edu.jhu.cobra.commons.graph.poset

import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.ListVal
import edu.jhu.cobra.commons.value.StrVal
import edu.jhu.cobra.commons.value.intVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Unit tests for [LabelEntriesCodec].
 *
 * - `key and labelOf map a label to its property name and back` -- prefix naming
 * - `absent property decodes as an own entry at count 0` -- absent entry
 * - `pair decodes as an own entry` -- `[first, latest]`
 * - `cut marker alone decodes as a cut label and with counts as a cut own label` -- cut forms
 * - `malformed entry fails with the diagnostic key` -- error text
 * - `decode passes origins through unchanged` -- opaque origins
 * - `owns is true for absent pair and cut own entries and false for a cut-only entry` -- ownership
 * - `encode omits a label first written at count 0 and encodes the other forms` -- stored value per form
 * - `changes skips a value equal to the row and deletes a property of a dropped label` -- sparse writes
 * - `changes of a fresh row writes every stored label` -- fresh row
 */
internal class LabelEntriesCodecTest {
    private val codec = LabelEntriesCodec<String>("e_", "cut", "entries")
    private val a = Label("a")
    private val b = Label("b")

    private fun pair(
        first: Int,
        latest: Int,
    ): ListVal = ListVal(listOf(first.intVal, latest.intVal))

    @Test
    fun `key and labelOf map a label to its property name and back`() {
        assertEquals("e_a", codec.key(a))
        assertEquals(a, codec.labelOf("e_a"))
        assertNull(codec.labelOf("labels"))
    }

    @Test
    fun `absent property decodes as an own entry at count 0`() {
        val history = codec.decode(setOf(a), { null })

        assertEquals(mapOf(a to LabelOwnEntry(0, 0)), history.own)
        assertTrue(history.cuts.isEmpty())
    }

    @Test
    fun `pair decodes as an own entry`() {
        val history = codec.decode(setOf(a), { pair(1, 3) })

        assertEquals(mapOf(a to LabelOwnEntry(1, 3)), history.own)
    }

    @Test
    fun `cut marker alone decodes as a cut label and with counts as a cut own label`() {
        val values = mapOf("e_a" to ListVal(listOf(StrVal("cut"))), "e_b" to ListVal(listOf(StrVal("cut"), 1.intVal, 2.intVal)))
        val history = codec.decode(setOf(a, b), values::get)

        assertEquals(setOf(a, b), history.cuts)
        assertEquals(mapOf(b to LabelOwnEntry(1, 2)), history.own)
    }

    @Test
    fun `malformed entry fails with the diagnostic key`() {
        val error = assertFailsWith<IllegalStateException> { codec.decode(setOf(a), { ListVal(listOf(1.intVal)) }) }

        assertEquals("Malformed entries: entry of a holds 1 parts", error.message)
    }

    @Test
    fun `decode passes origins through unchanged`() {
        val origins = mapOf("w" to 2)

        assertEquals(origins, codec.decode(setOf(a), { null }, origins).origins)
    }

    @Test
    fun `owns is true for absent pair and cut own entries and false for a cut-only entry`() {
        assertTrue(codec.owns(null))
        assertTrue(codec.owns(pair(1, 2)))
        assertTrue(codec.owns(ListVal(listOf(StrVal("cut"), 1.intVal, 2.intVal))))
        assertFalse(codec.owns(ListVal(listOf(StrVal("cut")))))
    }

    @Test
    fun `encode omits a label first written at count 0 and encodes the other forms`() {
        val history =
            LabelHistory<String>(
                own = mapOf(a to LabelOwnEntry(0, 0), b to LabelOwnEntry(1, null)),
                cuts = setOf(a),
            )

        assertEquals(ListVal(listOf(StrVal("cut"), 0.intVal, 0.intVal)), codec.encode(a, history))
        assertEquals(pair(1, 1), codec.encode(b, history))
        assertNull(codec.encode(b, LabelHistory<String>(own = mapOf(b to LabelOwnEntry(0, 0)))))
    }

    @Test
    fun `changes skips a value equal to the row and deletes a property of a dropped label`() {
        val row = mapOf<String, IValue>("e_a" to pair(1, 2), "e_b" to pair(1, 1))
        val updated = LabelHistory<String>(own = mapOf(a to LabelOwnEntry(1, 2)))

        assertEquals(mapOf<String, IValue?>("e_b" to null), codec.changes(setOf(a, b), updated, row::get, fresh = false))
    }

    @Test
    fun `changes of a fresh row writes every stored label`() {
        val updated = LabelHistory<String>(own = mapOf(a to LabelOwnEntry(0, 0)))

        assertEquals(mapOf<String, IValue?>("e_a" to null), codec.changes(emptySet(), updated, { null }, fresh = true))
    }
}
