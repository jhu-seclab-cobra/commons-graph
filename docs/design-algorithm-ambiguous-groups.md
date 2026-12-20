# Ambiguous Groups Design

## Design Overview

- **Classes:** None; one public extension function in `AmbiguousGroups.kt`, in
  `edu.jhu.cobra.commons.graph.algorithm`.
- **Relationships:** Independent of the other functions of [Graph algorithm design](design-algorithm.md).
- **Abstract:** None.
- **Exceptions:** No algorithm-specific exception type.
- **Dependency roles:** Kotlin collections describe the input and output; the caller functions supply eligibility,
  the key and the acceptance test.

An ambiguous group is a set of two or more eligible items that share one key and that the caller's acceptance test
accepts item by item; its members are items a caller cannot tell apart by the key. The function needs no Graph,
Storage or Node ID: items and keys are any types, so a caller can group Nodes by a bound name, declarations by a
table key or any other items. Steps and bounds: [Ambiguous groups](spec-algorithm-ambiguous-groups.md).

## Function Specifications

### `Iterable<T>.ambiguousGroupMembers(eligible, keyOf, accepts): Set<T>`

- **Visibility:** Public; `T` and `K` are any types with stable equality and hash code, and `K` is non-null.
- **Responsibility:** Return the items of the groups of two or more eligible items whose every item is accepted.
- **Behavior:** Group the eligible items by `keyOf`; ignore the items whose key is null; keep the groups that hold two
  or more items and whose items `accepts` all accepts; return their items as one set. The test order is `eligible`
  once per item, `keyOf` once per eligible item, then `accepts` per group of two or more items, in the order of the
  first item of each group, on its items in order until the first that `accepts` rejects.
- **Input:** A finite iterable, read once; `eligible`; `keyOf`; `accepts`, which accepts every item by default.
- **Output:** A mutable `HashSet` typed as `Set<T>`; empty when no group is kept.
- **Errors:** An exception of any caller function reaches the caller unchanged.
- **Verification:** `AmbiguousGroupsTest` checks a singleton group, an ineligible item, an item with no key, a group
  with a rejected item, and the calls of `accepts`.

## Caller Example

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.ambiguousGroupMembers

val names = listOf("a1", "a2", "b1", "x1", "x2")
// Items that share a first letter, leaving out the "x" items; "b1" is alone in its group and "a1", "a2" are kept.
val ambiguous = names.ambiguousGroupMembers(
    eligible = { !it.startsWith("x") },
    keyOf = { it.take(1) },
    accepts = { it != "b9" },
)
check(ambiguous == setOf("a1", "a2"))
```
