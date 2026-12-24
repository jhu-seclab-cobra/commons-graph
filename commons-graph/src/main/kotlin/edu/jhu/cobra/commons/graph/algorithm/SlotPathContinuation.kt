package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-slot-path-continuation.md#slotpathtremainingowed-lists-position-int-s---t-step-t---s-listslotpatht

/**
 * The slot paths that remain after consuming [owed] along this [SlotPath].
 *
 * Tested in order:
 * 1. When `first` is null (including when [owed] is empty), builds one slot per owed step with [position] in order and
 *    prepends them to this path via [prependSlots], returning that single path.
 * 2. When [owed] is empty, advances to each successor of `first` in `next`, returning one copy of this path per
 *    successor (a null successor stands for the end edge).
 * 3. Otherwise, requires [owed] to hold a single step equal to `step(first)` and returns this path unchanged.
 *
 * Cost: builds one slot per owed step in case 1, makes one copy of this path per successor of `first` in case 2, and
 * performs one comparison in case 3.
 *
 * @param T The slot type of the path.
 * @param S The step type.
 * @param owed The steps still owed.
 * @param position Builds a slot from its zero-based index in [owed] and the step.
 * @param step Reads the step of a slot.
 * @return The remaining slot paths.
 * @throws NoSuchElementException When [owed] is empty and a non-null `first` has no entry in `next`.
 * @throws IllegalArgumentException When `first` is non-null and [owed] holds more than one step.
 * @throws IllegalStateException When `first` is non-null and the single owed step differs from `step(first)`.
 */
public inline fun <T : Any, S> SlotPath<T>.remaining(
    owed: List<S>,
    position: (Int, S) -> T,
    step: (T) -> S,
): List<SlotPath<T>> {
    val start = first
    return when {
        start == null -> {
            val slots = owed.mapIndexed { index, item -> position(index, item) }
            listOf(prependSlots(slots, this))
        }

        owed.isEmpty() -> {
            next.getValue(start).map { copy(first = it) }
        }

        else -> {
            check(owed.single() == step(start)) { "The single owed step differs from the first slot's step" }
            listOf(this)
        }
    }
}
