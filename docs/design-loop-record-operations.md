# Loop record operations

## Design Overview

Code: `record/LoopRecordOperations.kt`

- **Classes** — The [loop record types](design-loop-record.md) hold the input and output data.
- **Relationships** — Two public extensions in the core module `commons-graph`, package
  `edu.jhu.cobra.commons.graph.record`, follow the [loop record operations](spec-loop-record-operations.md).
- **Abstract types** — None.
- **Exceptions** — Caller exceptions propagate unchanged.
- **Dependency roles** — The caller supplies the reference mappings and the test for self references.

## Class / Type Specifications

`LoopRecord<N>` supplies the ordered bindings. Each `LoopBinding<N>` holds its path, entry values and
ordered list of `BackEdgeValue<N>`. Neither function changes its input or keeps state between calls.

## Function Specifications

### `LoopRecord<N>.references(node: (N) -> Int, label: (Label) -> Int?, source: (N) -> Int): List<Int>`

List references in record order. For each binding, map the binding, path and entry values with `node`.
For each back edge, use `source`, `label` and `node` in that order. Omit a null label result.
Each field is mapped once, including repeated values. A mapper failure stops the call.

### `List<LoopBinding<N>>.withBackEdges(arrivals: Iterable<Pair<N, BackEdgeValue<N>>>, isSelf: (LoopBinding<N>, BackEdgeValue<N>) -> Boolean): List<LoopBinding<N>>`

Replace each binding's back edges with the arrivals keyed by its binding node, excluding values for which
`isSelf` returns true. Preserve binding and arrival order. Ignore unmatched keys and clear the back edges of
bindings without arrivals. A failed test propagates its exception.

## Exception / Error Types

Neither extension introduces an error type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.poset.Label
import edu.jhu.cobra.commons.graph.record.BackEdgeValue
import edu.jhu.cobra.commons.graph.record.LoopBinding
import edu.jhu.cobra.commons.graph.record.LoopRecord
import edu.jhu.cobra.commons.graph.record.references
import edu.jhu.cobra.commons.graph.record.withBackEdges

val bindings = listOf(LoopBinding(binding = 1, path = 2, entryValues = listOf(3), backEdges = emptyList()))
val arrivals = listOf(1 to BackEdgeValue(source = 4, label = Label("outer"), value = 5))
val rows = bindings.withBackEdges(arrivals) { binding, edge -> edge.value == binding.path }
check(rows.single().backEdges.single().value == 5)
val ids = LoopRecord(rows).references(node = { it }, label = { null }, source = { it })
check(ids == listOf(1, 2, 3, 4, 5))
```
