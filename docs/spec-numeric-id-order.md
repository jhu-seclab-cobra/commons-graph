# Numeric ID order

Declarations: [numeric ID order design](design-numeric-id-order.md).

## Compare two IDs

### Problem

Order ID texts that end in an issued count by that count, not by the digits as text, with a total order on every text.

### Steps

1. Compare the prefixes, the text before the first separator, as text.
2. On equal prefixes compare the numbers: the text after the last separator read as a `Long`, or `Long.MAX_VALUE` when it does not read as one.
3. On equal numbers compare the whole texts.

### Invariants

- The order is total and consistent: the three keys are each a total order and the last key is the identity of the text.
- With separator `_`: `AST_9` before `AST_10`; `ADG_20` before `AST_3`; `AST_10` before `AST_x`.
- A text without a separator has itself as prefix and as number text.

### Termination

No loop beyond the string scans.

### Complexity

O(L) time per comparison for texts of length L, with no allocation beyond the substrings.
