# Reverse postorder

## Design Overview

The public function in `algorithm/ReversePostorder.kt` in the core `commons-graph` module
uses the [finish order](spec-algorithm-postorder-walk.md) of the lazy walk.
The [reverse walk](spec-algorithm-reverse-postorder.md) needs every finish before it can
return the first key. It pairs each key with its iterator on one stack and fills the result
directly, without a sequence of intermediate results.

## Class / Type Specifications

Each call owns the stack, the marked keys and the finish list. Only the list remains reachable
through the returned view.

## Function Specifications

### `reversePostorder(root: K, successors: (K) -> Iterable<K>): List<K>`

Code: `algorithm/ReversePostorder.kt`

- **Responsibility** — Give each reachable key once in reverse finish order.
- **Input** — A root and ordered successor iterables describing a finite graph. Keys have
  stable equality and hash codes. Keep each iterator valid until exhausted.
- **Behavior** — Discover the root first. Request successors once at discovery, consuming
  each in the order given. Repeated keys keep their first discovery.
- **Output** — A read-only list starting with the root. The caller chooses traversal priority
  through the order of successors.
- **Errors** — Callback and iteration exceptions propagate unchanged.

## Exception / Error Types

The function introduces no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.reversePostorder

val edges = mapOf(0 to listOf(1, 2), 1 to listOf(3), 2 to listOf(3))
val order = reversePostorder(0) { edges[it].orEmpty() }
check(order == listOf(0, 2, 1, 3))
```
