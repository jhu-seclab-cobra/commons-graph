# Null-Keeping Map Read Design

## Design Overview

- **Functions:** Public top-level `getOrPutNullable` in `edu.jhu.cobra.commons.graph` (file `GetOrPutNullable.kt`).
- **Relationships:** Stands alone and depends on no Graph, Storage or Label type.
- **Abstract:** None; the key type, the value type and the compute function are parameters.
- **Exceptions:** None of its own; an exception thrown by the compute function propagates and stores nothing.
- **Dependency roles:** The function owns the presence test and the store. The caller owns the map, its thread confinement and the meaning of a stored null.

Steps and bounds: [Null-keeping map read](spec-nullable-get-or-put.md). Kotlin's `getOrPut` reads a null value as a missing entry and computes it again; this function reads the entry's presence.

## Function Specifications

### `MutableMap<K, V?>.getOrPutNullable(key: K, compute: () -> V?): V?`

Code: `GetOrPutNullable.kt`

- **Visibility:** Public, `inline`, with `V : Any`.
- **Responsibility:** Return the value stored for `key`, or compute it, store it and return it when the map holds no entry for `key`.
- **Behavior:** Tests `containsKey(key)`; on a hit returns `get(key)`, null included, without calling `compute`. On a miss calls `compute` once, puts its result, null included, and returns it.
- **Verification:** `GetOrPutNullableTest` checks that a null result and a non-null result are each computed once per key.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.getOrPutNullable

val found = HashMap<String, Int?>()
check(found.getOrPutNullable("a") { null } == null)
check(found.getOrPutNullable("a") { error("computed again") } == null)
```
