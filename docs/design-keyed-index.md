# Keyed Index Design

## Design Overview

- **Classes:** Public `KeyedIndex<K, V : Any, S>`.
- **Relationships:** None; the class stands alone and depends on no Graph, Storage or Label type. An entry such as
  [`FollowedSteps`](design-followed-steps.md) can implement the follow rule the caller passes.
- **Abstract:** None; the key type `K`, the entry type `V`, the stored type `S`, the decode function and the follow
  function are type and constructor parameters.
- **Exceptions:** No exception type of its own; an exception thrown by the caller's decode or follow function
  propagates to `of`.
- **Dependency roles:** `KeyedIndex` owns the map from key to entry. The caller owns the keys, decoding a stored value
  into an entry, and the rule by which an entry follows a stored value.

The class lives in `edu.jhu.cobra.commons.graph.index` in the core `commons-graph` module. A caller keeps an
in-memory entry derived from an immutable stored value beside that value, for example the recorded inputs of one edge.
The index returns the entry of a key while the entry still follows the stored value, and decodes the stored value once
when it does not. Its steps and bounds: [Keyed index](spec-keyed-index.md).

## Class / Type Specifications

### `KeyedIndex<K, V : Any, S>`

- **Responsibility:** Hold at most one entry per key and answer, for a key and a stored value, an entry that follows
  that value.
- **Constructor:** `KeyedIndex(decode: (S) -> V, follows: (V, S) -> Boolean)`. `decode` builds an entry from a stored
  value and is fixed for the life of the index. `follows` reports whether an entry accepts a stored value as one it
  follows; an accepting entry may update itself, as `FollowedSteps.follow` undoes steps.
- **State:** A hash map from key to entry.
- **Methods:** `of(key: K, stored: S): V` returns the held entry of `key` when `follows(entry, stored)` accepts
  `stored`. Otherwise it calls `decode(stored)` once, holds the result under `key` in place of the earlier entry and
  returns it.
- **Lifetime:** Lives as long as its owner; a replaced entry leaves the index at once.
- **Threading:** One owner calls every operation; the class holds no lock.

## Function Specifications

### `of(key: K, stored: S): V`

- **Responsibility:** Give the entry of `key` for the stored value `stored`.
- **Guarantees after return:** The returned entry is the one held under `key`. It was accepted by `follows` for
  `stored`, or it is the result of the single `decode(stored)` call this call made.
- **Cost:** A hit performs one map lookup and one `follows` call, with no `decode` call and no allocation by the
  index. A miss performs one map lookup, one `follows` call when an entry was held, one `decode` call and one map
  store.

## Exception / Error Types

The class introduces no exception type. A `decode` or `follows` failure propagates to the caller of `of`; a failed
`decode` leaves the held entry in place, and a failed `follows` leaves the entry the function left.

## Caller Examples

A caller keys entries by edge number and keeps the entry reusable while its identity-following log accepts the stored
value:

```kotlin
import edu.jhu.cobra.commons.graph.index.KeyedIndex

class Entry(val stored: List<String>?) {
    fun follow(value: List<String>?): Boolean = value === stored
}

val entries = KeyedIndex<Int, Entry, List<String>?>(decode = ::Entry, follows = Entry::follow)

val stored = listOf("a")
val first = entries.of(1, stored)
check(entries.of(1, stored) === first)         // hit: no decode
check(entries.of(1, listOf("a")) !== first)    // another list: decoded once, replaces the entry
```
