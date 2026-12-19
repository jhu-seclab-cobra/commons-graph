/**
 * Behavioral tests for the partitions a request reaches and the elements it looked up.
 *
 * - `a restricted request holds an element of a reached partition or of the global partition` -- other partitions
 *   do not count
 * - `a request without initial keys holds every element` -- null reaches every partition
 * - `reaching a partition outside the restricted set widens it to every partition` -- an unexpected visit
 * - `reaching a partition inside the restricted set keeps it restricted` -- an expected visit changes nothing
 * - `a looked-up element is held whatever its partitions` -- the explicit lookup
 */
package edu.jhu.cobra.commons.graph.partition

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

internal class PartitionMembershipTest {

    private fun request(vararg keys: String) = PartitionMembership("global", keys.toSet())

    @Test
    fun `a restricted request holds an element of a reached partition or of the global partition`() {
        val request = request("a")
        assertTrue(request.holds("e", setOf("b", "a")))
        assertTrue(request.holds("e", setOf("global")))
        assertFalse(request.holds("e", setOf("b")))
        assertFalse(request.holds("e", emptySet()))
    }

    @Test
    fun `a request without initial keys holds every element`() {
        val request = PartitionMembership("global", null)
        assertTrue(request.holds("e", setOf("b")))
        assertTrue(request.holds("e", emptySet()))
    }

    @Test
    fun `reaching a partition outside the restricted set widens it to every partition`() {
        val request = request("a")
        request.reach("b")
        assertTrue(request.holds("e", setOf("c")))
        assertTrue(request.holds("e", emptySet()))
    }

    @Test
    fun `reaching a partition inside the restricted set keeps it restricted`() {
        val request = request("a")
        request.reach("a")
        assertFalse(request.holds("e", setOf("b")))
    }

    @Test
    fun `a looked-up element is held whatever its partitions`() {
        val request = request("a")
        request.lookUp("e")
        assertTrue(request.holds("e", setOf("b")))
        assertFalse(request.holds("other", setOf("b")))
    }
}
