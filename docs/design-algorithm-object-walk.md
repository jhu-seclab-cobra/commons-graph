# Object Walk Design

## Design Overview

- **Classes:** Private `ObjectWalk` owns the state of one call; it is not part of the public interface.
- **Relationships:** `collectObjectIds` creates one `ObjectWalk` per call and returns its identifier set.
- **Abstract:** None.
- **Exceptions:** No algorithm-specific exception type.
- **Dependency roles:** Kotlin collections hold the seeds, results and traversal state; the two function parameters
  supply what differs between callers.

The function lives in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module, beside the
functions of [Graph algorithm design](design-algorithm.md). It needs no Graph, Storage, Node ID or map: the caller
describes its own objects through two functions, so the walk fits any structure of linked objects, such as
replaceable cells and unions, that carries identifiers. Algorithm steps and bounds:
[Object walk](spec-algorithm-object-walk.md).

## Class / Type Specifications

### `ObjectWalk<N, I>` (private)

- **Responsibility:** Own the state of one `collectObjectIds` call.
- **State:** The two caller functions, an identity-based set of visited objects, a stack of unread successor
  iterators and the insertion-ordered identifier set.
- **Methods:** `run` starts from each seed and returns the identifier set; a private method visits one object.
- **Lifetime:** All state except the returned set is released with the call.

## Function Specifications

### `collectObjectIds(seeds: Iterable<N>, successors: (N) -> Iterable<N>, identifiersOf: (N) -> Iterable<I>): Set<I>`

Code: `algorithm/ObjectWalk.kt`

- **Visibility:** Public; `N` is non-null, `I` is any type with stable equality and hash code.
- **Responsibility:** Return the identifiers carried by every object reachable from the seeds.
- **Behavior:** Walk depth first. A seed or successor that was visited before is skipped; otherwise the walk adds
  the identifiers of the object, then takes its successors in the order given. Visited objects are told apart by
  reference identity, never by `equals`, so distinct equal objects are both visited. An object that carries no
  identifier adds none and still leads to its successors; no seed gives an empty set.
- **Input:** Finite seeds and successor collections. `successors` and `identifiersOf` return the same result for
  the same object during the call, and the caller changes no object during the call.
- **Output:** The distinct identifiers in a `LinkedHashSet`, each at its first occurrence in visit order. The visit
  order is left first: the whole walk below the first successor precedes the second successor, and a seed
  precedes the later seeds.
- **Errors:** None for the documented input; an exception of a caller function reaches the caller unchanged.
- **Verification:** `ObjectWalkTest` covers no seeds, an object without identifiers, left-first order, a shared
  object, a cycle, equal but distinct objects and a chain of 100000 objects.

## Exception / Error Types

The function introduces no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.collectObjectIds

class Cell(val ids: List<String>, var next: Cell? = null)

val last = Cell(listOf("c"))
val first = Cell(listOf("a", "b"), last)
last.next = first
val ids = collectObjectIds(
    seeds = listOf(first),
    successors = { listOfNotNull(it.next) },
    identifiersOf = { it.ids },
)
check(ids.toList() == listOf("a", "b", "c"))
```

A caller that counts reads wraps the two functions; each is called once per visited object.
