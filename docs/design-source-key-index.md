# Source Key Index Design

## Design Overview

- **Classes:** None; `indexSourcesByKey` is a standalone top-level function in `edu.jhu.cobra.commons.graph.index`.
- **Relationships:** Stands alone and depends on no Graph, Storage or Label type.
- **Abstract:** None; source type `S`, record type `R`, key type `K`, `outgoing` and `keyIfEligible` are parameters.
- **Exceptions:** None of its own; any exception thrown by `sources`, `outgoing` or `keyIfEligible` propagates directly.
- **Dependency roles:** `indexSourcesByKey` builds and returns a fresh mutable `HashMap` of `LinkedHashSet` values. The
  caller supplies the sources, record sequence and eligibility rule, and owns the returned map and sets.

The function lives in `SourceKeyIndex.kt` in `edu.jhu.cobra.commons.graph.index` in the core `commons-graph` module. A
caller that groups sources by an eligible key on their outgoing records runs one pass over the sources and their records,
receiving a mutable map it can extend afterward. Steps and bounds: [Source key index](spec-source-key-index.md).

## Function Specifications

### `indexSourcesByKey(sources, outgoing, keyIfEligible)`

Code: `index/SourceKeyIndex.kt`

```kotlin
public fun <S, R, K : Any> indexSourcesByKey(
    sources: Iterable<S>,
    outgoing: (S) -> Sequence<R>,
    keyIfEligible: (R) -> K?,
): MutableMap<K, MutableSet<S>>
```

- **Responsibility:** Group each source under the keys of its eligible outgoing records.
- **Behavior:** Iterates `sources` once in order, invokes `outgoing(source)` once per source, and invokes
  `keyIfEligible(record)` once per yielded record in sequence order. Non-null keys insert `source` into that key's
  `LinkedHashSet`. Null keys are ignored, and sources with no eligible record create no map entry.
- **Parameters:** `sources`, finite iterable of sources; `outgoing`, supplies the outgoing records of one source;
  `keyIfEligible`, returns the key of an eligible record or `null` otherwise.
- **Output:** A mutable `HashMap<K, MutableSet<S>>` whose sets are `LinkedHashSet`s owned by the caller.
- **Cost:** One `outgoing` call per source, one `keyIfEligible` call per record, and one set insertion per eligible
  record; makes no copy of `sources` or any record sequence.
- **Errors:** None; exceptions thrown by `sources`, `outgoing` or `keyIfEligible` propagate unchanged.

## Exception / Error Types

The file introduces no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.index.indexSourcesByKey

val records = mapOf(
    "n1" to sequenceOf("k1" to true, "k2" to false),
    "n2" to sequenceOf("k1" to true, "k1" to true),
)
val index = indexSourcesByKey(
    sources = listOf("n1", "n2"),
    outgoing = { records.getValue(it) },
    keyIfEligible = { (key, keep) -> if (keep) key else null },
)
index.getOrPut("k3") { mutableSetOf() } += "n3"
check(index["k1"]?.toList() == listOf("n1", "n2"))
check("k2" !in index)
```
