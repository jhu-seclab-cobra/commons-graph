# Postorder Walk Design

## Design Overview

- **Classes:** None; one public function in `PostorderWalk.kt`.
- **Relationships:** The function is the finish-order sibling of the stack walk of
  [Depth-first walk](design-algorithm-depth-first-walk.md), which yields an item when it is popped. It differs from the
  fold of [Tree fold](design-algorithm-tree-fold.md) in giving the items, not results folded by frames, and in
  marking a key so that a graph with repeated items ends.
- **Abstract:** None.
- **Exceptions:** No algorithm-specific exception type.
- **Dependency roles:** Two `ArrayDeque` values hold the entered items and their children iterators and a `HashSet`
  the keys; the caller supplies the children of an item and its key.

The function lives in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module. It names no Graph,
Storage or Node ID type: the item type `T` and the key type `K` are type parameters. Steps and bounds:
[Postorder walk](spec-algorithm-postorder-walk.md).

## Function Specifications

### `postorderSequence(root: T, children: (T) -> Sequence<T>, keyOf: (T) -> K): Sequence<T>`

Code: `algorithm/PostorderWalk.kt`

- **Visibility:** Public; not `inline`, since the body runs inside a sequence builder. `K` has stable equality and
  hash code.
- **Responsibility:** Yield the items reachable from `root` in finish order, without recursion.
- **Behavior:** The key of the root is marked and the root is entered: its children iterator is taken with one
  `children` call. While an entered item has a next child, the child is taken; when its key is not marked, the key is
  marked and the child is entered, otherwise the child is skipped with no `children` call. An item whose iterator is
  exhausted is yielded. The root is yielded last. The order is not reversed; a caller that needs reverse postorder
  reverses the result.
- **Input:** A finite structure. The key is marked when the item is first met, before the item is entered.
- **Output:** Each reached item once, in finish order. A consumer that stops early leaves later items unentered.
- **Cost:** One `children` call and one iterator per entered item, one `keyOf` call per child taken; the stacks hold one
  entry per unfinished item.
- **Errors:** An exception of `children` or `keyOf` reaches the consumer that asked for the item, unchanged.
- **Verification:** `PostorderWalkTest` covers finish order with the root last, a key met twice by a diamond and by a
  cycle, and the `children` calls per entered item.

## Exception / Error Types

The function introduces no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.postorderSequence

val edges = mapOf(0 to listOf(1, 2), 1 to listOf(3), 2 to listOf(3))
val finished = postorderSequence(0, { edges[it].orEmpty().asSequence() }, { it }).toList()
check(finished == listOf(3, 1, 2, 0))
check(finished.asReversed() == listOf(0, 2, 1, 3))
```
