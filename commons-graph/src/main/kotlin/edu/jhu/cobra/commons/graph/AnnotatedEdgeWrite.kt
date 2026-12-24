package edu.jhu.cobra.commons.graph

// Design: docs/design-pending-annotation.md#writeannotatededgeexisting-annotation-insert-stamp-combine

/**
 * Writes one Edge that a construction may write more than once, with the annotation [PendingAnnotation.take] gave it.
 * With no [existing] Edge, [insert] adds one, and [stamp] puts [annotation] on it when there is one. With an
 * [existing] Edge and an [annotation], [combine] reconciles the two. With an [existing] Edge and no annotation
 * nothing changes.
 *
 * It calls [insert] at most once and [stamp] or [combine] at most once, and no other lambda. It reads no graph:
 * the caller looks the Edge up and passes it. It is `inline`, so the lambdas add no call object.
 *
 * @param existing The Edge already between the two Nodes, or null.
 * @param annotation The annotation for this write, or null.
 * @param insert Adds the Edge and returns it.
 * @param stamp Puts the annotation on the Edge that [insert] added.
 * @param combine Reconciles the annotation with [existing].
 */
public inline fun <E : Any, A : Any> writeAnnotatedEdge(
    existing: E?,
    annotation: A?,
    insert: () -> E,
    stamp: (E, A) -> Unit,
    combine: (E, A) -> Unit,
) {
    if (existing == null) {
        val edge = insert()
        if (annotation != null) stamp(edge, annotation)
    } else if (annotation != null) {
        combine(existing, annotation)
    }
}
