/**
 * Point-index lifecycle tests on the interpreter storage.
 *
 * - `hold_pointIndexTracksProjectionRetirementAndPublication` -- plain point reads and retained index entries follow
 *   held projection replacement, retirement and publication
 * - `retire_pointIndexKeepsSelectedChildrenAfterUnrelatedPrefix` -- retiring a fixed root and its edits keeps their
 *   plain point entries when unrelated committed children precede them
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.EntityNotExistException
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.StrVal
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class InterpretationStoragePointLifecycleTest {
    private lateinit var view: InterpretationStorage
    private val references = ReferenceEnumerationFixture()
    private var link = 0

    private fun named(name: String): Map<String, IValue> = mapOf("name" to StrVal(name))

    @BeforeTest
    fun setUp() {
        view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val source = view.addNode(named("source"))
        val target = view.addNode(named("target"))
        link = view.addEdge(source, target, "link", mapOf("p" to StrVal("base")))
    }

    @Test
    fun hold_pointIndexTracksProjectionRetirementAndPublication() {
        val change = view.openBuffer(references)
        view.atomic { view.setEdgeProperties(link, mapOf("p" to StrVal("changed"))) }
        assertEquals(StrVal("changed"), view.getEdgeProperty(link, "p"))
        change.hold()
        assertEquals(StrVal("base"), view.getEdgeProperty(link, "p"))
        assertEquals(true, change.segments.all { it.pointKeys.isEmpty() && it.pointOrder < 0 })
        view.publish(listOf(change))
        assertEquals(StrVal("changed"), view.getEdgeProperty(link, "p"))

        val allocation = view.openBuffer(references)
        val kept = view.addNode(named("kept"))
        val dropped = view.addNode(named("dropped"))
        allocation.hold()
        val oldProjection = allocation.stack.held!!.entries.values.single().projection
        assertEquals(StrVal("kept"), view.getNodeProperty(kept, "name"))
        assertEquals(StrVal("dropped"), view.getNodeProperty(dropped, "name"))

        view.retire(listOf(allocation), listOf(kept))
        val newProjection = allocation.stack.held!!.entries.values.single().projection
        assertEquals(true, oldProjection.pointKeys.isEmpty() && oldProjection.pointOrder < 0)
        assertEquals(StrVal("kept"), view.getNodeProperty(kept, "name"))
        assertFailsWith<EntityNotExistException> { view.getNodeProperty(dropped, "name") }
        view.publish(listOf(allocation))
        assertEquals(StrVal("kept"), view.getNodeProperty(kept, "name"))
        assertEquals(true, newProjection.pointKeys.isEmpty() && newProjection.pointOrder < 0)
    }

    @Test
    fun retire_pointIndexKeepsSelectedChildrenAfterUnrelatedPrefix() {
        for (width in listOf(0, 2, 4, 8)) {
            val storage = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
            val parent = storage.openBuffer(references)
            repeat(width) {
                val unrelated = storage.openBuffer()
                storage.addNode(named("unrelated"))
                unrelated.commit()
            }
            val selected = ArrayList<WriteBuffer>()
            var root = 0
            repeat(2) { index ->
                val child = storage.openBuffer()
                if (index == 0) {
                    root = storage.addNode(named("kept"))
                } else {
                    storage.atomic { storage.setNodeProperties(root, mapOf("name" to StrVal("updated"))) }
                }
                child.commit()
                selected += child
            }

            assertEquals(emptyList(), storage.retire(selected, listOf(root)))
            assertEquals(StrVal("updated"), storage.getNodeProperty(root, "name"))
            assertEquals(true, selected.flatMap(WriteBuffer::segments).all { it.pointKeys.isNotEmpty() })
            parent.discard()
            assertEquals(true, selected.flatMap(WriteBuffer::segments).all { it.pointKeys.isEmpty() })
        }
    }
}
