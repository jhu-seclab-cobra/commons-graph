package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-state-interning.md#indexstatesroots-iterables-keyof-s---k-expand-s-p-s---unit---unit-indexedstategraphs-p

/**
 * Numbers the states reachable from the [roots] in the order they are first reached and records the transitions
 * between them.
 *
 * Two states with equal keys are one state; the first one reached stands for it. The roots are numbered first, in the
 * order given, then each new state is expanded once, in index order, so the numbering is the order of a breadth-first
 * search that follows the transitions in the order [expand] emits them. Each emission is one transition from the
 * state being expanded, with the next rank of that state, so two equal emissions give two transitions.
 *
 * [keyOf] is called once per root and once per emission; [expand] once per distinct state. No list of transitions is
 * copied: the lists of the result are the lists the search appended to.
 *
 * @param S The state type.
 * @param K The key type; equality and hash code decide whether two states are one.
 * @param P The payload type of a transition.
 * @param roots The states to start from, in index order; roots with an equal key are one state.
 * @param keyOf The key of a state.
 * @param expand Emits the transitions of a state in order: each `emit(payload, target)` is one transition to the
 *   state `target`. It runs once per state, on the state reached first for its key.
 * @return The states by index and the transitions leaving each.
 */
public fun <S, K, P> indexStates(
    roots: Iterable<S>,
    keyOf: (S) -> K,
    expand: (state: S, emit: (payload: P, target: S) -> Unit) -> Unit,
): IndexedStateGraph<S, P> {
    val states = ArrayList<S>()
    val out = ArrayList<MutableList<RankedEdge<P>>>()
    val index = HashMap<K, Int>()

    fun intern(state: S): Int =
        index.getOrPut(keyOf(state)) {
            states += state
            out += ArrayList<RankedEdge<P>>()
            states.lastIndex
        }

    roots.forEach(::intern)
    var current = 0
    val emit: (P, S) -> Unit = { payload, target ->
        val leaving = out[current]
        leaving += RankedEdge(leaving.size, payload, intern(target))
    }
    while (current < states.size) {
        expand(states[current], emit)
        current++
    }
    return IndexedStateGraph(states, out)
}
