/**
 * - `nested writes and retired metadata preserve value and name order`: null and re-addition follow chronology,
 *   and retirement removes a committed child's metadata before its segment is pruned.
 * - `held metadata stays hidden until publication`: plain metadata reads exclude the held writer.
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.value.StrVal
import kotlin.test.Test
import kotlin.test.assertEquals

internal class MetadataPointReadTest {
    @Test
    fun `nested writes and retired metadata preserve value and name order`() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        view.setMeta("a", StrVal("base"))
        view.setMeta("b", StrVal("other"))
        val parent = view.openBuffer(ReferenceEnumerationFixture())
        val metadata = parent.stack.points.metadata
        view.setMeta("a", null)
        assertEquals(null, view.getMeta("a"))
        assertEquals(null, view.getMeta("absent"))
        val child = view.openBuffer()
        view.setMeta("c", StrVal("child"))
        child.commit()
        view.setMeta("a", StrVal("last"))
        assertEquals(listOf("b", "c", "a"), view.metaNames.toList())
        assertEquals(StrVal("last"), view.getMeta("a"))
        assertEquals(3, metadata.membershipCount)
        assertEquals(2, metadata.keyCount)

        view.retire(listOf(child), emptyList())
        assertEquals(null, view.getMeta("c"))
        assertEquals(listOf("b", "a"), view.metaNames.toList())
        assertEquals(2, metadata.membershipCount)
        assertEquals(1, metadata.keyCount)
        parent.discard()
        assertEquals(0, metadata.membershipCount)
        assertEquals(0, metadata.keyCount)
        assertEquals(StrVal("base"), view.getMeta("a"))
        assertEquals(setOf("a", "b"), view.metaNames)
        view.clear()
    }

    @Test
    fun `held metadata stays hidden until publication`() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        view.setMeta("selected", StrVal("base"))
        val writer = view.openBuffer(ReferenceEnumerationFixture())
        val metadata = writer.stack.points.metadata
        view.setMeta("selected", StrVal("held"))
        assertEquals(1, metadata.membershipCount)
        writer.hold()
        assertEquals(0, metadata.membershipCount)
        assertEquals(0, metadata.keyCount)
        assertEquals(StrVal("base"), view.getMeta("selected"))
        view.publish(listOf(writer))
        assertEquals(StrVal("held"), view.getMeta("selected"))
        view.clear()
    }
}
