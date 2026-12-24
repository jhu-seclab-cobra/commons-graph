# Incomplete components design

## Design Overview

The public function in `algorithm/IncompleteComponents.kt` belongs to the core `commons-graph` module.
The [walk from one start](design-algorithm-walk.md) excludes its start. Here each initial key belongs
to the result. The [closure](design-closures.md) consumes all seeds before expansion, so reading the
seeds can build the entire reverse index without retaining a separate list of keys.
The [specification](spec-algorithm-incomplete-components.md) gives the steps and bounds.

## Class / Type Specifications

The input map associates a key `K` with a caller record `C`. Each invocation owns a reverse index from
keys to sets of dependents. The seen set of the closure is the result. No new type is required.

## Function Specifications

### `incompleteComponents`

Code: `algorithm/IncompleteComponents.kt`

```kotlin
public fun <K : Any, C> incompleteComponents(
    components: Map<K, C>,
    incomplete: (C) -> Boolean,
    dependencies: (C) -> Sequence<K?>,
): Set<K>
```

- **Responsibility** — Find every component affected by an incomplete component or a missing dependency.
- **Input** — A finite map with stable keys and finite dependency sequences. Keep the map unchanged.
  A null dependency denotes a missing target. A non-null key outside the map cannot enter the result.
- **Behavior** — For each entry in map order, apply `incomplete` and then `dependencies` once each.
  Propagate through the reverse index without consulting the caller again.
- **Output** — Keys that pass the test, have a null dependency or depend transitively on such a key.
  Iteration order is unspecified.
- **Errors** — Exceptions from either projection or sequence iteration propagate unchanged.

## Exception / Error Types

The function defines no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.incompleteComponents

val inputs = mapOf("a" to listOf("b"), "b" to listOf(null), "c" to emptyList())
val keys = incompleteComponents(inputs, incomplete = { false }, dependencies = { it.asSequence() })
check(keys == setOf("a", "b"))
```
