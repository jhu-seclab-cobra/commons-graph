/**
 * Tests of the whole-set admission of a publication on an [InterpretationStorage]: every check runs before the first
 * change, the writes of buffers outside the group are protected, and a raw revert of the underlying storage after the
 * release of every buffer succeeds with notices in logical IDs.
 *
 * - `publish_earlyValidActionAndLateConflictChangeNothing` -- a conflict found last leaves the storage, the buffers,
 *   the bindings, the metadata and the listeners as they were
 * - `publish_refusesABufferThatIsNotHeld` -- an open or published buffer cannot be published
 * - `publish_refusesToDeleteAnEdgeAnOutsideBufferWrote` -- the deletion fails; without the outside write it succeeds
 * - `publish_refusesToRemoveMetadataAnOutsideBufferWrote` -- the same for a metadata name
 * - `revert_baseAfterPublicationRemovesPublishedEntitiesInLogicalIds` -- the raw revert succeeds after the release
 * - `revert_baseAfterDiscardOfHeldBufferHasNothingToUndo` -- discarding a held buffer leaves the base untouched
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.storage.IStorage.EdgeStructure
import edu.jhu.cobra.commons.value.IntVal
import edu.jhu.cobra.commons.value.StrVal
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

internal class InterpretationStorageInvalidationTest {
    private lateinit var base: LayeredContentStorage
    private lateinit var view: InterpretationStorage
    private lateinit var probe: StorageProbe
    private val notices = mutableListOf<RevertNotice>()
    private val references = ReferenceEnumerationFixture()
    private var stored = 0
    private var other = 0

    @BeforeTest
    fun setUp() {
        base = createGraphStorage()
        view = InterpretationStorage(base, ::graphWriteMerge)
        probe = StorageProbe(view, base, notices)
        stored = view.addNode(mapOf("name" to StrVal("stored")))
        other = view.addNode(mapOf("name" to StrVal("other")))
        view.addRevertListener { notices += it }
    }

    private fun held(writes: () -> Unit): HoldableBuffer =
        view.openBuffer(references).also {
            writes()
            it.hold()
        }

    @Test
    fun publish_earlyValidActionAndLateConflictChangeNothing() {
        val changer = held { view.atomic { view.setNodeProperties(stored, mapOf("name" to StrVal("x"))) } }
        var added = 0
        val valid =
            held {
                added = view.addNode(mapOf("name" to StrVal("added")))
                view.addEdge(added, stored, "link", emptyMap())
                view.setMeta("valid_meta", IntVal(1))
            }
        val late = held { view.atomic { view.setNodeProperties(stored, mapOf("name" to StrVal("y"))) } }
        view.publish(listOf(changer))
        val nodesBefore = base.nodeIDs.toSet()
        val edgesBefore = base.edgeIDs.toSet()
        notices.clear()

        probe.assertConflict("late conflict", Refusal(listOf(valid, late))) { view.publish(listOf(valid, late)) }

        assertEquals(
            listOf<Any?>(
                nodesBefore,
                edgesBefore,
                null,
                StrVal("x"),
                true,
                listOf(WriteBuffer.State.HELD, WriteBuffer.State.HELD),
            ),
            listOf(
                base.nodeIDs.toSet(),
                base.edgeIDs.toSet(),
                base.getMeta("valid_meta"),
                view.getNodeProperty(stored, "name"),
                view.containsNode(added) && added < 0,
                listOf(valid.state, late.state),
            ),
        )
        assertEquals(emptyList(), notices)
        assertEquals(setOf(stored, other, added), view.nodeIDs)
        assertEquals(valid, view.nodeSupplier(added))
    }

    @Test
    fun publish_refusesABufferThatIsNotHeld() {
        val open = view.openBuffer(references)
        probe.assertRefused("open", Refusal(listOf(open))) { view.publish(listOf(open)) }
        open.discard()
        val published = held { view.addNode(mapOf("name" to StrVal("n"))) }
        view.publish(listOf(published))

        probe.assertRefused("published", Refusal(listOf(published))) { view.publish(listOf(published)) }
    }

    @Test
    fun publish_refusesToDeleteAnEdgeAnOutsideBufferWrote() {
        val edge = view.addEdge(stored, other, "link", mapOf("p" to StrVal("v")))
        val spare = view.addEdge(other, stored, "link", mapOf("p" to StrVal("v")))
        val writer = held { view.atomic { view.setEdgeProperties(edge, mapOf("p" to StrVal("w"))) } }
        val remover =
            held {
                view.atomic { view.deleteEdge(edge) }
                view.atomic { view.deleteEdge(spare) }
            }
        val edgesBefore = base.edgeIDs.toSet()
        notices.clear()

        probe.assertRefused("edge removal", Refusal(listOf(writer, remover))) { view.publish(listOf(remover)) }

        assertEquals(
            Triple(edgesBefore, WriteBuffer.State.HELD, emptyList<RevertNotice>()),
            Triple(base.edgeIDs.toSet(), remover.state, notices),
        )
        view.publish(listOf(writer))
        view.publish(listOf(remover))
        assertEquals(Pair(false, false), view.containsEdge(edge) to view.containsEdge(spare))
    }

    @Test
    fun publish_refusesToRemoveMetadataAnOutsideBufferWrote() {
        view.setMeta("kept", IntVal(1))
        val remover = held { view.setMeta("kept", null) }
        val writer = view.openBuffer(references)
        view.setMeta("kept", IntVal(2))

        probe.assertRefused("meta removal", Refusal(listOf(remover, writer))) { view.publish(listOf(remover)) }

        assertEquals(IntVal(1), base.getMeta("kept"))
        writer.discard()
        view.publish(listOf(remover))
        assertEquals(null, base.getMeta("kept"))
    }

    @Test
    fun revert_baseAfterPublicationRemovesPublishedEntitiesInLogicalIds() {
        base.freeze()
        var added = 0
        var edge = 0
        val buffer =
            held {
                added = view.addNode(mapOf("name" to StrVal("added")))
                edge = view.addEdge(added, stored, "link", emptyMap())
            }
        view.publish(listOf(buffer))
        notices.clear()

        base.atomic { base.clearActiveLayer() }

        assertEquals(
            RevertNotice(
                removed = StorageEntityIds(setOf(added), setOf(edge)),
                restored = StorageEntityIds(setOf(stored), emptySet()),
                edgeStructuresBefore = mapOf(edge to EdgeStructure(added, stored, "link")),
            ),
            notices.single(),
        )
        assertFalse(view.containsNode(added) || view.containsEdge(edge))
    }

    @Test
    fun revert_baseAfterDiscardOfHeldBufferHasNothingToUndo() {
        base.freeze()
        val buffer = held { view.addNode(mapOf("name" to StrVal("added"))) }
        buffer.discard()
        notices.clear()

        base.atomic { base.clearActiveLayer() }

        assertEquals(setOf(stored, other), view.nodeIDs)
        assertEquals(emptyList<Int>(), notices.flatMap { it.removed.nodes })
    }
}
