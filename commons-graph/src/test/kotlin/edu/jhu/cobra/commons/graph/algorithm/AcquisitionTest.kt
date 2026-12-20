/*
 * - `all found values are validated and reused` excludes creation.
 * - `all missing keys are created in order` includes a null key.
 * - `a later validation failure prevents creation` checks an earlier missing key.
 * - `lookup and validation alternate before creation` checks mixed positions and callback order.
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class AcquisitionTest {
    @Test
    fun `all found values are validated and reused`() {
        val checked = mutableListOf<Int>()
        val values = acquireAll(
            keys = listOf(1, 2),
            lookup = { it * 2 },
            validate = { checked += it },
            create = { error("Unexpected creation") },
        )
        assertEquals(listOf(2, 4), checked)
        assertEquals(checked, values)
    }

    @Test
    fun `all missing keys are created in order`() {
        val values = acquireAll(
            keys = listOf(null, "b"),
            lookup = { null },
            validate = { error("Unexpected validation") },
            create = { it ?: "a" },
        )
        assertEquals(listOf("a", "b"), values)
    }

    @Test
    fun `a later validation failure prevents creation`() {
        assertFailsWith<IllegalArgumentException> {
            acquireAll(
                keys = listOf(1, 2),
                lookup = { it.takeIf { key -> key == 2 } },
                validate = { throw IllegalArgumentException() },
                create = { error("Unexpected creation") },
            )
        }
    }

    @Test
    fun `lookup and validation alternate before creation`() {
        val calls = mutableListOf<String>()
        val values = acquireAll(
            keys = listOf(1, 2, 3),
            lookup = { key ->
                calls += "read $key"
                key.takeIf { it == 2 }
            },
            validate = { calls += "check $it" },
            create = { key -> key.also { calls += "create $it" } },
        )
        assertEquals(listOf("read 1", "read 2", "check 2", "read 3", "create 1", "create 3"), calls)
        assertEquals(listOf(1, 2, 3), values)
    }
}
