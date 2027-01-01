package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.strVal
import kotlin.test.Test
import kotlin.test.assertEquals

/** The ACTIVE reads of an edge a write buffer deletes: no row and no property, before and after publication. */
internal class ActiveEdgeDeletionTest {
    private val access = createGraphStorage()
    private val view = InterpretationStorage(access, ::graphWriteMerge)
    private val first = view.addNode()
    private val second = view.addNode()
    private val absent = listOf(null, null, null, null, false)

    @Test
    fun `an edge added and deleted in one buffer has no active row`() {
        val buffer = view.openBuffer()
        val edge = addEdge()
        assertEquals(present("added".strVal), activeReads(edge))
        delete(edge)
        assertEquals(absent, activeReads(edge))
        buffer.commit()
        assertEquals(absent, activeReads(edge))
    }

    @Test
    fun `an edge deleted in a nested buffer has no active row until that buffer is discarded`() {
        val outer = view.openBuffer()
        val edge = addEdge()
        val discarded = view.openBuffer()
        delete(edge)
        assertEquals(absent, activeReads(edge))
        discarded.discard()
        assertEquals(present("added".strVal), activeReads(edge))
        val committed = view.openBuffer()
        delete(edge)
        committed.commit()
        assertEquals(absent, activeReads(edge))
        outer.commit()
        assertEquals(absent, activeReads(edge))
    }

    @Test
    fun `a stored edge deleted in a buffer has no active row`() {
        val edge = addEdge()
        assertEquals(present("added".strVal), activeReads(edge))
        val buffer = view.openBuffer()
        delete(edge)
        assertEquals(absent, activeReads(edge))
        buffer.commit()
        assertEquals(absent, activeReads(edge))
    }

    @Test
    fun `a frozen edge changed and deleted in one buffer keeps only its frozen row`() {
        val edge = addEdge()
        access.freeze()
        val buffer = view.openBuffer()
        change(edge, "changed".strVal)
        assertEquals(present("changed".strVal), activeReads(edge))
        delete(edge)
        assertEquals(absent, activeReads(edge))
        assertEquals(mapOf("p" to "added".strVal), view.getEdgeProperties(edge, StorageLayer.FROZEN))
        buffer.commit()
        assertEquals(absent, activeReads(edge))
    }

    @Test
    fun `a removed property of a live edge is present in the active layer without a value`() {
        val edge = addEdge()
        access.freeze()
        view.openBuffer()
        change(edge, null)
        val empty = emptyMap<String, IValue>()
        assertEquals(listOf(empty, empty, null, null, true), activeReads(edge))
    }

    private fun addEdge(): Int = view.addEdge(first, second, "link", mapOf("p" to "added".strVal))

    private fun change(edge: Int, value: IValue?) = view.atomic { view.setEdgeProperties(edge, mapOf("p" to value)) }

    private fun delete(edge: Int) = view.atomic { view.deleteEdge(edge) }

    private fun present(value: IValue): List<Any?> {
        val row = mapOf("p" to value)
        return listOf(row, row, value, value, true)
    }

    private fun activeReads(edge: Int): List<Any?> = listOf(
        view.getEdgeContents(edge, StorageLayer.ACTIVE)?.mapValues { it.value.snapshot() },
        view.getEdgeProperties(edge, StorageLayer.ACTIVE),
        view.getEdgeContent(edge, "p", StorageLayer.ACTIVE)?.snapshot(),
        view.getEdgeProperty(edge, "p", StorageLayer.ACTIVE),
        view.hasActiveEdgeProperty(edge, "p"),
    )
}
