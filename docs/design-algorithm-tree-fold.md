# Tree Fold Design

## Design Overview

- **Classes:** One public interface, `TreeFrame<M, R>`; the caller implements it, and the library holds no implementation.
- **Relationships:** `foldTree` is independent of the other functions of the package. `forEachBreadthFirst` ([walk](design-algorithm-walk.md)) walks a graph by keys and gives each item once; the fold walks a tree whose members the frames hand out, opens a frame per member and delivers each finished result to the parent frame.
- **Abstract:** `TreeFrame` has no implementation in the library.
- **Exceptions:** No algorithm-specific exception type; an exception of a frame or of `open` reaches the caller and leaves the stack of that call.
- **Dependency roles:** An `ArrayDeque` of frames is the only state; the caller supplies the frames and the function that opens a member.

The declarations live in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module, file `TreeFrame.kt`. They name no Graph, Storage or Node ID type: the member type `M` and the result type `R` are type parameters. Steps and bounds: [Tree fold](spec-algorithm-tree-fold.md).

## Class / Type Specifications

### `TreeFrame<M, R>`

Code: `algorithm/TreeFrame.kt`

- **Responsibility:** One open value of the tree: it hands out its members, takes the result of each member after that member finished, and gives its own result.
- **Methods:** `hasNext(): Boolean`; `next(): M`, called only after `hasNext` returned true; `accept(result: R)`, called after the frame of the member last returned by `next` finished; `finish(): R`, called once after `hasNext` returned false.
- **Values:** Each frame supplies its own `finish` result. A nullable `R` permits null, including at a leaf.
- **Lifetime:** A frame is opened when its member is reached and dropped when it finishes.

## Function Specifications

### `foldTree(root: TreeFrame<M, R>, open: (M) -> TreeFrame<M, R>): R`

- **Visibility:** Public; not `inline`.
- **Responsibility:** Fold a tree with an explicit stack of frames and return the result of the root.
- **Behavior:** The stack starts with the root. The top frame is taken; when `hasNext` holds, `open(next())` is pushed. Otherwise the frame is removed, `finish` gives its result, and the new top frame receives the result by `accept`. A removed frame with no frame beneath it is the root, and its result is returned. Each frame finishes once. For each non-root frame, `open` runs once and the parent accepts its result once.
- **Input:** A finite tree. A frame hands out its members in the order the caller wants them opened.
- **Output:** The result of the last frame finished, which is the root.
- **Cost:** O(frames); the stack holds one frame per open value on the current path, so no call recurses over the nesting depth.
- **Errors:** None for the documented input.
- **Verification:** `TreeFoldTest` covers the order of `open`, `accept` and `finish` on a nested tree, a null result and a nesting of 200000 frames.

## Exception / Error Types

The declarations introduce no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.TreeFrame
import edu.jhu.cobra.commons.graph.algorithm.foldTree

// The nesting depth of lists: a frame finishes with one more than its deepest member.
class Depth(private val items: Iterator<Any>) : TreeFrame<Any, Int> {
    private var deepest = 0

    override fun hasNext() = items.hasNext()

    override fun next() = items.next()

    override fun accept(result: Int) {
        deepest = maxOf(deepest, result)
    }

    override fun finish() = deepest + 1
}

fun open(value: Any) = Depth((value as? List<*>).orEmpty().filterNotNull().iterator())

check(foldTree(open(listOf(1, listOf(2, listOf(3)))), ::open) == 4)
```
