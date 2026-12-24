# Minimum children, acquisition and ancestor search

## Design Overview

Three public functions in `edu.jhu.cobra.commons.graph.algorithm` take the reads and actions
from the caller. The [algorithms](spec-algorithm-acquisition-and-checks.md) define their order and cost.

## Class / Type Specifications

The functions share no state. Only acquisition retains values across reads, in its result list.

## Function Specifications

### `requireMinimumChildren`

Code: `algorithm/MinimumChildren.kt`

```kotlin
public inline fun <N, L> requireMinimumChildren(
    node: N,
    bound: (N) -> Pair<L, Int>?,
    children: (N, L) -> Sequence<*>,
    failure: (N, L, Int, Int) -> Throwable,
): Unit
```

Read the bound once. A null bound returns without reading children. Otherwise count the finite
sequence for the given label once. Return normally at or above the minimum. Below it, throw the
failure returned for the node, label, minimum and actual count.

### `acquireAll`

Code: `algorithm/Acquisition.kt`

```kotlin
public inline fun <K, V : Any> acquireAll(
    keys: List<K>,
    lookup: (K) -> V?,
    validate: (V) -> Unit,
    create: (K) -> V,
): List<V>
```

Keep the keys stable during the call. Keys may be null. Look up each position once in order,
validating each non-null value before the next lookup. Only after all validations succeed,
create one value for each missing position in order. Return all values in key order.

### `firstAncestorOr`

Code: `algorithm/FirstAncestor.kt`

```kotlin
public inline fun <K : Any> firstAncestorOr(
    start: K,
    parentOf: (K) -> K?,
    matches: (K) -> Boolean,
    otherwise: () -> K,
): K
```

Supply a finite acyclic chain ending in null. Test the start and return the first matching element,
reading a parent only after rejection. On exhaustion call `otherwise` once and return its result.

## Exception / Error Types

All three propagate callback and iteration exceptions unchanged. A validation failure prevents
all creation. A creation failure leaves earlier creations in place.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.acquireAll
import edu.jhu.cobra.commons.graph.algorithm.firstAncestorOr
import edu.jhu.cobra.commons.graph.algorithm.requireMinimumChildren

val edges = mapOf(("root" to "item") to listOf("leaf"))
requireMinimumChildren(
    node = "root",
    bound = { "item" to 1 },
    children = { node, label -> edges[node to label].orEmpty().asSequence() },
    failure = { node, label, minimum, count -> IllegalStateException("$node needs $minimum $label, found $count") },
)

val names = mutableMapOf(1 to "one")
val values = acquireAll(
    keys = listOf(1, 2),
    lookup = names::get,
    validate = { check(it.isNotEmpty()) },
    create = { key -> key.toString().also { names[key] = it } },
)
check(values == listOf("one", "2"))

val parents = mapOf("leaf" to "root")
val found = firstAncestorOr("leaf", parents::get, matches = { it == "root" }) { "unknown" }
check(found == "root")
```
