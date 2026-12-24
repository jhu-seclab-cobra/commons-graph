# Depth-First Walk Design

## Design Overview

Code: `algorithm/DepthFirstWalk.kt`

- **Classes:** None; two public functions in `DepthFirstWalk.kt`, one per overload.
- **Relationships:** The two overloads share no code; the keyed one adds a seen set to the body of the other. The
  breadth-first walk and the filtered reachability of [Walk](design-algorithm-walk.md) are siblings: they mark a key
  when it is reached and return each key once, while this walk takes a stack of items from the caller's `children`
  and marks a key when its item is popped. [Object walk](design-algorithm-object-walk.md) collects identifiers of one
  object graph and does not return the items.
- **Abstract:** None.
- **Exceptions:** No algorithm-specific exception type.
- **Dependency roles:** An `ArrayDeque` holds the stack and a `HashSet` the keys; the caller supplies the children of
  an item and, in the keyed overload, the key of an item.

The functions live in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module, beside the
functions of [Graph algorithm design](design-algorithm.md). They name no Graph, Storage or Node ID type: the item type
`T` and the key type `K` are type parameters. Steps and bounds: [Depth-first walk](spec-algorithm-depth-first-walk.md).

## Function Specifications

### `depthFirstSequence(start: Iterable<T>, children: (T) -> Sequence<T>): Sequence<T>`

- **Visibility:** Public; not `inline`, since the body runs inside a sequence builder.
- **Responsibility:** Yield the items of a depth-first walk with a last-in first-out stack, over children the caller
  supplies, for a structure where each item is reached once (a tree).
- **Behavior:** The stack starts with the `start` items in the order given. A step pops the last item and yields it.
  When the consumer asks for the next item, `children` of the yielded item is called once and its items are pushed in
  the order given. A caller that prunes leaves the pruned item out of `children`; the start items are not filtered.
- **Input:** A finite tree. `start` is read when the sequence is first iterated.
- **Output:** Each item in pop order. A consumer that stops early leaves the children of the last yielded item and of
  every item below it unread. Each iteration is a new walk.
- **Cost:** One `children` call and one function call per item; no seen set, and no allocation beyond the stack, the
  sequence state and what `children` returns.
- **Errors:** An exception of `children` reaches the consumer that asked for the next item, unchanged.
- **Verification:** `DepthFirstWalkTest` covers pop order, several start items, the read-once and on-demand children
  and a pruned child.

### `depthFirstSequence(start: Iterable<T>, children: (T) -> Sequence<T>, keyOf: (T) -> K): Sequence<T>`

- **Visibility:** Public; `K` has stable equality and hash code.
- **Responsibility:** The same walk for a structure where an item can be pushed twice (a diamond, a cycle).
- **Behavior:** A popped item whose key is marked is skipped and its `children` is not called. Otherwise its key is
  marked, it is yielded, and its children follow as above. The key is marked at the pop, not at the push, so the
  first popped item of a key wins and the order is the order of the overload without a key on a structure with no
  repeated key. `keyOf` is called once per popped item.
- **Output:** The first popped item of each key, in pop order.
- **Errors:** An exception of `keyOf` or `children` reaches the consumer unchanged.
- **Verification:** `DepthFirstWalkTest` covers a key met twice, with the children reads counted, and the overload
  without a key on the same structure.

## Exception / Error Types

The functions introduce no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.depthFirstSequence

val edges = mapOf(1 to listOf(2, 3), 2 to listOf(4), 3 to listOf(4))
val walked = depthFirstSequence(listOf(1), { edges[it].orEmpty().asSequence() }, { it }).toList()
check(walked == listOf(1, 3, 4, 2))
```
