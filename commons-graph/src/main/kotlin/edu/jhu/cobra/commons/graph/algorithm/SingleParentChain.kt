package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-single-parent-chain.md#singleparentchains-kstart-s-keyof-s---k-countsstart-boolean--true-parents-s---lists

/**
 * The states from [start] along the only parent of each state, produced lazily by [states], with the reason the walk
 * ended in [end].
 *
 * [states] gives [start] first. After a state the walk asks [parents] for it, once, and only when the consumer asks
 * for the state after it, so a consumer that stops at a state asks no parents of that state. With exactly one parent,
 * the walk gives that parent unless its key was met before. [keyOf] gives the key of a state; a state whose key was
 * met before is not given and ends the walk with [End.REPEATED]. The key of [start] is met from the first state when
 * [countsStart] is true; when it is false the key of [start] is met only if a later state has it, so a walk that
 * returns to [start] gives [start]'s key once more and goes on.
 *
 * The walk is one pass: [states] can be iterated once, and the object holds one walk.
 *
 * @param S The state type.
 * @param K The key type; it has stable equality and hash code.
 * @param start The first state.
 * @param keyOf The key of a state; two states with equal keys are one state.
 * @param countsStart Whether the key of [start] is met before the walk leaves it.
 * @param parents The parents of a state, or null when they are unavailable; called once per given state.
 */
public class SingleParentChain<S, K>(
    start: S,
    keyOf: (S) -> K,
    countsStart: Boolean = true,
    parents: (S) -> List<S>?,
) {
    /** How a walk ended. */
    public enum class End {
        /** The last state has no parents. */
        ROOT,

        /** The only parent of the last state has a key met before. */
        REPEATED,

        /** The last state has more than one parent. */
        FORKED,

        /** The parents of the last state are unavailable. */
        UNAVAILABLE,
    }

    /**
     * The reason the walk ended, or null while [states] has not been iterated to its last state. A consumer that
     * stops early leaves it null.
     */
    public var end: End? = null
        private set

    /** The states in walk order, [start] first; lazy and iterable once. */
    public val states: Sequence<S> =
        sequence {
            val met = HashSet<K>()
            if (countsStart) met.add(keyOf(start))
            var current = start
            while (true) {
                yield(current)
                val next = parents(current)
                if (next == null || next.size != 1) {
                    end =
                        when {
                            next == null -> End.UNAVAILABLE
                            next.isEmpty() -> End.ROOT
                            else -> End.FORKED
                        }
                    return@sequence
                }
                current = next[0]
                if (!met.add(keyOf(current))) {
                    end = End.REPEATED
                    return@sequence
                }
            }
        }.constrainOnce()
}
