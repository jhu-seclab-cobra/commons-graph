/*
 * Tests of the cell coordinates (design-cell-address.md).
 *
 * - `components are opaque text with their length` -- encode, decode and colon text
 * - `a name without a readable length is rejected` -- missing colon, non-decimal length, length past the end
 * - `a name with text after the last component or a non-canonical length is rejected` -- framing
 * - `a component and an identifier are read from one name` -- one component then the rest
 * - `an identifier read fails when it is empty or the component is unreadable` -- identifier form
 */
package edu.jhu.cobra.commons.graph.storage

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class CellCoordinatesTest {
    private val cells = CellCoordinates("cells:")

    @Test
    fun `components are opaque text with their length`() {
        val name = cells.encode("a:b", "")
        assertEquals("cells:3:a:b0:", name)
        assertEquals(listOf("a:b", ""), cells.decode(name, 2, "bad framing"))
    }

    @Test
    fun `a name without a readable length is rejected`() {
        for (name in listOf("cells:x", "cells::a", "cells:1a", "cells:9:ab", "cells:-1:")) {
            val failure = assertFailsWith<IllegalArgumentException>(name) { cells.decode(name, 1, "bad framing") }
            assertEquals("Invalid cell coordinate length", failure.message)
        }
    }

    @Test
    fun `a name with text after the last component or a non-canonical length is rejected`() {
        for (name in listOf("cells:1:ab", "cells:01:a", "cells:+1:a", "cells:1:a1:b")) {
            val failure = assertFailsWith<IllegalArgumentException>(name) { cells.decode(name, 1, "bad framing") }
            assertEquals("bad framing", failure.message)
        }
    }

    @Test
    fun `a component and an identifier are read from one name`() {
        assertEquals("ab" to "r:1", cells.decodeWithIdentifier("cells:2:abr:1", "bad cell"))
    }

    @Test
    fun `an identifier read fails when it is empty or the component is unreadable`() {
        for (name in listOf("cells:2:ab", "cells:x")) {
            val failure = assertFailsWith<IllegalStateException>(name) { cells.decodeWithIdentifier(name, "bad cell") }
            assertEquals("bad cell", failure.message)
        }
    }
}
