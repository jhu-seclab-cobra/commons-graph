package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-nested-walk.md#walknested

/**
 * Walks a finite nesting from [root] in item order, finishing each nested list before the next sibling.
 *
 * [items] supplies one fresh iterator per list occurrence. [enter] projects each item once and [kindOf]
 * classifies the value once. Kinds in [nested] select lists. For every other kind [leaf] receives the value
 * and its kind. [exit] receives each exhausted list, including empty lists and the root.
 *
 * Returns no value. For N items the walk takes O(N + 1) time apart from callbacks and membership tests
 * and holds one frame per active list. Iterator and callback exceptions propagate unchanged.
 */
public inline fun <V, I, K> walkNested(
    root: V,
    items: (V) -> Iterator<I>,
    enter: (I) -> V,
    kindOf: (V) -> K,
    nested: Set<K>,
    leaf: (V, K) -> Unit,
    exit: (V) -> Unit,
): Unit {
    val frames = ArrayDeque<Pair<V, Iterator<I>>>()
    frames.addLast(root to items(root))
    while (frames.isNotEmpty()) {
        val (list, remaining) = frames.last()
        if (!remaining.hasNext()) {
            frames.removeLast()
            exit(list)
            continue
        }
        val value = enter(remaining.next())
        val kind = kindOf(value)
        if (kind in nested) frames.addLast(value to items(value)) else leaf(value, kind)
    }
}
