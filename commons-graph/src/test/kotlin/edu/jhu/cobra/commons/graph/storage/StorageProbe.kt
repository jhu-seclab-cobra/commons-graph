/**
 * The complete state of an [InterpretationStorage] a refusal must leave as it was: the underlying storage, the view,
 * the notices, the buffer stack (top, held registry with each held buffer's before-images, derived sets, view and
 * projection, every segment's private records), the logical ID bindings, the lazily built holding parts and merge
 * laws (by identity), each named buffer (state, committed children, segments, pins) and the target of a transfer.
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.MergeConflictException
import edu.jhu.cobra.commons.value.IValue
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

/**
 * What a refusal check looks at besides the view: the [buffers] whose state must not change, the [target] of a
 * transfer, and the [open] buffer whose commit was refused, which stays the OPEN top with its committed children.
 */
internal class Refusal(
    val buffers: List<WriteBuffer> = emptyList(),
    val target: IStorage? = null,
    val open: WriteBuffer? = null,
)

internal data class StorageState(
    val nodes: Map<Int, Map<String, IValue>>,
    val edges: Map<Int, Pair<IStorage.EdgeStructure, Map<String, IValue>>>,
    val meta: Map<String, IValue?>,
)

internal data class WritesState(
    val added: Map<Int, Map<String, IValue?>>,
    val changed: Map<Int, Map<String, IValue?>>,
    val deleted: Set<Int>,
)

internal data class SegmentState(
    val owner: WriteBuffer,
    val nodes: WritesState,
    val edges: WritesState,
    val structures: Map<Int, IStorage.EdgeStructure>,
    val relationMembership: Map<Int, RelationMembership>,
    val meta: Map<String, IValue?>,
)

internal data class ImagesState(
    val nodes: Map<Int, Map<String, IValue?>>,
    val edges: Map<Int, Map<String, IValue?>>,
    val meta: Map<String, IValue?>,
)

internal data class BufferState(
    val buffer: WriteBuffer,
    val state: WriteBuffer.State,
    val committed: List<WriteBuffer>,
    val segments: List<SegmentState>,
    val pins: List<Pair<SegmentState, ImagesState>>?,
)

internal data class HeldEntryState(
    val buffer: HoldableBuffer,
    val own: List<SegmentState>,
    val before: ImagesState,
    val derived: List<Set<Int>>,
    val view: List<SegmentState>,
    val projection: Pair<Segment, SegmentState>,
)

internal data class IdState(val next: Int, val toBase: Map<Int, Int>, val toLogical: Map<Int, Int>)

/** The lazily built parts of the view, by identity, and whether each exists. */
internal data class CachedParts(
    val supplied: SuppliedReads?,
    val reads: ViewReads?,
    val merge: WriteMerge?,
    val holdingReady: Boolean,
    val mergeReady: Boolean,
)

internal data class Snapshot(
    val base: StorageState,
    val view: StorageState,
    val notices: Int,
    val top: WriteBuffer?,
    val registry: HeldBuffers?,
    val entries: List<HeldEntryState>,
    val projections: Set<Segment>,
    val segments: List<SegmentState>,
    val ids: List<IdState>,
    val cached: CachedParts,
    val index: Map<String, Set<String>>,
    val buffers: List<BufferState>,
    val target: StorageState?,
)

