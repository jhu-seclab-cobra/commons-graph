package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-tree-fold.md#treeframem-r

/**
 * One open value of a tree that [foldTree] folds: it hands out its members one at a time, takes the result of each
 * member once that member is finished, and gives its own result when no member is left.
 *
 * @param M The member a frame hands out, which [foldTree]'s `open` turns into the frame of that member.
 * @param R The result of a finished frame; it may be a nullable type for a value that yields no result.
 */
public interface TreeFrame<M, R> {
    /** Whether a member is left to hand out. */
    public fun hasNext(): Boolean

    /** The next member. */
    public fun next(): M

    /** Receives the result of the member last returned by [next], once its frame has finished. */
    public fun accept(result: R)

    /** The result of this frame, called once after [hasNext] returned false. */
    public fun finish(): R
}

/**
 * Folds a tree with an explicit stack of frames, so no call recurses over the nesting depth.
 *
 * The stack starts with [root]. While it is not empty, the top frame is taken: when it has a member, [open] turns the
 * member into a frame and the frame is pushed, so a frame is opened in pre-order. Otherwise the frame is removed and
 * finished, and its result goes to the new top frame by [TreeFrame.accept], so each result reaches its parent after
 * the whole subtree below it is finished. One [open], one [TreeFrame.finish] and one [TreeFrame.accept] run per
 * frame.
 *
 * @param root The frame of the whole tree.
 * @param open The frame of a member that a frame handed out.
 * @return The result of [root], the last frame finished.
 */
public fun <M, R> foldTree(
    root: TreeFrame<M, R>,
    open: (M) -> TreeFrame<M, R>,
): R {
    val stack = ArrayDeque<TreeFrame<M, R>>()
    stack.addLast(root)
    while (true) {
        val frame = stack.last()
        if (frame.hasNext()) {
            stack.addLast(open(frame.next()))
            continue
        }
        stack.removeLast()
        val result = frame.finish()
        val parent = stack.lastOrNull() ?: return result
        parent.accept(result)
    }
}
