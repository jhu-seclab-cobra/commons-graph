package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-reachability.md#recursivereachabilityn-kisstart-n---boolean-predecessors-n-k---iterablen

/**
 * Whether a start node is reached from a node, where the predecessors of a node can themselves depend on `reached`.
 *
 * An answer is keyed by a node and a [K] value that the caller's predecessor function reads. A search walks the
 * predecessors of the asked node depth first, last found first, until a node with a decided `true` answer or a start
 * node; it marks every node on the path it followed `true`. A search that ends without a start marks every node it
 * visited `false`, but only when it made no assumption.
 *
 * [predecessors] may call [reached] again, for another key or for the key being solved. A request for a key that is
 * being solved answers `false` and counts as an assumption: the answer holds only while that key is open. A result is
 * cached when it is `true`, or when no assumption was made while its search ran; a failed search that made one is
 * therefore searched again by the next request.
 *
 * The object is not thread safe and keeps its cache for its whole life.
 *
 * @param N The node type; it has stable equality and hash code.
 * @param K The key type that is part of a question; two questions about one node with unequal keys are independent.
 * @param isStart Whether a node is a start node, which the search reaches without expanding it.
 * @param predecessors The nodes that lead to a node for a key, in the order the search takes them; called once per
 *   expanded node per search.
 */
public class RecursiveReachability<N, K>(
    private val isStart: (N) -> Boolean,
    private val predecessors: (N, K) -> Iterable<N>,
) {
    private val known = HashMap<Pair<N, K>, Boolean>()
    private val running = HashSet<Pair<N, K>>()
    private var assumptions = 0

    /**
     * Whether a start node reaches [node] over the predecessors for [key].
     *
     * A cached answer is returned without a search. A key being solved answers `false` and counts an assumption.
     * Otherwise one search runs, expanding each visited node once.
     */
    public fun reached(
        node: N,
        key: K,
    ): Boolean {
        val question = node to key
        return known[question] ?: if (running.add(question)) solve(question) else false.also { assumptions++ }
    }

    private fun solve(question: Pair<N, K>): Boolean {
        val assumedBefore = assumptions
        val result = search(question.first, question.second)
        running.remove(question)
        if (result || assumptions == assumedBefore) known[question] = result
        return result
    }

    private fun search(
        root: N,
        key: K,
    ): Boolean {
        val assumedBefore = assumptions
        // Each visited node and the node whose predecessors led back to it; the root maps to itself.
        val successor = hashMapOf(root to root)
        val work = ArrayDeque<N>()
        work.addLast(root)
        while (work.isNotEmpty()) {
            val node = work.removeLast()
            val decided = if (node == root) null else known[node to key]
            if (decided == false) continue
            if (decided == true || isStart(node)) {
                markAlong(node, successor, key)
                return true
            }
            for (predecessor in predecessors(node, key)) {
                if (successor.putIfAbsent(predecessor, node) == null) work.addLast(predecessor)
            }
        }
        if (assumptions == assumedBefore) successor.keys.forEach { known[it to key] = false }
        return false
    }

    // [from] is reached and, over the predecessors the search followed, every node from [from] back to the root.
    private fun markAlong(
        from: N,
        successor: Map<N, N>,
        key: K,
    ) {
        var node = from
        while (true) {
            known[node to key] = true
            val next = successor.getValue(node)
            if (next == node) return
            node = next
        }
    }
}
