package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-prefix-tree.md#prefixshapek--anychildren-mapk-prefixshapek

/**
 * The frozen form of a [PrefixTree] node: the shapes of its children by key. Equality and hash code are structural,
 * so two shapes are equal exactly when the nodes they were read from have the same keys below them.
 *
 * A shape read from a tree holds an immutable copy of the children, so a later [PrefixTree.add] does not change it.
 *
 * @param K The key type.
 * @property children The shape of the child under each key; empty at a leaf.
 */
public data class PrefixShape<K : Any>(
    val children: Map<K, PrefixShape<K>>,
)
