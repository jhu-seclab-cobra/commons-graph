# Agreed Value Design

## Design Overview

- **Functions:** Public top-level `agreedValue` in `edu.jhu.cobra.commons.graph` (file `AgreedValue.kt`).
- **Relationships:** Stands alone and depends on no Graph, Storage or Label type.
- **Abstract:** None; the element type, the projected type and the projection are parameters.
- **Exceptions:** None of its own; an exception thrown by the projection or by `equals` propagates.
- **Dependency roles:** The function owns the walk over the elements and the comparison of the projected values. The caller owns what an element stands for and what a missing agreement means.

Steps and bounds: [Agreed value](spec-agreed-value.md). The companion read that keeps a null result per key is [Null-keeping map read](design-nullable-get-or-put.md).

## Function Specifications

### `Iterable<T>.agreedValue(projection: (T) -> R): R?`

Code: `AgreedValue.kt`

- **Visibility:** Public, `inline`, with `R : Any`.
- **Responsibility:** Return the one value `projection` gives on every element, or null when the collection is empty or two elements give different values.
- **Behavior:** Reads the elements in iteration order, calls `projection` once per element read, and returns null at the first element whose value differs by `equals` from the first element's.
- **Verification:** `AgreedValueTest` checks agreement, disagreement, the empty collection and the stop at the first disagreement.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.agreedValue

check(listOf("ab", "cd").agreedValue { it.length } == 2)
check(listOf("ab", "c").agreedValue { it.length } == null)
check(emptyList<String>().agreedValue { it.length } == null)
```
