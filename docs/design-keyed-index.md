# Keyed Index Design

## Design Overview

- **Classes:** Public `KeyedIndex<K, V : Any, S>` and `SlotCache<K, T, E>`.
- **Relationships:** None; the classes stand alone and depend on no Graph, Storage or Label type. An entry such as
  [`FollowedSteps`](design-followed-steps.md) can implement the follow rule the caller passes.
- **Abstract:** None; the key type `K`, the entry type `V`, the stored type `S`, the decode function and the follow
  function are type and constructor parameters, as are the slot count and the element mapping of `SlotCache`.
- **Exceptions:** No exception type of its own; an exception thrown by the caller's decode, follow or element function
  propagates to `of`.
- **Dependency roles:** `KeyedIndex` owns the map from key to entry. The caller owns the keys, decoding a stored value
  into an entry, and the rule by which an entry follows a stored value. `SlotCache` owns the slots of each key and
  their reuse rule; the caller owns the keys, the meaning of a slot, the element mapping and the lock that serializes
  its calls.

The class lives in `edu.jhu.cobra.commons.graph.index` in the core `commons-graph` module. A caller keeps an
in-memory entry derived from an immutable stored value beside that value, for example the recorded inputs of one edge.
The index returns the entry of a key while the entry still follows the stored value, and decodes the stored value once
when it does not. A slot cache serves the lists a caller stores beside such an entry: it keeps the last stored list of
each slot and the immutable set built from it, and reuses the set while the list stays the same or equal. Their steps
and bounds: [Keyed index](spec-keyed-index.md).

## Class / Type Specifications

### `KeyedIndex<K, V : Any, S>`

Code: `index/KeyedIndex.kt`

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

### `SlotCache<K, T, E>`

Code: `index/SlotCache.kt`

- **Responsibility:** Keep, per key, a fixed number of slots, each the last stored list and the unmodifiable set built
  from it, and answer the set of a stored list for one slot.
- **Constructor:** `SlotCache(slots: Int, element: (T) -> E)`. `slots` is the number of slots of every key; `element`
  maps a list element to the element of the set.
- **State:** A hash map from key to an array of `slots` slots; a slot holds the stored list last seen and its set.
- **Methods:** `of(key: K, slot: Int, stored: List<T>?): Set<E>` answers the set for `stored` as the table below says.

| `stored` against the slot | Answer | Slot afterwards |
|---|---|---|
| null | the empty set | cleared when the key exists; no key is created |
| identical to the slot's list, or equal to it | the slot's set | the slot keeps its set and holds the newest list reference |
| any other list | a new unmodifiable set of the mapped elements in list order | replaced by the new list and set |

- **Lifetime:** A slot lives until a different list or a null list replaces it; the key's array lives as long as the
  cache.
- **Threading:** One owner calls every operation, or the caller holds its own lock around each call.

## Function Specifications

### `of(key: K, stored: S): V`

- **Responsibility:** Give the entry of `key` for the stored value `stored`.
- **Guarantees after return:** The returned entry is the one held under `key`. It was accepted by `follows` for
  `stored`, or it is the result of the single `decode(stored)` call this call made.
- **Cost:** A hit performs one map lookup and one `follows` call, with no `decode` call and no allocation by the
  index. A miss performs one map lookup, one `follows` call when an entry was held, one `decode` call and one map
  store.

### `SlotCache.of(key, slot, stored)`

- **Responsibility:** Give the set of `stored` for the slot, building it only for a list the slot does not hold.
- **Cost:** An identical list costs one reference comparison. An equal but distinct list costs one reference
  comparison and one linear list comparison, and builds nothing. A different list costs those comparisons, one set of
  the mapped elements and one array store. The cache copies no stored list; it holds the caller's list.

## Exception / Error Types

The classes introduce no exception type. A `decode` or `follows` failure propagates to the caller of `of`; a failed
`decode` leaves the held entry in place, and a failed `follows` leaves the entry the function left. A slot outside
`0 until slots` fails with an `IndexOutOfBoundsException` when the key holds a slot array.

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

A caller keeps the set of caller names of each edge for two storage layers and reuses it while the stored list is
equal:

```kotlin
import edu.jhu.cobra.commons.graph.index.SlotCache

val names = SlotCache<Int, String, String>(slots = 2, element = String::uppercase)

val set = names.of(1, 0, listOf("a", "b"))
check(names.of(1, 0, listOf("a", "b")) === set)  // equal list: the same set
check(names.of(1, 0, null).isEmpty())            // null list: slot cleared
```
