# Binding the slots of nested containers

## Design Overview

The public function in `algorithm/ContainerSlots.kt` in the core `commons-graph` module supplies
[neighbors to the closure](design-closures.md) as it binds slots. The caller supplies the
container test and all access to values. The [walk](spec-algorithm-container-slots.md) needs
no list of neighbors. Unlike `SlotWalk`, it identifies a container independently of its slots.

## Class / Type Specifications

A seed and a value read from a slot have the same type `V`. A container is a value accepted
by `isContainer`. The caller chooses the identifier type `K` and slot type `S`.

## Function Specifications

### `walkSlots`

Code: `algorithm/ContainerSlots.kt`

```kotlin
public inline fun <V, K, S> walkSlots(
    seeds: Iterable<V>,
    idOf: (V) -> K,
    crossinline isContainer: (V) -> Boolean,
    crossinline slots: (V) -> Sequence<S>,
    crossinline read: (V, S) -> Collection<V>,
    crossinline bind: (S, Collection<V>) -> Unit,
): Unit
```

- **Responsibility** — Bind nonempty slot reads across nested containers.
- **Input** — Finite seeds, reachable identifiers, slot sequences and results. Identifiers have
  stable equality and hashes. The first container represents its identifier. Keep read results
  stable through binding and iteration.
- **Behavior** — Each container supplies one snapshot at expansion. For each slot in that snapshot,
  the binding receives the nonempty collection returned by the read, including non-container values.
- **Output** — The caller observes bindings in breadth-first order through `bind`.
- **Errors** — Callback and iteration exceptions propagate.

## Exception / Error Types

The function defines no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.walkSlots

val contents = mapOf("a" to listOf("b"), "b" to listOf("leaf"))
val bound = mutableMapOf<String, Collection<String>>()
walkSlots(
    seeds = listOf("a"),
    idOf = { it },
    isContainer = contents::containsKey,
    slots = { sequenceOf(it) },
    read = { _, slot -> contents.getValue(slot) },
) { slot, values -> bound[slot] = values }
check(bound["b"] == listOf("leaf"))
```