internal class StorageProbe(
    private val view: InterpretationStorage,
    private val base: IStorage,
    private val notices: List<RevertNotice>,
) {
    /** The buffer stack of the view. */
    val stack: BufferStack get() = field("stack", view) as BufferStack

    /** The merge laws of the view; null until a holdable buffer first opens. */
    val merge: WriteMerge? get() = field("merge", view) as WriteMerge?

    /** Graph index answers by name. */
    var indexes: () -> Map<String, Set<String>> = { emptyMap() }

    private fun field(
        name: String,
        owner: Any,
    ): Any? = owner.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(owner)

    @Suppress("UNCHECKED_CAST")
    private fun ids(owner: Any): IdState =
        IdState(
            field("next", owner) as Int,
            (field("toBase", owner) as Map<Int, Int>).toMap(),
            (field("toLogical", owner) as Map<Int, Int>).toMap(),
        )

    private fun storage(storage: IStorage): StorageState =
        StorageState(
            storage.nodeIDs.associateWith { storage.getNodeProperties(it) },
            storage.edgeIDs.associateWith { storage.getEdgeStructure(it) to storage.getEdgeProperties(it) },
            storage.metaNames.associateWith { storage.getMeta(it) },
        )

    private fun viewState(): StorageState =
        StorageState(
            view.nodeIDs.associateWith { view.getNodeProperties(it) },
            view.edgeIDs.associateWith { view.getEdgeStructure(it) to view.getEdgeProperties(it) },
            view.metaNames.associateWith { view.getMeta(it) },
        )

    private fun EntityWrites.state() =
        WritesState(
            added.mapValues { it.value.mapValues { entry -> entry.value?.snapshot() } },
            changed.mapValues { it.value.mapValues { entry -> entry.value?.snapshot() } },
            deleted.toSet(),
        )

    private fun Segment.state() =
        SegmentState(
            owner,
            nodes.state(),
            edges.state(),
            structures.toMap(),
            relationMembership.toMap(),
            meta.toMap(),
        )

    private fun BeforeImages.state() =
        ImagesState(
            nodes.mapValues { it.value.mapValues { entry -> entry.value?.snapshot() } },
            edges.mapValues { it.value.mapValues { entry -> entry.value?.snapshot() } },
            meta.toMap(),
        )

    private fun HeldWrites.state() =
        HeldEntryState(
            buffer,
            own.map { it.state() },
            before.state(),
            listOf(addedNodes.toSet(), addedEdges.toSet(), changedNodes.toSet(), changedEdges.toSet()),
            this.view.map { it.state() },
            projection to projection.state(),
        )

    private fun bufferState(buffer: WriteBuffer) =
        BufferState(
            buffer,
            buffer.state,
            buffer.committed.toList(),
            buffer.segments.map { it.state() },
            (buffer as? HoldableBuffer)?.pins?.map { (segment, images) -> segment.state() to images.state() },
        )

    private fun cachedParts(): CachedParts {
        val holding = field("holding", view)
        return CachedParts(
            holding?.let { field("supplied", it) as SuppliedReads },
            holding?.let { field("reads", it) as ViewReads },
            merge,
            view.holdingReady,
            view.mergeReady,
        )
    }

    /** The state of the view and of [buffers], and of [target] when a transfer is attempted. */
    fun snapshot(
        buffers: List<WriteBuffer> = emptyList(),
        target: IStorage? = null,
    ): Snapshot {
        val registry = stack.held
        return Snapshot(
            storage(base),
            viewState(),
            notices.size,
            stack.top,
            registry,
            registry?.entries?.values?.map { it.state() }.orEmpty(),
            registry?.let { (field("projections", it) as Set<*>).filterIsInstance<Segment>().toSet() }.orEmpty(),
            stack.segments.map { it.state() },
            listOf(ids(field("nodeIds", view)!!), ids(field("edgeIds", view)!!)),
            cachedParts(),
            indexes(),
            buffers.map(::bufferState),
            target?.let(::storage),
        )
    }

    /**
     * Runs [call], which must fail with [IllegalStateException], and checks the refusal changed nothing: the whole
     * [snapshot] is as before the call and no notice came. When [Refusal.open] is the open buffer whose commit was
     * refused, it stays OPEN as the top and its committed children stay committed into it.
     */
    fun assertRefused(
        case: String,
        scope: Refusal = Refusal(),
        call: () -> Unit,
    ) = assertRejected<IllegalStateException>(case, scope, call)

    /** Like [assertRefused] for a call that fails with [MergeConflictException], which changes nothing either. */
    fun assertConflict(
        case: String,
        scope: Refusal = Refusal(),
        call: () -> Unit,
    ) = assertRejected<MergeConflictException>(case, scope, call)

    /** Like [assertRefused] for a call that fails with [T], which changes nothing either. */
    internal inline fun <reified T : Throwable> assertRejected(
        case: String,
        scope: Refusal = Refusal(),
        call: () -> Unit,
    ) {
        val before = snapshot(scope.buffers, scope.target)
        assertFailsWith<T>(case) { call() }
        assertEquals(before, snapshot(scope.buffers, scope.target), case)
        val open = scope.open ?: return
        assertSame(open, stack.top, case)
        assertEquals(WriteBuffer.State.OPEN, open.state, case)
        assertEquals(true, open.committed.all { it.state == WriteBuffer.State.COMMITTED }, case)
    }
}

/**
 * Replaces the logical-to-storage ID map of the node IDs of [view] by one that records every key bound afterwards,
 * so a test sees a second binding of one ID, which the map's size hides. Returns the list the bindings are appended to.
 */
internal fun recordNodeBindings(view: InterpretationStorage): List<Int> {
    val ids = InterpretationStorage::class.java.getDeclaredField("nodeIds").apply { isAccessible = true }.get(view)
    val field = ids.javaClass.getDeclaredField("toBase").apply { isAccessible = true }
    val events = mutableListOf<Int>()
    val recording =
        object : HashMap<Int, Int>(field.get(ids) as Map<Int, Int>) {
            override fun put(
                key: Int,
                value: Int,
            ): Int? = super.put(key, value).also { events += key }
        }
    field.set(ids, recording)
    return events
}
