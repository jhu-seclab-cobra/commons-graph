# Counted Pair Field Design

## Design Overview

- **Classes:** Public `CountedPairField<P : Any>`.
- **Relationships:** Uses `StoredTrees` of commons-value for the persistent list layout. It depends on no Graph, Label
  or Storage type. `CountedHistory` of commons-value holds the same pairs as a persistent tree, and `references` serves
  both.
- **Abstract:** None; the pair type `P`, its two projections to text and its constructor from two texts are
  constructor parameters.
- **Exceptions:** `IllegalStateException` from `decode`; `IllegalArgumentException` from `decodeAtBoundary`.
- **Dependency roles:** `CountedPairField` owns the entry layout, the part checks, the uniqueness check and the
  enumeration order. The caller owns the meaning of the two texts, the stored property name, the words of its failure
  messages and the reference numbering that `node` and `label` return.

The class lives in `edu.jhu.cobra.commons.graph.storage`. A caller stores an ordered pair of two texts with an
optional count as one entry of a persistent list of trees, for example the exact label and the writer of one record.
The list layout, the weights and the six-element read bound belong to `StoredTrees`; its steps and bounds:
[Counted pair field](spec-counted-pair-field.md).

## Class / Type Specifications

### `CountedPairField<P : Any>`

- **Responsibility:** Encode, decode and enumerate the references of the pairs of one stored property.
- **Constructor:** `CountedPairField(key, entry, firstPart, secondPart, first, second, pairOf)`. `key` is the stored
  property name that `StoredTrees` names in a malformed-record message. `entry`, `firstPart` and `secondPart` are the
  words that name one entry and its two texts in the messages of `decode`. `first` and `second` project a pair to its
  texts; `pairOf` builds a pair from them.
- **State:** One `StoredTrees` bound to `key`; no mutable state.
- **Entry:** `[first, second]`, or `[first, second, count]` when the count is not 0, with `count` an integer in
  `0..Int.MAX_VALUE`.
- **Threading:** No state is shared between calls; the stored lists are immutable once shared.

Code: `storage/CountedPairField.kt`

## Function Specifications

### `prepend(stored: ListVal?, pair: P, count: Int = 0): ListVal`

- **Responsibility:** Add one entry before the entries of `stored`; a null list is empty.
- **Behavior:** One `StoredTrees.encode` call. It reads at most six old list elements, allocates fixed-size lists and
  shares every older list.

### `encode(counted: Map<P, Int>): ListVal`

- **Responsibility:** The list of the pairs of `counted`, the first map entry the oldest.
- **Behavior:** The fold of `prepend` over the map entries.

### `decode(stored: ListVal): Map<P, Int>`

- **Responsibility:** Each entry of `stored` once, oldest first, as a pair with its count (0 when absent).
- **Errors:** `IllegalStateException` when an entry holds other than two or three parts, a part is not text, a count
  is not an integer in range, a pair repeats (the message names `entry` and the pair), or the list layout is malformed.

### `decodeAtBoundary(stored: ListVal, message: String): Map<P, Int>`

- **Responsibility:** `decode` for a compatibility value that a caller admits as an argument.
- **Errors:** `IllegalArgumentException` with `message` and the `decode` failure as cause.

### `references(pairs: Sequence<P>, node: (String) -> Int, label: (String) -> Int?): List<Int>`

- **Responsibility:** For each pair in the order given, the reference of its second text through `node`, then the
  reference of its first text through `label` when `label` returns one.
- **Behavior:** One pass; two projections and at most two function calls per pair. The caller supplies the pairs of
  a decoded list (`decode(stored).keys`) or of a persistent tree read oldest first, and gets one enumeration.

## Exception / Error Types

- `IllegalStateException` reports a malformed or repeated entry; `StoredTrees` reports the list layout failures with
  the same type.
- `IllegalArgumentException` reports the same failure at a field boundary through `decodeAtBoundary`.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.storage.CountedPairField

data class Owner(val kind: String, val id: String)

val owners = CountedPairField<Owner>(
    key = "owners", entry = "owner", firstPart = "kind", secondPart = "id",
    first = Owner::kind, second = Owner::id, pairOf = ::Owner,
)

val stored = owners.prepend(owners.prepend(null, Owner("a", "n1")), Owner("b", "n2"), count = 2)
check(owners.decode(stored) == mapOf(Owner("a", "n1") to 0, Owner("b", "n2") to 2))
val ids = mapOf("n1" to 1, "n2" to 2, "b" to 9)
val refs = owners.references(owners.decode(stored).keys.asSequence(), { ids.getValue(it) }, { ids[it] })
check(refs == listOf(1, 2, 9))
```
