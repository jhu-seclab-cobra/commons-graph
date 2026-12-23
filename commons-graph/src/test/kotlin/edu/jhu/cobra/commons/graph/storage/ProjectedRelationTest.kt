/**
 * Exact adjacency across ordinary and held writes.
 * - `selected reads ignore unrelated writes and sources` counts the rows returned for a hit and a miss.
 * - `two kinds select two blocks and release their records` checks append work, ordering and retirement.
 * - `retiring a cancellation keeps surviving ordinals` checks the original order across three writers.
 * - `publication releases projected records` checks cleanup after nested discard.
 * - `refused groups preserve both held writes` checks both publication orders.
 * - `restoring an edge prevents a second attachment` checks refusal after a layer change.
 * - `missing projected fields leave storage unchanged` checks refusal before attachment.
 * - `admission visits only the conflicting records` excludes unrelated sources, keys and edits.
 * - `admission visits each replacement once` counts repeated changes to one target.
 * - `admission skips retired records` checks that only the surviving target is visited.
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.value.strVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

internal class ProjectedRelationTest {
    private val widths = listOf(0, 2, 4, 8)

    private class Fixture {
        private val projection = AdjacencyProjection("link", "kind", "key")
        val physical = LayeredStorageImpl(StorageSchema(emptyList()), projection)
        val base = StorageAccess(physical)
        val view = InterpretationStorage(base, ::graphWriteMerge)
        val source = view.addNode()
        val other = view.addNode()
        val refs = ReferenceEnumerationFixture()
        val probe = StorageProbe(view, base, emptyList())
        val stack = probe.stack

        fun append(kind: String = "a", key: String = "selected", from: Int = source): Int {
            val target = view.addNode(mapOf("kind" to kind.strVal, "key" to key.strVal))
            return view.attachExact(from, target)
        }

        fun read(key: String = "selected"): List<Int> =
            view.supplied.exactOutgoing(source, setOf("a".strVal, "b".strVal), key.strVal).value.toList()

        fun edit(index: Int) = view.atomic { view.setNodeProperties(other, mapOf("note" to "value$index".strVal)) }

        fun ordinals(): Set<Pair<Int, Long>> = relationSnapshot(stack).values.flatMap { block ->
            block.records.map { it to block.block.segment.relationMembership.getValue(it).ordinal }
        }.toSet()
    }

    @Test
    fun `selected reads ignore unrelated writes and sources`() {
        for (dimension in listOf("held", "open", "sources")) {
            val samples = widths.map { width ->
                val fixture = Fixture()
                val root = fixture.view.openBuffer(fixture.refs)
                val child = fixture.view.openBuffer()
                val edge = fixture.append()
                val target = fixture.view.getEdgeStructure(edge).dst
                child.commit()
                fixture.view.atomic { fixture.view.setNodeProperties(target, mapOf("note" to "complete".strVal)) }
                root.hold()
                repeat(width) { index ->
                    when (dimension) {
                        "held" -> fixture.view.openBuffer(fixture.refs).also { fixture.edit(index) }.hold()
                        "open" -> {
                            fixture.view.openBuffer()
                            fixture.edit(index)
                        }
                        else -> fixture.append(from = fixture.view.addNode())
                    }
                }
                val before = fixture.probe.snapshot(listOf(root, child))
                val visits = RelationVisits(fixture.stack)
                assertEquals(listOf(edge), fixture.read())
                assertEquals(emptyList(), fixture.read("missing"))
                assertEquals(setOf(root, child), fixture.view.supplied.nodeContents(target).suppliers)
                val counts = visits.counts()
                assertEquals(before, fixture.probe.snapshot(listOf(root, child)))
                counts
            }
            assertEquals(List(widths.size) { samples.first() }, samples, dimension)
        }
    }

    @Test
    fun `two kinds select two blocks and release their records`() {
        val samples = widths.map { width ->
            val fixture = Fixture()
            val root = fixture.view.openBuffer(fixture.refs)
            val expected = listOf(fixture.append("b"), fixture.append("a"))
            root.hold()
            assertEquals(listOf(0L, 1L), root.segments.flatMap { it.relationMembership.values }.map { it.ordinal })
            val noise = List(width) { index ->
                val buffer = fixture.view.openBuffer(fixture.refs)
                val before = relationSnapshot(fixture.stack)
                fixture.append(key = "other$index")
                val incidences = PROJECTED_RELATION_INCIDENCES
                val delta = relationDelta(before, relationSnapshot(fixture.stack))
                assertEquals(listOf(incidences, 0, 0, incidences, 0), delta)
                buffer.hold()
                buffer
            }
            assertTrue(fixture.ordinals().all { it.second >= 0 })
            val visits = RelationVisits(fixture.stack)
            assertEquals(expected, fixture.read())
            assertEquals(listOf(2, 2, 2), visits.relations())
            val counts = visits.counts()
            fixture.view.retire(noise + root, emptyList())
            assertEquals(emptyMap(), relationSnapshot(fixture.stack))
            assertEquals(0, (noise + root).sumOf { buffer -> buffer.segments.sumOf { it.relationMembership.size } })
            assertEquals(0, fixture.stack.segments.sumOf { it.relationMembership.size })
            counts
        }
        assertEquals(List(widths.size) { samples.first() }, samples)
    }

    @Test
    fun `retiring a cancellation keeps surviving ordinals`() {
        val fixture = Fixture()
        val stored = fixture.append()
        fun held(kind: String): Int {
            val root = fixture.view.openBuffer(fixture.refs)
            val edge = fixture.view.addEdge(fixture.source, fixture.view.addNode(
                mapOf("kind" to kind.strVal, "key" to "selected".strVal),
            ), "link")
            root.hold()
            return edge
        }
        val first = held("b")
        val middle = fixture.view.openBuffer(fixture.refs)
        val canceled = fixture.view.addEdge(fixture.source, fixture.view.addNode(
            mapOf("kind" to "a".strVal, "key" to "selected".strVal),
        ), "link")
        val child = fixture.view.openBuffer()
        fixture.view.atomic { fixture.view.deleteEdge(canceled) }
        child.commit()
        middle.hold()
        val last = held("b")
        assertEquals(listOf(stored, first, last), fixture.read())
        val before = fixture.ordinals()
        fixture.view.retire(listOf(child), emptyList())
        assertEquals(listOf(stored, first, canceled, last), fixture.read())
        assertTrue(before.containsAll(fixture.ordinals()))
    }

    @Test
    fun `publication releases projected records`() {
        val fixture = Fixture()
        val root = fixture.view.openBuffer(fixture.refs)
        val child = fixture.view.openBuffer()
        val edge = fixture.append()
        child.commit()
        val removal = fixture.view.openBuffer()
        fixture.view.atomic { fixture.view.deleteEdge(edge) }
        removal.discard()
        root.hold()
        fixture.view.publish(listOf(root))
        assertEquals(emptyMap(), relationSnapshot(fixture.stack))
        assertEquals(listOf(edge), fixture.read())
    }

    @Test
    fun `refused groups preserve both held writes`() {
        for (reverse in listOf(false, true)) {
            val fixture = Fixture()
            val held = List(2) {
                val buffer = fixture.view.openBuffer(fixture.refs)
                fixture.append()
                buffer.hold()
                buffer
            }
            val group = if (reverse) held.reversed() else held
            fixture.probe.assertRefused("reverse=$reverse", Refusal(group)) { fixture.view.publish(group) }
        }
    }

    @Test
    fun `restoring an edge prevents a second attachment`() {
        val fixture = Fixture()
        val edge = fixture.append()
        fixture.physical.freeze()
        fixture.view.atomic { fixture.view.deleteEdge(edge) }
        val held = fixture.view.openBuffer(fixture.refs)
        fixture.append()
        held.hold()
        fixture.physical.atomic { fixture.physical.clearActiveLayer() }
        fixture.probe.assertRefused("restored edge", Refusal(listOf(held))) {
            fixture.view.publish(listOf(held))
        }
    }

    @Test
    fun `missing projected fields leave storage unchanged`() {
        val fixture = Fixture()
        val target = fixture.view.addNode()
        fixture.probe.assertRejected<IllegalArgumentException>("missing kind and key") {
            fixture.view.attachExact(fixture.source, target)
        }
    }

    @Test
    fun `admission visits only the conflicting records`() {
        for (dimension in listOf("keys", "sources", "held", "ordinary")) {
            for (width in widths) {
                val fixture = Fixture()
                val view = fixture.view
                repeat(width) { index ->
                    when (dimension) {
                        "keys" -> fixture.append(key = "other$index")
                        "sources" -> fixture.append(from = view.addNode())
                        "held" -> view.openBuffer(fixture.refs).also { fixture.edit(index) }.hold()
                    }
                }
                val held = view.openBuffer(fixture.refs)
                fixture.append()
                held.hold()
                val ordinary = view.openBuffer()
                if (dimension == "ordinary") repeat(width) { index ->
                    view.openBuffer().also { fixture.edit(index) }.commit()
                }
                fixture.append()
                val visits = RelationVisits(fixture.stack)
                fixture.probe.assertRefused(dimension, Refusal(listOf(held, ordinary), open = ordinary)) {
                    ordinary.commit()
                }
                assertEquals(listOf(1, 2, 2), visits.relations())
            }
        }
    }

    @Test
    fun `admission visits each replacement once`() {
        for (width in widths) {
            val fixture = Fixture()
            val view = fixture.view
            val root = view.openBuffer()
            var edge = fixture.append()
            val target = view.getEdgeStructure(edge).dst
            repeat(width) {
                val child = view.openBuffer()
                view.atomic { view.deleteEdge(edge) }
                edge = view.attachExact(fixture.source, target)
                child.commit()
            }
            val visits = RelationVisits(fixture.stack)
            root.commit()
            assertEquals(listOf(1, width + 1, 2 * width + 1), visits.relations())
        }
    }

    @Test
    fun `admission skips retired records`() {
        val fixture = Fixture()
        val obsolete = fixture.view.openBuffer(fixture.refs)
        fixture.append()
        obsolete.hold()
        val retained = fixture.view.openBuffer(fixture.refs)
        fixture.append()
        retained.hold()
        fixture.view.retire(listOf(obsolete), emptyList())
        val visits = RelationVisits(fixture.stack)
        fixture.view.publish(listOf(retained))
        assertEquals(listOf(1, 1, 1), visits.relations())
    }
}
