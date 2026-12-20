# Unordered Pair

Declaration: [Unordered pair design](design-unordered-pair.md). The pair holds two distinct values of one type and compares and hashes them without regard to their order.

## Equality and Hash

### Problem

For values `a` and `b` of one type with `a != b`, make `UnorderedPair(a, b)` and `UnorderedPair(b, a)` equal with one hash code, and keep the hash codes of pairs of values with neighboring hash codes apart.

### Steps

1. Construction: if `first == second`, throw `IllegalArgumentException`; otherwise store `first`, `second` and the set `{first, second}` in that order.
2. `equals(other)`: true when `other` is an `UnorderedPair` and either `first == other.first && second == other.second` or `first == other.second && second == other.first`.
3. `hashCode()`: let `x = first.hashCode()` and `y = second.hashCode()`; return `x + y + x * y` in `Int` arithmetic.

### Invariants

- `UnorderedPair(a, b) == UnorderedPair(b, a)` and their hash codes are equal, because the hash is symmetric in `x` and `y`.
- The hash is `(x + 1) * (y + 1) - 1` in `Int` arithmetic, so two pairs whose element hash codes have the same sum differ when their products differ. `UnorderedPair("a", "d")` and `UnorderedPair("b", "c")` share the sum 197 and hash to 9897 and 9899.
- A data class over a pair and a nullable field hashes as `31 * pair.hashCode() + field.hashCode()` (0 for null).

### Termination

Straight-line code; no loop.

### Complexity

Construction allocates the pair and one two-element set. `equals` makes at most four element comparisons; `hashCode` makes two element hash calls and no allocation.
