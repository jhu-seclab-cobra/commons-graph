# Numeric ID Order Design

## Design Overview

- **Functions:** `numericIdOrder` (top-level function) in `edu.jhu.cobra.commons.graph`.
- **Relationships:** Pure function over ID texts; it reads no graph. A caller passes the result to `sortedWith` or `compareBy`.
- **Exceptions:** None.
- **Dependency roles:** Pure comparator factory. Algorithm steps: [Numeric ID order](spec-numeric-id-order.md).

IDs such as `AST_9` and `AST_10` are texts that end in an issued count. A plain text order puts `AST_10` before `AST_9`. The order here reads the count, with the separator of the ID format given by the caller.

## Function Specifications

### `numericIdOrder(separator: Char = '_'): Comparator<String>`

Code: `NumericIdOrder.kt`

- **Visibility:** Public.
- **Behavior:** Compares in turn the prefix (the text before the first `separator`), the number (the text after the last `separator` read as a `Long`; `Long.MAX_VALUE` when it is not one) and the whole text. A text with no separator is its own prefix and number text. A keyed ID whose text after the last separator is not a number sorts after the numbered IDs of its prefix and is ordered by the whole text.
- **Cost:** One prefix split and one number parse per side of each comparison; no cache.
- **Verification:** `NumericIdOrderTest` covers digit count, prefix, non-number, tie, no separator and another separator.

## Caller Examples

```kotlin
val creationOrder: Comparator<String> = numericIdOrder('_')
val ordered = ids.sortedWith(creationOrder)
```
