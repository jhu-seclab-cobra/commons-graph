package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-cycle-cut-search.md#cyclecutsearchk-r--anycut-r

/**
 * A recursive search over a graph that may hold cycles, which stores the result of a key only when no cycle cut it
 * read lies above the key (the lowlink test of Tarjan's strongly connected components search).
 *
 * [visit] expands a key with the caller's function and gives that function a way to read each child. A child that is
 * on the stack of the search is a cut: the read answers [cut] and records the depth of that child. A child with a
 * stored result answers the stored result and records nothing. Any other child is visited by the same expansion. The
 * lowlink of a key is the lowest depth among its cuts and the lowlinks of the children it visited, at most its own
 * depth; the result of a key is stored when its lowlink is not below its depth. A result that read a cut at a key
 * above it is not stored, since it depends on that key's expansion being still open, and a later read of the same key
 * expands it again.
 *
 * The search is recursive: its depth is the longest chain of expansions. The stored results live as long as the
 * search object, so a caller that needs a fresh search creates a new object. One object is not thread-safe.
 *
 * @param K The key of a vertex; it has stable equality and hash code.
 * @param R The result of one expansion; it is not null, so a stored result differs from a missing one.
 * @param cut The result a read answers for a child that is on the stack.
 */
public class CycleCutSearch<K, R : Any>(
    private val cut: R,
) {
    private val onStack = HashMap<K, Int>()
    private val stored = HashMap<K, R>()

    // The lowest depth read by the expansion running now; meaningful only inside an expansion.
    private var lowest = Int.MAX_VALUE

    /**
     * The result of [key], expanding it unless a result is stored.
     *
     * The depth of [key] is the number of keys on the stack when it is pushed. [expand] receives the key and the read
     * function of its children, which it may call for any key during the expansion and never after it returns. The key
     * is popped when [expand] returns or throws; after a throw the cuts it recorded are dropped and nothing is stored
     * for it.
     *
     * @param key The key to expand; it is not on the stack.
     * @param expand The result of a key given the read function of its children.
     * @return The result of [expand] for [key].
     */
    public fun visit(
        key: K,
        expand: (key: K, child: (K) -> R) -> R,
    ): R {
        val depth = onStack.size
        onStack[key] = depth
        val outer = lowest
        lowest = depth
        val result: R
        val reached: Int
        try {
            result = expand(key) { child -> read(child, expand) }
            reached = lowest
        } finally {
            onStack.remove(key)
            lowest = outer
        }
        if (reached >= depth) stored[key] = result
        lowest = minOf(outer, reached)
        return result
    }

    private fun read(
        child: K,
        expand: (K, (K) -> R) -> R,
    ): R {
        val depth = onStack[child]
        if (depth != null) {
            lowest = minOf(lowest, depth)
            return cut
        }
        return stored[child] ?: visit(child, expand)
    }
}
