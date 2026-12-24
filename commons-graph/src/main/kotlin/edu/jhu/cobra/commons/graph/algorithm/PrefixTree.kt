package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-prefix-tree.md#prefixtreek--any

/**
 * A prefix tree (trie) over sequences of keys. Sequences that begin with the same keys share one node for each common
 * prefix. The root stands for the empty prefix; every other node stands for the keys on the way from the root to it.
 *
 * Keys are compared by `equals` and `hashCode`. An empty sequence adds no node, so a tree with no sequence is its
 * root alone. The tree is mutable through [add] only; [children] is a read-only view of the live children.
 *
 * Cost: [add] makes one hash lookup for each key of the sequence; [shape] visits each node of the tree once, on its
 * first read. Recursion depth is the length of the longest sequence.
 *
 * @param K The key type; a key is never null.
 */
public class PrefixTree<K : Any> {
    private val branches = HashMap<K, PrefixTree<K>>()

    /** The child nodes by the key that follows this node's prefix; each child is the node of its extended prefix. */
    public val children: Map<K, PrefixTree<K>> get() = branches

    /**
     * The frozen shape of this node: the shape of each child under its key. It is built once, on the first read, and
     * holds an immutable copy; an [add] after that read does not change it.
     */
    public val shape: PrefixShape<K> by lazy(LazyThreadSafetyMode.NONE) {
        PrefixShape(java.util.Map.copyOf(branches.mapValues { (_, child) -> child.shape }))
    }

    /** Extends the tree below this node with [keys] in order; each key already present is reused, not repeated. */
    public fun add(keys: Iterable<K>) {
        var node = this
        for (key in keys) node = node.branches.getOrPut(key) { PrefixTree() }
    }

    public companion object {
        /** The tree below one root of every sequence in [sequences]; no sequence gives the root alone. */
        public fun <K : Any> of(sequences: Iterable<Iterable<K>>): PrefixTree<K> =
            PrefixTree<K>().also { root -> sequences.forEach(root::add) }
    }
}
