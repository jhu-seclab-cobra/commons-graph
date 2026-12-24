# Keyed Lookup Design

## Design Overview

- **Classes:** None; `keyedLookup` returns either the caller's `pointRead` or a map lookup reference from one scan.
- **Relationships:** Standalone function in `edu.jhu.cobra.commons.graph.algorithm`; calls `scan` and `keyOf` only when
  `pointRead` is null.
- **Abstract:** None.
- **Exceptions:** None of its own; whatever a caller lambda throws reaches the caller.
- **Dependency roles:** Kotlin sequences and maps hold the scanned index when `pointRead` is null; no graph, label or
  storage type appears.

The function lives in `KeyedLookup.kt` in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module,
beside the functions of [Graph algorithm design](design-algorithm.md). Callers that support direct per-key lookup pass
`pointRead` and skip scanning; callers without direct lookup pass null for `pointRead` and pay for one scan of the
candidate elements to serve a batch of lookups. Steps and bounds: [Keyed lookup](spec-algorithm-keyed-lookup.md).

## Function Specifications

### `keyedLookup(pointRead: ((K) -> E?)?, scan: () -> Sequence<E>, keyOf: (E) -> K): (K) -> E?`

Code: `algorithm/KeyedLookup.kt`

- **Visibility:** Public; `K` is any type with stable equality and hash code when indexed, `E` is non-null.
- **Responsibility:** Provide a per-key lookup function backed either by `pointRead` or by a single index of `scan`.
- **Behavior:** When `pointRead` is non-null, returns `pointRead` directly and never calls `scan` or `keyOf`. When
  `pointRead` is null, calls `scan()` once at creation, reads the entire sequence into a map keyed by `keyOf` (the
  later element wins on equal keys), and returns a function reading that map.
- **Parameters:** `pointRead`, optional direct lookup `(K) -> E?`; `scan`, producer of candidate elements when
  `pointRead` is null; `keyOf`, key extractor for each scanned element.
- **Input:** A finite sequence from `scan` when `pointRead` is null; elements and keys stay consistent during indexing.
- **Output:** A `(K) -> E?` function returning the matching element for a key, or null when no element matches.
- **Cost:** With non-null `pointRead`: zero map or sequence allocations at creation and one `pointRead` call per lookup.
  With null `pointRead`: one call to `scan`, one map holding the distinct keys, and one map read per lookup.
- **Errors:** None; exceptions thrown by `scan`, `keyOf` or `pointRead` propagate unchanged.
- **Verification:** `KeyedLookupTest` covers non-null `pointRead` skipping `scan`, null `pointRead` scanning once across
  lookups, later-wins duplicate keys, absent keys and an empty scan.

## Exception / Error Types

The function introduces no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.keyedLookup

val direct = keyedLookup<String, Int>(
    pointRead = { key -> if (key == "a") 1 else null },
    scan = { emptySequence() },
    keyOf = { it.toString() },
)
check(direct("a") == 1 && direct("b") == null)

val indexed = keyedLookup<String, Pair<String, Int>>(
    pointRead = null,
    scan = { sequenceOf("a" to 1, "a" to 2) },
    keyOf = { it.first },
)
check(indexed("a") == ("a" to 2) && indexed("b") == null)
```
