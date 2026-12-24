# Relation Classes Design

## Design Overview

- **Classes:** None; one public function in `RelationClasses.kt`.
- **Relationships:** It calls [`visitPairs`](design-algorithm-pair-visits.md) with every element eligible to enumerate the unordered pairs in list order, and adds the merging of classes.
- **Abstract:** None.
- **Exceptions:** No algorithm-specific exception type.
- **Dependency roles:** Kotlin lists and sets hold the elements and the classes; a caller function supplies the relation on two elements.

The function lives in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module. It names no Graph, Storage or Node type: the element type `E` is a type parameter, so a caller whose elements are positions, node IDs or locations uses it unchanged. What it means for two elements to be related, and how costly the question is, belong to the caller's relation. Steps and bounds: [Relation classes](spec-algorithm-relation-classes.md).

## Function Specifications

### `relationClasses(elements: List<E>, related: (E, E) -> Boolean): Set<Set<E>>`

Code: `algorithm/RelationClasses.kt`

- **Visibility:** Public `inline`; it calls only Kotlin standard library declarations and the public `visitPairs`, so the explicit API mode accepts it. `related` is inlined into the caller.
- **Responsibility:** Join the elements that a chain of related pairs connects into one class and return the classes of two or more elements.
- **Behavior:** Each element starts in a class of its own. The unordered pairs are visited once in list order, the earlier element first. A pair whose two elements are in one class is skipped without calling `related`. For another pair, `related` is called, and when it answers true the two classes merge. The relation needs no transitivity: the merge makes the classes transitive.
- **Input:** A finite list of distinct elements; with fewer than two elements there is no pair. Two equal elements would be one class member, so a caller does not pass them.
- **Output:** A set of the classes that hold two or more elements, each a set; empty when no pair is related. The classes are mutable sets that the caller may read; the function keeps no reference to them.
- **Cost:** At most `n * (n - 1) / 2` calls of `related` for `n` elements, none for a pair already joined. Each visited pair scans the classes to find its two, which is O(n), and `visitPairs` copies the list once.
- **Errors:** None for the documented input. An exception of `related` reaches the caller unchanged.
- **Verification:** `RelationClassesTest` covers two related elements with a dropped singleton, a chain joined through a middle element, a skipped pair with the call order, and fewer than two elements.

## Exception / Error Types

The function introduces no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.relationClasses

// Numbers that end in the same digit or begin with the same digit are joined; a number alone is dropped.
val numbers = listOf(11, 20, 31, 42, 5)
val classes = relationClasses(numbers) { a, b -> a % 10 == b % 10 || a / 10 == b / 10 }

check(classes == setOf(setOf(11, 31)))
```
