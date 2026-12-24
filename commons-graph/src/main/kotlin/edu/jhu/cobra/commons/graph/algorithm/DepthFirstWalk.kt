package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-depth-first-walk.md#design-overview

/**
 * The items of a depth-first walk with a last-in first-out stack, over children the caller supplies, with no seen
 * set.
 *
 * The stack starts with the [start] items in the order given. Each step pops the last item and yields it; only when
 * the consumer asks for the next item are the children of the yielded item read, once, and pushed in the order
 * given, so the last child is yielded first. A caller that prunes leaves the pruned item out of [children]. Nothing is
 * read until the sequence is consumed, a consumer that stops early leaves the remaining children unread, and each
 * iteration is a new walk. No key is kept, so a structure where an item is reachable twice yields it twice and a
 * cycle never ends; use the overload with a key function for such a structure.
 *
 * @param start The items the stack starts with; the last one is yielded first.
 * @param children The items pushed after one item was yielded, in the order they are pushed.
 * @return Each item in pop order.
 */
public fun <T> depthFirstSequence(
    start: Iterable<T>,
    children: (T) -> Sequence<T>,
): Sequence<T> =
    sequence {
        val stack = ArrayDeque<T>()
        stack.addAll(start)
        while (stack.isNotEmpty()) {
            val item = stack.removeLast()
            yield(item)
            for (child in children(item)) stack.addLast(child)
        }
    }

/**
 * The items of a depth-first walk with a last-in first-out stack that yields the first popped item of each key.
 *
 * As the overload without a key: the stack starts with the [start] items, each step pops the last item, and the
 * children of a yielded item are read after the consumer asks for the next item. A popped item whose key was met
 * before is skipped, with its children unread. A key is marked when its item is popped, not when it is pushed, so an
 * item that [children] pushed twice is skipped at its second pop, and an item the caller never pushes is never marked.
 * [keyOf] is called once per popped item.
 *
 * @param start The items the stack starts with; the last one is yielded first.
 * @param children The items pushed after one item was yielded, in the order they are pushed.
 * @param keyOf The key of an item; two items with equal keys are one item.
 * @return The first popped item of each key, in pop order.
 */
public fun <T, K> depthFirstSequence(
    start: Iterable<T>,
    children: (T) -> Sequence<T>,
    keyOf: (T) -> K,
): Sequence<T> =
    sequence {
        val seen = HashSet<K>()
        val stack = ArrayDeque<T>()
        stack.addAll(start)
        while (stack.isNotEmpty()) {
            val item = stack.removeLast()
            if (!seen.add(keyOf(item))) continue
            yield(item)
            for (child in children(item)) stack.addLast(child)
        }
    }
