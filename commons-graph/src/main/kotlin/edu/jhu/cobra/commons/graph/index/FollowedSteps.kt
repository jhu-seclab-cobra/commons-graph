package edu.jhu.cobra.commons.graph.index

import java.util.Collections
import java.util.IdentityHashMap

// Design: docs/design-followed-steps.md#followedstepsr--any-l-k

/**
 * An identity-following step log over immutable stored values.
 *
 * Keeps the stored value last followed, a stack of steps recorded since construction, a reference-identity map from
 * the value each step replaced to the number of steps before that step, and the distinct labels of the initial state
 * and active steps in recording order. [follow] retains all steps on a reference-identity hit without allocating,
 * undoes every step after a known replaced value newest first, and leaves the log unchanged on an unfamiliar value.
 *
 * Callers supply [onUndo] once at construction to reverse their own derived state for each undone step key. Stored
 * values must not be mutated in place, and each recorded `after` value must be distinct by identity from the current
 * value and from every replaced value still on the stack.
 *
 * Not thread-safe: one owner calls every operation.
 *
 * @param R The type of stored value followed by reference identity.
 * @param L The label type kept in recording order.
 * @param K The step key handed back to [onUndo] when a step is undone.
 * @param initial The stored value followed initially, or null for an absent value.
 * @param initialLabels The labels already present in [initial], kept in first-occurrence order.
 * @param onUndo Called once per undone step, newest first, with that step's key.
 */
public class FollowedSteps<R : Any, L, K>(
    initial: R?,
    initialLabels: Iterable<L> = emptyList(),
    private val onUndo: (K) -> Unit = {},
) {
    private var current: R? = initial
    private val labelOrder = LinkedHashSet<L>().apply { addAll(initialLabels) }
    private val steps = ArrayList<Step<R, L, K>>()
    private val positions = IdentityHashMap<R?, Int>()

    /** The labels currently present, in recording order. This view reflects later [record] and [follow] calls. */
    public val labels: Set<L> = Collections.unmodifiableSet(labelOrder)

    /** The number of steps undone since construction. */
    public var undone: Long = 0L
        private set

    /**
     * Records one step under [label] with [key] whose write replaced the followed value with [after].
     *
     * The replaced value is remembered by reference identity at the current step count, [label] is added to [labels]
     * if not already present, and the followed value becomes [after].
     *
     * @param label The label of the step.
     * @param key The step payload passed to [onUndo] if this step is later undone.
     * @param after The stored value after the write, or null for an absent value.
     */
    public fun record(
        label: L,
        key: K,
        after: R?,
    ) {
        positions[current] = steps.size
        steps.add(Step(current, label, key, labelOrder.add(label)))
        current = after
    }

    /**
     * Follows [stored] by reference identity.
     *
     * When [stored] is the currently followed value, returns true after one reference comparison and allocates
     * nothing. When [stored] is a value replaced by an earlier step, undoes every step after that position newest
     * first (incrementing [undone], removing labels added by those steps, forgetting their replaced values, and
     * calling [onUndo]), makes [stored] the followed value, and returns true. Otherwise changes nothing and returns
     * false.
     *
     * @param stored The stored value to follow, or null for an absent value.
     * @return True when [stored] is known and now followed; false for any other value.
     */
    public fun follow(stored: R?): Boolean {
        if (stored === current) return true
        val position = positions[stored] ?: return false
        undoTo(position)
        current = stored
        return true
    }

    private fun undoTo(position: Int) {
        while (steps.size > position) {
            val step = steps.removeAt(steps.lastIndex)
            undone++
            if (step.labelAdded) labelOrder.remove(step.label)
            positions.remove(step.before)
            onUndo(step.key)
        }
    }

    private class Step<R, L, K>(
        val before: R?,
        val label: L,
        val key: K,
        val labelAdded: Boolean,
    )
}
