# Last Pair Cache Design

## Design Overview

- **Classes:** Public `LastPairCache<A, B, V>`.
- **Relationships:** Stands alone and depends on no Graph, Storage or Label type.
- **Abstract:** None; key types `A`, `B`, value type `V` and the `load` function are type and method parameters.
- **Exceptions:** None of its own; any exception thrown by `load` or key `equals`/`hashCode` propagates directly.
- **Dependency roles:** `LastPairCache` owns the last-pair fields and a reference to the shared nested `HashMap`. The
  caller supplies the keys, the `load` function and serialized single-owner access across an instance and its siblings.

The class lives in `LastPairCache.kt` in `edu.jhu.cobra.commons.graph.index` in the core `commons-graph` module. It
accelerates repeated queries for the same `(first, second)` pair by checking the last pair directly with `==` before
consulting a shared two-level map. Steps and bounds: [Last pair cache](spec-last-pair-cache.md).

## Class / Type Specifications

### `LastPairCache<A, B, V>`

Code: `index/LastPairCache.kt`

- **Responsibility:** Answer `get(first, second, load)` using a per-instance last-pair cache backed by a shared
  two-level `HashMap<A, HashMap<B, V>>`.
- **Constructors:** `LastPairCache()` creates an empty cache with its own backing nested map and no last pair.
- **State:** `rows: HashMap<A, HashMap<B, V>>` (shared across siblings), `hasLast: Boolean`, `lastFirst: A?`,
  `lastSecond: B?` and `lastValue: V?`.
- **Methods:**
  - `get(first: A, second: B, load: (A, B) -> V): V` returns the cached value for `(first, second)`, calling `load` at
    most once per distinct pair across the instance and all siblings.
  - `sibling(): LastPairCache<A, B, V>` returns a new `LastPairCache` sharing the same `rows` map and starting with
    `hasLast = false`.
- **Lifetime:** Lives as long as its owner; shared `rows` entries stay cached for the lifetime of the cache family.
- **Threading:** Not thread-safe; one caller owns a cache and its siblings at a time.

## Function Specifications

### `get(first: A, second: B, load: (A, B) -> V): V`

- **Responsibility:** Return the value for `(first, second)` from the last-pair slot, the nested map, or `load`.
- **Behavior:** Checks `hasLast && first == lastFirst && second == lastSecond`. On a hit, returns the stored last
  value without touching `rows` or allocating. Otherwise looks up `rows[first]?.get(second)`; if missing, invokes
  `load(first, second)` and inserts the result into `rows`. On success, sets the last pair to `(first, second)` and
  the returned value. If `load` throws, neither `rows` nor the last-pair fields change.
- **Output:** The cached or loaded `V`. **Errors:** Exceptions from `load` propagate unchanged.

### `sibling(): LastPairCache<A, B, V>`

- **Responsibility:** Create a view sharing cached pairs with an independent last-pair fast path.
- **Output:** A new `LastPairCache` backed by the same `rows` with no last pair recorded yet.

## Exception / Error Types

The class introduces no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.index.LastPairCache

val cache = LastPairCache<String, String, Int>()
val first = cache.get("site1", "callee1") { a, b -> a.length + b.length }
check(cache.get("site1", "callee1") { error("hit") } == first)
val child = cache.sibling()
check(child.get("site1", "callee1") { error("shared") } == first)
```
