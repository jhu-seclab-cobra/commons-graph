package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-postorder-walk.md#postordersequenceroot-t-children-t---sequencet-keyof-t---k-sequencet

/**
 * The items reachable from [root] in an iterative depth-first postorder: an item is yielded after every item it
 * entered, so a child comes before the item that entered it.
 *
 * A key is marked when its item is first met, so an item reached again, by another parent or by a cycle, is neither
 * entered nor yielded again. An item is entered once: its children are taken then, with one [children] call, and read
 * one at a time in the order given while the walk is inside the item. The item is yielded when no child is left.
 * The root is yielded last. The order is not reversed; a caller that wants reverse postorder reverses the result.
 *
 * Nothing is read until the sequence is consumed, and each iteration is a new walk. The walk is iterative: the stack
 * holds one item and one children iterator per entered item that is not finished.
 *
 * @param root The item the walk starts from; it is entered first and yielded last.
 * @param children The items one item leads to, in the order the walk takes them; called once per entered item.
 * @param keyOf The key of an item; two items with equal keys are one item.
 * @return Each reached item once, in finish order.
 */
public fun <T, K> postorderSequence(
    root: T,
    children: (T) -> Sequence<T>,
    keyOf: (T) -> K,
): Sequence<T> =
    sequence {
        val seen = hashSetOf(keyOf(root))
        val items = ArrayDeque<T>()
        val pending = ArrayDeque<Iterator<T>>()
        items.addLast(root)
        pending.addLast(children(root).iterator())
        while (pending.isNotEmpty()) {
            val rest = pending.last()
            if (rest.hasNext()) {
                val child = rest.next()
                if (seen.add(keyOf(child))) {
                    items.addLast(child)
                    pending.addLast(children(child).iterator())
                }
            } else {
                pending.removeLast()
                yield(items.removeLast())
            }
        }
    }
