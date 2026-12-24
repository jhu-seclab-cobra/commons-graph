package edu.jhu.cobra.commons.graph.storage

// Design: docs/design-storage-interpretation.md#write-buffers

/**
 * The writes of one scoped evaluation on an [InterpretationStorage]: every node, edge, property and metadata write
 * made while it is the innermost open buffer stays private to the view until the outermost buffer commits.
 *
 * A buffer opened while another is open nests in it. Committing a nested buffer hands its writes to its parent;
 * the parent may still discard that committed child while the parent is the innermost open buffer. Committing the
 * outermost buffer publishes every retained write to the underlying storage in write order. Discarding a buffer
 * drops its writes and those of its committed children and notifies the view's revert listeners.
 */
public open class WriteBuffer internal constructor(
    internal val parent: WriteBuffer?,
    internal val stack: BufferStack,
) {
    /** Current lifecycle state. Only the owning view can transition a buffer. */
    public var state: State = State.OPEN
        internal set

    /** True when this buffer was opened inside another buffer. */
    public val isNested: Boolean get() = parent != null

    internal val segments = ArrayList<Segment>()
    internal val committed = ArrayList<WriteBuffer>()

    /**
     * The enumeration of the nearest holdable buffer from this one outwards; null when none is holdable. Like [root],
     * it is fixed when this buffer opens.
     */
    internal open val enumeration: ReferenceEnumeration? = parent?.enumeration

    /**
     * The outermost buffer this one is nested in, or this buffer itself. It is fixed when this buffer opens, since
     * [parent] never changes, so reading it costs the same at every nesting depth.
     */
    public val root: WriteBuffer = parent?.root ?: this

    /** Hands the writes to the parent buffer, or publishes them when this buffer is the outermost one. */
    public fun commit(): Unit = stack.commit(this)

    /** Drops the writes of this buffer and of its committed children; a held buffer is released. */
    public fun discard(): Unit = stack.discard(this)

    /** Lifecycle of a write buffer. */
    public enum class State { OPEN, HELD, COMMITTED, DISCARDED }
}

/**
 * A buffer whose finished writes the owner of the evaluation may hold instead of publishing them.
 *
 * Only the outermost open buffer holds. A holdable buffer opened inside another commits into its parent like any
 * buffer; the parent's hold then carries it. A held buffer hides its edges, its changes to and deletions of entities
 * it did not add, and its metadata writes from plain reads, and keeps the nodes it added visible with their own
 * properties. The held buffer leaves the view through [InterpretationStorage.publish] or [discard].
 *
 * @property references The graph codec that names the entities a record refers to; the retention, publication and
 *   protection of this buffer's writes read it.
 * @property registry The view's one registry of held buffers; a hold of this buffer enters it.
 */
public class HoldableBuffer internal constructor(
    parent: WriteBuffer?,
    stack: BufferStack,
    internal val references: ReferenceEnumeration,
    internal val registry: HeldBuffers,
) : WriteBuffer(parent, stack) {
    override val enumeration: ReferenceEnumeration get() = references

    /** The values a publication moved under this open buffer, per segment that wrote the key; see [BeforeImages]. */
    internal val pins = HashMap<Segment, BeforeImages>()

    /** Ends the evaluation of this buffer: its writes stay in the view as described above and nothing is published. */
    public fun hold(): Unit = stack.hold(this)
}
