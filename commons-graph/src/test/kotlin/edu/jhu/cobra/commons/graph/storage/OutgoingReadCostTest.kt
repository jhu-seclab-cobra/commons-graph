/**
 * - `should keep outgoing read work independent of unrelated held buffers` counts segment and relation visits.
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.storage.ReferenceEnumerationFixture.Companion.FIXED
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.StrVal
import kotlin.test.Test
import kotlin.test.assertEquals

internal class OutgoingReadCostTest {
    @Test
    fun `should keep outgoing read work independent of unrelated held buffers`() {
        val reads = listOf(4, 16, 64).map(::outgoingRead)

        assertEquals(List(reads.size) { listOf(2, 3, 2, 0, 3) }, reads)
    }

    // One held buffer writes the read source, [unrelated] held buffers write other nodes, and an open buffer writes
    // the source again; the returned edges and the segments and relation blocks both reads visit.
    private fun outgoingRead(unrelated: Int): List<Int> {
        val base = createGraphStorage()
        val view = InterpretationStorage(base, ::graphWriteMerge)
        val references = ReferenceEnumerationFixture()
        val source = view.addNode(named("source"))
        val target = view.addNode(named("target"))
        val stored = view.addEdge(source, target, FIXED, named("stored"))
        val first = view.openBuffer(references)
        val held = view.addEdge(source, target, FIXED, named("held"))
        first.hold()
        repeat(unrelated) {
            val buffer = view.openBuffer(references)
            val other = view.addNode(named("other$it"))
            view.addEdge(other, target, FIXED, named("other$it"))
            buffer.hold()
        }
        val openBuffer = view.openBuffer()
        val open = view.addEdge(source, target, FIXED, named("open"))
        val visits = ReadVisits(openBuffer.stack)

        val plain = view.getOutgoingEdges(source)
        val supplied = view.supplied.outgoingEdges(source)

        assertEquals(setOf(stored, open), plain)
        assertEquals(setOf(stored, held, open), supplied.value)
        return listOf(plain.size, supplied.value.size, supplied.suppliers.size) + visits.counts()
    }

    private fun named(name: String): Map<String, IValue> = mapOf("name" to StrVal(name))
}

// Counts the segments a read walks (open segments, held projections and held visible copies) and the relation blocks
// it folds, without a product observer API.
private class ReadVisits(stack: BufferStack) {
    private var segments = 0
    private var blocks = 0

    init {
        val counted = CountedSegments(stack.segments) { segments++ }
        val field = BufferStack::class.java.getDeclaredField("segments")
        field.isAccessible = true
        field.set(stack, counted)
        val viewField = HeldWrites::class.java.getDeclaredField("view").apply { isAccessible = true }
        for (entry in checkNotNull(stack.held).entries.values) {
            viewField.set(entry, CountedSegments(entry.view) { segments++ })
        }
        val effects = stack.points.relationEffects
        for (name in listOf("relations", "suppliedRelations")) {
            val index = RelationEffects::class.java.getDeclaredField(name).apply { isAccessible = true }
            @Suppress("UNCHECKED_CAST")
            val original = index.get(effects) as Map<RelationKey, LinkedHashMap<Segment, RelationBlock>>
            index.set(effects, CountedRelations(original) { blocks += it })
        }
    }

    fun counts(): List<Int> = listOf(segments, blocks)
}

private class CountedRelations(
    items: Map<RelationKey, LinkedHashMap<Segment, RelationBlock>>,
    private val visit: (Int) -> Unit,
) : HashMap<RelationKey, LinkedHashMap<Segment, RelationBlock>>(items) {
    override fun get(key: RelationKey): LinkedHashMap<Segment, RelationBlock>? =
        super.get(key)?.also { visit(it.size) }
}

// The segment list of a buffer stack that reports each element an iteration or an index read visits.
private class CountedSegments(items: Collection<Segment>, private val visit: () -> Unit) : ArrayList<Segment>(items) {
    override fun get(index: Int): Segment = super.get(index).also { visit() }

    override fun iterator(): MutableIterator<Segment> = listIterator()

    override fun listIterator(): MutableListIterator<Segment> = listIterator(0)

    override fun listIterator(index: Int): MutableListIterator<Segment> {
        val inner = super.listIterator(index)
        return object : MutableListIterator<Segment> by inner {
            override fun next(): Segment = inner.next().also { visit() }

            override fun previous(): Segment = inner.previous().also { visit() }
        }
    }
}
