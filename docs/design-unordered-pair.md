# Unordered Pair Design

## Design Overview

- **Classes:** Public `UnorderedPair<T>` in `edu.jhu.cobra.commons.graph` (file `UnorderedPair.kt`).
- **Relationships:** Stands alone and depends on no Graph, Storage or Label type.
- **Abstract:** None; the element type `T` is a type parameter.
- **Exceptions:** The constructor raises `IllegalArgumentException` when the two values are equal.
- **Dependency roles:** The class owns the order-free equality and hash of two distinct values. The caller owns the meaning of the values and any further field of its own key; a caller that adds a field wraps the pair in a data class over the pair and that field, whose hash is `31 * pair.hashCode() + field.hashCode()`.

The class lives in `UnorderedPair.kt` beside the other root files of the core `commons-graph` module. Steps and bounds: [Unordered pair](spec-unordered-pair.md).

## Class / Type Specifications

### `UnorderedPair<T>`

Code: `UnorderedPair.kt`

- **Visibility:** Public class.
- **Constructor:** `UnorderedPair(first: T, second: T)`; throws `IllegalArgumentException` when `first == second`.
- **State:** `first` and `second` in the order of construction, and `members: Set<T>`, a set of the two values in that order, built once at construction. Immutable; safe for concurrent use when `T` is.
- **Equality:** `UnorderedPair(a, b) == UnorderedPair(b, a)`.
- **Hash:** `first.hashCode() + second.hashCode() + first.hashCode() * second.hashCode()` in `Int` arithmetic. A set of two values hashes by the sum alone, which many pairs of values created in a row share (neighboring hash codes); the product tells them apart.
- **Verification:** `UnorderedPairTest` checks equality and hash in both orders, the refusal of equal values, the hash value of a fixed pair, the hash of a data class over the pair and a field, and the order of `first`, `second` and `members`.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.UnorderedPair

data class Link(val ends: UnorderedPair<String>, val note: String?)

check(Link(UnorderedPair("a", "b"), null) == Link(UnorderedPair("b", "a"), null))
check(UnorderedPair("a", "b").members == setOf("a", "b"))
```
