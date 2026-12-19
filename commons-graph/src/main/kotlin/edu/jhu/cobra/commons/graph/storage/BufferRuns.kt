package edu.jhu.cobra.commons.graph.storage

/**
 * The writes of one scope split into runs by owner, each run in a buffer of its own. A run is one uninterrupted stretch
 * of writes of the body or of one nested owner; a nested owner ends the run of its invoker and the invoker's next run
 * starts when the nested owner returns or throws.
 *
 * The scope owns the open run, the owner whose runs are written (null for the body), the runs of the running body and
 * the committed runs a retirement may still drop ([runs]). It opens every run with [InterpretationStorage.openBuffer]
 * inside the buffer that is innermost when the scope starts, so the caller keeps the outer buffer. Owner handles are
 * the caller's values, compared by identity; the scope reads no state of one.
 *
 * @param O The type of the owner handle.
 * @param T The type of the tag a caller records on a run that no owner wrote.
 * @param storage The storage whose buffers the runs use.
 */
public class BufferRuns<O : Any, T : Any>(
    private val storage: InterpretationStorage,
) {
    private var open: WriteBuffer? = null
    private var writer: O? = null
    private var bodyRuns: MutableList<WriteBuffer> = ArrayList()
    private val kept = ArrayList<BufferRun<O, T>>()

    /** The committed runs a retirement may still drop, in the order they were opened or kept. */
    public val runs: List<BufferRun<O, T>> get() = kept

    /**
     * Starts the body of a new traversal: its runs go to a new list, and it opens the first run.
     *
     * @return The list of the buffers of the body runs, which grows as the body's runs open.
     */
    public fun startBody(): List<WriteBuffer> {
        val own = ArrayList<WriteBuffer>()
        bodyRuns = own
        writer = null
        openRun()
        return own
    }

    /**
     * Commits the open run.
     *
     * @throws IllegalStateException No run is open.
     */
    public fun endRun() {
        val run = checkNotNull(open) { "No run is open" }
        open = null
        run.commit()
    }

    /**
     * Runs [body] for [owner] in runs of its own. The run of the invoker ends first. When [body] returns, its last
     * run is committed and the invoker's next run starts. When [body] throws, the open run is discarded, the other
     * runs of [owner] are retired with no explicit root, the runs the retirement released leave [runs], the runs it
     * kept stay under [owner], and the invoker's next run starts; the exception propagates unchanged.
     *
     * @param owner The handle of the nested owner; no other nested owner uses it.
     */
    public fun nested(
        owner: O,
        body: () -> Unit,
    ) {
        val invoker = writer
        val first = kept.size
        endRun()
        writer = owner
        openRun()
        var returned = false
        try {
            body()
            returned = true
        } finally {
            if (returned) endRun() else unwind(owner, first)
            writer = invoker
            openRun()
        }
    }

    private fun unwind(
        owner: O,
        first: Int,
    ) {
        val discarded = open
        open = null
        discarded?.discard()
        val since = kept.subList(first, kept.size)
        val ended = since.filter { it.owner === owner && it.buffer !== discarded }.map { it.buffer }
        val retained = if (ended.isEmpty()) emptySet() else storage.retireWithRoots(ended, emptyList()).toHashSet()
        since.removeAll { it.owner === owner && it.buffer !in retained }
    }

    /**
     * Opens a buffer outside the runs: it belongs to no owner and is not in [runs] until [keepSide].
     *
     * @return The opened buffer, which is the open run until [keepSide] or [discardSide].
     */
    public fun openSide(): WriteBuffer = storage.openBuffer().also { open = it }

    /** Commits the buffer [openSide] opened and records it in [runs] with [tag]. */
    public fun keepSide(tag: T) {
        val side = checkNotNull(open) { "No run is open" }
        open = null
        side.commit()
        kept += BufferRun(side, null, tag)
    }

    /** Discards the buffer [openSide] opened. */
    public fun discardSide() {
        val side = checkNotNull(open) { "No run is open" }
        open = null
        side.discard()
    }

    /** Records [buffer], committed and kept by an earlier retirement, in [runs] with no owner and no tag. */
    public fun keep(buffer: WriteBuffer) {
        kept += BufferRun(buffer, null, null)
    }

    /** Discards the open run, if any; the scope has no open run afterwards. */
    public fun discardOpen() {
        val run = open ?: return
        open = null
        run.discard()
    }

    private fun openRun() {
        val opened = storage.openBuffer().also { open = it }
        val owner = writer
        if (owner == null) bodyRuns += opened else kept += BufferRun(opened, owner, null)
    }
}
