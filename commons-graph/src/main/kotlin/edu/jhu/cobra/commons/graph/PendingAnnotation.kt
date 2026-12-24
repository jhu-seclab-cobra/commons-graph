package edu.jhu.cobra.commons.graph

// Design: docs/design-pending-annotation.md#pendingannotationn-a--anykeyof-n---any

/**
 * The one annotation held for the next Edge that leaves a given source. A construction that adds Edges in order
 * [start]s an annotation for a source, and the first write of an Edge from that source [take]s it, so the annotation
 * reaches exactly one Edge write. A source is identified by [keyOf], so two distinct objects that stand for one
 * source match.
 *
 * The holder keeps at most one annotation: [start] replaces the held one and [clear] drops it. It is not
 * thread-safe; a construction that runs on one thread holds one instance.
 *
 * @param N The source type.
 * @param A The annotation type.
 * @param keyOf The identity of a source; [take] holds a source to the annotation when the keys are equal. It is
 *   called once per [start] and once per [take] while an annotation is held, and never while none is held.
 */
public class PendingAnnotation<N, A : Any>(
    private val keyOf: (N) -> Any,
) {
    private var held: Saved<A>? = null

    /** Holds [annotation] for the next Edge that leaves [source], replacing the held annotation. */
    public fun start(
        source: N,
        annotation: A,
    ) {
        held = Saved(keyOf(source), annotation)
    }

    /** Drops the held annotation, if any. */
    public fun clear() {
        held = null
    }

    /**
     * Returns the held annotation and drops it when its source has the key of [source]; otherwise returns null and
     * keeps the annotation.
     */
    public fun take(source: N): A? {
        val current = held ?: return null
        if (current.key != keyOf(source)) return null
        held = null
        return current.annotation
    }

    /** The held annotation with its source key, or null when none is held; [restore] puts it back. */
    public fun save(): Saved<A>? = held

    /** Makes [saved], a result of [save] of this holder, the held annotation; null drops it. */
    public fun restore(saved: Saved<A>?) {
        held = saved
    }

    /**
     * An annotation with the key of its source, as [save] returns it. It is immutable, and only the holder reads it.
     */
    public class Saved<out T> internal constructor(
        internal val key: Any,
        internal val annotation: T,
    )
}
