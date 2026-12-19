/*
 * Tests of stable-key node interning (design-node-interning.md).
 *
 * - `a hit that passes validation returns the stored node without creating` -- one lookup, one validation, no creation
 * - `a hit that fails validation raises the caller error and creates nothing` -- error propagates, no creation
 * - `a miss creates and initializes once without validating` -- one lookup, one creation, no validation
 */
package edu.jhu.cobra.commons.graph

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

internal class NodeInterningTest {
    private class StubNode(
        val id: NodeID,
        var payload: String = "",
    )

    @Test
    fun `a hit that passes validation returns the stored node without creating`() {
        val stored = StubNode("k1", "ok")
        var lookups = 0
        var validations = 0
        var creations = 0

        val result =
            internNode(
                key = "k1",
                lookup = { id ->
                    lookups++
                    assertEquals("k1", id)
                    stored
                },
                validate = { existing ->
                    validations++
                    assertSame(stored, existing)
                    check(existing.payload == "ok")
                },
                create = {
                    creations++
                    StubNode(it, "new")
                },
            )

        assertSame(stored, result)
        assertEquals(1, lookups)
        assertEquals(1, validations)
        assertEquals(0, creations)
    }

    @Test
    fun `a hit that fails validation raises the caller error and creates nothing`() {
        val stored = StubNode("k2", "other")
        var lookups = 0
        var validations = 0
        var creations = 0

        val error =
            assertFailsWith<IllegalStateException> {
                internNode(
                    key = "k2",
                    lookup = {
                        lookups++
                        stored
                    },
                    validate = { existing ->
                        validations++
                        check(existing.payload == "expected") { "Key ${existing.id} holds ${existing.payload}" }
                    },
                    create = {
                        creations++
                        StubNode(it, "expected")
                    },
                )
            }

        assertEquals("Key k2 holds other", error.message)
        assertEquals(1, lookups)
        assertEquals(1, validations)
        assertEquals(0, creations)
    }

    @Test
    fun `a miss creates and initializes once without validating`() {
        val table = HashMap<NodeID, StubNode>()
        var lookups = 0
        var validations = 0
        var creations = 0

        val result =
            internNode(
                key = "k3",
                lookup = { id ->
                    lookups++
                    table[id]
                },
                validate = { validations++ },
                create = { id ->
                    creations++
                    StubNode(id).also {
                        it.payload = "initialized"
                        table[id] = it
                    }
                },
            )

        assertSame(table["k3"], result)
        assertEquals("k3", result.id)
        assertEquals("initialized", result.payload)
        assertEquals(1, lookups)
        assertEquals(0, validations)
        assertEquals(1, creations)
    }
}
